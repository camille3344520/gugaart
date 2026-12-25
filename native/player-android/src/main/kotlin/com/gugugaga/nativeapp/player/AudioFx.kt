package com.gugugaga.nativeapp.player

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import com.gugugaga.app.player.AudioBoost
import com.gugugaga.app.player.audioFxPlan
import com.gugugaga.app.player.isSpeechBand






internal class SessionAudioFx(private val tag: String) {
    private var session = 0
    private var eq: Equalizer? = null
    private var loud: LoudnessEnhancer? = null

    fun apply(sessionId: Int, boost: AudioBoost) {
        if (sessionId <= 0) return
        if (sessionId != session) {
            release()
            session = sessionId
        }
        val plan = audioFxPlan(boost)
        if (plan.speechLiftMb > 0) {
            val e = eq ?: runCatching { Equalizer(0, sessionId) }.onFailure { Log.w(tag, "no equalizer: ${it.message}") }.getOrNull()?.also { eq = it }
            if (e != null) runCatching {
                val (min, max) = e.bandLevelRange.let { it[0].toInt() to it[1].toInt() }
                for (b in 0 until e.numberOfBands) {
                    val hz = e.getCenterFreq(b.toShort()) / 1000.0
                    val level = if (isSpeechBand(hz)) plan.speechLiftMb else 0
                    e.setBandLevel(b.toShort(), level.coerceIn(min, max).toShort())
                }
                e.enabled = true
            }.onFailure { Log.w(tag, "equalizer refused: ${it.message}") }
        } else {
            eq?.let { runCatching { it.enabled = false } }
        }
        if (plan.loudnessMb > 0) {
            val l = loud ?: runCatching { LoudnessEnhancer(sessionId) }.onFailure { Log.w(tag, "no loudness enhancer: ${it.message}") }.getOrNull()?.also { loud = it }
            if (l != null) runCatching {
                l.setTargetGain(plan.loudnessMb)
                l.enabled = true
            }.onFailure { Log.w(tag, "loudness enhancer refused: ${it.message}") }
        } else {
            loud?.let { runCatching { it.enabled = false } }
        }
    }

    fun release() {
        eq?.let { runCatching { it.release() } }
        loud?.let { runCatching { it.release() } }
        eq = null
        loud = null
        session = 0
    }
}





internal fun vlcEqualizer(boost: AudioBoost): org.videolan.libvlc.MediaPlayer.Equalizer? {
    if (boost.isOff) return null
    val plan = audioFxPlan(boost)
    val eq = org.videolan.libvlc.MediaPlayer.Equalizer.create()
    eq.setPreAmp((plan.loudnessMb / 100f).coerceIn(-20f, 20f))
    for (b in 0 until org.videolan.libvlc.MediaPlayer.Equalizer.getBandCount()) {
        val hz = org.videolan.libvlc.MediaPlayer.Equalizer.getBandFrequency(b).toDouble()
        eq.setAmp(b, if (isSpeechBand(hz)) plan.speechLiftMb / 100f else 0f)
    }
    return eq
}
