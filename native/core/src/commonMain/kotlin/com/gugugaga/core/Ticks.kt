package com.gugugaga.core

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToLong


const val TICKS_PER_MS = 10_000L
const val TICKS_PER_SECOND = 10_000_000L


fun ticksToMs(ticks: Long?): Long {
    if (ticks == null || ticks < 0) return 0
    return (ticks + TICKS_PER_MS / 2) / TICKS_PER_MS
}

fun msToTicks(ms: Long?): Long {
    if (ms == null || ms < 0) return 0
    return ms * TICKS_PER_MS
}

fun msToTicks(ms: Double?): Long {
    if (ms == null || !ms.isFinite() || ms < 0) return 0
    return (ms * TICKS_PER_MS).roundToLong()
}

fun ticksToSeconds(ticks: Long?): Double {
    if (ticks == null || ticks < 0) return 0.0
    return ticks.toDouble() / TICKS_PER_SECOND
}

fun secondsToTicks(seconds: Double?): Long {
    if (seconds == null || !seconds.isFinite() || seconds < 0) return 0
    return (seconds * TICKS_PER_SECOND).roundToLong()
}

enum class DurationStyle { Clock, Short, Zh }

private fun pad2(n: Long): String = n.toString().padStart(2, '0')


private fun jsRound(x: Double): Long = floor(x + 0.5).toLong()







fun formatDuration(ms: Long?, style: DurationStyle = DurationStyle.Short): String {
    val total = max(0L, jsRound((ms ?: 0L) / 1000.0))
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    if (style == DurationStyle.Clock) {
        val mm = if (h > 0) pad2(m) else m.toString()
        return "${if (h > 0) "$h:" else ""}$mm:${pad2(s)}"
    }

    var hh = h
    var mm = if (total >= 60) jsRound((total % 3600) / 60.0) else 0L
    if (mm == 60L) {
        hh += 1
        mm = 0
    }
    if (style == DurationStyle.Zh) {
        if (hh > 0) return if (mm > 0) "${hh}小时${mm}分钟" else "${hh}小时"
        if (mm > 0) return "${mm}分钟"
        return "${s}秒"
    }
    if (hh > 0) return if (mm > 0) "${hh}h ${mm}m" else "${hh}h"
    if (mm > 0) return "${mm}m"
    return "${s}s"
}


fun formatRuntime(runTimeTicks: Long?, style: DurationStyle = DurationStyle.Short): String = formatDuration(ticksToMs(runTimeTicks), style)


private fun toFixed(x: Double, digits: Int): String {
    var p = 1.0
    repeat(digits) { p *= 10 }
    val scaled = floor(x * p + 0.5).toLong()
    val s = scaled.toString().padStart(digits + 1, '0')
    return if (digits == 0) s else s.substring(0, s.length - digits) + "." + s.substring(s.length - digits)
}

private fun trimNum(n: Double): String = (if (n >= 100) toFixed(n, 0) else toFixed(n, 1)).removeSuffix(".0")


fun formatBitrate(bitsPerSecond: Long?): String {
    val b = (bitsPerSecond ?: 0L).toDouble()
    if (b <= 0) return ""
    if (b >= 1_000_000) return "${trimNum(b / 1_000_000)} Mbps"
    return "${jsRound(b / 1000)} kbps"
}

fun formatBitrate(bitsPerSecond: Double?): String = formatBitrate(bitsPerSecond?.takeIf { it.isFinite() }?.roundToLong())


fun formatFileSize(bytes: Long?): String = formatFileSize(bytes?.toDouble())

fun formatFileSize(bytes: Double?): String {
    val n = bytes ?: 0.0
    if (!n.isFinite() || n <= 0) return ""
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var v = n
    var i = 0
    while (v >= 1024 && i < units.size - 1) {
        v /= 1024
        i++
    }
    val shown = if (i >= 3) toFixed(v, 2).replace(Regex("\\.?0+$"), "") else jsRound(v).toString()
    return "$shown ${units[i]}"
}

