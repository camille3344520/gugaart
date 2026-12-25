package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.gugugaga.app.player.AutoNextState
import com.gugugaga.app.player.PlayerSnapshot
import kotlinx.coroutines.delay








const val CREDITS_COUNTDOWN_S = 10


fun creditsCountdownArmed(enabled: Boolean, hasNext: Boolean, autoNext: AutoNextState, creditsStartMs: Long?, posMs: Double): Boolean =
    enabled && hasNext && autoNext != AutoNextState.Idle && creditsStartMs != null && posMs >= creditsStartMs


fun nextButtonLabel(seconds: Int?): String = if (seconds == null) "下一集" else "下一集 · $seconds"





@Composable
fun rememberNextCountdown(play: PlaySession, snap: PlayerSnapshot, position: () -> Double, duration: Double): Int? {
    val enabled = com.gugaart.ui.mascot.LocalGugaPrefs.current.creditsAutoNext
    val credits = snap.markers.credits?.startMs
    val positionNow by rememberUpdatedState(position)
    var left by remember(snap.itemId) { mutableStateOf<Int?>(null) }
    val waiting = enabled && snap.next != null && credits != null && snap.autoNext != AutoNextState.Idle
    LaunchedEffect(snap.itemId, waiting) {
        left = null
        if (!waiting || credits == null) return@LaunchedEffect
        while (!creditsCountdownArmed(true, true, play.controller.value.autoNext, credits, positionNow())) {
            if (play.controller.value.autoNext == AutoNextState.Idle) return@LaunchedEffect
            delay(250)
        }
        var n = CREDITS_COUNTDOWN_S
        left = n
        while (n > 0) {
            delay(1000)
            if (!play.controller.value.paused) {
                n--
                left = n
            }
        }

        play.controller.playNext(auto = true)
    }
    return left ?: if (snap.autoNext == AutoNextState.Counting && duration > 0) ((duration - position()) / 1000).toInt().coerceAtLeast(0) else null
}
