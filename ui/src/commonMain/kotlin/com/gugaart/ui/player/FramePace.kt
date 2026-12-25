package com.gugaart.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue









const val SLOW_GRAB_MS = 300L


const val SLOW_GRABS = 2


class FramePace {

    var slow: Int by mutableIntStateOf(0)
        private set

    private var limit: Int by mutableIntStateOf(Int.MAX_VALUE)
    private var row = 0


    fun allows(pixels: Int): Boolean = pixels < limit


    fun grabbed(ms: Long): Boolean = (ms >= SLOW_GRAB_MS).also { if (it) slow++ }


    fun keepsUp(ms: Long, pixels: Int): Boolean {
        if (!grabbed(ms)) {
            row = 0
            return true
        }
        if (pixels <= 0 || !allows(pixels)) return true
        if (++row < SLOW_GRABS) return true
        row = 0
        limit = pixels
        return false
    }


    fun retry() {
        limit = Int.MAX_VALUE
        row = 0
    }
}


internal val framePace = FramePace()





fun forgetPlaybackLimits() {
    danmakuOverload.forget()
    framePace.retry()
}


internal const val PEOPLE_TOO_SLOW_LINE = "画面太大，这台带不动「避开人物」，先停了"
