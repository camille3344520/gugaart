package com.gugugaga.desktop.mpv






object ScrubSeek {
    const val KEYFRAME_JUMP_MS = 60_000L

    fun keyframe(fromMs: Long, toMs: Long): Boolean = kotlin.math.abs(toMs - fromMs) > KEYFRAME_JUMP_MS
}
