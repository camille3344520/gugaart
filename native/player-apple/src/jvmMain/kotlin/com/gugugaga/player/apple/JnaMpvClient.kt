package com.gugugaga.player.apple

import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.StringArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write









internal class JnaMpvClient(libPath: String) : MpvClient {
    private val handle: Pointer
    private val lock = ReentrantReadWriteLock()
    @Volatile private var alive = true
    @Volatile private var initialized = false
    private val channel = Channel<MpvEvent>(Channel.UNLIMITED)
    override val events: Flow<MpvEvent> = channel.receiveAsFlow()
    private val freed = CountDownLatch(1)
    private var loop: Thread? = null

    init {
        LibMpv.load(libPath)
        handle = LibMpv.mpv_create() ?: throw MpvClientException(-2, "mpv_create failed")
    }

    private fun message(code: Int): String = LibMpv.mpv_error_string(code) ?: "error $code"

    override fun setOption(name: String, value: String) {
        val r = lock.read { if (!alive) -3 else LibMpv.mpv_set_option_string(handle, name, value) }
        if (r < 0) throw MpvClientException(r, "option $name: ${message(r)}")
    }

    override fun initialize() {
        val r = offUi { lock.read { if (!alive) -3 else LibMpv.mpv_initialize(handle) } }
        if (r < 0) throw MpvClientException(r, "mpv_initialize: ${message(r)}")
        initialized = true
        loop = Thread(::runLoop, "gugu-mpv-events").apply { isDaemon = true; start() }
    }

    override suspend fun command(vararg args: String) {
        val r = offUiSuspend { lock.read { if (!alive) -3 else LibMpv.mpv_command(handle, StringArray(args, "UTF-8")) } }
        if (r < 0) throw MpvClientException(r, "${args.firstOrNull()}: ${message(r)}")
    }

    override suspend fun getProperty(name: String): String? = offUiSuspend { getPropertyNow(name) }


    fun getPropertyNow(name: String): String? = lock.read { if (!alive) null else LibMpv.getString(handle, name) }

    override fun setProperty(name: String, value: String): Boolean {
        val set = { lock.read { alive && LibMpv.mpv_set_property_string(handle, name, value) >= 0 } }
        if (!onUiThread()) return set()

        ioExecutor.execute { set() }
        return true
    }

    override fun observe(name: String, format: MpvFormat) {
        val f = when (format) {
            MpvFormat.String -> LibMpv.FORMAT_STRING
            MpvFormat.Flag -> LibMpv.FORMAT_FLAG
            MpvFormat.Int64 -> LibMpv.FORMAT_INT64
            MpvFormat.Double -> LibMpv.FORMAT_DOUBLE
        }
        lock.read { if (alive) LibMpv.mpv_observe_property(handle, 0, name, f) }
    }

    override suspend fun still(maxWidth: Int): MpvStill? = offUiSuspend {
        lock.read {
            if (!alive) return@read null
            val node = Memory(LibMpv.NODE_SIZE).apply { clear() }
            if (LibMpv.mpv_command_ret(handle, StringArray(arrayOf("screenshot-raw", "video"), "UTF-8"), node) < 0) return@read null
            try {
                readStill(node, maxWidth)
            } finally {
                LibMpv.mpv_free_node_contents(node)
            }
        }
    }


    private fun readStill(node: Pointer, maxWidth: Int): MpvStill? {
        if (node.getInt(8) != LibMpv.FORMAT_NODE_MAP) return null
        val list = node.getPointer(0) ?: return null
        val num = list.getInt(0)
        val values = list.getPointer(8) ?: return null
        val keys = list.getPointer(16) ?: return null
        var w = 0
        var h = 0
        var stride = 0
        var format: String? = null
        var data: Pointer? = null
        var size = 0L
        for (i in 0 until num) {
            val key = keys.getPointer(i * 8L)?.getString(0) ?: continue
            val v = values.share(i * LibMpv.NODE_SIZE)
            when (key) {
                "w" -> w = v.getLong(0).toInt()
                "h" -> h = v.getLong(0).toInt()
                "stride" -> stride = v.getLong(0).toInt()
                "format" -> format = v.getPointer(0)?.getString(0)
                "data" -> if (v.getInt(8) == LibMpv.FORMAT_BYTE_ARRAY) v.getPointer(0)?.let { ba ->
                    data = ba.getPointer(0)
                    size = ba.getLong(8)
                }
            }
        }
        val src = data ?: return null
        if (w <= 0 || h <= 0 || stride < w * 4 || format != "bgr0" || size < stride.toLong() * h) return null
        val step = ((w + maxWidth - 1) / maxWidth).coerceAtLeast(1)
        val ow = (w + step - 1) / step
        val oh = (h + step - 1) / step
        val out = ByteArray(ow * oh * 4)
        if (step == 1) {
            for (y in 0 until h) src.read(y.toLong() * stride, out, y * w * 4, w * 4)
        } else {
            val row = ByteArray(w * 4)
            for (oy in 0 until oh) {
                src.read((oy * step).toLong() * stride, row, 0, row.size)
                var o = oy * ow * 4
                var x = 0
                while (x < w) {
                    System.arraycopy(row, x * 4, out, o, 4)
                    o += 4
                    x += step
                }
            }
        }
        return MpvStill(ow, oh, out)
    }

