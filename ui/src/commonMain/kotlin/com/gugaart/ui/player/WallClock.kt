package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.gugaart.ui.tv.player.endClock
import com.gugugaga.app.platform.localUtcOffsetMs
import com.gugugaga.core.currentTimeMillis
import kotlinx.coroutines.delay
import kotlin.math.abs





private const val DAY_MS = 86_400_000L
private const val MINUTE_MS = 60_000L


fun dayMsNow(): Long = currentTimeMillis().let { (it + localUtcOffsetMs(it)).mod(DAY_MS) }


val LocalDayClock = staticCompositionLocalOf<() -> Long> { ::dayMsNow }


internal fun msToNextMinute(dayMs: Long): Long = MINUTE_MS - dayMs.mod(MINUTE_MS) + 50L


@Composable
internal fun rememberMinute(clock: () -> Long): Int {
    var minute by remember(clock) { mutableIntStateOf((clock() / MINUTE_MS).toInt()) }
    LaunchedEffect(clock) {
        while (true) {
            delay(msToNextMinute(clock()))
            minute = (clock() / MINUTE_MS).toInt()
        }
    }
    return minute
}


internal data class EndTime(val atMs: Double, val text: String)


private const val END_DRIFT_MS = 1_500.0





internal fun endTimeOf(dayMs: Long, remainMs: Double, rate: Double, before: EndTime?): EndTime {
    val speed = rate.coerceAtLeast(0.1)
    val at = dayMs + remainMs / speed
    if (before != null && abs(at - before.atMs) < END_DRIFT_MS) return before
    val minute = (dayMs / MINUTE_MS).toInt()

    return EndTime(at, "${endClock(minute / 60, minute % 60, remainMs + (dayMs % MINUTE_MS) * speed, speed)} 结束")
}
