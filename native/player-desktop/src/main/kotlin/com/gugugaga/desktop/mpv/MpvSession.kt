package com.gugugaga.desktop.mpv

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException
import kotlin.coroutines.ContinuationInterceptor
import kotlin.math.roundToLong


interface MpvChild {
    val pid: Long?
    val isAlive: Boolean
    fun onExit(cb: (Int?) -> Unit)

    fun kill()
}


interface MpvSessionDeps {

    fun spawn(exe: String, args: List<String>): MpvChild
    suspend fun connect(pipe: String, timeoutMs: Long, isAlive: () -> Boolean): MpvTransport
}

object DefaultMpvSessionDeps : MpvSessionDeps {
    override fun spawn(exe: String, args: List<String>): MpvChild {
        val pb = ProcessBuilder(listOf(exe) + args)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .redirectInput(ProcessBuilder.Redirect.from(File("NUL")))
        cleanChildEnvInPlace(pb.environment())
        val p = pb.start()
        return object : MpvChild {
            override val pid: Long? = runCatching { p.pid() }.getOrNull()
            override val isAlive: Boolean get() = p.isAlive
            override fun onExit(cb: (Int?) -> Unit) {
                p.onExit().thenAccept { cb(runCatching { it.exitValue() }.getOrNull()) }
            }
            override fun kill() {
                p.destroyForcibly()
            }
        }
    }

    override suspend fun connect(pipe: String, timeoutMs: Long, isAlive: () -> Boolean): MpvTransport =
        PipeTransport.connect(pipe, timeoutMs, isAlive)
}

data class MpvSessionOptions(
    val mpvPath: String,

    val wid: Long,
    val extraArgs: List<String> = emptyList(),

    val allowedSchemes: List<String> = listOf("http:", "https:"),
    val windowTitle: String = "咕咕嘎嘎播放器 - mpv",

    val background: String,
    val cache: MpvCache,

    val defaultUserAgent: String? = null,
    val logFile: String? = null,
    val emit: (MpvEvent) -> Unit,
    val onExit: (Int?) -> Unit = {},
    val loadTimeoutMs: Long = 45_000,
    val clockIntervalMs: Long = 250,

    val firstFrameDelayMs: Long = 40,
    val deps: MpvSessionDeps = DefaultMpvSessionDeps,
    val wallClock: () -> Long = System::currentTimeMillis,
    val pipeName: () -> String = { newPipePath() },
)

private class CurrentLoad(val gen: Int, val switched: Boolean) {
    var fileLoaded = false
    var firstFrame = false
    var ended = false
    var waiter: CompletableDeferred<Unit>? = null
}








class MpvSession private constructor(private val o: MpvSessionOptions, private val scope: CoroutineScope) {
    private val dispatcher = scope.coroutineContext[ContinuationInterceptor]!!
    private var child: MpvChild? = null
    private var ipc: MpvIpc? = null
    private var destroying = false
    @Volatile
    private var exited = false

    private var positionMs = 0L
    private var durationMs = 0L
    private var rate = 1.0
    private var paused = true
    private var buffering = false
    private var lastClockAt = Long.MIN_VALUE / 2
    private var clockJob: Job? = null
    private var seekPending = false
    private var fps: Double? = null
    private var videoW = 0
    private var videoH = 0

    private var generation = 0
    private var cur: CurrentLoad? = null

    private var shown = false

    private var quiet = false
    private var headersDirty = false
    private var mapOptions = true

    companion object {
        suspend fun start(o: MpvSessionOptions, scope: CoroutineScope): MpvSession {
            val s = MpvSession(o, scope)
            withContext(s.dispatcher) { s.boot() }
            return s
        }
    }

    val pid: Long? get() = child?.pid
    val isAlive: Boolean get() = !exited && !destroying
    val hasPicture: Boolean get() = shown

    private fun emit(e: MpvEvent) {
        if (!quiet) o.emit(e)
    }