    override fun destroy() {
        lock.write {
            if (!alive) return
            alive = false
        }
        if (!initialized) {
            LibMpv.mpv_terminate_destroy(handle)
            channel.close()
            return
        }
        LibMpv.mpv_wakeup(handle)

        if (!onUiThread()) freed.await(10, TimeUnit.SECONDS)
    }





    fun <T> withHandle(block: (Pointer) -> T): T? = lock.read { if (!alive) null else block(handle) }


    fun awaitFreed(timeoutMs: Long): Boolean = freed.await(timeoutMs, TimeUnit.MILLISECONDS)

    private fun runLoop() {
        try {
            while (alive) {
                val ev = LibMpv.mpv_wait_event(handle, 0.5)
                val id = ev.getInt(0)
                if (id == LibMpv.EVENT_NONE) continue
                val data = ev.getPointer(16)
                val out: MpvEvent? = when (id) {
                    LibMpv.EVENT_SHUTDOWN -> MpvEvent.Shutdown
                    LibMpv.EVENT_START_FILE -> MpvEvent.StartFile
                    LibMpv.EVENT_FILE_LOADED -> MpvEvent.FileLoaded
                    LibMpv.EVENT_END_FILE -> MpvEvent.EndFile(endReason(data?.getInt(0) ?: -1), data?.getInt(4) ?: 0)
                    LibMpv.EVENT_PLAYBACK_RESTART -> MpvEvent.PlaybackRestart
                    LibMpv.EVENT_VIDEO_RECONFIG -> MpvEvent.VideoReconfig
                    LibMpv.EVENT_AUDIO_RECONFIG -> MpvEvent.AudioReconfig
                    LibMpv.EVENT_PROPERTY_CHANGE -> data?.let(::property)
                    else -> null
                }
                if (out != null) channel.trySend(out)
                if (id == LibMpv.EVENT_SHUTDOWN) break
            }
        } finally {
            lock.write { alive = false }
            LibMpv.mpv_terminate_destroy(handle)
            channel.close()
            freed.countDown()

            relieveMallocPressure()
        }
    }








    private fun relieveMallocPressure() {
        runCatching { NativeLibrary.getInstance("System").getFunction("malloc_zone_pressure_relief").invokeLong(arrayOf<Any?>(null, 0L)) }
    }


    private fun property(p: Pointer): MpvEvent.Property {
        val name = p.getPointer(0).getString(0)
        val value = p.getPointer(16)
        val v: Any? = if (value == null) null else when (p.getInt(8)) {
            LibMpv.FORMAT_STRING -> value.getPointer(0)?.getString(0, "UTF-8")
            LibMpv.FORMAT_FLAG -> value.getInt(0) != 0
            LibMpv.FORMAT_INT64 -> value.getLong(0)
            LibMpv.FORMAT_DOUBLE -> value.getDouble(0)
            else -> null
        }
        return MpvEvent.Property(name, v)
    }

    private fun endReason(r: Int) = when (r) {
        0 -> EndReason.Eof
        2 -> EndReason.Stop
        3 -> EndReason.Quit
        4 -> EndReason.Error
        5 -> EndReason.Redirect
        else -> EndReason.Other
    }





    private fun onUiThread(): Boolean = Thread.currentThread().name.startsWith("AWT-EventQueue") || ObjC.isMainThread()

    private fun <T> offUi(block: () -> T): T {
        if (!onUiThread()) return block()
        return java.util.concurrent.CompletableFuture.supplyAsync(block, ioExecutor).get()
    }

    private suspend fun <T> offUiSuspend(block: () -> T): T = if (onUiThread()) withContext(Dispatchers.IO) { block() } else block()

    private companion object {
        val ioExecutor = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r, "gugu-mpv-call").apply { isDaemon = true } }
    }
}
