package com.gugaart.ui.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalWindowInfo
import kotlin.time.Clock


const val AWAY_MS = 120_000L





@Composable
fun OnAppReturn(awayMs: Long = AWAY_MS, now: () -> Long = { Clock.System.now().toEpochMilliseconds() }, block: () -> Unit) {
    val window = LocalWindowInfo.current
    val run by rememberUpdatedState(block)
    LaunchedEffect(window, awayMs) {
        var left: Long? = null
        snapshotFlow { window.isWindowFocused }.collect { here ->
            if (!here) {
                if (left == null) left = now()
            } else {
                val since = left
                left = null
                if (since != null && now() - since >= awayMs) run()
            }
        }
    }
}