    private suspend fun boot() {
        val pipe = o.pipeName()
        val args = buildMpvArgs(MpvArgsInput(o.wid, o.extraArgs, o.windowTitle, o.cache, o.background, o.logFile), pipe)
        val c = try {
            o.deps.spawn(o.mpvPath, args)
        } catch (e: IOException) {
            throw MpvException(MpvErrorCode.SpawnFailed, "cannot start mpv: ${e.message}")
        }
        child = c
        c.onExit { code -> scope.launch { onChildExit(code) } }
        val transport = try {
            o.deps.connect(pipe, 8_000) { !exited && c.isAlive }
        } catch (e: IOException) {
            destroy()
            throw MpvException(MpvErrorCode.SpawnFailed, e.message ?: "no IPC pipe")
        }
        val i = MpvIpc(transport, scope, onEvent = ::onEvent)
        ipc = i
        val props = listOf("time-pos", "duration", "pause", "speed", "paused-for-cache", "track-list", "video-params", "container-fps", "eof-reached")
        try {
            props.mapIndexed { idx, name -> scope.async { i.observe(idx + 1, name) } }.awaitAll()
        } catch (e: IOException) {
            destroy()
            throw MpvException(MpvErrorCode.SpawnFailed, "mpv IPC failed: ${e.message}")
        }
    }

    private fun onChildExit(code: Int?) {
        if (exited) return
        exited = true
        failLoad(MpvException(MpvErrorCode.MpvExited, "mpv exited ($code)"))
        clockJob?.cancel()
        ipc?.close()
        if (!destroying && shown && !quiet) emit(MpvEvent.Error(MpvErrorCode.MpvExited, "mpv exited unexpectedly (code $code)", true))
        o.onExit(code)
    }



    private fun emitClock(force: Boolean = false) {
        if (quiet) return
        val now = o.wallClock()
        if (!force && now - lastClockAt < o.clockIntervalMs) {
            if (clockJob?.isActive != true) {
                val wait = o.clockIntervalMs - (now - lastClockAt)
                clockJob = scope.launch {
                    delay(wait)
                    emitClock(true)
                }
            }
            return
        }
        clockJob?.cancel()
        clockJob = null
        lastClockAt = now
        emit(MpvEvent.Clock(positionMs, durationMs, rate, paused, buffering, now))
    }

    private fun onProp(name: String?, data: kotlinx.serialization.json.JsonElement?) {
        when (name) {
            "time-pos" -> data.asDouble()?.let {
                positionMs = maxOf(0L, (it * 1000).roundToLong())
                emitClock()
            }
            "duration" -> data.asDouble()?.let {
                durationMs = maxOf(0L, (it * 1000).roundToLong())
                emitClock()
            }
            "pause" -> data.asBool()?.let {
                if (it != paused) {
                    paused = it
                    emit(if (it) MpvEvent.Pause else MpvEvent.Play)
                    emitClock(true)
                }
            }
            "speed" -> data.asDouble()?.let {
                rate = it
                emitClock(true)
            }
            "paused-for-cache" -> data.asBool()?.let {
                if (it != buffering) {
                    buffering = it
                    emit(MpvEvent.Buffering(it))
                    emitClock(true)
                }
            }
            "track-list" -> (data as? JsonArray)?.let(::emitTracks)
            "video-params" -> (data as? JsonObject)?.let { p ->
                val w = p["w"].asDouble()?.toInt()
                val h = p["h"].asDouble()?.toInt()
                if (w != null && h != null && (w != videoW || h != videoH)) {
                    videoW = w
                    videoH = h
                    emitVideoSize()
                }
            }
            "container-fps" -> data.asDouble()?.let {
                if (it > 0) {
                    fps = it
                    if (videoW > 0) emitVideoSize()
                }
            }

            "eof-reached" -> if (data.asBool() == true) markEnded()
        }
    }

    private fun markEnded() {
        val c = cur ?: return
        if (c.ended || !c.fileLoaded) return
        c.ended = true
        emit(MpvEvent.Ended)
    }

    private fun emitVideoSize() = emit(MpvEvent.VideoSize(videoW, videoH, fps))

    private fun emitTracks(list: JsonArray) {
        val audio = mutableListOf<MpvTrack>()
        val sub = mutableListOf<MpvTrack>()
        val video = mutableListOf<MpvTrack>()
        for (raw in list) {
            val t = raw as? JsonObject ?: continue
            val id = t["id"].asDouble()?.toInt() ?: continue
            val type = t.str("type") ?: continue
            if (type != "audio" && type != "sub" && type != "video") continue
            val lang = t.str("lang")
            val title = t.str("title")
            val track = MpvTrack(
                id = id.toString(),
                type = if (type == "sub") "subtitle" else type,
                label = title ?: lang ?: "$type $id",
                lang = lang,
                codec = t.str("codec"),
                channels = t["demux-channel-count"].asDouble()?.toInt(),
                isDefault = t["default"].asBool() == true,
                selected = t["selected"].asBool() == true,
                external = t["external"].asBool() == true,
            )
            when (type) {
                "audio" -> audio += track
                "sub" -> sub += track
                else -> video += track
            }
        }
        emit(MpvEvent.Tracks(audio, sub, video))
    }

