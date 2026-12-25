package com.gugugaga.nativeapp.player

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.gugugaga.app.player.AspectMode
import com.gugugaga.app.player.PlayerClock
import com.gugugaga.app.player.PlayerEvent
import com.gugugaga.app.player.PlayerTime
import com.gugugaga.app.player.PlayerTrack
import com.gugugaga.app.player.PlayerTracks
import com.gugugaga.app.player.VideoSize
import com.gugugaga.core.PlayerExternalSubtitle
import com.gugugaga.core.PlayerLoadOptions
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.Locale
import kotlin.math.roundToInt

private const val TAG = "GuguVlc"
private const val CLOCK_INTERVAL_MS = 250L
private const val NETWORK_CACHING_MS = 60_000







class VlcCore(
    private val context: Context,
    private val layer: VideoLayer,
    private val sink: (PlayerEvent) -> Unit,
    private val defaultUserAgent: String,





    private val passthrough: Boolean = false,
) : PlayerCore, SurfaceHolder.Callback {
    override val name = "vlc"

    private val main = Handler(Looper.getMainLooper())
    private var libVLC: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var videoLayout: VLCVideoLayout? = null
    private var surfaceView: SurfaceView? = null
    private var surfaceReady = false
    private var released = false
    private val gate = FirstFrameGate()
    private val focus = AudioFocusGuard(context) { mediaPlayer?.pause() }

    private var pendingLoad: PlayerLoadOptions? = null
    private var fileLoaded = false
    private var readySent = false
    private var buffering = false
    private var paused = true
    private var eof = false
    private var rate = 1.0
    private var volume = 1.0
    private var muted = false
    private var lastVideoSize = ""
    private var tracksDirty = false
    private var aspectMode = AspectMode.Contain
    private var extSubs: List<PlayerExternalSubtitle> = emptyList()

    private var loadStartMs = 0L
    private var timeSeen = false

    private val ticker = object : Runnable {
        override fun run() {
            emitClock()
            main.postDelayed(this, CLOCK_INTERVAL_MS)
        }
    }

    override val isPlaying: Boolean get() = fileLoaded && !paused && !eof

    override val videoAspect: Float
        get() {
            val mp = mediaPlayer ?: return 0f
            if (!fileLoaded) return 0f
            val track = mp.currentVideoTrack ?: return 0f
            val w = track.width
            val h = track.height
            return if (w > 0 && h > 0) w.toFloat() / h else 0f
        }

    companion object {
        fun isSupported(): Boolean = Build.VERSION.SDK_INT >= 21
    }



    override fun play() {
        mediaPlayer?.play()
    }

    override fun pause() {
        mediaPlayer?.pause()
    }

    override fun seek(ms: Long) {
        mediaPlayer?.time = ms.coerceAtLeast(0)
    }

    override fun setRate(rate: Double) {
        this.rate = rate.coerceIn(0.25, 4.0)
        mediaPlayer?.setRate(this.rate.toFloat())
    }

    override fun setVolume(volume01: Double) {
        volume = volume01.coerceIn(0.0, 1.0)
        if (!muted) {
            mediaPlayer?.volume = (volume * 100.0).roundToInt()
        }
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
        mediaPlayer?.volume = if (muted) 0 else (volume * 100.0).roundToInt()
    }

    override fun selectAudio(id: String) {
        val tid = TrackIds.parseMpv(id, 'a')
        if (tid == null) {
            sink(PlayerEvent.Error("bad_track", "unknown audio track id '$id'", false))
            return
        }
        mediaPlayer?.setAudioTrack(tid)
    }

    override fun selectSubtitle(id: String?) {
        if (id == null) {
            mediaPlayer?.setSpuTrack(-1)
            return
        }
        val tid = TrackIds.parseMpv(id, 's')
        if (tid == null) {
            sink(PlayerEvent.Error("bad_track", "unknown subtitle track id '$id'", false))
            return
        }
        val mp = mediaPlayer ?: return
        val before = mp.spuTrack
        mp.setSpuTrack(tid)

        if (vlcSubtitleNeedsRefill(before, tid, fileLoaded && !eof)) {
            val at = vlcRefillPositionMs(mp.time, timeSeen, loadStartMs)
            if (at >= 0) {
                Log.i(TAG, "subtitle $before -> $tid: re-reading from $at ms")
                mp.setTime(at, false)
            }
        }
    }

    override fun setSubtitleDelay(ms: Long) {

        mediaPlayer?.setSpuDelay(ms * 1000L)
    }

    override fun setAspect(mode: AspectMode) {
        aspectMode = mode
        applyAspect()
    }






    private fun applyAspect() {
        val mp = mediaPlayer ?: return
        mp.videoScale = when (vlcScale(aspectMode)) {
            VlcScale.BestFit -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
            VlcScale.FitScreen -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            VlcScale.Fill -> MediaPlayer.ScaleType.SURFACE_FILL
            VlcScale.Ratio16x9 -> MediaPlayer.ScaleType.SURFACE_16_9
            VlcScale.Ratio4x3 -> MediaPlayer.ScaleType.SURFACE_4_3
        }
    }




    private var subtitleOptions: List<String> = emptyList()


    private var builtSubtitleOptions: List<String>? = null


    private var currentLoad: PlayerLoadOptions? = null

    private var audioBoost = com.gugugaga.app.player.AudioBoost()


    private var videoOff = false

    override fun setVideoOff(off: Boolean) {
        videoOff = off
        mediaPlayer?.let { mp -> runCatching { mp.setVideoTrackEnabled(!off) }.onFailure { Log.w(TAG, "video track refused: ${it.message}") } }
    }






    private fun keepVideoOff() {
        if (!videoOff) return
        val mp = mediaPlayer ?: return
        runCatching { if (mp.videoTrack != -1) mp.setVideoTrackEnabled(false) }.onFailure { Log.w(TAG, "video track refused: ${it.message}") }
    }

    override fun setAudioBoost(boost: com.gugugaga.app.player.AudioBoost) {
        audioBoost = boost
        mediaPlayer?.let { mp -> runCatching { mp.setEqualizer(vlcEqualizer(boost)) }.onFailure { Log.w(TAG, "equalizer refused: ${it.message}") } }
    }

    override fun setSubtitleStyle(style: com.gugugaga.app.player.SubtitleStyle) {
        subtitleOptions = com.gugugaga.app.player.vlcSubtitleOptions(style)
        if (vlcRebuildForStyle(builtSubtitleOptions, subtitleOptions, currentLoad != null, fileLoaded)) rebuildForStyle()
    }





    private fun rebuildForStyle() {
        if (released) return
        val opts = currentLoad ?: return
        Log.i(TAG, "subtitle look changed before the media started: new libVLC instance")
        main.removeCallbacks(ticker)
        val mp = mediaPlayer
        val vlc = libVLC
        mediaPlayer = null
        libVLC = null
        builtSubtitleOptions = null
        surfaceView?.let { runCatching { it.holder.removeCallback(this) } }
        surfaceView = null
        videoLayout = null
        surfaceReady = false
        if (mp != null) {
            runCatching {
                mp.setEventListener(null)
                mp.detachViews()
                mp.stop()
                mp.release()
            }
        }
        if (vlc != null) runCatching { vlc.release() }
        pendingLoad = opts

        val nmp = try {
            ensureVlc().second
        } catch (e: CoreException) {
            sink(PlayerEvent.Error("load_failed", e.message ?: "libVLC failed to start", true))
            return
        }
        if (surfaceReady && pendingLoad != null) startPendingLoad(nmp)
    }

    private fun ensureVlc(): Pair<LibVLC, MediaPlayer> {
        val existingLib = libVLC
        val existingMp = mediaPlayer
        if (existingLib != null && existingMp != null) return existingLib to existingMp

        if (!isSupported()) throw CoreException("engine_unavailable", "libVLC needs Android 5.0+")
        return try {
            val layout = layer.vlcVideoLayout()
            videoLayout = layout

            val options = ArrayList<String>().apply {
                add("--network-caching=$NETWORK_CACHING_MS")
                add("--file-caching=30000")
                add("--live-caching=30000")
                add("--drop-late-frames")
                add("--skip-frames")
                add("--codec=mediacodec_ndk,mediacodec_jni,all")
                add("--http-reconnect")
                add(if (passthrough) "--spdif" else "--no-spdif")

                addAll(subtitleOptions)
            }

            val vlc = LibVLC(context.applicationContext, options)
            builtSubtitleOptions = subtitleOptions
            Log.i(TAG, "libVLC instance, subtitle look $subtitleOptions")
            val mp = MediaPlayer(vlc)

            mp.setEventListener { event ->
                main.post { handleVlcEvent(event) }
            }

            libVLC = vlc
            mediaPlayer = mp
            if (!audioBoost.isOff) runCatching { mp.setEqualizer(vlcEqualizer(audioBoost)) }
            if (videoOff) runCatching { mp.setVideoTrackEnabled(false) }



            layer.show(name)
            mp.attachViews(layout, null, true, false)
            val view = layout.findViewById<SurfaceView>(org.videolan.R.id.surface_video)
                ?: throw IllegalStateException("VLCVideoLayout has no video surface")
            surfaceView = view
            applyAspect()
            view.holder.addCallback(this)
            if (view.holder.surface?.isValid == true) surfaceCreated(view.holder)

            main.removeCallbacks(ticker)
            main.postDelayed(ticker, CLOCK_INTERVAL_MS)

            vlc to mp
        } catch (t: Throwable) {
            Log.e(TAG, "libVLC failed to start: ${t.javaClass.simpleName}", t)
            throw CoreException("engine_unavailable", "libVLC failed to start: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    override fun load(opts: PlayerLoadOptions) {
        if (released) throw CoreException("aborted", "released")
        val (_, mp) = ensureVlc()
        fileLoaded = false
        readySent = false
        eof = false
        buffering = false
        lastVideoSize = ""
        loadStartMs = (opts.startMs ?: 0L).coerceAtLeast(0)
        timeSeen = false
        gate.onLoad((opts.startMs ?: 0L).coerceAtLeast(0).toDouble(), PlayerTime.now())?.let(sink)
        currentLoad = opts
        pendingLoad = opts
        if (surfaceReady) startPendingLoad(mp)
    }

    private fun startPendingLoad(mp: MediaPlayer) {
        val opts = pendingLoad ?: return
        val vlc = libVLC ?: return
        pendingLoad = null

        val headers = opts.headers.orEmpty()
        val ua = headers.entries.firstOrNull { it.key.equals("user-agent", ignoreCase = true) }?.value ?: defaultUserAgent

        val uri = Uri.parse(opts.url)
        val media = Media(vlc, uri).apply {
            setHWDecoderEnabled(true, false)
            addOption(":network-caching=$NETWORK_CACHING_MS")
            addOption(":file-caching=30000")
            addOption(":live-caching=30000")
            addOption(":drop-late-frames")
            addOption(":skip-frames")
            addOption(":http-reconnect")
            addOption(":http-user-agent=$ua")
            val start = opts.startMs ?: 0L
            if (start > 0) {
                addOption(":start-time=${start / 1000.0}")
            }
        }

        extSubs = opts.externalSubtitles.orEmpty()
        for (sub in extSubs) {
            media.addSlave(IMedia.Slave(IMedia.Slave.Type.Subtitle, 3, sub.url))
        }

        mp.media = media
        media.release()

        mp.setRate(rate.toFloat())
        mp.volume = if (muted) 0 else (volume * 100.0).roundToInt()
        mp.play()
    }

    private fun handleVlcEvent(event: MediaPlayer.Event) {
        if (released) return
        val mp = mediaPlayer ?: return
        when (event.type) {
            MediaPlayer.Event.Playing -> {
                fileLoaded = true
                if (paused) {
                    paused = false
                    focus.playing(true)
                    sink(PlayerEvent.Play)
                }
                if (!readySent) {
                    val len = mp.length
                    if (len > 0) {
                        readySent = true
                        sink(PlayerEvent.Ready(len.toDouble()))
                    }
                }
                markTracksDirty()
                emitVideoSize()
                val pos = mp.time.toDouble().coerceAtLeast(0.0)
                val (w, h) = videoWh()
                gate.onRendered(pos, w, h)?.let { e ->
                    logFirstFrame(name, e, gate.sinceLoad(PlayerTime.now()))
                    sink(e)
                }
            }
            MediaPlayer.Event.Paused -> {
                if (!paused) {
                    paused = true
                    focus.playing(false)
                    sink(PlayerEvent.Pause)
                }
            }
            MediaPlayer.Event.Buffering -> {
                val isBuf = event.buffering < 100f
                if (buffering != isBuf) {
                    buffering = isBuf
                    sink(PlayerEvent.Buffering(isBuf))
                }
            }
            MediaPlayer.Event.LengthChanged -> {
                val len = mp.length
                if (!readySent && len > 0) {
                    readySent = true
                    sink(PlayerEvent.Ready(len.toDouble()))
                }
            }
            MediaPlayer.Event.EndReached -> {
                eof = true
                focus.playing(false)
                sink(PlayerEvent.Ended)
            }
            MediaPlayer.Event.EncounteredError -> {
                fileLoaded = false
                sink(PlayerEvent.Error("load_failed", "libVLC could not open the stream", true))
            }
            MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESDeleted, MediaPlayer.Event.ESSelected -> {
                markTracksDirty()
                keepVideoOff()
            }
            MediaPlayer.Event.Vout -> {
                keepVideoOff()
                emitVideoSize()
            }
        }
    }



    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        val mp = mediaPlayer ?: return
        if (pendingLoad != null) startPendingLoad(mp)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        gate.reset()
    }



    private fun emitClock() {
        val mp = mediaPlayer ?: return
        if (!fileLoaded) return
        val t = mp.time
        if (t > 0) timeSeen = true
        val pos = t.toDouble().coerceAtLeast(0.0)
        val dur = mp.length.toDouble().coerceAtLeast(0.0)
        val clock = PlayerClock(
            positionMs = pos,
            durationMs = dur,
            rate = mp.rate.toDouble(),
            paused = paused || eof,
            buffering = buffering,
            sampledAt = PlayerTime.now(),
        )
        sink(PlayerEvent.Clock(clock, bufferedMs = null))
    }

    private fun videoWh(): Pair<Int?, Int?> {
        val mp = mediaPlayer ?: return null to null
        val track = mp.currentVideoTrack ?: return null to null
        return track.width.takeIf { it > 0 } to track.height.takeIf { it > 0 }
    }

    private fun emitVideoSize() {
        val (w, h) = videoWh()
        if (w == null || h == null) return
        val track = mediaPlayer?.currentVideoTrack
        val fps = if (track != null && track.frameRateDen > 0) {
            (track.frameRateNum.toDouble() / track.frameRateDen).takeIf { it > 0 }
        } else null
        val key = "${w}x$h@${fps ?: 0.0}"
        if (key == lastVideoSize) return
        lastVideoSize = key
        sink(PlayerEvent.VideoSizeChanged(VideoSize(w, h, fps)))
    }

    private fun markTracksDirty() {
        if (!fileLoaded || tracksDirty) return
        tracksDirty = true
        main.postDelayed({
            tracksDirty = false
            if (!released && fileLoaded) emitTracks()
        }, 120)
    }

    private fun emitTracks() {
        val mp = mediaPlayer ?: return
        val audio = ArrayList<PlayerTrack>()
        val subs = ArrayList<PlayerTrack>()
        val video = ArrayList<PlayerTrack>()

        val currentAudio = mp.audioTrack
        val currentSub = mp.spuTrack

        val audioList = mp.audioTracks
        if (audioList != null) {
            for (t in audioList) {
                if (t.id < 0) continue
                audio += PlayerTrack(
                    id = TrackIds.mpv('a', t.id),
                    type = "audio",
                    label = t.name.ifBlank { "Audio #${t.id}" },
                    lang = null,
                    codec = null,
                    channels = null,
                    isDefault = false,
                    selected = t.id == currentAudio,
                    external = false,
                )
            }
        }

        val subList = mp.spuTracks
        if (subList != null) {
            val ids = subList.map { it.id }.filter { it >= 0 }


            val external = vlcExternalSubtitleIds(ids, extSubs.size)
            for (t in subList) {
                if (t.id < 0) continue
                subs += PlayerTrack(
                    id = TrackIds.mpv('s', t.id),
                    type = "subtitle",
                    label = t.name.ifBlank { "Subtitle #${t.id}" },
                    lang = null,
                    codec = null,
                    channels = null,
                    isDefault = false,
                    selected = t.id == currentSub,
                    external = t.id in external,
                )
            }
            if (ids.isNotEmpty()) Log.i(TAG, "spu tracks ${subList.joinToString { "${it.id}:${it.name}" }} external=$external selected=$currentSub")
        }

        val (w, h) = videoWh()
        if (w != null && h != null) {
            video += PlayerTrack(
                id = TrackIds.mpv('v', 0),
                type = "video",
                label = "${w}x$h",
                lang = null,
                codec = null,
                channels = null,
                isDefault = true,
                selected = true,
                external = false,
            )
        }

        sink(PlayerEvent.Tracks(PlayerTracks(audio, subs, video)))
    }



    override fun pauseForBackground() {
        mediaPlayer?.pause()
    }

    override fun snapshot(maxWidth: Int, done: (Bitmap?) -> Unit) {
        if (!fileLoaded || !surfaceReady) {
            done(null)
            return
        }
        SurfaceSnapshot.capture(surfaceView, maxWidth, TAG, done)
    }

    override fun release() {
        if (released) return
        released = true
        main.removeCallbacks(ticker)
        focus.release()
        gate.reset()
        val mp = mediaPlayer
        val vlc = libVLC
        mediaPlayer = null
        libVLC = null

        surfaceView?.let { runCatching { it.holder.removeCallback(this) } }
        surfaceView = null
        videoLayout = null

        if (mp != null) {
            runCatching {
                mp.detachViews()
                mp.stop()
                mp.release()
            }
        }
        if (vlc != null) {
            runCatching { vlc.release() }
        }
        layer.show(null)
    }
}
