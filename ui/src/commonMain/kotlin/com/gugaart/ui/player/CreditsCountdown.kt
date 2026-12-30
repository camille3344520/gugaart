package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.gugugaga.app.player.AutoNextState
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.PlayerTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first











const val CREDITS_COUNTDOWN_S = 10


fun creditsCountdownArmed(enabled: Boolean, hasNext: Boolean, autoNext: AutoNextState, creditsStartMs: Long?, posMs: Double): Boolean =
    enabled && hasNext && autoNext != AutoNextState.Idle && creditsStartMs != null && posMs >= creditsStartMs


fun creditsCountFrom(restMs: Double?): Int = if (restMs == null) CREDITS_COUNTDOWN_S else (restMs / 1000).toInt().coerceIn(1, CREDITS_COUNTDOWN_S)


internal const val TAIL_STILL_MS = 1_000.0


private const val TAIL_STEP_MS = 250L


private const val TAIL_STEP_MAX_MS = 1_000.0


private const val TAIL_MOVED_MS = 20.0
private const val TAIL_BACK_MS = 1_500.0












internal class TailCountdown {
    private var top = Double.NaN
    private var still = 0.0
    private var byClock = false
    private var swapped = false


    var leftMs = Double.POSITIVE_INFINITY
        private set


    val seconds: Int get() = (leftMs / 1000).toInt().coerceAtLeast(0)


    fun step(elapsedMs: Double, positionMs: Double, durationMs: Double, paused: Boolean, swapping: Boolean): Boolean {
        val rest = (durationMs - positionMs).coerceAtLeast(0.0)
        val first = top.isNaN()
        val jumpedBack = !first && !swapping && !swapped && positionMs < top - TAIL_BACK_MS

        if (first || jumpedBack || !swapping && (swapped || positionMs >= top + TAIL_MOVED_MS)) {
            top = positionMs
            leftMs = if (jumpedBack) rest else minOf(leftMs, rest)
            still = 0.0
            byClock = false
        } else if (paused) {
            still = 0.0
            byClock = false
        } else {
            val passed = elapsedMs.coerceIn(0.0, TAIL_STEP_MAX_MS)
            still += passed
            if (byClock) {
                leftMs -= passed
            } else if (still >= TAIL_STILL_MS) {
                byClock = true
                leftMs -= still
            }
        }
        swapped = swapping
        return byClock && leftMs <= 0
    }
}


fun nextButtonLabel(seconds: Int?): String = if (seconds == null) "下一集" else "下一集 · $seconds"





@Composable
fun rememberNextCountdown(play: PlaySession, snap: PlayerSnapshot, position: () -> Double, duration: Double): Int? = rememberNextCount(play, snap, position, duration)()




@Composable
internal fun rememberNextCount(play: PlaySession, snap: PlayerSnapshot, position: () -> Double, duration: Double): () -> Int? {
    val enabled = com.gugaart.ui.mascot.LocalGugaPrefs.current.creditsAutoNext
    val credits = snap.markers.credits?.startMs
    val positionNow by rememberUpdatedState(position)
    fun rest(): Double? = (play.controller.clock.value.durationMs.takeIf { it > 0 } ?: duration).takeIf { it > 0 }?.let { it - position() }
    val restNow by rememberUpdatedState(::rest)
    var left by remember(snap.itemId) { mutableStateOf<Int?>(null) }
    val waiting = enabled && snap.next != null && credits != null && snap.autoNext != AutoNextState.Idle
    LaunchedEffect(snap.itemId, waiting) {
        left = null
        if (!waiting || credits == null) return@LaunchedEffect
        while (!creditsCountdownArmed(true, true, play.controller.value.autoNext, credits, positionNow())) {
            if (play.controller.value.autoNext == AutoNextState.Idle) return@LaunchedEffect
            delay(250)
        }
        var n = creditsCountFrom(restNow())
        left = n
        while (n > 0) {
            delay(1000)
            if (!play.controller.value.paused) {
                n--
                left = n
            }
        }

        play.controller.engineFlow.first { it != null }
        play.controller.playNext(auto = true)
    }

    val durationNow by rememberUpdatedState(duration)
    var tail by remember(snap.itemId) { mutableStateOf<Int?>(null) }

    val counting = snap.next != null && snap.autoNext == AutoNextState.Counting && snap.phase == PlayPhase.Ready
    LaunchedEffect(snap.itemId, counting) {
        tail = null
        if (!counting) return@LaunchedEffect
        val count = TailCountdown()
        var at = PlayerTime.now()
        while (true) {
            val now = PlayerTime.now()
            val s = play.controller.value

            if (s.itemId != snap.itemId || s.phase != PlayPhase.Ready || s.autoNext != AutoNextState.Counting) return@LaunchedEffect
            val total = play.controller.clock.value.durationMs.takeIf { it > 0 } ?: durationNow
            if (left == null && total > 0) {
                val done = count.step(now - at, positionNow(), total, s.paused, swapping = s.switching != null)
                tail = count.seconds
                if (done) {

                    play.controller.engineFlow.first { it != null }

                    val then = play.controller.value
                    if (!then.paused && then.itemId == snap.itemId && then.autoNext == AutoNextState.Counting) {
                        play.controller.playNext(auto = true)
                        return@LaunchedEffect
                    }
                }
            }
            at = now
            delay(TAIL_STEP_MS)
        }
    }

    return {
        val first = if (waiting && creditsCountdownArmed(true, true, snap.autoNext, credits, position())) creditsCountFrom(rest()) else null
        left ?: tail ?: first ?: if (snap.autoNext == AutoNextState.Counting && duration > 0) ((duration - position()) / 1000).toInt().coerceAtLeast(0) else null
    }
}
