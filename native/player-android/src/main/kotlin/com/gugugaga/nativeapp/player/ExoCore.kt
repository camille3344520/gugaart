@file:Suppress("DEPRECATION")

package com.gugugaga.nativeapp.player

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.ScrubbingModeParameters
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import com.gugugaga.app.player.AspectMode
import com.gugugaga.app.player.PlayerClock
import com.gugugaga.app.player.PlayerEvent
import com.gugugaga.app.player.PlayerTime
import com.gugugaga.app.player.PlayerTrack
import com.gugugaga.app.player.PlayerTracks
import com.gugugaga.core.EngineId
import com.gugugaga.core.PlayerLoadOptions
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "GuguExo"
private const val CLOCK_INTERVAL_MS = 250L


@OptIn(UnstableApi::class)
internal class DelayableTextRenderer(renderer: TextRenderer, private val delayUs: AtomicLong) :
    ForwardingRenderer(renderer) {
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        val d = delayUs.get()
        super.render(positionUs - d, elapsedRealtimeUs - d)
    }
}








@OptIn(UnstableApi::class)
internal class GuguRenderersFactory(context: Context, private val passthrough: Boolean, private val subtitleDelayUs: AtomicLong) :
    NextRenderersFactory(context) {
    init {
        setEnableDecoderFallback(true)
        setExtensionRendererMode(EXTENSION_RENDERER_MODE_ON)
    }

    override fun buildTextRenderers(context: Context, output: TextOutput, outputLooper: Looper, extensionRendererMode: Int, out: ArrayList<Renderer>) {
        val textRenderer = TextRenderer(output, outputLooper)
        textRenderer.experimentalSetLegacyDecodingEnabled(true)
        out.add(DelayableTextRenderer(textRenderer, subtitleDelayUs))
    }

    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParameters: Boolean): AudioSink? {
        if (passthrough) return super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParameters)

        return DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
            .setAudioCapabilities(androidx.media3.exoplayer.audio.AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
            .build()
    }
}







