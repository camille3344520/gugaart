package com.gugugaga.player.apple

import androidx.compose.ui.awt.ComposeWindow
import com.gugugaga.app.player.VideoRect
import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent















internal class MacLayerHost(private val windowOf: () -> ComposeWindow?) : VideoLayerHost {
    constructor(window: ComposeWindow) : this({ window })


    private val window: ComposeWindow get() = windowOf() ?: error("the app window is not there yet")

    private val _displayHdr = MutableStateFlow(false)
    override val displayHdr: StateFlow<Boolean> get() = _displayHdr

    private var known: Set<Long> = emptySet()
    @Volatile private var mpvWindow: Pointer? = null
    private var metal: Pointer? = null
    @Volatile private var container: Pointer? = null
    @Volatile private var rect: VideoRect? = null
    @Volatile private var released = false
    private val resizeListener = object : ComponentAdapter() {
        override fun componentResized(e: ComponentEvent?) = applyAsync()
        override fun componentMoved(e: ComponentEvent?) = applyAsync()
    }


    @Volatile var ownLayer = false
        private set

    override fun prepare(client: MpvClient) {
        refreshHdr()


        if (tryOwnLayer(client)) return

        check(installOverrides()) { "this libmpv has no window class we know: its picture cannot be taken into the app window" }
        known = ObjC.onMain { appWindows().map { Pointer.nativeValue(it) }.toSet() }
        refreshHdr()


        for ((k, v) in WINDOW_OPTIONS) client.setOption(k, v)
    }


    private fun tryOwnLayer(client: MpvClient): Boolean {
        if (System.getProperty(FORCE_ADOPT_PROPERTY) == "true") return false
        try {
            client.setOption("gpu-api", "vulkan")
            client.setOption("gpu-context", "moltenvk")
        } catch (_: MpvClientException) {
            return false
        }
        val layer = ObjC.onMain {
            val l = ObjC.msg(ObjC.msg(ObjC.cls("CAMetalLayer"), "alloc")!!, "init")!!
            ObjC.transaction {
                ObjC.send(l, "setFrame:", ObjC.Rect(0.0, 0.0, IDLE_W, IDLE_H))
                ObjC.send(l, "setDrawableSize:", ObjC.Point(IDLE_W * 2, IDLE_H * 2))
            }
            l
        }
        client.setOption("wid", Pointer.nativeValue(layer).toString())
        metal = layer
        ownLayer = true
        return true
    }

    @Volatile private var core: MpvClient? = null
    private val adoptSeq = java.util.concurrent.atomic.AtomicLong()
    private var lastNudge = ""
    private var nudgeFlip = 0








