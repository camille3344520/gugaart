package com.gugaart.ui.desktop

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.em
import com.gugaart.ui.player.EndTime
import com.gugaart.ui.player.LocalDayClock
import com.gugaart.ui.player.endTimeOf
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.player.LocalTvPlayerClock
import kotlinx.coroutines.delay


@Composable
internal fun DockEndTime(position: () -> Double, duration: Double, rate: Double, modifier: Modifier) {
    val fixed = LocalTvPlayerClock.current
    val clock = LocalDayClock.current
    fun now(before: EndTime?): EndTime {
        val dayMs = if (fixed != null) (fixed.first * 60L + fixed.second) * 60_000L else clock()
        return endTimeOf(dayMs, (duration - position()).coerceAtLeast(0.0), rate, before)
    }

    var end by remember { mutableStateOf(Snapshot.withoutReadObservation { now(null) }) }
    LaunchedEffect(duration, rate, fixed) {
        while (true) {
            end = now(end)
            delay(500)
        }
    }
    BasicText(end.text, modifier.testTag("player-end"), style = Guga.note(Guga.player.hint, Guga.colors.dim, letterSpacing = 0.04.em), maxLines = 1, softWrap = false)
}
