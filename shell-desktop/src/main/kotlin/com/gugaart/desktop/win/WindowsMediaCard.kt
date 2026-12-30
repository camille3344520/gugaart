package com.gugaart.desktop.win

import com.sun.jna.Callback
import com.sun.jna.CallbackReference
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit










internal class WindowsMediaCard(

    private val window: () -> Long,

    private val onKey: (MediaKey) -> Unit,

    private val log: (String) -> Unit,
) : MediaCardHost {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "gugu-media").apply { isDaemon = true } }
    @Volatile private var dead = false


    private var controls: Pointer? = null
    private var updater: Pointer? = null
    private val token = Memory(8)
    private var shown: ByteArray? = null
    private val pressed by lazy { ButtonHandler { args -> button(args) } }

    override fun show(card: SystemCard, picture: ByteArray?) = later {
        val c = controls ?: open() ?: return@later
        val u = updater!!
        ok("Type", call(u, UPDATER_PUT_TYPE, TYPE_VIDEO))
        val video = out(u, UPDATER_VIDEO)
        try {
            withString(card.title) { ok("Title", call(video, VIDEO_PUT_TITLE, it)) }
            withString(card.line) { ok("Subtitle", call(video, VIDEO_PUT_SUBTITLE, it)) }
        } finally {
            release(video)
        }
        if (picture !== shown) {
            thumbnail(u, picture)
            shown = picture
        }
        ok("Update", call(u, UPDATER_UPDATE))
        ok("IsPlayEnabled", call(c, PUT_PLAY, flag(card.canPlay)))
        ok("IsPauseEnabled", call(c, PUT_PAUSE, flag(card.canPlay)))
        ok("IsNextEnabled", call(c, PUT_NEXT, flag(card.next)))
        ok("IsPreviousEnabled", call(c, PUT_PREVIOUS, flag(card.prev)))
        ok("PlaybackStatus", call(c, PUT_STATUS, card.status.native))
        ok("IsEnabled", call(c, PUT_ENABLED, flag(true)))
    }

    override fun clear() = later {
        val c = controls ?: return@later
        val u = updater!!
        shown = null
        ok("IsEnabled", call(c, PUT_ENABLED, flag(false)))
        ok("ClearAll", call(u, UPDATER_CLEAR))
        ok("Update", call(u, UPDATER_UPDATE))
        ok("PlaybackStatus", call(c, PUT_STATUS, STATUS_CLOSED))
    }

    override fun close() {
        later {
            val c = controls ?: return@later
            call(c, REMOVE_BUTTON, token.getLong(0))
            updater?.let(::release)
            release(c)
            controls = null
            updater = null
        }
        worker.shutdown()
    }


    private fun later(block: () -> Unit) {
        if (dead || worker.isShutdown) return
        runCatching {
            worker.execute {
                if (dead) return@execute
                try {
                    block()
                } catch (t: Throwable) {
                    dead = true
                    log("[media] 系统媒体卡片不可用：${t.message ?: t::class.simpleName}")

                    controls?.let { runCatching { call(it, PUT_ENABLED, flag(false)) } }
                }
            }
        }
    }


    private fun open(): Pointer? {
        val hwnd = window()
        if (hwnd == 0L) return null
        ok("RoInitialize", COMBASE.getFunction("RoInitialize").invokeInt(arrayOf<Any?>(RO_INIT_MULTITHREADED)))
        val interop = factory("Windows.Media.SystemMediaTransportControls", IID_INTEROP)
        val c = try {
            out(interop, INTEROP_FOR_WINDOW, Pointer(hwnd), guid(IID_CONTROLS))
        } finally {
            release(interop)
        }
        controls = c
        updater = out(c, DISPLAY_UPDATER)
        ok("add_ButtonPressed", call(c, ADD_BUTTON, pressed.pointer, token))
        return c
    }

    private fun button(args: Pointer) {
        val b = IntByReference()
        if (call(args, ARGS_BUTTON, b) >= 0) MediaKey.of(b.value)?.let(onKey)
    }


    private fun thumbnail(u: Pointer, picture: ByteArray?) {
        if (picture == null || picture.isEmpty()) {
            ok("Thumbnail", call(u, UPDATER_PUT_THUMBNAIL, null))
            return
        }
        val bytes = Memory(picture.size.toLong()).apply { write(0, picture, 0, picture.size) }
        val memory = SHLWAPI.getFunction("SHCreateMemStream").invokePointer(arrayOf<Any?>(bytes, picture.size)) ?: error("SHCreateMemStream")
        val held = mutableListOf(memory)
        try {
            val stream = PointerByReference()
            ok("CreateRandomAccessStreamOverStream", SHCORE.getFunction("CreateRandomAccessStreamOverStream").invokeInt(arrayOf<Any?>(memory, 0, guid(IID_STREAM), stream)))
            held += stream.value
            val references = factory("Windows.Storage.Streams.RandomAccessStreamReference", IID_REFERENCES).also { held += it }
            val reference = out(references, REFERENCES_FROM_STREAM, stream.value).also { held += it }
            ok("Thumbnail", call(u, UPDATER_PUT_THUMBNAIL, reference))
        } finally {
            held.forEach(::release)
        }
    }


    internal fun readBack(): String? = ask {
        val c = controls ?: return@ask null
        val u = updater!!

        val video = PointerByReference().also { call(u, UPDATER_VIDEO, it) }.value
        fun bool(slot: Int) = Memory(1).also { ok("get $slot", call(c, slot, it)) }.getByte(0).toInt()
        fun text(slot: Int): String {
            val h = video?.let { out(it, slot, orNull = true) } ?: return ""
            return try {
                COMBASE.getFunction("WindowsGetStringRawBuffer").invokePointer(arrayOf<Any?>(h, null)).getWideString(0)
            } finally {
                COMBASE.getFunction("WindowsDeleteString").invokeInt(arrayOf<Any?>(h))
            }
        }
        val status = IntByReference().also { ok("get status", call(c, PUT_STATUS - 1, it)) }.value
        val picture = out(u, UPDATER_PUT_THUMBNAIL - 1, orNull = true)?.also(::release) != null
        try {
            "${text(VIDEO_PUT_TITLE - 1)} | ${text(VIDEO_PUT_SUBTITLE - 1)} | $status | play=${bool(PUT_PLAY - 1)} pause=${bool(PUT_PAUSE - 1)} prev=${bool(PUT_PREVIOUS - 1)} next=${bool(PUT_NEXT - 1)} | picture=$picture | on=${bool(PUT_ENABLED - 1)}"
        } finally {
            video?.let(::release)
        }
    }


    internal fun press(native: Int): Int? = ask {
        val args = FakeArgs(native)
        call(pressed.pointer, 3, null, args.pointer).also { java.lang.ref.Reference.reachabilityFence(args) }
    }

    private fun <T> ask(block: () -> T): T? {
        val done = CompletableFuture<T?>()
        later { done.complete(runCatching(block).getOrNull()) }
        return runCatching { done.get(3, TimeUnit.SECONDS) }.getOrNull()
    }



    fun interface Query : Callback { fun invoke(self: Pointer?, iid: Pointer?, out: Pointer?): Int }
    fun interface Count : Callback { fun invoke(self: Pointer?): Int }
    fun interface Pressed : Callback { fun invoke(self: Pointer?, sender: Pointer?, args: Pointer?): Int }
    fun interface GetButton : Callback { fun invoke(self: Pointer?, out: Pointer?): Int }





    private class ButtonHandler(onPress: (Pointer) -> Unit) {
        private val known = listOf(IID_UNKNOWN, IID_AGILE, IID_HANDLER).map { guid(it).getByteArray(0, 16) }
        private val query = Query { self, iid, out ->
            val mine = iid != null && known.any { it.contentEquals(iid.getByteArray(0, 16)) }
            out?.setPointer(0, if (mine) self else null)
            if (mine) 0 else E_NOINTERFACE
        }
        private val addRef = Count { 2 }
        private val releaseRef = Count { 1 }
        private val invoke = Pressed { _, _, args ->

            try {
                if (args != null) onPress(args)
            } catch (_: Throwable) {
            }
            0
        }
        private val table = tableOf(query, addRef, releaseRef, invoke)
        private val self = Memory(8).apply { setPointer(0, table) }
        val pointer: Pointer get() = self
    }


    private class FakeArgs(native: Int) {
        private val nothing = Count { 1 }
        private val button = GetButton { _, out -> out?.setInt(0, native); 0 }
        private val table = tableOf(nothing, nothing, nothing, nothing, nothing, nothing, button)
        private val self = Memory(8).apply { setPointer(0, table) }
        val pointer: Pointer get() = self
    }

    private companion object {
        val COMBASE: NativeLibrary by lazy { NativeLibrary.getInstance("combase") }
        val SHCORE: NativeLibrary by lazy { NativeLibrary.getInstance("shcore") }
        val SHLWAPI: NativeLibrary by lazy { NativeLibrary.getInstance("shlwapi") }

        const val RO_INIT_MULTITHREADED = 1
        const val E_NOINTERFACE = 0x80004002.toInt()
        const val TYPE_VIDEO = 2
        const val STATUS_CLOSED = 0

        const val IID_UNKNOWN = "00000000-0000-0000-c000-000000000046"
        const val IID_AGILE = "94ea2b94-e9cc-49e0-c0ff-ee64ca8f5b90"
        const val IID_INTEROP = "ddb0472d-c911-4a1f-86d9-dc3d71a95f5a"
        const val IID_CONTROLS = "99fa3ff4-1742-42a6-902e-087d41f965ec"
        const val IID_STREAM = "905a0fe1-bc53-11df-8c49-001e4fc686da"
        const val IID_REFERENCES = "857309dc-3fbf-4e7d-986f-ef3b1a07a964"

        const val IID_HANDLER = "0557e996-7b23-5bae-aa81-ea0d671143a4"


        const val INTEROP_FOR_WINDOW = 6
        const val PUT_STATUS = 7
        const val DISPLAY_UPDATER = 8
        const val PUT_ENABLED = 11
        const val PUT_PLAY = 13
        const val PUT_PAUSE = 17
        const val PUT_PREVIOUS = 25
        const val PUT_NEXT = 27
        const val ADD_BUTTON = 32
        const val REMOVE_BUTTON = 33
        const val UPDATER_PUT_TYPE = 7
        const val UPDATER_PUT_THUMBNAIL = 11
        const val UPDATER_VIDEO = 13
        const val UPDATER_CLEAR = 16
        const val UPDATER_UPDATE = 17
        const val VIDEO_PUT_TITLE = 7
        const val VIDEO_PUT_SUBTITLE = 9
        const val ARGS_BUTTON = 6
        const val REFERENCES_FROM_STREAM = 8

        fun flag(on: Boolean): Byte = if (on) 1 else 0

        fun ok(what: String, hr: Int) {
            if (hr < 0) error("$what 0x${Integer.toHexString(hr)}")
        }

        fun call(o: Pointer, slot: Int, vararg args: Any?): Int =
            Function.getFunction(o.getPointer(0).getPointer(slot * 8L), Function.ALT_CONVENTION).invokeInt(arrayOf<Any?>(o, *args))


        fun out(o: Pointer, slot: Int, vararg args: Any?): Pointer = out(o, slot, *args, orNull = false)!!

        fun out(o: Pointer, slot: Int, vararg args: Any?, orNull: Boolean): Pointer? {
            val r = PointerByReference()
            ok("slot $slot", call(o, slot, *args, r))
            return r.value ?: if (orNull) null else error("slot $slot: null")
        }

        fun release(o: Pointer) {
            call(o, 2)
        }

        fun guid(s: String): Memory {
            val u = UUID.fromString(s)
            val hi = u.mostSignificantBits
            return Memory(16).apply {
                setInt(0, (hi ushr 32).toInt())
                setShort(4, (hi ushr 16).toShort())
                setShort(6, hi.toShort())
                for (i in 0 until 8) setByte(8L + i, (u.leastSignificantBits ushr (56 - 8 * i)).toByte())
            }
        }

        fun withString(s: String, block: (Pointer?) -> Unit) {
            val h = PointerByReference()
            ok("WindowsCreateString", COMBASE.getFunction("WindowsCreateString").invokeInt(arrayOf<Any?>(WString(s), s.length, h)))
            try {
                block(h.value)
            } finally {
                COMBASE.getFunction("WindowsDeleteString").invokeInt(arrayOf<Any?>(h.value))
            }
        }

        fun factory(name: String, iid: String): Pointer {
            val r = PointerByReference()
            withString(name) { ok(name, COMBASE.getFunction("RoGetActivationFactory").invokeInt(arrayOf<Any?>(it, guid(iid), r))) }
            return r.value ?: error(name)
        }

        fun tableOf(vararg methods: Callback): Memory =
            Memory(8L * methods.size).apply { methods.forEachIndexed { i, m -> setPointer(8L * i, CallbackReference.getFunctionPointer(m)) } }
    }
}
