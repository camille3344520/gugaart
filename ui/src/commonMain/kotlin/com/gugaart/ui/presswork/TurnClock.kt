package com.gugaart.ui.presswork

import androidx.compose.runtime.MonotonicFrameClock
import com.gugaart.ui.theme.PressSpec








internal class TurnClock(private val base: MonotonicFrameClock) : MonotonicFrameClock {
    private var last = 0L
    private var skipped = 0L
    private var stalls = 0
    private var running = false

    override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R = base.withFrameNanos { now ->
        val over = now - last - STEP
        if (running && over > 0L && stalls < PressSpec.STALLS_MAX) {
            stalls++
            skipped += over
        }
        running = true
        last = now
        onFrame(now - skipped)
    }

    private companion object {
        const val STEP = PressSpec.FRAME_MAX_MS * 1_000_000L
    }
}
