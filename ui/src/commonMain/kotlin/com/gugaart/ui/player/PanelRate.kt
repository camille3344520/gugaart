package com.gugaart.ui.player

import kotlin.math.abs
import kotlin.math.roundToInt







const val PANEL_TICKS = 25


data class PanelGrid(val periodNs: Long, val shiftNs: Long)


private const val PANEL_TOLERANCE = 0.005





fun measuredVsyncNs(ticks: LongArray): Long? {
    if (ticks.size < PANEL_TICKS) return null
    val gaps = LongArray(ticks.size - 1) { ticks[it + 1] - ticks[it] }.sorted()
    val mid = gaps[gaps.size / 2]
    if (mid <= 0) return null
    val same = gaps.filter { abs(it - mid) * 25 <= mid }
    return if (same.size * 4 < gaps.size * 3) null else same.sum() / same.size
}





fun panelVsyncFix(reportedNs: Long, measuredNs: Long): Long? {
    if (reportedNs <= 0 || measuredNs <= 0) return null
    val times = measuredNs.toDouble() / reportedNs
    val whole = times.roundToInt()
    return if (whole >= 1 && abs(times - whole) <= PANEL_TOLERANCE * whole) null else measuredNs
}













fun panelGrid(periodNs: Long, appOffsetNs: Long): PanelGrid {
    val late = appOffsetNs.mod(periodNs).toDouble() / periodNs
    val tenths = if (late <= 0.07 || late >= 0.45) 6 else if (late <= 0.15) 5 else 0
    return PanelGrid(periodNs, periodNs * tenths / 10)
}





fun panelGridFor(reportedNs: Long, measuredNs: Long, appOffsetNs: Long, touched: Boolean): PanelGrid? {
    val grid = panelGrid(panelVsyncFix(reportedNs, measuredNs) ?: reportedNs, appOffsetNs)
    return grid.takeIf { touched || it.shiftNs != 0L || it.periodNs != reportedNs }
}
