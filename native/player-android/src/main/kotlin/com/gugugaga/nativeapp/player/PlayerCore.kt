package com.gugugaga.nativeapp.player

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.SurfaceView
import com.gugugaga.app.player.AspectMode
import com.gugugaga.app.player.PlayerEvent
import com.gugugaga.core.PlayerLoadOptions


const val PLAYER_TAG = "GuguPlayer"






interface PlayerCore {

    val name: String


    fun load(opts: PlayerLoadOptions)
    fun play()
    fun pause()
    fun seek(ms: Long)
    fun setRate(rate: Double)
    fun setVolume(volume01: Double)
    fun setMuted(muted: Boolean)
    fun selectAudio(id: String)
    fun selectSubtitle(id: String?)
    fun setSubtitleDelay(ms: Long)
    fun setAspect(mode: AspectMode)


    fun setShaders(paths: List<String>) {}


    fun selectSecondarySubtitle(id: String?) {}





    fun setSubtitleStyle(style: com.gugugaga.app.player.SubtitleStyle) {}


    fun setAudioBoost(boost: com.gugugaga.app.player.AudioBoost) {}


    fun setVideoOff(off: Boolean) {}


    fun setScrubbing(on: Boolean) {}


    fun snapshot(maxWidth: Int, done: (Bitmap?) -> Unit)





    fun throughputBps(): Double? = null


    fun stats(done: (com.gugugaga.app.player.EngineStats?) -> Unit) = done(null)


    val isPlaying: Boolean


    val videoAspect: Float

    fun pauseForBackground()


    fun release()
}


class CoreException(val code: String, message: String) : Exception(message)


internal object SurfaceSnapshot {
    private val main = Handler(Looper.getMainLooper())

    fun capture(surface: SurfaceView?, maxWidth: Int, tag: String, done: (Bitmap?) -> Unit) {
        if (surface == null || !surface.holder.surface.isValid || surface.width <= 0 || surface.height <= 0) {
            done(null)
            return
        }
        val (w, h) = SnapshotMath.scaled(surface.width, surface.height, maxWidth)
        val bmp = try {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        } catch (t: Throwable) {
            done(null)
            return
        }
        try {
            PixelCopy.request(surface, bmp, { result ->
                if (result != PixelCopy.SUCCESS || blank(bmp)) {
                    bmp.recycle()
                    done(null)
                } else {
                    done(bmp)
                }
            }, main)
        } catch (t: Throwable) {
            Log.w(tag, "PixelCopy failed: ${t.javaClass.simpleName}")
            bmp.recycle()
            done(null)
        }
    }


    private fun blank(bmp: Bitmap): Boolean {
        val cols = 32
        val rows = 18
        val px = IntArray(cols * rows)
        var i = 0
        for (r in 0 until rows) for (c in 0 until cols) {
            val x = ((c + 0.5) * bmp.width / cols).toInt().coerceIn(0, bmp.width - 1)
            val y = ((r + 0.5) * bmp.height / rows).toInt().coerceIn(0, bmp.height - 1)
            px[i++] = bmp.getPixel(x, y)
        }
        return SnapshotMath.isBlank(px)
    }
}


internal fun logFirstFrame(engine: String, e: PlayerEvent.FirstFrame, sinceLoadMs: Long) {
    Log.i(PLAYER_TAG, "firstFrame engine=$engine gen=${e.generation} switched=${e.switched} ms=$sinceLoadMs size=${e.width ?: 0}x${e.height ?: 0}")
}