    private fun onEvent(m: JsonObject) {

        when (m.str("event")) {
            "property-change" -> onProp(m.str("name"), m["data"])
            "file-loaded" -> onFileLoaded()
            "end-file" -> onEndFile(m)
            "seek" -> seekPending = true
            "playback-restart" -> onPlaybackRestart()
        }
    }

    private fun onEndFile(m: JsonObject) {
        val c = cur
        when (m.str("reason")) {
            "eof" -> markEnded()
            "error" -> {
                if (c == null || c.ended) return
                val message = m.str("file_error") ?: "playback failed"
                if (!c.fileLoaded) {

                    shown = false
                    failLoad(MpvException(MpvErrorCode.PlaybackError, message))
                }
                emit(MpvEvent.Error(MpvErrorCode.PlaybackError, message, true))
            }

        }
    }

    private fun onPlaybackRestart() {
        val c = cur
        val wasSeek = seekPending
        seekPending = false
        if (c == null || !c.fileLoaded) return
        if (!c.firstFrame) {

            c.firstFrame = true
            val gen = c.gen
            val emitFirst = {
                if (cur?.gen == gen) {
                    emitClock(true)
                    emit(MpvEvent.FirstFrame(gen, positionMs, videoW.takeIf { it > 0 }, videoH.takeIf { videoW > 0 }, c.switched))
                }
            }
            if (o.firstFrameDelayMs > 0) scope.launch {
                delay(o.firstFrameDelayMs)
                emitFirst()
            } else emitFirst()
            return
        }
        if (wasSeek) {
            emit(MpvEvent.Seeked(positionMs))
            emitClock(true)
        }
    }





    private fun onFileLoaded() {
        val c = cur ?: return
        c.fileLoaded = true
        shown = true
        if (durationMs > 0) {
            readyFor(c, durationMs)
            return
        }
        scope.launch {
            var duration = 0L
            try {
                ipc?.command(listOf("get_property", "duration"), 1_500).asDouble()?.let {
                    duration = (it * 1000).roundToLong()
                    durationMs = duration
                }
            } catch (_: IOException) {

            }
            readyFor(c, duration)
        }
    }

    private fun readyFor(c: CurrentLoad, duration: Long) {
        if (cur?.gen != c.gen) return
        emit(MpvEvent.Ready(duration))
        c.waiter?.complete(Unit)
        c.waiter = null
    }

    private fun failLoad(e: MpvException) {
        val c = cur ?: return
        val w = c.waiter ?: return
        c.waiter = null
        w.completeExceptionally(e)
    }



    private suspend fun set(name: String, value: Any?) {
        val i = ipc ?: throw MpvException(MpvErrorCode.NoSession, "mpv not running")
        i.command(listOf("set_property", name, value))
    }

    suspend fun setBackground(color: String) = withContext(dispatcher) { set("background-color", color) }






    suspend fun load(opts: MpvLoadOptions): MpvLoadResult = withContext(dispatcher) {
        val i = ipc
        if (i == null || !isAlive) throw MpvException(MpvErrorCode.NoSession, "mpv not running")
        val spec = buildLoadSpec(opts, o.allowedSchemes, o.defaultUserAgent)
        failLoad(MpvException(MpvErrorCode.Aborted, "superseded by a newer load"))
        val gen = ++generation
        val switched = shown
        quiet = false
        val c = CurrentLoad(gen, switched)
        if (switched) emit(MpvEvent.SourceSwitching(gen, positionMs))
        cur = c
        seekPending = false
        positionMs = spec.fileOptions["start"]?.toDoubleOrNull()?.let { (it * 1000).roundToLong() } ?: 0L
        durationMs = 0
        videoW = 0
        videoH = 0
        fps = null
        buffering = false
        val loaded = CompletableDeferred<Unit>()
        c.waiter = loaded
        try {
            if (spec.headerFields.isNotEmpty() || headersDirty) {
                set("http-header-fields", spec.headerFields)
                headersDirty = spec.headerFields.isNotEmpty()
            }
            sendLoadfile(i, spec)
            applyAfter(spec)
            try {
                withTimeout(o.loadTimeoutMs) { loaded.await() }
            } catch (_: TimeoutCancellationException) {
                throw MpvException(MpvErrorCode.LoadTimeout, "mpv load timed out")
            }
        } catch (e: MpvException) {
            if (c.waiter === loaded) c.waiter = null
            throw e
        } catch (e: IOException) {
            if (c.waiter === loaded) c.waiter = null
            if (exited) throw MpvException(MpvErrorCode.MpvExited, "mpv exited")
            throw MpvException(MpvErrorCode.PlaybackError, e.message ?: "load failed")
        }
        if (cur === c) {
            for (s in opts.externalSubtitles) {
                val u = runCatching { java.net.URI(s.url) }.getOrNull() ?: continue
                if (u.scheme != "http" && u.scheme != "https") continue
                scope.launch {
                    runCatching { i.command(listOf("sub-add", u.toASCIIString(), "auto", s.label ?: s.lang ?: "external", s.lang ?: "")) }
                }
            }
        }
        MpvLoadResult(gen, switched, pid)
    }

