package com.gugaart.desktop

import com.gugugaga.desktop.player.VideoStage
import com.gugugaga.desktop.win32.Win32
import java.awt.Dimension
import java.awt.Frame
import java.awt.GraphicsConfiguration
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import kotlin.math.roundToInt






internal val PAGE_MINIMUM = Dimension(1100, 720)


internal val PLAYER_MINIMUM = Dimension(640, 420)


internal fun windowMinimum(player: Boolean, work: Rectangle): Dimension {
    val want = if (player) PLAYER_MINIMUM else PAGE_MINIMUM
    return Dimension(minOf(want.width, work.width), minOf(want.height, work.height))
}


internal fun fitWindow(bounds: Rectangle, min: Dimension, work: Rectangle): Rectangle {
    if (bounds.width >= min.width && bounds.height >= min.height) return bounds
    val w = maxOf(bounds.width, min.width)
    val h = maxOf(bounds.height, min.height)
    val x = bounds.x.coerceIn(work.x, maxOf(work.x, work.x + work.width - w))
    val y = bounds.y.coerceIn(work.y, maxOf(work.y, work.y + work.height - h))
    return Rectangle(x, y, w, h)
}


internal fun openWindow(saved: Rectangle, work: Rectangle): Rectangle {
    if (saved.width <= work.width && saved.height <= work.height) return saved
    return fitWindow(Rectangle(saved.x, saved.y, 0, 0), Dimension(minOf(saved.width, work.width), minOf(saved.height, work.height)), work)
}


internal fun openOnItsScreen(saved: Rectangle): Rectangle {
    fun shared(on: GraphicsConfiguration) = on.bounds.intersection(saved).let { if (it.isEmpty) 0L else it.width.toLong() * it.height }
    val on = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration }.maxByOrNull(::shared) ?: return saved
    return openWindow(saved, workArea(on))
}


internal fun workArea(on: GraphicsConfiguration): Rectangle {
    val b = on.bounds
    val i = Toolkit.getDefaultToolkit().getScreenInsets(on)
    return Rectangle(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom)
}





internal class StageMinimum(private val stage: VideoStage) {

    var player = false
        set(v) {
            if (field == v) return
            field = v
            apply()
        }

    init {
        stage.frame.addPropertyChangeListener("graphicsConfiguration") { apply() }
    }

    fun apply() {
        val work = workArea(stage.frame.graphicsConfiguration)
        val min = windowMinimum(player, work)
        stage.minUserSize = min


        if (!stage.isFullscreen && !stage.isMaximized && !minimized) {
            val now = userBounds()
            val to = fitWindow(now, min, work)

            if (to != now) stage.ui.bounds = to
        }
        if (!minimized && stage.ui.minimumSize != min) stage.ui.minimumSize = min
    }

    private val minimized: Boolean get() = stage.frame.extendedState and Frame.ICONIFIED != 0 || Win32.isIconic(stage.stageHwnd)


    private fun userBounds(): Rectangle {
        val r = stage.normalDeviceRect ?: return stage.ui.bounds
        val o = stage.frame.graphicsConfiguration.bounds
        val k = stage.scale
        return Rectangle(((r.left - o.x) / k).roundToInt() + o.x, ((r.top - o.y) / k).roundToInt() + o.y, (r.width / k).roundToInt(), (r.height / k).roundToInt())
    }
}
