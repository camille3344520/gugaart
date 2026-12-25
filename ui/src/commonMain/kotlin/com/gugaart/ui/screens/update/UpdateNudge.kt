package com.gugaart.ui.screens.update

import kotlin.time.Clock
import kotlin.time.ExperimentalTime








object UpdateNudge {

    const val FIRST_MS = 20_000L

    const val AFTER_START_MS = 60L * 60_000L

    const val EVERY_MS = 3L * 60L * 60_000L

    const val TICK_MS = 30L * 60_000L


    fun due(lastCheckAt: Long?, now: Long, interval: Long): Boolean {
        if (lastCheckAt == null || lastCheckAt <= 0L) return true
        val since = now - lastCheckAt
        return since < 0L || since >= interval
    }

    @OptIn(ExperimentalTime::class)
    fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()
}