    private suspend fun sendLoadfile(i: MpvIpc, spec: LoadSpec) {
        if (mapOptions) {
            try {
                i.command(listOf("loadfile", spec.url, "replace", -1, spec.fileOptions))
                return
            } catch (e: MpvCommandException) {

                if (e.code != "invalid parameter") throw MpvException(MpvErrorCode.PlaybackError, e.message ?: "loadfile failed")
                mapOptions = false
            }
        }
        for ((k, v) in legacyProperties(spec, o.cache)) set(k, v)
        i.command(listOf("loadfile", spec.url, "replace"))
    }

    private suspend fun applyAfter(spec: LoadSpec) {
        spec.afterVolume?.let { set("volume", it) }
        spec.afterSpeed?.let { set("speed", it) }
        spec.afterMute?.let { set("mute", it) }
    }

    suspend fun command(c: MpvTransportCommand) = withContext(dispatcher) {
        when (c) {
            MpvTransportCommand.Play -> set("pause", false)
            MpvTransportCommand.Pause -> set("pause", true)
            is MpvTransportCommand.Seek -> {
                if (!c.ms.isFinite() || c.ms < 0) throw MpvException(MpvErrorCode.InvalidCommand, "invalid seek position")

                ipc?.command(listOf("seek", c.ms / 1000.0, if (ScrubSeek.keyframe(positionMs, c.ms.toLong())) "absolute+keyframes" else "absolute+exact"))
            }
            is MpvTransportCommand.Rate -> {
                if (!c.rate.isFinite()) throw MpvException(MpvErrorCode.InvalidCommand, "invalid rate")
                set("speed", c.rate.coerceIn(0.1, 8.0))
            }
            is MpvTransportCommand.Volume -> {
                if (!c.volume.isFinite()) throw MpvException(MpvErrorCode.InvalidCommand, "invalid volume")
                set("volume", Math.round(c.volume.coerceIn(0.0, 1.0) * 100).toInt())
            }
            is MpvTransportCommand.Mute -> set("mute", c.muted)
            is MpvTransportCommand.Audio -> {
                val n = c.id.toIntOrNull()
                if (n == null || n < 0) throw MpvException(MpvErrorCode.InvalidCommand, "invalid audio track id")
                set("aid", n)
            }
            is MpvTransportCommand.Subtitle -> {
                if (c.id == null) {
                    set("sid", "no")
                } else {
                    val n = c.id.toIntOrNull()
                    if (n == null || n < 0) throw MpvException(MpvErrorCode.InvalidCommand, "invalid subtitle track id")
                    set("sid", n)
                }
            }
            is MpvTransportCommand.SecondarySubtitle -> {
                if (c.id == null) {
                    set("secondary-sid", "no")
                } else {
                    val n = c.id.toIntOrNull()
                    if (n == null || n < 0) throw MpvException(MpvErrorCode.InvalidCommand, "invalid subtitle track id")
                    set("secondary-sid", n)
                }
            }
            is MpvTransportCommand.SubDelay -> {
                if (!c.ms.isFinite()) throw MpvException(MpvErrorCode.InvalidCommand, "invalid subtitle delay")
                set("sub-delay", c.ms / 1000.0)
            }
            is MpvTransportCommand.Shaders -> set("glsl-shaders", c.paths.joinToString(";"))
            is MpvTransportCommand.SubStyle -> {

                for ((k, v) in c.props) {
                    try {
                        set(k, v)
                    } catch (e: MpvCommandException) {
                        Unit
                    }
                }
            }
            is MpvTransportCommand.AudioFilter -> {

                try {
                    set("af", c.af)
                } catch (e: MpvCommandException) {
                    Unit
                }
            }
            is MpvTransportCommand.Aspect -> {
                val props = aspectProperties(c.mode) ?: throw MpvException(MpvErrorCode.InvalidCommand, "invalid aspect mode")
                for ((k, v) in props) set(k, v)
            }
        }
        Unit
    }


