package com.gugugaga.nativeapp.player

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.view.SurfaceHolder
import com.gugugaga.app.player.AspectMode
import com.gugugaga.app.player.MPV_SUB_DEFAULT_QUERIES
import com.gugugaga.app.player.MpvSubBase
import com.gugugaga.app.player.SubtitleStyle
import com.gugugaga.app.player.mpvSubBase
import com.gugugaga.app.player.mpvSubtitleProperties
import com.gugugaga.app.player.PlayerClock
import com.gugugaga.app.player.PlayerEvent
import com.gugugaga.app.player.PlayerTime
import com.gugugaga.app.player.PlayerTrack
import com.gugugaga.app.player.PlayerTracks
import com.gugugaga.app.player.VideoSize
import com.gugugaga.core.EngineId
import com.gugugaga.core.PlayerExternalSubtitle
import com.gugugaga.core.PlayerLoadOptions
import dev.jdtech.mpv.MPVLib
import java.io.File
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.Locale

private const val TAG = "GuguMpv"
private const val CLOCK_INTERVAL_MS = 250L


private const val SURFACE_WAIT_MS = 3_000L


private data class MpvVideoWh(val w: Int?, val h: Int?, val fps: Double?)


private class MpvFileInfo(val durationSec: Double?, val tracks: PlayerTracks, val size: MpvVideoWh)






internal const val LAVF_RECONNECT =
    "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_on_http_error=500,reconnect_max_retries=2,reconnect_delay_max=30"
















