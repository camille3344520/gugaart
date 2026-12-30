package com.gugaart.ui.idle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.gugaart.ui.components.CoverFlowState
import com.gugaart.ui.mascot.LocalGugaPrefs
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlin.time.TimeSource














class IdleClock(
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val now: () -> Long = monotonic(),
) {
    private var last = now()
    private var input = last

    fun touch() {
        last = now()
        input = last
    }


    fun stay() {
        last = now()
    }

    fun idleMs(): Long = now() - last


    fun inputMs(): Long = now() - input


    suspend fun sleep(ms: Long) = sleeper(ms)

    companion object {
        fun monotonic(): () -> Long {
            val start = TimeSource.Monotonic.markNow()
            return { start.elapsedNow().inWholeMilliseconds }
        }
    }
}


val LocalIdleClock = staticCompositionLocalOf<IdleClock?> { null }





val LocalPageShown = compositionLocalOf { true }

object IdleRules {

    const val HOME_AFTER_MS = 10 * 60_000L


    const val FLIP_EVERY_MS = 5_000L


    const val FLIP_RESUME_MS = 5_000L


    const val ROTATE_MIN_MS = 10 * 60_000L
    const val ROTATE_MAX_MS = 20 * 60_000L


    const val ROTATE_QUIET_MS = 15_000L




    fun shouldGoHome(idleMs: Long, enabled: Boolean, signedIn: Boolean, atHome: Boolean, playing: Boolean): Boolean =
        enabled && signedIn && !atHome && !playing && idleMs >= HOME_AFTER_MS


    fun homeCheckIn(idleMs: Long): Long = (HOME_AFTER_MS - idleMs).coerceAtLeast(1_000L)





    fun shouldFlip(idleMs: Long, sinceFlipMs: Long, enabled: Boolean, visible: Boolean, count: Int, busy: Boolean): Boolean =
        enabled && visible && count > 1 && !busy && idleMs >= FLIP_RESUME_MS && sinceFlipMs >= FLIP_EVERY_MS







    fun flipRunning(enabled: Boolean, pageShown: Boolean, windowFocused: Boolean, reducedMotion: Boolean): Boolean =
        enabled && pageShown && windowFocused && !reducedMotion


    fun nextPage(current: Int, count: Int): Int = if (count <= 0) 0 else (current + 1) % count


    fun rotateDelayMs(random: Random): Long = ROTATE_MIN_MS + random.nextLong(ROTATE_MAX_MS - ROTATE_MIN_MS + 1)
}






@Composable
fun CoverAutoFlip(flow: CoverFlowState, visible: () -> Boolean, flip: (Int) -> Unit = { flow.animateTo(it) }) {
    val clock = LocalIdleClock.current ?: return
    val running = IdleRules.flipRunning(
        enabled = LocalGugaPrefs.current.coverAutoFlip,
        pageShown = LocalPageShown.current,
        windowFocused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused,
        reducedMotion = com.gugugaga.ds.physics.LocalMotionPrefs.current.reducedMotion,
    )
    if (!running) return
    val seen = rememberUpdatedState(visible)
    val go = rememberUpdatedState(flip)
    LaunchedEffect(flow, clock) {
        var lastFlip = 0L
        val since = IdleClock.monotonic()
        while (true) {
            delay(500)
            val busy = flow.dragging || flow.velocity != 0f
            if (IdleRules.shouldFlip(clock.idleMs(), since() - lastFlip, true, seen.value(), flow.count, busy)) {
                go.value(IdleRules.nextPage(flow.settled, flow.count))
                lastFlip = since()
            }
        }
    }
}





@Composable
fun CoverRotation(onRotate: () -> Unit) {
    val clock = LocalIdleClock.current ?: return
    if (!LocalPageShown.current) return
    val go = rememberUpdatedState(onRotate)
    LaunchedEffect(clock) {
        while (true) {
            delay(IdleRules.rotateDelayMs(Random.Default))
            while (clock.idleMs() < IdleRules.ROTATE_QUIET_MS) delay(2_000)
            go.value()
        }
    }
}