    suspend fun screenshotToFile(file: String) = withContext(dispatcher) {
        val i = ipc
        if (i == null || !isAlive) throw MpvException(MpvErrorCode.NoSession, "mpv not running")
        i.command(listOf("screenshot-to-file", file, "video"), 3_000)
        Unit
    }

    suspend fun getProperty(name: String): kotlinx.serialization.json.JsonElement? = withContext(dispatcher) {
        ipc?.command(listOf("get_property", name), 3_000)
    }


    suspend fun release() = withContext(dispatcher) {
        val i = ipc
        if (!isAlive || i == null) return@withContext
        failLoad(MpvException(MpvErrorCode.Aborted, "released"))
        cur = null
        generation++
        quiet = true
        clockJob?.cancel()
        runCatching { i.command(listOf("set_property", "pause", true), 2_000) }
        Unit
    }


    suspend fun clearPicture() = withContext(dispatcher) {
        val i = ipc
        if (!isAlive || i == null) return@withContext
        cur = null
        shown = false
        quiet = true
        runCatching { i.command(listOf("stop"), 2_000) }
        Unit
    }


    suspend fun destroy() = withContext(dispatcher) {
        if (destroying && exited) return@withContext
        destroying = true
        clockJob?.cancel()
        failLoad(MpvException(MpvErrorCode.Aborted, "mpv destroyed"))
        val c = child
        if (c == null || exited || !c.isAlive) {
            ipc?.close()
            return@withContext
        }
        val gone = CompletableDeferred<Unit>()
        c.onExit { gone.complete(Unit) }
        ipc?.let { i -> scope.launch { runCatching { i.command(listOf("quit"), 1_000) } } }
        if (withTimeoutOrNull(1_500) { gone.await() } == null) {
            c.kill()
            withTimeoutOrNull(1_000) { gone.await() }
        }
        ipc?.close()
    }
}





fun aspectProperties(mode: String): List<Pair<String, Any>>? = when (mode) {
    "contain" -> listOf("keepaspect" to true, "panscan" to 0.0, "video-aspect-override" to "no")
    "cover" -> listOf("keepaspect" to true, "video-aspect-override" to "no", "panscan" to 1.0)
    "fill" -> listOf("panscan" to 0.0, "video-aspect-override" to "no", "keepaspect" to false)
    "16:9" -> listOf("keepaspect" to true, "panscan" to 0.0, "video-aspect-override" to "16:9")
    "4:3" -> listOf("keepaspect" to true, "panscan" to 0.0, "video-aspect-override" to "4:3")
    else -> null
}





fun legacyProperties(spec: LoadSpec, cache: MpvCache? = null): List<Pair<String, Any?>> {
    val o = spec.fileOptions
    val out = mutableListOf<Pair<String, Any?>>(
        "http-header-fields" to spec.headerFields,
        "user-agent" to (o["user-agent"] ?: ""),
        "referrer" to (o["referrer"] ?: ""),
        "start" to (o["start"] ?: "none"),
        "force-media-title" to (o["force-media-title"] ?: ""),
        "http-proxy" to (o["http-proxy"] ?: ""),
        "pause" to false,
    )
    o["aid"]?.let { out += "aid" to (it.toIntOrNull() ?: it) }
    o["sid"]?.let { out += "sid" to (it.toIntOrNull() ?: it) }
    o["audio-spdif"]?.let { out += "audio-spdif" to it }
    (o["demuxer-max-bytes"] ?: cache?.let { "${it.demuxerMaxMiB}MiB" })?.let { out += "demuxer-max-bytes" to it }
    (o["demuxer-max-back-bytes"] ?: cache?.let { "${it.demuxerBackMiB}MiB" })?.let { out += "demuxer-max-back-bytes" to it }
    (o["cache-secs"] ?: cache?.cacheSecs?.toString())?.let { out += "cache-secs" to it }
    (o["demuxer-readahead-secs"] ?: cache?.readaheadSecs?.toString())?.let { out += "demuxer-readahead-secs" to it }
    return out
}
