package com.gugaart.desktop.mac

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.WindowState
import com.gugugaga.app.platform.WindowControls









internal class MacWindowControls(
    private val onClose: () -> Unit,
    private val native: MacFullscreen = MacFullscreen.System,
    private val requests: FullscreenRequests = FullscreenRequests(),

    handleOf: (() -> Long?)? = null,
) : WindowControls {
    private var win: java.awt.Window? = null
    private var st: WindowState? = null
    private var scope: WindowScope? = null
    private val handle: () -> Long? = handleOf ?: { (win as? androidx.compose.ui.awt.ComposeWindow)?.windowHandle?.takeIf { it != 0L } }

    private var max by mutableStateOf(false)
    private var fs by mutableStateOf(false)
    private var top by mutableStateOf(false)

    override val maximized: Boolean get() = max
    override val fullscreen: Boolean get() = fs
    override val alwaysOnTop: Boolean get() = top

    fun attach(window: java.awt.Window, state: WindowState, windowScope: WindowScope) {
        win = window
        st = state
        scope = windowScope

        window.addComponentListener(object : java.awt.event.ComponentAdapter() {
            override fun componentResized(e: java.awt.event.ComponentEvent?) = sync()
        })
        window.addWindowStateListener { sync() }
        sync()
    }

    fun sync() {
        val s = st
        val native = handle()?.let(native::isFullScreen)
        fs = native ?: (s?.placement == WindowPlacement.Fullscreen)
        max = !fs && s?.placement == WindowPlacement.Maximized
        top = win?.isAlwaysOnTop == true
    }

    override fun minimize() {
        st?.isMinimized = true
    }

    override fun toggleMaximize() {

        if (fs) return
        val s = st ?: return
        s.placement = if (s.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
        sync()
    }

    override fun close() = onClose()

    override fun setFullscreen(on: Boolean) {
        val h = handle()
        val actual = h?.let(native::isFullScreen)
        if (h == null || actual == null) {

            st?.placement = if (on) WindowPlacement.Fullscreen else WindowPlacement.Floating
            sync()
            return
        }
        if (requests.request(on, actual)) {
            native.toggle(h)

            if (win != null) for (ms in longArrayOf(FullscreenRequests.SETTLE_MS + 300, 3_000)) {
                javax.swing.Timer(ms.toInt()) { sync() }.apply { isRepeats = false }.start()
            }
        }
    }

    override fun setAlwaysOnTop(on: Boolean) {
        win?.isAlwaysOnTop = on
        top = on
    }


    @Composable
    override fun DragArea(modifier: Modifier, content: @Composable () -> Unit) {
        val sc = scope
        if (sc == null) {
            Box(modifier) { content() }
            return
        }
        Box(
            modifier.pointerInput(Unit) {
                var lastDownAt = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val t = down.uptimeMillis
                    if (t - lastDownAt < 450) {
                        lastDownAt = 0L
                        toggleMaximize()
                    } else {
                        lastDownAt = t
                    }
                }
            },
        ) {
            with(sc) { WindowDraggableArea { content() } }
        }
    }
}
