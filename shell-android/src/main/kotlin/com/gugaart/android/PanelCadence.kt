package com.gugaart.android

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.OptIn
import androidx.core.view.children
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoFrameReleaseControl
import androidx.media3.exoplayer.video.VideoFrameReleaseHelper
import androidx.media3.exoplayer.video.afterVsyncSample
import androidx.media3.ui.PlayerView
import com.gugaart.ui.player.PANEL_TICKS
import com.gugaart.ui.player.PanelGrid
import com.gugaart.ui.player.measuredVsyncNs
import com.gugaart.ui.player.panelGridFor
import com.gugugaga.nativeapp.player.VideoLayer
import java.util.Locale
import kotlin.math.roundToInt

















@OptIn(UnstableApi::class)
internal class PanelCadence(private val layer: VideoLayer) : ViewTreeObserver.OnPreDrawListener, Player.Listener {
    private var view: PlayerView? = null
    private var player: ExoPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    private val next = Runnable(::listen)


    @Volatile private var round = 0


    private var done = 0


    @Volatile private var grid: PanelGrid? = null
    private var said: String? = null

    fun install() = layer.root.viewTreeObserver.addOnPreDrawListener(this)

    override fun onPreDraw(): Boolean {
        if (view == null && layer.root.visibility != View.VISIBLE) return true
        val v = view ?: layer.frame.children.filterIsInstance<PlayerView>().firstOrNull()?.also { view = it } ?: return true
        val p = v.player as? ExoPlayer
        if (p === player) return true

        player?.removeListener(this)
        player = p
        grid = null
        said = null
        p?.addListener(this)
        onIsPlayingChanged(p?.isPlaying == true)
        return true
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        said = null
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        round++
        done = 0
        main.removeCallbacks(next)
        if (isPlaying) listen()
    }

    private fun listen() {
        val mine = ++round
        val ticks = LongArray(PANEL_TICKS)
        var n = 0
        beats.post {
            val beat = Choreographer.getInstance()
            beat.postFrameCallback(object : Choreographer.FrameCallback {
                override fun doFrame(at: Long) {
                    if (mine != round) return
                    ticks[n++] = at
                    if (n < ticks.size) beat.postFrameCallback(this) else main.post { if (mine == round) heard(ticks) }
                }
            })
        }
    }

    private fun heard(ticks: LongArray) {

        if (player?.isPlaying != true) return
        done++
        val reported = layer.root.display?.refreshRate?.takeIf { it > 0f }
        val measured = measuredVsyncNs(ticks)
        if (reported != null && measured != null) {
            val reportedNs = (1e9 / reported).toLong()
            val want = panelGridFor(reportedNs, measured, layer.root.display?.appVsyncOffsetNanos ?: 0, touched = grid != null)
            grid = want
            val by = if (want == null || want.periodNs == reportedNs) "reported" else "measured"
            say(reported, measured, if (want != null && !feed(want, ticks.last())) "unreachable" else if (want == null || want.shiftNs == 0L) by else "$by+${(want.shiftNs * 100.0 / want.periodNs).roundToInt()}")
        } else if (done == SETTLE_ROUNDS && said == null) {
            say(reported, null, "reported")
        }

        main.postDelayed(next, if (done < SETTLE_ROUNDS) 0 else REST_MS)
    }


    private fun feed(now: PanelGrid, at: Long): Boolean {
        val p = player ?: return false
        return (0 until p.rendererCount).map(p::getRenderer).filterIsInstance<MediaCodecVideoRenderer>().count { r ->
            runCatching {
                val helper = HELPER!!.get(CONTROL!!.get(r)) as VideoFrameReleaseHelper
                helper.afterVsyncSample { tick -> grid?.let { helper.setVsyncData(tick + it.shiftNs, it.periodNs) } }

                helper.setVsyncData(at + now.shiftNs, now.periodNs)
            }.isSuccess
        } > 0
    }


    private fun say(reported: Float?, measuredNs: Long?, exo: String) {
        val hz = measuredNs?.let { 1e9 / it }
        val key = "${hz?.roundToInt()} $exo"
        if (key == said) return
        said = key
        Log.i(TAG, "[fps] panel reported=${text(reported?.toDouble())} measured=${text(hz)} exo=$exo")
    }

    private fun text(hz: Double?) = hz?.let { String.format(Locale.ROOT, "%.3f", it) } ?: "?"

    private companion object {
        const val TAG = "GugaArt"
        const val SETTLE_ROUNDS = 6
        const val REST_MS = 2_000L


        val beats: Handler by lazy { Handler(HandlerThread("guga-vsync").apply { start() }.looper) }

        val CONTROL by lazy { field(MediaCodecVideoRenderer::class.java, "videoFrameReleaseControl") }
        val HELPER by lazy { field(VideoFrameReleaseControl::class.java, "frameReleaseHelper") }

        fun field(of: Class<*>, name: String) = runCatching { of.getDeclaredField(name).apply { isAccessible = true } }.getOrNull()
    }
}
