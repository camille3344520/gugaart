package com.gugugaga.player.apple

import com.gugugaga.app.player.FrameSnapshot
import com.gugugaga.app.player.NativeCommand
import com.gugugaga.app.player.NativeCommandException
import com.gugugaga.app.player.NativePlayerBackend
import com.gugugaga.app.player.PlayerClock
import com.gugugaga.app.player.PlayerEvent
import com.gugugaga.app.player.PlayerTime
import com.gugugaga.app.player.PlayerTrack
import com.gugugaga.app.player.PlayerTracks
import com.gugugaga.app.player.VideoRect
import com.gugugaga.app.player.VideoSize
import com.gugugaga.core.EngineId
import com.gugugaga.core.PlayerExternalSubtitle
import com.gugugaga.core.PlayerLoadOptions
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext






















@OptIn(ExperimentalCoroutinesApi::class)
class MpvAppleCore(
    private val newClient: () -> MpvClient,
    private val layer: VideoLayerHost,

    private val options: List<Pair<String, String>>,
    private val defaultUserAgent: String? = null,

    private val allowedSchemes: Set<String> = setOf("http", "https"),




    private val localFileRoots: List<String> = emptyList(),

    private val toSnapshot: (MpvStill) -> FrameSnapshot? = { null },
    private val now: () -> Double = PlayerTime::now,
    private val clockIntervalMs: Double = 250.0,

    private val settleMs: Long = 3_000,

    private val idleQuitMs: Long = 120_000,
    dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
    private val log: (String) -> Unit = {},

    private val forceHwdec: String? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val confined = dispatcher
    private val listeners = LinkedHashSet<(PlayerEvent) -> Unit>()

    private val listenersLock = SynchronizedObject()

    private var client: MpvClient? = null
    private var eventsJob: Job? = null
    private var tracksJob: Job? = null
    private var settleJob: Job? = null
    private var idleJob: Job? = null

    private var attached = false
    private var shutDown = false
    private var viewport: VideoRect? = null
    private val gate = FrameGate()

    private var fileLoaded = false
    private var readySent = false
    private var fileActive = false
    private var skipEndFiles = 0
    private var pendingPlay = false
    private var startupKeyframe = false
    private var extSubs: List<PlayerExternalSubtitle> = emptyList()

    private var positionMs = 0.0
    private var durationMs = 0.0
    private var cacheEndMs: Double? = null
    private var paused = true
    private var buffering = false
    private var eof = false
    private var rate = 1.0
    private var volume = 1.0
    private var muted = false
    private var lastClockAt = Double.NEGATIVE_INFINITY
    private var lastVideoSize = ""


    private var away: Away? = null

    private class Away(val sink: PipFrameSink, val saved: PipSaved, val fast: Boolean, val reloaded: Boolean)





    var onPictureAwayEnded: (() -> Unit)? = null


    fun onEvent(listener: (PlayerEvent) -> Unit): () -> Unit {
        synchronized(listenersLock) { listeners += listener }
        return { synchronized(listenersLock) { listeners -= listener } }
    }

    private fun emit(e: PlayerEvent) {
        val ls = synchronized(listenersLock) { listeners.toList() }
        ls.forEach { it(e) }
    }




    suspend fun invoke(cmd: NativeCommand): Any? = withContext(confined) {
        when (cmd) {
            is NativeCommand.Load -> load(cmd.opts)
            NativeCommand.Play -> {
                if (fileLoaded) set("pause", "no") else pendingPlay = true
                Unit
            }
            NativeCommand.Pause -> {
                pendingPlay = false
                set("pause", "yes")
                Unit
            }
            is NativeCommand.Seek -> seek(cmd.ms)
            is NativeCommand.Rate -> {
                rate = cmd.rate.coerceIn(0.1, 8.0)
                set("speed", rate.toString())
                Unit
            }
            is NativeCommand.Volume -> {
                volume = cmd.volume.coerceIn(0.0, 1.0)
                set("volume", (volume * 100.0).toString())
                Unit
            }
            is NativeCommand.Mute -> {
                muted = cmd.muted
                set("mute", flag(muted))
                Unit
            }
            is NativeCommand.Audio -> selectTrack(cmd.id, 'a', "aid")
            is NativeCommand.Subtitle -> if (cmd.id == null) {
                set("sid", "no")
                Unit
            } else {
                selectTrack(cmd.id!!, 's', "sid")
            }
            is NativeCommand.SubDelay -> {
                set("sub-delay", (cmd.ms / 1000.0).toString())
                Unit
            }
            is NativeCommand.Shaders -> {

                set("glsl-shaders", cmd.paths.joinToString(":"))
                Unit
            }

            is NativeCommand.SecondarySubtitle -> Unit
            is NativeCommand.SubStyle -> {
                applySubStyle(cmd.style)
                Unit
            }
            is NativeCommand.AudioFx -> {

                val plan = com.gugugaga.app.player.mpvAudioPlan(cmd.boost, com.gugugaga.app.player.MpvAudioFilters.EQUALIZER)
                set("af", plan.af)
                set("volume-gain", plan.volumeGainDb.toString())
                Unit
            }
            is NativeCommand.VideoOff -> {
                setUserVideoOff(cmd.off)
                Unit
            }
            is NativeCommand.Aspect -> {
                val (keep, panscan, override) = appleAspect(cmd.mode)
                set("keepaspect", flag(keep))
                set("panscan", panscan.toString())
                set("video-aspect-override", override)
                Unit
            }
            is NativeCommand.Viewport -> {
                viewport = cmd.rect
                layer.setViewport(cmd.rect)
                Unit
            }
            NativeCommand.Snapshot -> still(SNAPSHOT_MAX_WIDTH)
            is NativeCommand.FrameSample -> still(cmd.maxWidth.coerceAtLeast(1))
            NativeCommand.Destroy -> release(keepPicture = true)
        }
    }

    private fun set(name: String, value: String) {
        client?.setProperty(name, value)
    }


    private var subBase: com.gugugaga.app.player.MpvSubBase? = null
    private var subBaseOf: MpvClient? = null

    private var appliedSubStyle: com.gugugaga.app.player.SubtitleStyle? = null






    private suspend fun applySubStyle(style: com.gugugaga.app.player.SubtitleStyle) {
        val c = client ?: return
        val opt = options.toMap()
        val base = subBase.takeIf { subBaseOf === c } ?: com.gugugaga.app.player.mpvSubBase(
            opt["sub-font"] ?: "sans-serif",
            opt["sub-fonts-dir"],
            com.gugugaga.app.player.MPV_SUB_DEFAULT_QUERIES.associateWith { q -> runCatching { c.getProperty(q) }.getOrNull() },
        ).also {
            subBase = it
            subBaseOf = c
            appliedSubStyle = null
        }
        for ((k, v) in com.gugugaga.app.player.mpvSubtitleProperties(style, base, appliedSubStyle)) set(k, v)
        appliedSubStyle = style
        if (opt.containsKey("sub-ass-force-style")) set("sub-ass-force-style", "Fontname=${style.fontFamily ?: base.font}")
    }

    private fun flag(b: Boolean) = if (b) "yes" else "no"

    private fun clearTimers() {
        settleJob?.cancel()
        idleJob?.cancel()
        settleJob = null
        idleJob = null
    }


    private fun ensureCore(): MpvClient {
        client?.let { return it }
        if (shutDown) throw NativeCommandException("aborted", "shutting down")
        val c = try {
            newClient()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw NativeCommandException("engine_unavailable", "libmpv is not available: ${e.message ?: e::class.simpleName}")
        }
        try {

            eventsJob = scope.launch(start = CoroutineStart.UNDISPATCHED) { c.events.collect { handle(c, it) } }
            for ((k, v) in options) {
                try {
                    c.setOption(k, v)
                } catch (e: MpvClientException) {
                    log("mpv option $k skipped (${e.error})")
                }
            }
            layer.prepare(c)
            c.initialize()
            for ((name, format) in MpvAppleOptions.observed) c.observe(name, format)
        } catch (e: CancellationException) {
            dropCore(c)
            throw e
        } catch (e: Throwable) {
            dropCore(c)
            throw NativeCommandException("engine_unavailable", "mpv could not start: ${e.message ?: e::class.simpleName}")
        }
        client = c
        resetFileState()
        return c
    }


    private suspend fun ensureAttached(c: MpvClient) {
        if (attached) return
        try {
            layer.attach(c)
            layer.setViewport(viewport)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            dropCore(c)
            throw NativeCommandException("engine_unavailable", "the video layer could not be placed: ${e.message ?: e::class.simpleName}")
        }
        attached = true
    }


    private fun dropCore(c: MpvClient) {
        endAway(c, restore = false, notify = true)
        if (client === c) {
            client = null
            eventsJob?.cancel()
            eventsJob = null
        } else if (client == null) {
            eventsJob?.cancel()
            eventsJob = null
        }
        tracksJob?.cancel()
        attached = false
        resetFileState()
        gate.reset()
        runCatching { layer.release() }
        runCatching { c.destroy() }
        runCatching { layer.dispose() }
    }

    private fun resetFileState() {
        fileLoaded = false
        readySent = false
        fileActive = false
        skipEndFiles = 0
        pendingPlay = false
        eof = false
        buffering = false
        paused = true
        lastVideoSize = ""
    }





    fun prewarm() {
        scope.launch {
            if (shutDown || client != null) return@launch
            val c = try {
                ensureCore()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                return@launch
            }
            if (idleJob == null && !fileActive) idleJob = scope.launch {
                delay(idleQuitMs)
                if (client === c && !fileActive) dropCore(c)
            }
        }
    }

    private suspend fun load(opts: PlayerLoadOptions) {
        val scheme = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):").find(opts.url)?.groupValues?.get(1)?.lowercase()
        val allowed = scheme != null && (scheme in allowedSchemes || (scheme == "file" && localFileAllowed(opts.url, localFileRoots)))
        if (!allowed) throw NativeCommandException("invalid_url", "unsupported url scheme: ${scheme ?: "(none)"}")
        clearTimers()
        val c = ensureCore()

        if (away == null) ensureAttached(c)
        fileLoaded = false
        readySent = false
        eof = false
        buffering = false
        pendingPlay = false
        lastVideoSize = ""
        positionMs = 0.0
        durationMs = 0.0
        cacheEndMs = null
        tracksJob?.cancel()
        val start = (opts.startMs ?: 0L).coerceAtLeast(0)
        gate.onLoad(start.toDouble())?.let(::emit)

        val headers = LoadHeaders.of(opts.headers, defaultUserAgent)
        headers.userAgent?.let { c.setProperty("user-agent", it) }
        c.setProperty("referrer", headers.referrer.orEmpty())
        c.setProperty("http-header-fields", headers.fieldsProperty)
        c.setProperty("http-proxy", safeProxy(opts.url, opts.httpProxy).orEmpty())

        val (cacheFwd, cacheBack) = opts.cacheMiB?.takeIf { it > 0 }?.let { com.gugugaga.core.playbackCacheBytes(it) }
            ?: ((options.lastOrNull { it.first == "demuxer-max-bytes" }?.second ?: "256MiB") to (options.lastOrNull { it.first == "demuxer-max-back-bytes" }?.second ?: "128MiB"))
        c.setProperty("demuxer-max-bytes", cacheFwd)
        c.setProperty("demuxer-max-back-bytes", cacheBack)

        val prebuffer = opts.prebufferSec?.takeIf { it > 0 }?.toString()
        c.setProperty("cache-secs", prebuffer ?: options.lastOrNull { it.first == "cache-secs" }?.second ?: "300")
        c.setProperty("demuxer-readahead-secs", prebuffer ?: options.lastOrNull { it.first == "demuxer-readahead-secs" }?.second ?: "60")
        c.setProperty("force-media-title", opts.title?.replace(Regex("[\\r\\n\\u0000]+"), " ")?.trim().orEmpty())
        c.setProperty("start", if (start > 0) mpvSeconds(start) else "none")


        startupKeyframe = start > 0
        c.setProperty("hr-seek", if (startupKeyframe) "no" else "default")
        val plan = MpvApplePlan.forLoad(opts.isHdr == true, opts.isDolbyVision == true, opts.doviProfile, layer.displayHdr.value)
        c.setProperty("hwdec", away?.let { PipPlan.hwdec(forceHwdec ?: plan.hwdec) } ?: forceHwdec ?: plan.hwdec)
        c.setProperty("target-colorspace-hint", flag(plan.colorspaceHint))
        c.setProperty("pause", "yes")
        c.setProperty("speed", rate.toString())
        c.setProperty("volume", (volume * 100.0).toString())
        c.setProperty("mute", flag(muted))
        c.setProperty("sid", "no")
        extSubs = opts.externalSubtitles.orEmpty()
        if (fileActive) skipEndFiles++
        fileActive = true
        try {
            c.command("loadfile", opts.url, "replace")
        } catch (e: MpvClientException) {
            fileActive = false
            if (skipEndFiles > 0) skipEndFiles--
            throw NativeCommandException("load_failed", "mpv refused the load: ${e.message}")
        }
    }

    private suspend fun seek(ms: Double) {
        val c = client ?: throw NativeCommandException("no_session", "nothing is loaded")

        startupKeyframe = false
        c.setProperty("hr-seek", "default")
        val target = ms.coerceAtLeast(0.0)
        try {
            c.command("seek", (target / 1000.0).toString(), seekFlags(positionMs, target))
        } catch (e: MpvClientException) {
            throw NativeCommandException("invalid_command", "seek refused: ${e.message}")
        }
    }

    private fun selectTrack(id: String, prefix: Char, prop: String) {
        val tid = AppleTrackIds.parse(id, prefix) ?: throw NativeCommandException("bad_track", "unknown track id '$id'")
        set(prop, tid.toString())
    }

    private suspend fun still(maxWidth: Int): FrameSnapshot? {
        val c = client
        if (c == null || !fileLoaded || !gate.hasPicture) throw NativeCommandException("no_session", "no picture on screen")
        val raw = c.still(maxWidth) ?: return null
        return toSnapshot(raw)
    }






    suspend fun release(keepPicture: Boolean = true) = withContext(confined) {
        clearTimers()
        pendingPlay = false
        val c = client ?: return@withContext
        c.setProperty("pause", "yes")
        if (keepPicture && gate.hasPicture) {
            settleJob = scope.launch {
                delay(settleMs)
                clearPicture(c)
            }
        } else {
            clearPicture(c)
        }
        idleJob = scope.launch {
            delay(idleQuitMs)
            if (client === c) dropCore(c)
        }
    }


    private suspend fun clearPicture(c: MpvClient) {
        if (client !== c) return
        endAway(c, restore = true, notify = true)
        tracksJob?.cancel()
        if (fileActive) skipEndFiles++
        fileActive = false
        fileLoaded = false
        pendingPlay = false
        gate.reset()
        runCatching { c.command("stop") }
        runCatching { layer.release() }
        attached = false
    }



    private var audioReconfigs = 0


    suspend fun audioReconfigCount(): Int = withContext(confined) { audioReconfigs }


    suspend fun isPictureAway(): Boolean = withContext(confined) { away != null }







    suspend fun pictureAway(makeSink: (PipSize) -> PipFrameSink): Boolean = withContext(confined) {
        val c = client ?: return@withContext false
        if (away != null) return@withContext true
        if (!fileLoaded || !gate.hasPicture) return@withContext false
        val (w, h) = videoWh(c)
        val fps = (c.getProperty("container-fps") ?: c.getProperty("estimated-vf-fps"))?.toDoubleOrNull()
        val sink = makeSink(PipPlan.frameSize(w, h))
        val opened = try {
            sink.open(c)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log("pip: no render context (${e.message ?: e::class.simpleName})")
            false
        }
        if (!opened) {
            runCatching { sink.close() }
            return@withContext false
        }
        val saved = PipSaved(c.getProperty("hwdec") ?: MpvApplePlan.HW, c.getProperty("sws-scaler"), c.getProperty("sws-fast"))
        val fast = PipPlan.fastScaler(w, h, fps)
        sink.start()
        for ((k, v) in PipPlan.enter(saved, fast)) c.setProperty(k, v)
        var reloaded = false
        if (!waitVo(c, PipPlan.VO_PIP, VO_SWITCH_MS)) {

            reloaded = true
            runCatching { c.command("video-reload") }
            waitVo(c, PipPlan.VO_PIP, VO_RELOAD_MS)
        }
        runCatching { layer.release() }
        attached = false
        away = Away(sink, saved, fast, reloaded)
        log("pip: picture away (${PipPlan.frameSize(w, h)}, fast scaler $fast, video-reload $reloaded)")
        true
    }


    suspend fun pictureBack() = withContext(confined) {
        val c = client ?: return@withContext
        if (away == null) return@withContext
        endAway(c, restore = true, notify = false)
        if (fileActive) ensureAttached(c)
        waitVo(c, PipPlan.VO_WINDOW, VO_RELOAD_MS)
    }





    private fun endAway(c: MpvClient, restore: Boolean, notify: Boolean) {
        val a = away ?: return
        away = null
        if (restore) {
            for ((k, v) in PipPlan.leave(a.saved, a.fast)) c.setProperty(k, v)
            if (a.reloaded) scope.launch { runCatching { c.command("video-reload") } }

            if (inBackground && backgroundVid == null) {
                backgroundVid = "auto"
                c.setProperty("vid", "no")
            }
        }
        runCatching { a.sink.stop() }
        runCatching { a.sink.close() }
        if (notify) onPictureAwayEnded?.let { runCatching { it() } }
    }




    private var inBackground = false
    private var backgroundVid: String? = null







    suspend fun background(on: Boolean) = withContext(confined) {
        inBackground = on
        val c = client ?: return@withContext
        if (userVideoOff) return@withContext
        if (on) {
            if (backgroundVid != null || away != null) return@withContext
            backgroundVid = c.getProperty("vid") ?: "auto"
            c.setProperty("vid", "no")
        } else {
            val saved = backgroundVid ?: return@withContext
            backgroundVid = null
            c.setProperty("vid", saved.takeIf { it != "no" && it.isNotBlank() } ?: "auto")
        }
    }


    private var userVideoOff = false

    private suspend fun setUserVideoOff(off: Boolean) = withContext(confined) {
        userVideoOff = off
        val c = client ?: return@withContext
        if (off) {
            backgroundVid = null
            c.setProperty("vid", "no")
        } else if (!inBackground) {
            c.setProperty("vid", "auto")
        } else {
            backgroundVid = "auto"
        }
    }


    suspend fun videoOffForBackground(): Boolean = withContext(confined) { backgroundVid != null }

    private suspend fun waitVo(c: MpvClient, vo: String, timeoutMs: Long): Boolean {
        var waited = 0L
        while (waited < timeoutMs) {
            if (c.getProperty("current-vo") == vo) return true
            delay(VO_POLL_MS)
            waited += VO_POLL_MS
        }
        return c.getProperty("current-vo") == vo
    }


    suspend fun shutdown() = withContext(confined) {
        shutDown = true
        clearTimers()
        client?.let { dropCore(it) }
        scope.cancel()
    }


    suspend fun hasPicture(): Boolean = withContext(confined) { client != null && fileLoaded && gate.hasPicture }





    suspend fun screenshotToFile(path: String) = withContext(confined) {
        val c = client
        if (c == null || !fileLoaded || !gate.hasPicture) throw NativeCommandException("no_session", "no picture on screen")
        try {
            c.command("screenshot-to-file", path, "video")
        } catch (e: MpvClientException) {
            throw NativeCommandException("playback_error", "mpv did not write the screenshot: ${e.message}")
        }
    }





    suspend fun loadReceiving(): Boolean = withContext(confined) {
        val c = client ?: return@withContext false
        if (!fileActive || fileLoaded) return@withContext false
        val size = c.getProperty("file-size")?.toDoubleOrNull() ?: 0.0
        val pos = c.getProperty("stream-pos")?.toDoubleOrNull() ?: 0.0
        size > 0.0 || pos > 0.0
    }


    suspend fun property(name: String): String? = withContext(confined) { client?.getProperty(name) }


    suspend fun sampleThroughput(): Double? = withContext(confined) {
        val c = client ?: return@withContext null
        if (!fileLoaded) return@withContext null
        c.getProperty("cache-speed")?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    }


    suspend fun sampleStats(): com.gugugaga.app.player.EngineStats? = withContext(confined) {
        val c = client ?: return@withContext null
        if (!fileLoaded) return@withContext null
        com.gugugaga.app.player.mpvStats(c.getProperty("hwdec-current"), c.getProperty("frame-drop-count"), c.getProperty("decoder-frame-drop-count"), c.getProperty("display-fps"))
    }



    private suspend fun handle(c: MpvClient, e: MpvEvent) {
        if (client !== c) return
        when (e) {
            is MpvEvent.Property -> onProperty(c, e)
            MpvEvent.FileLoaded -> onFileLoaded(c)
            is MpvEvent.EndFile -> when {
                skipEndFiles > 0 -> skipEndFiles--
                else -> {
                    fileActive = false
                    if (!fileLoaded) {
                        val (code, message) = loadFailure(e.error)
                        emit(PlayerEvent.Error(code, message, fatal = true))
                    } else if (e.reason == EndReason.Error) {

                        fileLoaded = false
                        emit(PlayerEvent.Error("network", "the stream ended with an error (${e.error})", fatal = true))
                    }
                }
            }
            MpvEvent.PlaybackRestart -> if (fileLoaded) {
                c.getProperty("time-pos")?.toDoubleOrNull()?.let { positionMs = secondsToMs(it) }
                emit(PlayerEvent.Seeked(positionMs))
                emitClock(force = true)
                emitVideoSize(c)
                val (w, h) = videoWh(c)
                gate.onRendered(positionMs, w, h)?.let { first ->
                    if (startupKeyframe) {
                        startupKeyframe = false
                        c.setProperty("hr-seek", "default")
                    }
                    emit(first)
                }
            }
            MpvEvent.VideoReconfig -> if (fileLoaded) emitVideoSize(c)
            MpvEvent.AudioReconfig -> audioReconfigs++
            MpvEvent.Shutdown -> {

                clearTimers()
                dropCore(c)
                emit(PlayerEvent.Error("mpv_exited", "the mpv core shut down", fatal = true))
            }
            MpvEvent.StartFile -> Unit
        }
    }

    private fun onProperty(c: MpvClient, e: MpvEvent.Property) {
        when (e.name) {
            "time-pos" -> (e.value as? Double)?.let {
                positionMs = secondsToMs(it)
                emitClock(force = false)
            }
            "duration" -> (e.value as? Double)?.let {
                durationMs = secondsToMs(it)
                emitClock(force = true)
            }
            "speed" -> (e.value as? Double)?.let { rate = it }
            "demuxer-cache-time" -> cacheEndMs = (e.value as? Double)?.let(::secondsToMs)
            "pause" -> (e.value as? Boolean)?.let { v ->
                if (paused != v) {
                    paused = v
                    emit(if (v) PlayerEvent.Pause else PlayerEvent.Play)
                    emitClock(force = true)
                }
            }
            "paused-for-cache" -> (e.value as? Boolean)?.let { v ->
                if (buffering != v) {
                    buffering = v
                    emit(PlayerEvent.Buffering(v))
                    emitClock(force = true)
                }
            }
            "eof-reached" -> {
                val v = e.value as? Boolean ?: false
                if (v && !eof && fileLoaded) {
                    eof = true
                    emitClock(force = true)
                    emit(PlayerEvent.Ended)
                } else if (!v) {
                    eof = false
                }
            }
            "track-list/count", "aid", "sid" -> if (fileLoaded) {

                tracksJob?.cancel()
                tracksJob = scope.launch {
                    delay(TRACKS_SETTLE_MS)
                    if (client === c && fileLoaded) emitTracks(c)
                }
            }
        }
    }

    private suspend fun onFileLoaded(c: MpvClient) {
        fileLoaded = true
        for (s in extSubs) {
            runCatching { c.command("sub-add", s.url, "auto", s.label.orEmpty(), s.lang.orEmpty()) }
        }
        c.getProperty("duration")?.toDoubleOrNull()?.let { durationMs = secondsToMs(it) }
        if (!readySent) {
            readySent = true
            emit(PlayerEvent.Ready(durationMs))
        }
        emitTracks(c)
        emitVideoSize(c)
        if (pendingPlay) {
            pendingPlay = false
            c.setProperty("pause", "no")
        }
    }

    private fun emitClock(force: Boolean) {
        if (!fileLoaded) return
        val t = now()
        if (!force && t - lastClockAt < clockIntervalMs) return
        lastClockAt = t
        val clock = PlayerClock(positionMs, durationMs, rate, paused = paused || eof, buffering = buffering, sampledAt = t)
        emit(PlayerEvent.Clock(clock, bufferedMs = cacheEndMs))
    }

    private suspend fun int(c: MpvClient, name: String): Int? = c.getProperty(name)?.toDoubleOrNull()?.toInt()
    private suspend fun yes(c: MpvClient, name: String): Boolean = c.getProperty(name) == "yes"

    private suspend fun videoWh(c: MpvClient): Pair<Int?, Int?> {
        val w = int(c, "video-params/w") ?: int(c, "width")
        val h = int(c, "video-params/h") ?: int(c, "height")
        return w?.takeIf { it > 0 } to h?.takeIf { it > 0 }
    }

    private suspend fun emitVideoSize(c: MpvClient) {
        val (w, h) = videoWh(c)
        if (w == null || h == null) return
        val fps = (c.getProperty("container-fps") ?: c.getProperty("estimated-vf-fps"))?.toDoubleOrNull()?.takeIf { it > 0 }
        val key = "${w}x$h@${fps ?: 0.0}"
        if (key == lastVideoSize) return
        lastVideoSize = key
        emit(PlayerEvent.VideoSizeChanged(VideoSize(w, h, fps)))
    }

    private suspend fun emitTracks(c: MpvClient) {
        val audio = ArrayList<PlayerTrack>()
        val subs = ArrayList<PlayerTrack>()
        val video = ArrayList<PlayerTrack>()
        val count = int(c, "track-list/count") ?: 0
        for (i in 0 until count) {
            val p = "track-list/$i"
            val type = c.getProperty("$p/type") ?: continue
            val tid = c.getProperty("$p/id")?.toLongOrNull() ?: continue
            val lang = appleLang(c.getProperty("$p/lang"))
            val title = c.getProperty("$p/title")?.takeIf { it.isNotBlank() }
            val codec = c.getProperty("$p/codec")?.lowercase()
            val isDefault = yes(c, "$p/default")
            val selected = yes(c, "$p/selected")
            val external = yes(c, "$p/external")
            when (type) {
                "audio" -> {
                    val ch = int(c, "$p/demux-channel-count")?.takeIf { it > 0 }
                    audio += PlayerTrack(AppleTrackIds.of('a', tid), "audio", title ?: appleTrackLabel(lang, codec, ch), lang, codec, ch, isDefault, selected, external)
                }
                "sub" -> subs += PlayerTrack(AppleTrackIds.of('s', tid), "subtitle", title ?: appleTrackLabel(lang, codec, null), lang, codec, null, isDefault, selected, external)
                "video" -> {
                    if (yes(c, "$p/albumart")) continue
                    val w = int(c, "$p/demux-w")
                    val h = int(c, "$p/demux-h")
                    val label = title ?: if (w != null && h != null) "${w}x$h ${codec.orEmpty()}".trim() else (codec ?: "video")
                    video += PlayerTrack(AppleTrackIds.of('v', tid), "video", label, null, codec, null, isDefault, selected, external)
                }
            }
        }
        emit(PlayerEvent.Tracks(PlayerTracks(audio, subs, video)))
    }

    private companion object {
        const val SNAPSHOT_MAX_WIDTH = 1920
        const val TRACKS_SETTLE_MS = 120L
        const val VO_POLL_MS = 15L
        const val VO_SWITCH_MS = 1_500L
        const val VO_RELOAD_MS = 3_000L
    }
}






interface PipFrameSink {
    fun open(client: MpvClient): Boolean
    fun start()
    fun stop()
    fun close()
}




class MpvAppleBackend(private val core: MpvAppleCore, private val audioOnly: Boolean = false) : NativePlayerBackend {
    override val engineId: EngineId get() = EngineId.Mpv
    override val audioEffects: Boolean get() = true

    override val videoOff: Boolean get() = audioOnly


    override val sampleIntervalMs: Long get() = 1_000L

    override fun onEvent(listener: (PlayerEvent) -> Unit): () -> Unit = core.onEvent(listener)

    override suspend fun invoke(cmd: NativeCommand): Any? = core.invoke(cmd)

    override suspend fun sampleThroughput(): Double? = core.sampleThroughput()
    override suspend fun sampleStats(): com.gugugaga.app.player.EngineStats? = core.sampleStats()

    override suspend fun loadReceiving(): Boolean = core.loadReceiving()
}
