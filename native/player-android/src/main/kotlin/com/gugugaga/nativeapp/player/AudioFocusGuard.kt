package com.gugugaga.nativeapp.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build






class AudioFocusGuard(context: Context, private val onPause: () -> Unit) {
    private val app = context.applicationContext
    private val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var request: AudioFocusRequest? = null
    private var noisyRegistered = false

    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) onPause()
    }

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) onPause()
        }
    }


    fun playing(on: Boolean) {
        if (on) acquire() else abandon()
    }

    private fun acquire() {
        if (request == null) {
            val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(listener)
                .build()
            runCatching { am.requestAudioFocus(r) }
            request = r
        }
        if (!noisyRegistered) {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            runCatching {
                if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(noisy, filter, Context.RECEIVER_NOT_EXPORTED) else app.registerReceiver(noisy, filter)
                noisyRegistered = true
            }
        }
    }

    private fun abandon() {
        request?.let { r -> runCatching { am.abandonAudioFocusRequest(r) } }
        request = null
        if (noisyRegistered) {
            runCatching { app.unregisterReceiver(noisy) }
            noisyRegistered = false
        }
    }

    fun release() = abandon()
}