class MpvCore(
    private val context: Context,
    private val layer: VideoLayer,
    private val sink: (PlayerEvent) -> Unit,
    private val defaultUserAgent: String,




    private val passthrough: Boolean = false,
) : PlayerCore, MPVLib.EventObserver, SurfaceHolder.Callback {
    override val name = "mpv"


    private var vo = MpvVideoPlan.VO_DEFAULT

    private val main = Handler(Looper.getMainLooper())
    private var mpv: MPVLib? = null
    private var surfaceReady = false
    private var released = false
    private val gate = FirstFrameGate()
    private val focus = AudioFocusGuard(context) { mpvCall("pause (focus)") { it.setPropertyBoolean("pause", true) } }


    private val state = MpvStateCache()


    private val calls = MpvCallQueue(
        onSlow = { label, ms -> Log.w(TAG, "mpv call held the worker $ms ms: $label (mpv core busy)") },
        onError = { label, t -> Log.w(TAG, "mpv call failed: $label: ${t.javaClass.simpleName}") },
    )


    private var loadGen = 0


    private val acks = HashMap<String, Long>()

    private var pendingLoad: PlayerLoadOptions? = null

    private var fileLoaded = false

    private var fileOpened = false
    private var readySent = false
    private var buffering = false
    private var paused = true
    private var eof = false
    private var rate = 1.0
    private var volume = 1.0
    private var muted = false
    private var lastVideoSize = ""
    private var tracksDirty = false
    private var extSubs: List<PlayerExternalSubtitle> = emptyList()

    private var fileActive = false
    private var skipEndFiles = 0


    private var startupKeyframe = false

    private val ticker = object : Runnable {
        override fun run() {
            emitClock()
            main.postDelayed(this, CLOCK_INTERVAL_MS)
        }
    }

    override val isPlaying: Boolean get() = fileLoaded && !paused && !eof

    override val videoAspect: Float
        get() = if (mpv != null && fileLoaded) state.videoAspect else 0f

    companion object {
        private val SUPPORTED_ABIS = setOf("arm64-v8a", "armeabi-v7a", "x86_64")


        const val SYSTEM_FONTS = "/system/fonts"


        fun isSupported(): Boolean = Build.VERSION.SDK_INT >= 26 && Build.SUPPORTED_ABIS.any { it in SUPPORTED_ABIS }
    }



    override fun play() {
        expectAck("pause")
        mpvCall("play") { it.setPropertyBoolean("pause", false) }
    }

    override fun pause() {
        expectAck("pause")
        mpvCall("pause") { it.setPropertyBoolean("pause", true) }
    }

    override fun seek(ms: Long) {
        if (mpv == null) return


        startupKeyframe = false


        val from = ClockMath.secondsToMs(state.timePos)
        val flags = if (ScrubSeek.keyframe(from, ms)) "absolute+keyframes" else "absolute"
        val target = (ms.coerceAtLeast(0) / 1000.0).toString()
        expectAck("seek")
        mpvCall("seek") { m ->
            setHrSeek(m, StartupSeek.MPV_RESTORE)
            m.command(arrayOf("seek", target, flags))
        }
    }

    override fun setRate(rate: Double) {
        this.rate = rate.coerceIn(0.1, 8.0)
        val r = this.rate
        mpvCall("speed") { it.setPropertyDouble("speed", r) }
    }

    override fun setVolume(volume01: Double) {
        volume = volume01.coerceIn(0.0, 1.0)
        val v = volume * 100.0
        mpvCall("volume") { it.setPropertyDouble("volume", v) }
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
        mpvCall("mute") { it.setPropertyBoolean("mute", muted) }
    }

    override fun selectAudio(id: String) = selectTrack(id, 'a', "aid")

    override fun selectSubtitle(id: String?) {
        if (id == null) {
            expectAck("sid")
            mpvCall("sid") { it.setPropertyString("sid", "no") }
        } else {
            selectTrack(id, 's', "sid")
        }
    }

    override fun selectSecondarySubtitle(id: String?) {

        if (id == null) {
            expectAck("secondary-sid")
            mpvCall("secondary-sid") { it.setPropertyString("secondary-sid", "no") }
        } else {
            selectTrack(id, 's', "secondary-sid")
        }
    }

    override fun setSubtitleDelay(ms: Long) {
        val s = ms / 1000.0
        mpvCall("sub-delay") { it.setPropertyDouble("sub-delay", s) }
    }

    override fun setAspect(mode: AspectMode) {
        val (keep, panscan, override) = mpvAspect(mode)
        mpvCall("aspect") { m ->
            m.setPropertyBoolean("keepaspect", keep)
            m.setPropertyDouble("panscan", panscan)
            m.setPropertyString("video-aspect-override", override)
        }
    }

    override fun setShaders(paths: List<String>) {

        val chain = paths.joinToString(":")
        mpvCall("glsl-shaders") { it.setPropertyString("glsl-shaders", chain) }
    }

    private var audioBoost = com.gugugaga.app.player.AudioBoost()


    @Volatile private var videoOff = false

    override fun setVideoOff(off: Boolean) {
        videoOff = off
        mpvCall("vid") { m -> runCatching { m.setPropertyString("vid", if (off) "no" else "auto") } }
    }

    override fun setAudioBoost(boost: com.gugugaga.app.player.AudioBoost) {
        audioBoost = boost


        val plan = com.gugugaga.app.player.mpvAudioPlan(boost, com.gugugaga.app.player.MpvAudioFilters.NONE)
        mpvCall("volume-gain") { m ->
            runCatching { m.setPropertyString("volume-gain", plan.volumeGainDb.toString()) }.onFailure { Log.w(TAG, "volume-gain refused: ${it.message}") }
        }
    }


    @Volatile private var subBase: MpvSubBase? = null
    private var subStyle = SubtitleStyle()

    @Volatile private var appliedSubStyle: SubtitleStyle? = null

    override fun setSubtitleStyle(style: SubtitleStyle) {
        subStyle = style
        applySubtitleStyle()
    }

    private fun applySubtitleStyle() {
        val style = subStyle

        mpvCall("subtitle style") { m ->
            val base = subBase ?: mpvSubBase("sans-serif", SYSTEM_FONTS, MPV_SUB_DEFAULT_QUERIES.associateWith { q -> runCatching { m.getPropertyString(q) }.getOrNull() })
                .also { subBase = it }

            val dir = style.fontFile?.let { SubFontsDir.merge(File(context.filesDir, "mpv/sub-fonts"), File(SYSTEM_FONTS), File(it)) }
            val sent = style.copy(fontsDir = dir)
            for ((k, v) in mpvSubtitleProperties(sent, base, appliedSubStyle)) runCatching { m.setPropertyString(k, v) }
            appliedSubStyle = sent
        }
    }

    private fun selectTrack(id: String, prefix: Char, prop: String) {
        val tid = TrackIds.parseMpv(id, prefix)
        if (tid == null) {
            sink(PlayerEvent.Error("bad_track", "unknown track id '$id'", false))
            return
        }
        expectAck(prop)
        mpvCall(prop) { it.setPropertyString(prop, tid.toString()) }
    }


    override fun stats(done: (com.gugugaga.app.player.EngineStats?) -> Unit) {
        val m = mpv ?: return done(null)
        val queued = calls.submit("stats") {
            fun p(name: String) = runCatching { m.getPropertyString(name) }.getOrNull()
            val s = com.gugugaga.app.player.mpvStats(p("hwdec-current"), p("frame-drop-count"), p("decoder-frame-drop-count"), p("display-fps"))
            main.post { done(if (released) null else s) }
        }
        if (!queued) done(null)
    }




    private fun mpvCall(label: String, block: (MPVLib) -> Unit) {
        val m = mpv ?: return
        calls.submit(label) { block(m) }
    }





    private fun <T> mpvRead(label: String, read: (MPVLib) -> T, deliver: (T) -> Unit) {
        val m = mpv ?: return
        val gen = loadGen
        calls.submit(label) {
            val v = read(m)
            main.post { if (!released && gen == loadGen) deliver(v) }
        }
    }

    private fun expectAck(what: String) {
        acks[what] = android.os.SystemClock.uptimeMillis()
    }


    private fun ack(what: String) {
        val t = acks.remove(what) ?: return
        val ms = android.os.SystemClock.uptimeMillis() - t
        if (ms in 0..10_000) Log.i(TAG, "[tvperf] mpv-ack $what ms=$ms")
    }



    private fun ensureMpv(): MPVLib {
        mpv?.let { return it }
        if (!isSupported()) throw CoreException("engine_unavailable", "libmpv needs Android 8+ on arm64-v8a / armeabi-v7a / x86_64")
        return try {
            val view = layer.mpvSurfaceView()
            val configDir = File(context.filesDir, "mpv").apply { mkdirs() }
            val m = MPVLib.create(context.applicationContext) ?: throw IllegalStateException("MPVLib.create returned null")

            m.setOptionString("config", "no")

            ExoNet.mpvLogPath?.let { p -> m.setOptionString("log-file", p) }
            m.setOptionString("config-dir", configDir.absolutePath)
            m.setOptionString("vo", vo)
            m.setOptionString("gpu-context", "android")
            m.setOptionString("opengl-es", "yes")
            m.setOptionString("hwdec", "mediacodec,mediacodec-copy")
            m.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
            m.setOptionString("tone-mapping", "bt.2446a")
            m.setOptionString("tone-mapping-mode", "auto")
            m.setOptionString("gamut-mapping-mode", "auto")
            m.setOptionString("hdr-compute-peak", "auto")
            m.setOptionString("ao", "audiotrack,opensles")
            m.setOptionString("idle", "yes")
            m.setOptionString("keep-open", "yes")
            m.setOptionString("save-position-on-quit", "no")
            m.setOptionString("input-default-bindings", "no")
            m.setOptionString("osc", "no")
            m.setOptionString("osd-level", "0")
            m.setOptionString("sub-auto", "no")
            m.setOptionString("sid", "no")
            m.setOptionString("sub-fonts-dir", SYSTEM_FONTS)
            m.setOptionString("cache", "yes")
            m.setOptionString("cache-secs", "120")


            m.setOptionString("cache-pause-wait", "0.3")
            m.setOptionString("demuxer-max-bytes", "160MiB")
            m.setOptionString("demuxer-max-back-bytes", "48MiB")
            m.setOptionString("demuxer-readahead-secs", "60")
            m.setOptionString("network-timeout", "25")
            m.setOptionString("stream-lavf-o", LAVF_RECONNECT)
            m.setOptionString("tls-verify", "yes")
            ensureCaBundle(File(configDir, "cacert.pem"))?.let { m.setOptionString("tls-ca-file", it.absolutePath) }
            m.init()
            m.addObserver(this)

            for (p in MpvObserved.DOUBLES) m.observeProperty(p, MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            for (p in MpvObserved.INTS) m.observeProperty(p, MPVLib.MpvFormat.MPV_FORMAT_INT64)
            m.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            m.observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            m.observeProperty("eof-reached", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            m.observeProperty("track-list/count", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            m.observeProperty("aid", MPVLib.MpvFormat.MPV_FORMAT_STRING)
            m.observeProperty("sid", MPVLib.MpvFormat.MPV_FORMAT_STRING)
            m.observeProperty("secondary-sid", MPVLib.MpvFormat.MPV_FORMAT_STRING)
            mpv = m
            if (!subStyle.isDefault) applySubtitleStyle()
            if (!audioBoost.isOff) setAudioBoost(audioBoost)
            if (videoOff) setVideoOff(true)
            view.holder.addCallback(this)
            layer.show(name)
            if (view.holder.surface?.isValid == true) surfaceCreated(view.holder)
            main.removeCallbacks(ticker)
            main.postDelayed(ticker, CLOCK_INTERVAL_MS)
            m
        } catch (t: Throwable) {
            Log.e(TAG, "libmpv failed to start: ${t.javaClass.simpleName}")
            throw CoreException("engine_unavailable", "libmpv failed to start: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    override fun load(opts: PlayerLoadOptions) {
        if (released) throw CoreException("aborted", "released")
        ensureMpv()
        loadGen++
        fileLoaded = false
        fileOpened = false
        readySent = false
        eof = false
        buffering = false
        lastVideoSize = ""
        state.clearForLoad()
        gate.onLoad((opts.startMs ?: 0L).coerceAtLeast(0).toDouble(), PlayerTime.now())?.let(sink)
        pendingLoad = opts
        if (surfaceReady) startPendingLoad()

    }


    private fun startPendingLoad() {
        val opts = pendingLoad ?: return
        pendingLoad = null
        val headers = opts.headers.orEmpty()
        val ua = headers.entries.firstOrNull { it.key.equals("user-agent", ignoreCase = true) }?.value ?: defaultUserAgent
        val headerFields = headers.filterKeys { !it.equals("user-agent", ignoreCase = true) }.entries.joinToString(",") { "${it.key}: ${it.value}" }
        val start = (opts.startMs ?: 0L)




        val seekPlan = StartupSeek.steps(EngineId.Mpv, opts.startMs)
        startupKeyframe = StartupSeek.Step.RestoreAfterFirstFrame in seekPlan
        val hrSeeks = seekPlan.filterIsInstance<StartupSeek.Step.MpvHrSeek>().map { it.value }

        val plan = MpvVideoPlan.forLoad(
            opts.isHdr == true, opts.isDolbyVision == true, opts.doviProfile, isDisplayHdr(context), opts.isH264HighBitDepth == true,
            isTv = isTvDevice(context),
        )
        if (opts.isH264HighBitDepth == true) Log.i(TAG, "hwdec=no for this file: H.264 deeper than 8 bit (Hi10P), MediaCodec on TV chips cannot decode it")
        val newVo = if (plan.vo != vo && surfaceReady) plan.vo else null
        vo = plan.vo

        val spdif = spdifCodecsFor(context, passthrough)
        val speed = rate
        val vol = volume * 100.0
        val mute = muted
        extSubs = opts.externalSubtitles.orEmpty()
        if (fileActive) skipEndFiles++
        fileActive = true
        val url = opts.url

        val (cacheFwd, cacheBack) = opts.cacheMiB?.takeIf { it > 0 }?.let { com.gugugaga.core.playbackCacheBytes(it) } ?: ("160MiB" to "48MiB")

        val prebuffer = opts.prebufferSec?.takeIf { it > 0 }
        mpvCall("loadfile") { m ->
            m.setPropertyString("user-agent", ua)
            m.setPropertyString("demuxer-max-bytes", cacheFwd)
            m.setPropertyString("demuxer-max-back-bytes", cacheBack)
            m.setPropertyString("cache-secs", (prebuffer ?: 120).toString())
            m.setPropertyString("demuxer-readahead-secs", (prebuffer ?: 60).toString())
            m.setPropertyString("http-header-fields", headerFields)
            m.setPropertyString("start", if (start > 0) (start / 1000.0).toString() else "none")
            hrSeeks.forEach { setHrSeek(m, it) }
            m.setPropertyString("hwdec", plan.hwdec)
            m.setPropertyString("target-colorspace-hint", if (plan.colorspaceHint) "yes" else "no")
            newVo?.let { m.setPropertyString("vo", it) }
            m.setPropertyString("audio-spdif", spdif)
            m.setPropertyBoolean("pause", true)
            m.setPropertyDouble("speed", speed)
            m.setPropertyDouble("volume", vol)
            m.setPropertyBoolean("mute", mute)
            m.setPropertyString("sid", "no")
            m.command(arrayOf("loadfile", url, "replace"))
        }
    }



    override fun surfaceCreated(holder: SurfaceHolder) {
        if (mpv == null) return
        surfaceReady = true
        val surface = holder.surface
        val out = vo
        mpvCall("attach surface") { m ->
            m.attachSurface(surface)
            m.setOptionString("force-window", "yes")
            m.setPropertyString("vo", out)
        }
        if (pendingLoad != null) startPendingLoad()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        mpvCall("surface size") { it.setPropertyString("android-surface-size", "${width}x$height") }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        val m = mpv ?: return
        surfaceReady = false
        gate.reset()


        val inTime = calls.submitAndWait("detach surface", SURFACE_WAIT_MS) {
            m.setPropertyString("vo", "null")
            m.setOptionString("force-window", "no")
            m.detachSurface()
        }
        if (!inTime) Log.w(TAG, "mpv did not let go of the surface within $SURFACE_WAIT_MS ms (core busy)")
    }





    override fun eventProperty(property: String) = state.onUnset(property)

    override fun eventProperty(property: String, value: Long) {
        if (state.onLong(property, value)) return
        if (property == "track-list/count") main.post { markTracksDirty() }
    }

    override fun eventProperty(property: String, value: Double) {
        state.onDouble(property, value)
    }

    override fun eventProperty(property: String, value: Boolean) {
        main.post {
            if (released) return@post
            when (property) {
                "pause" -> {
                    ack("pause")
                    if (paused != value) {
                        paused = value
                        focus.playing(!value)
                        sink(if (value) PlayerEvent.Pause else PlayerEvent.Play)
                    }
                }
                "paused-for-cache" -> setBuffering(value)
                "eof-reached" -> if (value && !eof && fileLoaded) {
                    eof = true
                    focus.playing(false)
                    sink(PlayerEvent.Ended)
                } else if (!value) {
                    eof = false
                }
            }
        }
    }

    override fun eventProperty(property: String, value: String) {
        when (property) {
            "aid", "sid" -> main.post {
                ack(property)
                markTracksDirty()
            }
            "secondary-sid" -> main.post { ack(property) }
        }
    }

    override fun event(eventId: Int) {
        main.post {
            if (released) return@post
            when (eventId) {
                MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                    fileOpened = true
                    onFileLoaded()
                }

                MPVLib.MpvEvent.MPV_EVENT_END_FILE -> when {
                    skipEndFiles > 0 -> skipEndFiles--
                    else -> {
                        fileActive = false
                        if (!fileOpened && pendingLoad == null) sink(PlayerEvent.Error("load_failed", "mpv could not open the stream", true))
                    }
                }


                MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> mpvRead("playback restart", { m -> m.getPropertyDouble("time-pos") to readVideoSize(m) }) { (posSec, size) ->
                    if (!fileLoaded) return@mpvRead
                    ack("seek")
                    val pos = ClockMath.secondsToMs(posSec).toDouble()
                    sink(PlayerEvent.Seeked(pos))
                    emitVideoSize(size)
                    gate.onRendered(pos, size.w, size.h)?.let { e ->

                        if (startupKeyframe) {
                            startupKeyframe = false
                            mpvCall("hr-seek restore") { setHrSeek(it, StartupSeek.MPV_RESTORE) }
                        }
                        logFirstFrame(name, e, gate.sinceLoad(PlayerTime.now()))
                        sink(e)
                    }
                }
                MPVLib.MpvEvent.MPV_EVENT_VIDEO_RECONFIG -> mpvRead("video reconfig", ::readVideoSize) { size -> if (fileLoaded) emitVideoSize(size) }
            }
        }
    }


    private fun onFileLoaded() {
        val subs = extSubs
        mpvRead("file loaded", { m ->
            for (s in subs) m.command(arrayOf("sub-add", s.url, "auto", s.label ?: "", s.lang ?: ""))
            MpvFileInfo(m.getPropertyDouble("duration"), readTracks(m), readVideoSize(m))
        }) { info ->
            fileLoaded = true
            if (!readySent) {
                readySent = true
                sink(PlayerEvent.Ready(ClockMath.secondsToMs(info.durationSec ?: state.duration).toDouble()))
            }
            sink(PlayerEvent.Tracks(info.tracks))
            emitVideoSize(info.size)
        }
    }

    private fun setBuffering(b: Boolean) {
        if (buffering == b) return
        buffering = b
        sink(PlayerEvent.Buffering(b))
    }





    private fun setHrSeek(m: MPVLib, value: String) {
        try {
            m.setPropertyString("hr-seek", value)
        } catch (_: Throwable) {
            try {
                m.setOptionString("hr-seek", value)
            } catch (_: Throwable) {

            }
        }
    }

    private fun markTracksDirty() {
        if (!fileLoaded || tracksDirty) return
        tracksDirty = true
        main.postDelayed({
            tracksDirty = false
            if (!released && fileLoaded) mpvRead("tracks", ::readTracks) { tracks -> if (fileLoaded) sink(PlayerEvent.Tracks(tracks)) }
        }, 120)
    }




    private fun emitClock() {
        if (mpv == null || !fileLoaded) return
        val pos = ClockMath.secondsToMs(state.timePos)
        val cache = state.cacheTime
        val clock = PlayerClock(
            positionMs = pos.toDouble(),
            durationMs = ClockMath.secondsToMs(state.duration).toDouble(),
            rate = state.speed ?: rate,
            paused = paused || eof,
            buffering = buffering,
            sampledAt = PlayerTime.now(),
        )
        sink(PlayerEvent.Clock(clock, bufferedMs = cache?.let { ClockMath.secondsToMs(it).toDouble() }))
    }


    private fun readVideoSize(m: MPVLib): MpvVideoWh {
        val w = m.getPropertyInt("video-params/w") ?: m.getPropertyInt("width")
        val h = m.getPropertyInt("video-params/h") ?: m.getPropertyInt("height")
        val ok = w != null && w > 0 && h != null && h > 0
        val fps = if (!ok) null else (m.getPropertyDouble("container-fps") ?: m.getPropertyDouble("estimated-vf-fps"))?.takeIf { it > 0 }
        return MpvVideoWh(w?.takeIf { it > 0 }, h?.takeIf { it > 0 }, fps)
    }

    private fun emitVideoSize(size: MpvVideoWh) {
        val w = size.w ?: return
        val h = size.h ?: return
        val key = "${w}x$h@${size.fps ?: 0.0}"
        if (key == lastVideoSize) return
        lastVideoSize = key
        sink(PlayerEvent.VideoSizeChanged(VideoSize(w, h, size.fps)))
    }


    private fun readTracks(m: MPVLib): PlayerTracks =
        MpvTrackList.parse(runCatching { m.getPropertyString("track-list") }.getOrNull()) ?: readTracksPerIndex(m)

    private fun readTracksPerIndex(m: MPVLib): PlayerTracks {
        val audio = ArrayList<PlayerTrack>()
        val subs = ArrayList<PlayerTrack>()
        val video = ArrayList<PlayerTrack>()
        val count = m.getPropertyInt("track-list/count") ?: 0
        for (i in 0 until count) {
            val type = m.getPropertyString("track-list/$i/type") ?: continue
            val tid = m.getPropertyInt("track-list/$i/id") ?: continue
            val lang = normalizeLang(m.getPropertyString("track-list/$i/lang"))
            val title = m.getPropertyString("track-list/$i/title")?.takeIf { it.isNotBlank() }
            val codec = m.getPropertyString("track-list/$i/codec")?.lowercase(Locale.ROOT)
            val isDefault = m.getPropertyBoolean("track-list/$i/default") == true
            val selected = m.getPropertyBoolean("track-list/$i/selected") == true
            val external = m.getPropertyBoolean("track-list/$i/external") == true
            when (type) {
                "audio" -> {
                    val ch = m.getPropertyInt("track-list/$i/demux-channel-count")?.takeIf { it > 0 }
                    audio += PlayerTrack(TrackIds.mpv('a', tid), "audio", title ?: describeTrack(lang, codec, ch), lang, codec, ch, isDefault, selected, external)
                }
                "sub" -> subs += PlayerTrack(TrackIds.mpv('s', tid), "subtitle", title ?: describeTrack(lang, codec, null), lang, codec, null, isDefault, selected, external)
                "video" -> {
                    if (m.getPropertyBoolean("track-list/$i/albumart") == true) continue
                    val w = m.getPropertyInt("track-list/$i/demux-w")
                    val h = m.getPropertyInt("track-list/$i/demux-h")
                    val label = title ?: if (w != null && h != null) "${w}x$h ${codec ?: ""}".trim() else (codec ?: "video")
                    video += PlayerTrack(TrackIds.mpv('v', tid), "video", label, null, codec, null, isDefault, selected, external)
                }
            }
        }
        return PlayerTracks(audio, subs, video)
    }



    override fun pauseForBackground() {
        mpvCall("pause (background)") { it.setPropertyBoolean("pause", true) }
    }


    override fun snapshot(maxWidth: Int, done: (Bitmap?) -> Unit) {
        if (!fileLoaded || !surfaceReady) {
            done(null)
            return
        }
        SurfaceSnapshot.capture(layer.mpvSurfaceView(), maxWidth, TAG, done)
    }

    override fun release() {
        if (released) return
        released = true
        main.removeCallbacks(ticker)
        focus.release()
        gate.reset()
        val m = mpv
        mpv = null
        runCatching { layer.mpvSurfaceView().holder.removeCallback(this) }
        if (m != null) {
            runCatching { m.removeObserver(this) }


            val inTime = calls.submitAndWait("stop + detach", SURFACE_WAIT_MS) {
                runCatching { m.command(arrayOf("stop")) }
                runCatching { m.detachSurface() }
            }
            if (!inTime) Log.w(TAG, "mpv did not stop within $SURFACE_WAIT_MS ms on release (core busy)")
            calls.close("destroy") { m.destroy() }
        }
        layer.show(null)
    }





    private fun ensureCaBundle(target: File): File? {
        if (target.isFile && target.length() > 1024) return target
        return try {
            val ks = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
            val sb = StringBuilder()
            for (alias in ks.aliases()) {
                val cert = ks.getCertificate(alias) as? X509Certificate ?: continue
                sb.append("-----BEGIN CERTIFICATE-----\n")
                sb.append(Base64.encodeToString(cert.encoded, Base64.NO_WRAP).chunked(64).joinToString("\n"))
                sb.append("\n-----END CERTIFICATE-----\n")
            }
            if (sb.isEmpty()) null else target.also { it.writeText(sb.toString()) }
        } catch (t: Throwable) {
            Log.w(TAG, "could not export the CA bundle: ${t.javaClass.simpleName}")
            null
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun spdifCodecsFor(context: Context, passthrough: Boolean): String = try {
    val caps = androidx.media3.exoplayer.audio.AudioCapabilities.getCapabilities(context, androidx.media3.common.AudioAttributes.DEFAULT, null)
    MpvVideoPlan.spdifCodecs(passthrough) { caps.supportsEncoding(it) }
} catch (_: Throwable) {
    ""
}


private fun isTvDevice(context: Context): Boolean = try {
    val ui = context.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
    ui?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
        context.packageManager.hasSystemFeature("android.software.leanback")
} catch (_: Throwable) {
    false
}

private fun isDisplayHdr(context: Context): Boolean = try {
    val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
    val types = dm?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.hdrCapabilities?.supportedHdrTypes
    types != null && types.isNotEmpty()
} catch (_: Throwable) {
    false
}
