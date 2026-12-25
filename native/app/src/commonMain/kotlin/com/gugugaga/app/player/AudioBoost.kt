package com.gugugaga.app.player










data class AudioBoost(val dialogue: Boolean = false, val gainDb: Int = 0) {
    val isOff: Boolean get() = !dialogue && gainDb <= 0
}


val AUDIO_GAIN_STEPS: List<Int> = listOf(0, 3, 6, 10)


fun audioGainLabel(db: Int): String = if (db <= 0) "关" else "+$db dB"










enum class MpvAudioFilters { NONE, EQUALIZER, FULL }


data class MpvAudioPlan(val af: String, val volumeGainDb: Int)


val MpvAudioFilters.dialogue: Boolean get() = this != MpvAudioFilters.NONE









fun mpvAudioPlan(boost: AudioBoost, filters: MpvAudioFilters): MpvAudioPlan {
    val gain = boost.gainDb.coerceIn(0, 12)
    if (boost.isOff) return MpvAudioPlan("", 0)
    return when (filters) {
        MpvAudioFilters.FULL -> MpvAudioPlan(
            "@gugaboost:lavfi=[" + buildList {
                if (boost.dialogue) {
                    add("dynaudnorm=f=150:g=15:p=0.9:m=10")
                    add("equalizer=f=2000:t=o:w=1.5:g=4")
                }
                if (gain > 0) add("volume=volume=${gain}dB")
                add("alimiter=limit=0.97:level=0")
            }.joinToString(",") + "]",
            0,
        )
        MpvAudioFilters.EQUALIZER -> MpvAudioPlan(
            if (boost.dialogue) "@gugaboost:lavfi=[volume=volume=-3dB,equalizer=f=2000:t=o:w=1.5:g=4]" else "",
            gain,
        )
        MpvAudioFilters.NONE -> MpvAudioPlan("", gain)
    }
}






data class AudioFxPlan(val speechLiftMb: Int, val loudnessMb: Int)

fun audioFxPlan(boost: AudioBoost): AudioFxPlan = AudioFxPlan(
    speechLiftMb = if (boost.dialogue) 500 else 0,

    loudnessMb = boost.gainDb.coerceIn(0, 12) * 100 + if (boost.dialogue) 200 else 0,
)


fun isSpeechBand(centerHz: Double): Boolean = centerHz in 900.0..4200.0


fun interface AudioBoostControl {
    fun set(boost: AudioBoost)


    val dialogue: Boolean get() = true
}


fun interface AudioOnlyControl {
    fun set(off: Boolean)
}
