package com.gugugaga.desktop.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.awt.ComposeDialog
import com.gugugaga.desktop.mpv.VideoHostLike
import com.gugugaga.desktop.mpv.Viewport
import com.gugugaga.desktop.win32.Win32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinUser
import java.awt.Canvas
import java.awt.Color
import java.awt.Dialog
import java.awt.Frame
import java.awt.Graphics
import java.awt.Rectangle
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.SwingUtilities
import kotlin.math.roundToInt









class VideoCanvas(bg: Color) : Canvas() {
    init {
        background = bg
        isFocusable = false
    }


    var paintBase = true

    override fun paint(g: Graphics) {
        if (!paintBase) return
        g.color = background
        g.fillRect(0, 0, width, height)
    }

    override fun update(g: Graphics) = paint(g)
}


















@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class VideoStage(
    title: String,
    neutral: Color,
    initial: Rectangle,
    alwaysOnTop: Boolean,

    onKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { false },

    private val onCloseRequest: (() -> Unit)? = null,
    content: @Composable (VideoStage) -> Unit,
) : VideoHostLike {

    var alwaysOnTop: Boolean = alwaysOnTop
        private set


    var onStateChange: () -> Unit = {}
    val frame: Frame = Frame(title)
    val canvas = VideoCanvas(neutral)
    val ui: ComposeDialog = ComposeDialog(frame, Dialog.ModalityType.MODELESS)

    @Volatile var stageHwnd = 0L
        private set
    @Volatile var uiHwnd = 0L
        private set
    @Volatile var canvasHwnd = 0L
        private set

    private var viewport: Viewport = Viewport.Fullscreen
    private var fullscreenSaved: Win32.R? = null
    val isFullscreen: Boolean get() = fullscreenSaved != null
    private var dragStartCursor: Pair<Int, Int>? = null
    private var dragStartRect: Win32.R? = null

    @Volatile var followCorrections = 0
        private set

    var repaintOnResize = true

    init {
        frame.isUndecorated = true
        frame.background = neutral
        frame.layout = null
        frame.isAlwaysOnTop = alwaysOnTop
        frame.bounds = initial
        frame.add(canvas)
        canvas.setBounds(0, 0, initial.width, initial.height)

        ui.isUndecorated = true
        ui.isTransparent = true
        ui.isAlwaysOnTop = alwaysOnTop
        ui.bounds = initial
        ui.title = title
        ui.setContent(onPreviewKeyEvent = onKey, onKeyEvent = { false }) { content(this@VideoStage) }

        frame.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) {
                layoutCanvas()
                if (repaintOnResize) frame.repaint()
            }
        })
        ui.addComponentListener(object : ComponentAdapter() {
            override fun componentMoved(e: ComponentEvent) = followUi()
            override fun componentResized(e: ComponentEvent) = followUi()
        })
        frame.addWindowListener(object : WindowAdapter() {

            override fun windowActivated(e: WindowEvent) {
                if (ui.isVisible && frame.extendedState and Frame.ICONIFIED == 0) {
                    ui.toFront()
                    focusUiContent()
                }
            }
            override fun windowClosing(e: WindowEvent) = closeRequested()
            override fun windowIconified(e: WindowEvent) = onStateChange()
            override fun windowDeiconified(e: WindowEvent) = onStateChange()
        })
        ui.defaultCloseOperation = javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE
        ui.addWindowListener(object : WindowAdapter() {

            override fun windowClosing(e: WindowEvent) = closeRequested()
        })
    }

    private fun closeRequested() {
        val cb = onCloseRequest
        if (cb != null) cb() else dispose()
    }


    override val hwnd: Long get() = canvasHwnd





    fun focusUiContent() {
        val target = ui.mostRecentFocusOwner?.takeIf { it !== ui } ?: firstFocusable(ui.contentPane)
        (target ?: ui).requestFocus()
    }

    private fun firstFocusable(c: java.awt.Container): java.awt.Component? {
        for (child in c.components) {
            if (child.isFocusable && child.isVisible && child !is java.awt.Container) return child
            if (child is java.awt.Container) {
                if (child.isFocusable && child.isVisible && child.componentCount == 0) return child
                firstFocusable(child)?.let { return it }
            }
        }
        return null
    }

    fun show() {
        frame.isVisible = true
        stageHwnd = Win32.hwndOf(frame)
        canvasHwnd = Win32.hwndOf(canvas)

        for (h in listOf(stageHwnd, canvasHwnd)) {
            val st = Win32.style(h)
            if (st and Win32.WS_CLIPCHILDREN == 0L) Win32.setStyle(h, st or Win32.WS_CLIPCHILDREN)
        }
        frame.repaint()
        canvas.repaint()
        ui.isVisible = true
        uiHwnd = ui.windowHandle
    }


    val scale: Double get() = frame.graphicsConfiguration.defaultTransform.scaleX




    override fun setViewport(v: Viewport) {
        if (SwingUtilities.isEventDispatchThread()) {
            viewport = v
            layoutCanvas()
        } else SwingUtilities.invokeLater { setViewport(v) }
    }






    fun layoutCanvas() {
        val w = frame.width
        val h = frame.height
        val r = when (val v = viewport) {
            Viewport.Fullscreen -> Rectangle(0, 0, w, h)
            is Viewport.Rect -> Rectangle(v.x, v.y, maxOf(1, v.w), maxOf(1, v.h))
        }
        if (canvas.bounds != r) {
            canvas.bounds = r
            if (repaintOnResize) frame.repaint()
        }
    }




    fun moveToDevice(x: Int, y: Int) {
        val r = Win32.rect(stageHwnd) ?: return
        val nr = Win32.R(x, y, x + r.width, y + r.height)
        Win32.deferMove(listOf(stageHwnd to nr, uiHwnd to nr), moveOnly = true)
    }


    fun setDeviceBounds(nr: Win32.R) {
        Win32.deferMove(listOf(stageHwnd to nr, uiHwnd to nr))

        val s = scale
        val w = (nr.width / s).roundToInt()
        val h = (nr.height / s).roundToInt()
        val r = when (val v = viewport) {
            Viewport.Fullscreen -> Rectangle(0, 0, w, h)
            is Viewport.Rect -> Rectangle(v.x, v.y, maxOf(1, v.w), maxOf(1, v.h))
        }
        canvas.bounds = r

        if (repaintOnResize) frame.repaint(0, 0, w, h)
    }

    fun setUserBounds(r: Rectangle) {
        val s = scale
        val dx = frame.graphicsConfiguration.bounds.x
        val dy = frame.graphicsConfiguration.bounds.y

        setDeviceBounds(
            Win32.R(
                ((r.x - dx) * s + dx).roundToInt(),
                ((r.y - dy) * s + dy).roundToInt(),
                ((r.x - dx + r.width) * s + dx).roundToInt(),
                ((r.y - dy + r.height) * s + dy).roundToInt(),
            ),
        )
    }


    private fun followUi() {
        if (stageHwnd == 0L || uiHwnd == 0L) return
        val u = Win32.rect(uiHwnd) ?: return
        val s = Win32.rect(stageHwnd) ?: return
        if (u != s && !Win32.isIconic(stageHwnd)) {
            followCorrections++
            Win32.deferMove(listOf(stageHwnd to u))
            layoutCanvas()
        }
    }


    fun dragBegin() {
        if (isFullscreen) return
        dragStartCursor = Win32.cursor()
        dragStartRect = Win32.rect(stageHwnd)
    }

    fun dragUpdate() {
        val c0 = dragStartCursor ?: return
        val r0 = dragStartRect ?: return
        val (cx, cy) = Win32.cursor()
        if (isMaximized) {

            if (kotlin.math.abs(cx - c0.first) < 6 && kotlin.math.abs(cy - c0.second) < 6) return
            val saved = maximizedSaved ?: return
            val fx = (c0.first - r0.left).toDouble() / maxOf(1, r0.width)
            val nl = (cx - fx * saved.width).roundToInt()
            val nt = r0.top + (cy - c0.second)
            maximizedSaved = null
            val nr = Win32.R(nl, nt, nl + saved.width, nt + saved.height)
            setDeviceBounds(nr)
            dragStartCursor = cx to cy
            dragStartRect = nr
            onStateChange()
            return
        }
        moveToDevice(r0.left + cx - c0.first, r0.top + cy - c0.second)
    }

    fun dragEnd() {
        dragStartCursor = null
        dragStartRect = null
    }




    fun monitorRect(): Win32.R {
        val u = User32.INSTANCE
        val mon = u.MonitorFromWindow(Win32.hwnd(stageHwnd), WinUser.MONITOR_DEFAULTTONEAREST)
        val mi = WinUser.MONITORINFO()
        u.GetMonitorInfo(mon, mi)
        return Win32.R(mi.rcMonitor.left, mi.rcMonitor.top, mi.rcMonitor.right, mi.rcMonitor.bottom)
    }





    fun setFullscreen(on: Boolean) {
        if (on == isFullscreen) return
        if (on) {
            fullscreenSaved = Win32.rect(stageHwnd)
            frame.isAlwaysOnTop = true
            ui.isAlwaysOnTop = true
            setDeviceBounds(monitorRect())
        } else {
            val saved = fullscreenSaved ?: return
            fullscreenSaved = null
            setDeviceBounds(saved)
            applyTopmost()


            for (ms in listOf(250, 900)) javax.swing.Timer(ms) { if (!isFullscreen) applyTopmost() }.apply { isRepeats = false; start() }
        }
        ui.toFront()
        focusUiContent()
        onStateChange()
    }

    private fun applyTopmost() {
        frame.isAlwaysOnTop = alwaysOnTop
        ui.isAlwaysOnTop = alwaysOnTop
    }

    fun setAlwaysOnTop(on: Boolean) {
        alwaysOnTop = on
        if (!isFullscreen) applyTopmost()
        onStateChange()
    }



    private var maximizedSaved: Win32.R? = null
    val isMaximized: Boolean get() = maximizedSaved != null


    fun workAreaRect(): Win32.R {
        val u = User32.INSTANCE
        val mon = u.MonitorFromWindow(Win32.hwnd(stageHwnd), WinUser.MONITOR_DEFAULTTONEAREST)
        val mi = WinUser.MONITORINFO()
        u.GetMonitorInfo(mon, mi)
        return Win32.R(mi.rcWork.left, mi.rcWork.top, mi.rcWork.right, mi.rcWork.bottom)
    }

    fun setMaximized(on: Boolean) {
        if (isFullscreen || on == isMaximized) return
        if (on) {
            maximizedSaved = Win32.rect(stageHwnd)
            setDeviceBounds(workAreaRect())
        } else {
            val saved = maximizedSaved ?: return
            maximizedSaved = null
            setDeviceBounds(saved)
        }
        onStateChange()
    }

    fun toggleMaximized() = setMaximized(!isMaximized)


    val normalDeviceRect: Win32.R? get() = maximizedSaved ?: fullscreenSaved ?: Win32.rect(stageHwnd)




    object Edge {
        const val LEFT = 1
        const val TOP = 2
        const val RIGHT = 4
        const val BOTTOM = 8
    }

    private var resizeEdges = 0
    private var resizeStartCursor: Pair<Int, Int>? = null
    private var resizeStartRect: Win32.R? = null


    var minUserSize = java.awt.Dimension(640, 400)

    fun resizeBegin(edges: Int) {
        if (isFullscreen || isMaximized) return
        resizeEdges = edges
        resizeStartCursor = Win32.cursor()
        resizeStartRect = Win32.rect(stageHwnd)
    }

    fun resizeUpdate() {
        val c0 = resizeStartCursor ?: return
        val r0 = resizeStartRect ?: return
        val (cx, cy) = Win32.cursor()
        val dx = cx - c0.first
        val dy = cy - c0.second
        val minW = (minUserSize.width * scale).roundToInt()
        val minH = (minUserSize.height * scale).roundToInt()
        var l = r0.left
        var t = r0.top
        var r = r0.right
        var b = r0.bottom
        if (resizeEdges and Edge.LEFT != 0) l = minOf(r0.left + dx, r0.right - minW)
        if (resizeEdges and Edge.RIGHT != 0) r = maxOf(r0.right + dx, r0.left + minW)
        if (resizeEdges and Edge.TOP != 0) t = minOf(r0.top + dy, r0.bottom - minH)
        if (resizeEdges and Edge.BOTTOM != 0) b = maxOf(r0.bottom + dy, r0.top + minH)
        val nr = Win32.R(l, t, r, b)
        if (nr != Win32.rect(stageHwnd)) setDeviceBounds(nr)
    }

    fun resizeEnd() {
        resizeEdges = 0
        resizeStartCursor = null
        resizeStartRect = null
    }



    fun setNeutral(c: Color) {
        if (frame.background == c && canvas.background == c) return
        frame.background = c
        canvas.background = c
        frame.repaint()
        canvas.repaint()
    }




    fun minimize() {
        frame.extendedState = frame.extendedState or Frame.ICONIFIED
        onStateChange()
    }

    fun restore() {
        frame.extendedState = Frame.NORMAL
        if (!ui.isVisible) ui.isVisible = true
        ui.toFront()
    }

    fun dispose() {
        ui.dispose()
        frame.dispose()
    }
}
