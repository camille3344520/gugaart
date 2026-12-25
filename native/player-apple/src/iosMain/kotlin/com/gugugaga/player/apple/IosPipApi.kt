package com.gugugaga.player.apple

import com.gugugaga.app.player.PictureInPicture





interface IosPip : PictureInPicture {

    var playback: PipPlayback?


    fun enterIfPlaying()


    fun report(): PipReport


    fun resetStats()
}


data class PipReport(
    val active: Boolean,
    val enterMs: Double?,
    val frames: Int,
    val maxGapMs: Double,
    val hitches: Int,
    val renderErrors: Int,
    val lastEnd: PipEnd?,
    val error: String?,
)