    private fun scheduleAdopt(pw: Long, ph: Long) {
        val c = core ?: return
        val seq = adoptSeq.incrementAndGet()
        timer.schedule({
            if (adoptSeq.get() != seq || released) return@schedule
            runCatching {
                kotlinx.coroutines.runBlocking {
                    if (c.getProperty("osd-dimensions/w")?.toDoubleOrNull()?.toLong() == pw && c.getProperty("osd-dimensions/h")?.toDoubleOrNull()?.toLong() == ph) return@runBlocking
                    val current = c.getProperty("video-aspect-override").orEmpty()
                    val forced = current.toDoubleOrNull()?.takeIf { it > 0 && current != lastNudge }
                    val w = c.getProperty("video-dec-params/dw")?.toDoubleOrNull() ?: return@runBlocking
                    val h = c.getProperty("video-dec-params/dh")?.toDoubleOrNull()?.takeIf { it > 0 } ?: return@runBlocking
                    val base = forced ?: lastBase.takeIf { current == lastNudge && it > 0 } ?: (w / h)
                    lastBase = base
                    nudgeFlip = 1 - nudgeFlip
                    lastNudge = String.format(java.util.Locale.ROOT, "%.6f", base * (1.0 + 0.0001 * (1 + nudgeFlip)))
                    c.setProperty("video-aspect-override", lastNudge)
                    if (needsReshow(c.getProperty("pause"), c.getProperty("paused-for-cache"))) runCatching { c.command("seek", "0", "relative+exact") }
                }
            }
        }, ADOPT_DEBOUNCE_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    private var lastBase = 0.0

    override suspend fun attach(client: MpvClient) {
        core = client
        released = false
        if (metal != null) {

            ObjC.onMain {
                container?.let { ObjC.transaction { ObjC.send(it, "removeFromSuperlayer") } }
                container = null
                place(metal!!)
            }
            window.addComponentListener(resizeListener)
            apply()
            return
        }
        val deadline = System.nanoTime() + ATTACH_TIMEOUT_MS * 1_000_000
        while (true) {
            if (released) error("released while attaching")
            if (ObjC.onMain { take() }) break
            if (System.nanoTime() > deadline) error("mpv did not create its video output window (vo=${client.getProperty("current-vo")})")
            delay(15)
        }
        window.addComponentListener(resizeListener)
        apply()
    }


    private fun take(): Boolean {
        val mine = appWindows().firstOrNull { Pointer.nativeValue(it) !in known && findMetalView(it) != null } ?: return false
        val view = findMetalView(mine)!!
        val layer = ObjC.msg(view, "layer")!!
        ObjC.msg(mine, "retain")
        ObjC.msg(layer, "retain")
        ObjC.send(mine, "orderOut:", null)

        ObjC.transaction { ObjC.send(view, "setLayer:", ObjC.msg(ObjC.cls("CALayer"), "layer")) }
        mpvWindow = mine
        metal = layer
        place(layer)
        return true
    }


    private fun place(layer: Pointer) {
        val host = hostLayer() ?: error("the app window has no layer")
        ObjC.transaction {
            val box = ObjC.msg(ObjC.msg(ObjC.cls("CALayer"), "alloc")!!, "init")!!
            ObjC.send(box, "setMasksToBounds:", 1)
            ObjC.send(box, "setOpaque:", 1)
            ObjC.send(host, "insertSublayer:atIndex:", box, 0)
            ObjC.send(box, "addSublayer:", layer)
            ObjC.send(box, "release")
            container = box
        }
    }

    override fun setViewport(rect: VideoRect?) {
        this.rect = rect
        applyAsync()
    }

    private fun applyAsync() {
        if (released || container == null) return
        ObjC.onMainAsync { apply() }
    }


    private fun apply() = ObjC.onMain {
        val box = container ?: return@onMain
        val layer = metal ?: return@onMain
        val host = hostLayer() ?: return@onMain
        val bounds = ObjC.msgRect(host, "bounds")
        val flipped = ObjC.msgBool(host, "isGeometryFlipped")
        val frame = layerFrame(rect, bounds.w, bounds.h, flipped)
        ObjC.transaction {
            ObjC.send(box, "setFrame:", ObjC.Rect(frame[0], frame[1], frame[2], frame[3]))
            ObjC.send(layer, "setFrame:", ObjC.Rect(0.0, 0.0, frame[2], frame[3]))
        }
        if (ownLayer) {

            val scale = ObjC.msgDouble(Pointer(window.windowHandle), "backingScaleFactor").takeIf { it > 0 } ?: 1.0
            val pw = (frame[2] * scale).coerceAtLeast(2.0)
            val ph = (frame[3] * scale).coerceAtLeast(2.0)
            ObjC.transaction {
                ObjC.send(layer, "setContentsScale:", scale)
                ObjC.send(layer, "setDrawableSize:", ObjC.Point(pw, ph))
            }
            refreshHdr()
            scheduleAdopt(pw.toLong(), ph.toLong())
            return@onMain
        }
        val win = mpvWindow ?: return@onMain
        val ours = ObjC.msgDouble(Pointer(window.windowHandle), "backingScaleFactor").takeIf { it > 0 } ?: 1.0
        val theirs = ObjC.msgDouble(win, "backingScaleFactor").takeIf { it > 0 } ?: 1.0
        val w = (frame[2] * ours / theirs).coerceAtLeast(IDLE_W)
        val h = (frame[3] * ours / theirs).coerceAtLeast(IDLE_H)
        val cur = ObjC.msgRect(win, "frame")
        if (kotlin.math.abs(cur.w - w) > 0.01 || kotlin.math.abs(cur.h - h) > 0.01) {
            ObjC.send(win, "setFrame:display:", ObjC.Rect(cur.x, cur.y, w, h), 0)
        }
        refreshHdr()
    }


    fun refreshDisplay() = refreshHdr()

    private fun refreshHdr() {
        _displayHdr.value = runCatching {
            val handle = windowOf()?.windowHandle?.takeIf { it != 0L }
            ObjC.onMain {
                val screen = handle?.let { ObjC.msg(Pointer(it), "screen") } ?: ObjC.msg(ObjC.cls("NSScreen"), "mainScreen") ?: return@onMain false
                ObjC.msgDouble(screen, "maximumPotentialExtendedDynamicRangeColorComponentValue") > 1.0
            }
        }.getOrDefault(false)
    }

    override fun release() {
        if (released) return
        released = true
        runCatching { windowOf()?.removeComponentListener(resizeListener) }
        if (ownLayer) {

            ObjC.onMain {
                container?.let { ObjC.transaction { ObjC.send(it, "removeFromSuperlayer") } }
                container = null
                metal?.let { ObjC.send(it, "setDrawableSize:", ObjC.Point(IDLE_W * 2, IDLE_H * 2)) }
            }
            return
        }
        val parked = ObjC.onMain {
            val box = container ?: return@onMain null





            ObjC.transaction {
                ObjC.send(box, "setFrame:", ObjC.Rect(0.0, 0.0, 1.0, 1.0))
                metal?.let { ObjC.send(it, "setFrame:", ObjC.Rect(0.0, 0.0, 1.0, 1.0)) }
            }
            mpvWindow?.let { win ->
                val cur = ObjC.msgRect(win, "frame")
                ObjC.send(win, "setFrame:display:", ObjC.Rect(cur.x, cur.y, IDLE_W, IDLE_H), 0)
            }
            box
        } ?: return


        for (i in 1..2) timer.schedule({ ObjC.onMainAsync { nudge(parked, i) } }, PARK_MS * i / 3, java.util.concurrent.TimeUnit.MILLISECONDS)
        timer.schedule({ ObjC.onMainAsync { unpark(parked) } }, PARK_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
    }


    private fun nudge(box: Pointer, step: Int) {
        if (container != box || !released) return
        val win = mpvWindow ?: return
        val cur = ObjC.msgRect(win, "frame")
        ObjC.send(win, "setFrame:display:", ObjC.Rect(cur.x, cur.y, IDLE_W + 2.0 * (step % 2), IDLE_H), 0)
    }


    private fun unpark(box: Pointer) {
        if (container != box || !released) return
        ObjC.transaction { ObjC.send(box, "removeFromSuperlayer") }
        container = null
    }






    override fun dispose() {
        release()
        ObjC.onMain {
            container?.let { ObjC.transaction { ObjC.send(it, "removeFromSuperlayer") } }
            container = null
            if (ownLayer) {
                metal?.let { ObjC.send(it, "release") }
                metal = null
            }
            metal?.let { layer ->
                ObjC.transaction { ObjC.send(layer, "removeFromSuperlayer") }

                runCatching { superSetDrawableSize(layer, 1.0, 1.0) }
                ObjC.send(layer, "release")
            }
            metal = null
            mpvWindow?.let {
                ObjC.send(it, "close")
                ObjC.send(it, "release")
            }
            mpvWindow = null
        }
        released = false
        ownLayer = false
        known = emptySet()
    }

    private fun hostLayer(): Pointer? {
        val handle = windowOf()?.windowHandle ?: return null
        if (handle == 0L) return null
        val content = ObjC.msg(Pointer(handle), "contentView") ?: return null
        return ObjC.msg(content, "layer")
    }


    fun debugCounts(): Pair<Int, Int> = ObjC.onMain {
        (hostLayer()?.let { ObjC.array(ObjC.msg(it, "sublayers")).size } ?: 0) to appWindows().size
    }

    fun debugTree(): String = ObjC.onMain {
        val sb = StringBuilder()
        fun dump(l: Pointer, indent: String) {
            sb.append(indent).append(ObjC.classNameOf(l)).append(" frame=").append(ObjC.msgRect(l, "frame"))
                .append(" opaque=").append(ObjC.msgBool(l, "isOpaque")).append(" scale=").append(ObjC.msgDouble(l, "contentsScale")).append('\n')
            ObjC.array(ObjC.msg(l, "sublayers")).forEach { dump(it, "$indent  ") }
        }
        hostLayer()?.let { dump(it, "") }
        metal?.let { sb.append("metal: edr=").append(ObjC.msgBool(it, "wantsExtendedDynamicRangeContent")).append(" pixelFormat=").append(ObjC.msgLong(it, "pixelFormat")).append('\n') }
        sb.toString()
    }

    companion object {
        private const val ATTACH_TIMEOUT_MS = 5_000L

        private const val ADOPT_DEBOUNCE_MS = 40L


        const val FORCE_ADOPT_PROPERTY = "gugu.apple.adoptLayer"


        private const val PARK_MS = 360L

        private val timer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "gugu-mpv-layer").apply { isDaemon = true } }





        const val IDLE_W = 160.0
        const val IDLE_H = 90.0

        val WINDOW_OPTIONS = listOf(
            "gpu-api" to "vulkan",
            "gpu-context" to "macvk",
            "force-window" to "immediate",
            "border" to "no",
            "focus-on" to "never",
            "ontop" to "no",
            "auto-window-resize" to "no",
            "keepaspect-window" to "no",
            "native-fs" to "no",
            "window-dragging" to "no",
            "macos-menu-shortcuts" to "no",
            "macos-app-activation-policy" to "regular",
        )






        fun layerFrame(rect: VideoRect?, hostW: Double, hostH: Double, flipped: Boolean): DoubleArray {
            if (rect == null) return doubleArrayOf(0.0, 0.0, hostW, hostH)
            val y = if (flipped) rect.y.toDouble() else hostH - rect.y - rect.h
            return doubleArrayOf(rect.x.toDouble(), y, rect.w.toDouble(), rect.h.toDouble())
        }








        fun needsReshow(pause: String?, pausedForCache: String?): Boolean = pause == "yes" || pausedForCache == "yes"


        private fun superSetDrawableSize(layer: Pointer, w: Double, h: Double) {
            val objc = NativeLibrary.getInstance("objc")
            val imp = objc.getFunction("class_getMethodImplementation").invokePointer(arrayOf<Any>(ObjC.cls("CAMetalLayer"), ObjC.sel("setDrawableSize:"))) ?: return
            Function.getFunction(imp).invokeVoid(arrayOf<Any>(layer, ObjC.sel("setDrawableSize:"), ObjC.Point(w, h)))
        }

        private fun appWindows(): List<Pointer> = ObjC.array(ObjC.msg(ObjC.msg(ObjC.cls("NSApplication"), "sharedApplication")!!, "windows"))

        private fun findMetalView(win: Pointer): Pointer? {
            val content = ObjC.msg(win, "contentView") ?: return null
            return ObjC.array(ObjC.msg(content, "subviews")).firstOrNull { v ->
                ObjC.msg(v, "layer")?.let { ObjC.classNameOf(it).endsWith("MetalLayer") } == true
            }
        }



        fun interface Getter : Callback {
            fun invoke(self: Pointer?, sel: Pointer?): Long
        }

        fun interface Action0 : Callback {
            fun invoke(self: Pointer?, sel: Pointer?)
        }

        fun interface Action1 : Callback {
            fun invoke(self: Pointer?, sel: Pointer?, arg: Pointer?)
        }


        private val visible = Getter { _, _ -> 2L }
        private val no = Getter { _, _ -> 0L }
        private val nothing0 = Action0 { _, _ -> }
        private val nothing1 = Action1 { _, _, _ -> }
        @Volatile private var overridesInstalled = false


        private val WINDOW_CLASSES = listOf("swift.Window", "mpv.Window", "libmpv.Window")

        @Synchronized
        fun installOverrides(): Boolean {
            if (overridesInstalled) return true
            val objc = NativeLibrary.getInstance("objc")
            val lookUp: Function = objc.getFunction("objc_lookUpClass")
            val replace: Function = objc.getFunction("class_replaceMethod")
            val cls = WINDOW_CLASSES.firstNotNullOfOrNull { lookUp.invokePointer(arrayOf<Any>(it)) } ?: return false
            fun put(selector: String, imp: Callback, types: String) = replace.invokePointer(arrayOf<Any>(cls, ObjC.sel(selector), imp, types))
            put("occlusionState", visible, "Q@:")
            put("canBecomeKeyWindow", no, "c@:")
            put("canBecomeMainWindow", no, "c@:")
            put("makeKeyAndOrderFront:", nothing1, "v@:@")
            put("orderFront:", nothing1, "v@:@")
            put("orderFrontRegardless", nothing0, "v@:")
            put("makeKeyWindow", nothing0, "v@:")
            put("makeMainWindow", nothing0, "v@:")
            overridesInstalled = true
            return true
        }
    }
}