@OptIn(UnstableApi::class)
class ExoCore(
    private val context: Context,
    private val layer: VideoLayer,
    private val sink: (PlayerEvent) -> Unit,
    private val passthrough: Boolean,
    private val defaultUserAgent: String,




    private val preloader: ExoPreloader? = null,
) : PlayerCore, Player.Listener {
    override val name = "exoplayer"

    private val main = Handler(Looper.getMainLooper())


    private val bandwidth by lazy { preloader?.kit?.bandwidth ?: androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(context).build() }


    private val displayHdrTypes: List<Int> by lazy {
        runCatching { CodecProbe(context).displayHdrTypes() }.getOrDefault(emptyList())
    }


    private var hdrOnSdrReported = false
    private var player: ExoPlayer? = null
    private val subtitleDelayUs = AtomicLong(0)
    private val gate = FirstFrameGate()

    private var volume = 1.0
    private var muted = false
    private var rate = 1.0

    private var readySent = false
    private var buffering = false
    private var pendingSeek = false
    private var codecErrorSent = false
    private var tracks: Tracks = Tracks.EMPTY
    private var released = false
    private var lastVideoSize = ""


    private var startupKeyframe = false

    private val ticker = object : Runnable {
        override fun run() {
            emitClock()
            main.postDelayed(this, CLOCK_INTERVAL_MS)
        }
    }

    override val isPlaying: Boolean get() = player?.let { it.playWhenReady && it.playbackState == Player.STATE_READY } == true

    override val videoAspect: Float
        get() {
            val s = player?.videoSize ?: return 0f
            if (s.width <= 0 || s.height <= 0) return 0f
            return s.width * s.pixelWidthHeightRatio / s.height
        }


    private var videoDecoder: String? = null

    override fun stats(done: (com.gugugaga.app.player.EngineStats?) -> Unit) {
        val p = player ?: return done(null)
        val counters = p.videoDecoderCounters
        counters?.ensureUpdated()
        val name = videoDecoder
        done(com.gugugaga.app.player.EngineStats(hardware = name?.let { com.gugugaga.app.player.isHardwareCodecName(it) }, decoder = name, droppedFrames = counters?.droppedBufferCount?.toLong()))
    }





    override fun throughputBps(): Double? = (bandwidth.bitrateEstimate / 8.0).takeIf { it.isFinite() && it > 0.0 }



    override fun play() {
        player?.play()
        if (player != null) ExoNet.spare.start()
    }

    override fun pause() {
        player?.pause()
    }

    override fun seek(ms: Long) {
        val p = player ?: return

        p.setSeekParameters(if (ScrubSeek.keyframe(p.currentPosition, ms)) SeekParameters.CLOSEST_SYNC else SeekParameters.DEFAULT)
        startupKeyframe = false
        pendingSeek = true
        p.seekTo(ms.coerceAtLeast(0))
    }

    override fun setRate(rate: Double) {
        this.rate = rate.coerceIn(0.1, 8.0)
        player?.playbackParameters = PlaybackParameters(this.rate.toFloat(), 1f)
    }

    override fun setVolume(volume01: Double) {
        volume = volume01.coerceIn(0.0, 1.0)
        applyVolume()
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
        applyVolume()
    }

    override fun selectAudio(id: String) = selectTrack(id, C.TRACK_TYPE_AUDIO)

    override fun selectSubtitle(id: String?) = if (id == null) disableSubtitles() else selectTrack(id, C.TRACK_TYPE_TEXT)

    override fun setSubtitleDelay(ms: Long) = subtitleDelayUs.set(ms * 1000L)

    override fun setAspect(mode: AspectMode) = layer.setAspect(mode)



    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val renderers = GuguRenderersFactory(context, passthrough, subtitleDelayUs)
        val builder = ExoPlayer.Builder(context)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),  true)
            .setHandleAudioBecomingNoisy(true)

        val p = preloader?.kit?.buildPlayer(builder, renderers) ?: builder
            .setRenderersFactory(renderers)
            .setTrackSelector(guguTrackSelector(context))
            .setLoadControl(guguLoadControl())
            .setBandwidthMeter(bandwidth)
            .build()


        p.setScrubbingModeParameters(ScrubbingModeParameters.DEFAULT.buildUpon().setDisabledTrackTypes(emptySet()).build())
        p.addListener(this)

        p.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                videoDecoder = decoderName
            }
        })
        layer.exoPlayerView().player = p
        layer.show(name)
        player = p
        if (!audioBoost.isOff) audioFx.apply(sessionOf(p), audioBoost)
        main.removeCallbacks(ticker)
        main.postDelayed(ticker, CLOCK_INTERVAL_MS)
        return p
    }

    override fun load(opts: PlayerLoadOptions) {
        if (released) throw CoreException("aborted", "released")

        ExoBuffer.targetMiB = opts.cacheMiB
        ExoBuffer.prebufferSec = opts.prebufferSec
        val p = ensurePlayer()
        readySent = false
        buffering = false
        pendingSeek = false
        codecErrorSent = false



        hdrOnSdrReported = false
        tracks = Tracks.EMPTY
        lastVideoSize = ""
        val start = (opts.startMs ?: 0L).coerceAtLeast(0)
        gate.onLoad(start.toDouble(), PlayerTime.now())?.let(sink)

        if (p.mediaItemCount == 0) {
            p.stop()
            p.clearMediaItems()
        }
        p.playWhenReady = false
        p.playbackParameters = PlaybackParameters(rate.toFloat(), 1f)
        applyVolume()


        val pre = preloader?.take(opts)
        val mainSource: MediaSource = pre ?: ExoSources.main(context, opts, defaultUserAgent)
        val dataSourceFactory = ExoSources.dataSourceFactory(context, opts, defaultUserAgent)


        val subSources = ArrayList<MediaSource>()
        val subFactory = SingleSampleMediaSource.Factory(dataSourceFactory).setTreatLoadErrorsAsEndOfStream(true)
        opts.externalSubtitles.orEmpty().forEachIndexed { i, s ->
            val mime = subtitleMime(s.format, s.url)
            if (mime == null) {
                Log.w(TAG, "skipping external subtitle #$i: unsupported format '${s.format}'")
                return@forEachIndexed
            }
            val cfg = MediaItem.SubtitleConfiguration.Builder(Uri.parse(s.url))
                .setId("ext:$i")
                .setMimeType(mime)
                .setLanguage(s.lang)
                .setLabel(s.label ?: s.lang)
                .setSelectionFlags(0)
                .build()
            subSources.add(subFactory.createMediaSource(cfg, C.TIME_UNSET))
        }
        val source: MediaSource = if (subSources.isEmpty()) mainSource else MergingMediaSource(mainSource, *subSources.toTypedArray())



        val plan = StartupSeek.steps(EngineId.Exoplayer, opts.startMs)
        startupKeyframe = StartupSeek.Step.RestoreAfterFirstFrame in plan
        if (StartupSeek.Step.ExoClosestSync in plan) p.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        p.setMediaSource(source, if (start > 0) start else C.TIME_UNSET)
        p.prepare()

        ExoNet.spare.start()


        preloader?.retire(pre)
    }





    override fun setSubtitleStyle(style: com.gugugaga.app.player.SubtitleStyle) = layer.setSubtitleStyle(style)

    private val audioFx = SessionAudioFx(TAG)
    private var audioBoost = com.gugugaga.app.player.AudioBoost()


    private var videoOff = false

    override fun setVideoOff(off: Boolean) {
        videoOff = off
        val p = player ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, off).build()
    }

    override fun setAudioBoost(boost: com.gugugaga.app.player.AudioBoost) {
        audioBoost = boost
        player?.let { audioFx.apply(sessionOf(it), boost) }
    }


    private fun sessionOf(p: ExoPlayer): Int {
        if (p.audioSessionId == C.AUDIO_SESSION_ID_UNSET) runCatching {
            p.audioSessionId = (context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager).generateAudioSessionId()
        }
        return p.audioSessionId
    }

    override fun setScrubbing(on: Boolean) {
        val p = player ?: return
        val want = on && ExoNet.scrubbingMode
        if (p.isScrubbingModeEnabled == want) return
        p.setScrubbingModeEnabled(want)
        Log.i(TAG, "scrubbing mode ${if (want) "on" else "off"}")
    }

    private fun applyVolume() {
        player?.volume = if (muted) 0f else volume.toFloat()
    }



    private fun selectTrack(id: String, type: Int) {
        val p = player ?: return
        val prefix = if (type == C.TRACK_TYPE_AUDIO) 'a' else 's'
        val (gi, ti) = TrackIds.parseExo(id, prefix) ?: run {
            sink(PlayerEvent.Error("bad_track", "unknown ${if (type == C.TRACK_TYPE_AUDIO) "audio" else "subtitle"} track id '$id'", false))
            return
        }
        val group = p.currentTracks.groups.getOrNull(gi)
        if (group == null || group.type != type || ti !in 0 until group.length) {
            sink(PlayerEvent.Error("bad_track", "track '$id' is not available", false))
            return
        }
        if (!group.isTrackSupported(ti, true)) {
            val f = group.getTrackFormat(ti)
            sink(PlayerEvent.Error("unsupported_codec", "${CodecNames.fromMime(f.sampleMimeType)} track is not supported by ExoPlayer", false))
            return
        }
        val builder = p.trackSelectionParameters.buildUpon()
        if (type == C.TRACK_TYPE_TEXT) builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, ti))
        p.trackSelectionParameters = builder.build()
    }

    private fun disableSubtitles() {
        val p = player ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
    }

    private fun buildTracks(t: Tracks): PlayerTracks {
        val audio = ArrayList<PlayerTrack>()
        val subs = ArrayList<PlayerTrack>()
        val video = ArrayList<PlayerTrack>()
        t.groups.forEachIndexed { gi, group ->
            for (ti in 0 until group.length) {
                val f = group.getTrackFormat(ti)
                val lang = normalizeLang(f.language)
                val codec = CodecNames.fromMime(f.sampleMimeType ?: f.codecs)
                val isDefault = (f.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0
                val selected = group.isTrackSelected(ti)
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> {
                        val ch = f.channelCount.takeIf { it > 0 }
                        audio += PlayerTrack(TrackIds.exo('a', gi, ti), "audio", f.label ?: describeTrack(lang, codec, ch), lang, codec, ch, isDefault, selected, false)
                    }
                    C.TRACK_TYPE_TEXT -> {
                        val external = f.id?.startsWith("ext:") == true || f.id?.contains(":ext:") == true
                        subs += PlayerTrack(TrackIds.exo('s', gi, ti), "subtitle", f.label ?: describeTrack(lang, codec, null), lang, codec, null, isDefault, selected, external)
                    }
                    C.TRACK_TYPE_VIDEO -> {
                        val label = if (f.width > 0 && f.height > 0) "${f.width}x${f.height} ${codec ?: ""}".trim() else (codec ?: "video")
                        video += PlayerTrack(TrackIds.exo('v', gi, ti), "video", f.label ?: label, null, codec, null, isDefault, selected, false)
                    }
                }
            }
        }
        return PlayerTracks(audio, subs, video)
    }


    private fun checkUnsupportedCodecs() {
        if (codecErrorSent) return
        val bad = when {
            tracks.containsType(C.TRACK_TYPE_VIDEO) && !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO, true) -> C.TRACK_TYPE_VIDEO
            tracks.containsType(C.TRACK_TYPE_AUDIO) && !tracks.isTypeSupported(C.TRACK_TYPE_AUDIO, true) -> C.TRACK_TYPE_AUDIO
            else -> return
        }
        val codecs = tracks.groups.filter { it.type == bad }.flatMap { g -> (0 until g.length).map { CodecNames.fromMime(g.getTrackFormat(it).sampleMimeType) } }.distinct().joinToString(",")
        codecErrorSent = true
        player?.pause()
        sink(PlayerEvent.Error("unsupported_codec", "no ${if (bad == C.TRACK_TYPE_VIDEO) "video" else "audio"} decoder for: $codecs", true))
    }



    override fun onPlaybackStateChanged(state: Int) {
        val p = player ?: return
        when (state) {
            Player.STATE_BUFFERING -> setBuffering(true)
            Player.STATE_READY -> {
                if (!readySent) {
                    readySent = true
                    sink(PlayerEvent.Ready(ClockMath.exoMs(p.duration).toDouble()))
                    emitVideoSize(p.videoSize)
                }
                setBuffering(false)
                checkUnsupportedCodecs()
                if (pendingSeek) {
                    pendingSeek = false
                    sink(PlayerEvent.Seeked(p.currentPosition.coerceAtLeast(0).toDouble()))
                }
            }
            Player.STATE_ENDED -> {
                setBuffering(false)
                sink(PlayerEvent.Ended)
            }
            else -> Unit
        }
    }

    private fun setBuffering(b: Boolean) {
        if (buffering == b) return
        buffering = b
        sink(PlayerEvent.Buffering(b))
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        sink(if (playWhenReady) PlayerEvent.Play else PlayerEvent.Pause)
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason != Player.DISCONTINUITY_REASON_SEEK && reason != Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) return
        val p = player ?: return
        if (p.playbackState == Player.STATE_READY) {
            pendingSeek = false
            sink(PlayerEvent.Seeked(newPosition.positionMs.coerceAtLeast(0).toDouble()))
        } else {
            pendingSeek = true
        }
    }

    override fun onTracksChanged(tracks: Tracks) {
        this.tracks = tracks
        sink(PlayerEvent.Tracks(buildTracks(tracks)))
        if (player?.playbackState == Player.STATE_READY) checkUnsupportedCodecs()
        checkHdrOnSdr()

        player?.let { emitVideoSize(it.videoSize) }
    }








    private fun checkHdrOnSdr() {
        val transfer = player?.videoFormat?.colorInfo?.colorTransfer ?: return
        if (!HdrGuard.shouldHandOver(transfer, displayHdrTypes, hdrOnSdrReported)) return
        hdrOnSdrReported = true
        Log.w(PLAYER_TAG, "HDR on an SDR screen (colorTransfer=$transfer): handing the picture to mpv for tone mapping")
        sink(PlayerEvent.Error("hdr_on_sdr", "HDR 片源在这块屏幕上不支持，改由 mpv 做色调映射", fatal = true))
    }

    override fun onRenderedFirstFrame() {
        val p = player ?: return

        if (startupKeyframe) {
            startupKeyframe = false
            p.setSeekParameters(SeekParameters.DEFAULT)
        }
        val s = p.videoSize
        val e = gate.onRendered(p.currentPosition.coerceAtLeast(0).toDouble(), s.width.takeIf { it > 0 }, s.height.takeIf { it > 0 }) ?: return
        logFirstFrame(name, e, gate.sinceLoad(PlayerTime.now()))
        sink(e)
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) = emitVideoSize(videoSize)

    private fun emitVideoSize(s: VideoSize) {
        if (s.width <= 0 || s.height <= 0) return
        val fps = player?.videoFormat?.frameRate?.takeIf { it > 0f }
        val key = "${s.width}x${s.height}@${fps ?: 0f}"
        if (key == lastVideoSize) return
        lastVideoSize = key
        sink(PlayerEvent.VideoSizeChanged(com.gugugaga.app.player.VideoSize(s.width, s.height, fps?.toDouble())))
    }

    override fun onPlayerError(error: PlaybackException) {

        Log.w(TAG, "player error ${error.errorCodeName}")
        val code = mapError(error)
        sink(PlayerEvent.Error(code, error.errorCodeName, fatal = true))
    }

    private fun mapError(e: PlaybackException): String {
        val cause = e.cause
        if (cause is HttpDataSource.InvalidResponseCodeException) return "http_${cause.responseCode}"
        return when (e.errorCode) {
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            -> "unsupported_codec"
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            -> "network"
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "not_found"
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> "behind_live_window"
            else -> "playback_error"
        }
    }



    private fun emitClock() {
        val p = player ?: return
        if (p.mediaItemCount == 0 || p.playbackState == Player.STATE_IDLE) return
        val clock = PlayerClock(
            positionMs = p.currentPosition.coerceAtLeast(0).toDouble(),
            durationMs = ClockMath.exoMs(p.duration).toDouble(),
            rate = p.playbackParameters.speed.toDouble(),
            paused = !p.playWhenReady || p.playbackState == Player.STATE_ENDED,
            buffering = p.playbackState == Player.STATE_BUFFERING,
            sampledAt = PlayerTime.now(),
        )
        sink(PlayerEvent.Clock(clock, bufferedMs = ClockMath.exoMs(p.bufferedPosition).toDouble()))
    }

    override fun pauseForBackground() {
        player?.pause()

        ExoNet.spare.pause()
    }

    override fun snapshot(maxWidth: Int, done: (Bitmap?) -> Unit) {
        if (!gate.hasRendered && player?.videoSize?.width?.let { it > 0 } != true) {
            done(null)
            return
        }
        SurfaceSnapshot.capture(layer.exoPlayerView().videoSurfaceView as? SurfaceView, maxWidth, TAG, done)
    }

    override fun release() {
        if (released) return
        released = true
        main.removeCallbacks(ticker)
        gate.reset()
        player?.let {
            it.removeListener(this)
            layer.exoPlayerView().player = null
            it.release()
        }
        player = null
        audioFx.release()
        preloader?.retire(null)
        ExoNet.spare.stop()
        layer.show(null)
    }
}
