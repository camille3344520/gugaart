package com.gugugaga.app.player

import androidx.compose.ui.graphics.ImageBitmap
import com.gugugaga.core.EngineId
import com.gugugaga.core.PlayerLoadOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull


sealed interface NativeCommand {
    val name: String

    data class Load(val opts: PlayerLoadOptions) : NativeCommand { override val name get() = "load" }
    data object Play : NativeCommand { override val name get() = "play" }
    data object Pause : NativeCommand { override val name get() = "pause" }
    data class Seek(val ms: Double) : NativeCommand { override val name get() = "seek" }
    data class Rate(val rate: Double) : NativeCommand { override val name get() = "rate" }
    data class Volume(val volume: Double) : NativeCommand { override val name get() = "volume" }
    data class Mute(val muted: Boolean) : NativeCommand { override val name get() = "mute" }

    data class Audio(val id: String) : NativeCommand { override val name get() = "audio" }

    data class Subtitle(val id: String?) : NativeCommand { override val name get() = "subtitle" }




    data class SecondarySubtitle(val id: String?) : NativeCommand { override val name get() = "secondarySubtitle" }
    data class SubDelay(val ms: Double) : NativeCommand { override val name get() = "subDelay" }

    data class Shaders(val paths: List<String>) : NativeCommand { override val name get() = "shaders" }

    data class SubStyle(val style: SubtitleStyle) : NativeCommand { override val name get() = "subStyle" }

    data class AudioFx(val boost: AudioBoost) : NativeCommand { override val name get() = "audioFx" }


    data class VideoOff(val off: Boolean) : NativeCommand { override val name get() = "videoOff" }
    data class Aspect(val mode: AspectMode) : NativeCommand { override val name get() = "aspect" }

    data class Viewport(val rect: VideoRect?) : NativeCommand { override val name get() = "viewport" }

    data object Snapshot : NativeCommand { override val name get() = "snapshot" }

    data class FrameSample(val maxWidth: Int) : NativeCommand { override val name get() = "frameSample" }
    data object Destroy : NativeCommand { override val name get() = "destroy" }
}


class NativeCommandException(val code: String, val reason: String) : Exception("[$code] $reason")





interface NativePlayerBackend {
    val engineId: EngineId





    val sampleIntervalMs: Long get() = 500L


    fun onEvent(listener: (PlayerEvent) -> Unit): () -> Unit


    suspend fun invoke(cmd: NativeCommand): Any?


    suspend fun setScrubbing(on: Boolean) {}





    suspend fun sampleThroughput(): Double? = null


    suspend fun sampleStats(): EngineStats? = null


    val watchdogClock: (() -> Double)? get() = null








    suspend fun loadReceiving(): Boolean = false






    val secondarySubtitles: Boolean get() = false





    val audioEffects: Boolean get() = false


    val audioDialogue: Boolean get() = true


    val videoOff: Boolean get() = false
}


fun nativeErrorCode(e: Throwable): String? {
    when (e) {
        is NativeCommandException -> return e.code
        is EngineException -> return e.code
        else -> Unit
    }
    return Regex("^\\[([\\w.-]+)]\\s").find(e.message ?: "")?.groupValues?.get(1)
}












@OptIn(ExperimentalCoroutinesApi::class)
class NativeEngine(
    private val backend: NativePlayerBackend,
    private val now: () -> Double = PlayerTime::now,

    private val loadTimeoutMs: Long = 20_000,






    private val loadSlowGraceMs: Long = 30_000,

    private val commandGraceMs: Double = 800.0,

    val snapshotTimeoutMs: Long = 400,
    private val confined: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
) : PlayerEngine {
    override val id: EngineId get() = backend.engineId
    private val scope = CoroutineScope(SupervisorJob() + confined)

    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 256)
    override val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()
    private val _clock = MutableStateFlow(PlayerClock.empty(now()))
    override val clock: StateFlow<PlayerClock> = _clock.asStateFlow()
    private val _tracks = MutableStateFlow<PlayerTracks?>(null)
    override val tracks: StateFlow<PlayerTracks?> = _tracks.asStateFlow()

    private var clockValue: PlayerClock
        get() = _clock.value
        set(v) {
            _clock.value = v
        }

    private class Expect(val paused: Boolean, val until: Double)
    private class Frame(var done: Boolean, var ready: Boolean, val basePosMs: Double)

    private var expect: Expect? = null
    private val readyWaiters = LinkedHashSet<CompletableDeferred<Unit>>()
    private var frame = Frame(done = false, ready = false, basePosMs = 0.0)

    private var loadProgressed = false
    private val frameWaiters = LinkedHashSet<CompletableDeferred<Unit>>()
    private var destroyed = false
    private var bufferedMs = 0.0
    private var videoSize: VideoSize? = null
    private var audioSwitchable = false
    private var pendingAudio: String? = null
    private var pendingSubtitle: String? = null
    private var hasPendingSubtitle = false
    private var wantViewport: VideoRect? = null
    private var sentViewport: Any? = UNSENT
    private var snapshotFailures = 0
    private val unsubscribe: () -> Unit = backend.onEvent { e -> scope.launch { handle(e) } }

    override val canSwitchAudio: Boolean get() = audioSwitchable


    private var wantShaders: List<String> = emptyList()
    private val shaderControl = ShaderControl { paths ->
        scope.launch {
            wantShaders = paths
            send(NativeCommand.Shaders(paths))
        }
    }





    override val shaders: ShaderControl? get() = if (backend.engineId == EngineId.Mpv) shaderControl else null



    private var wantSecondary: String? = null

    private var pendingSecondary = false
    private val secondaryControl = SecondarySubtitleControl { trackId ->
        scope.launch {
            wantSecondary = trackId
            applySecondary()
        }
    }

    private fun applySecondary() {
        val want = wantSecondary
        if (want == null) {
            pendingSecondary = false
            fire(NativeCommand.SecondarySubtitle(null))
            return
        }
        val id = resolveTrack(want)
        pendingSecondary = id == null
        if (id != null) fire(NativeCommand.SecondarySubtitle(id))
    }

    override val secondarySubtitle: SecondarySubtitleControl? get() = if (backend.secondarySubtitles) secondaryControl else null


    private var wantSubStyle: SubtitleStyle = SubtitleStyle()
    private val subStyleControl = SubtitleStyleControl { style ->
        scope.launch {
            wantSubStyle = style
            send(NativeCommand.SubStyle(style))
        }
    }


    override val subtitleStyle: SubtitleStyleControl get() = subStyleControl


    private var wantAudioFx: AudioBoost = AudioBoost()
    private val audioFxControl = object : AudioBoostControl {
        override fun set(boost: AudioBoost) {
            scope.launch {
                wantAudioFx = boost
                send(NativeCommand.AudioFx(boost))
            }
        }

        override val dialogue: Boolean get() = backend.audioDialogue
    }

    override val audioBoost: AudioBoostControl? get() = if (backend.audioEffects) audioFxControl else null


    private var wantVideoOff = false
    private val audioOnlyControl = AudioOnlyControl { off ->
        scope.launch {
            wantVideoOff = off
            send(NativeCommand.VideoOff(off))
        }
    }

    override val audioOnly: AudioOnlyControl? get() = if (backend.videoOff) audioOnlyControl else null


    override val watchdogClock: (() -> Double)? get() = backend.watchdogClock

    override val frameSource: VideoFrameSource = object : VideoFrameSource {
        override val sampleIntervalMs: Long get() = backend.sampleIntervalMs
        override suspend fun sample(maxWidth: Int): ImageBitmap? = sampleFrame(maxWidth)
    }



    private val _throughput = MutableStateFlow<Double?>(null)
    override val throughput: StateFlow<Double?> = _throughput.asStateFlow()
    private var lastThroughputAt = Double.NEGATIVE_INFINITY





    private fun maybeSampleThroughput() {
        val t = now()
        if (t - lastThroughputAt < 1_000.0) return
        lastThroughputAt = t
        scope.launch {
            val v = try {
                backend.sampleThroughput()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (!destroyed) _throughput.value = v?.takeIf { it.isFinite() && it > 0.0 }
        }
    }



    private fun handle(e: PlayerEvent) {
        if (destroyed) return
        when (e) {
            is PlayerEvent.Clock -> {
                e.bufferedMs?.let { bufferedMs = it }
                val c = e.clock
                val ex = expect
                if (ex != null && now() < ex.until && c.paused != ex.paused) return
                expect = null
                clockValue = c
                maybeSampleThroughput()
                if (frame.ready && !c.paused && !c.buffering && c.positionMs > frame.basePosMs + 40) markFirstFrame()
            }
            is PlayerEvent.Ready -> {
                clockValue = clockValue.copy(durationMs = if (e.durationMs > 0) e.durationMs else clockValue.durationMs)
                frame.ready = true
                readyWaiters.forEach { it.complete(Unit) }
                readyWaiters.clear()
            }
            PlayerEvent.Play -> clockValue = reanchor(clockValue, now()) { it.copy(paused = false) }
            PlayerEvent.Pause -> clockValue = reanchor(clockValue, now()) { it.copy(paused = true) }
            is PlayerEvent.Buffering -> clockValue = reanchor(clockValue, now()) { it.copy(buffering = e.buffering) }
            is PlayerEvent.Seeked -> {
                clockValue = reanchor(clockValue, now()) { it.copy(positionMs = e.positionMs, buffering = false) }
                if (frame.ready) markFirstFrame()
            }
            is PlayerEvent.Tracks -> {
                if (!frame.ready) loadProgressed = true
                _tracks.value = e.tracks
                audioSwitchable = e.tracks.audio.size > 1
                flushPending()
            }
            is PlayerEvent.VideoSizeChanged -> {
                if (!frame.ready) loadProgressed = true
                videoSize = e.size
                if (frame.ready) markFirstFrame()
            }
            is PlayerEvent.FirstFrame -> if (frame.ready) markFirstFrame() else loadProgressed = true
            is PlayerEvent.Error -> if (e.fatal && readyWaiters.isNotEmpty()) {
                readyWaiters.forEach { it.completeExceptionally(EngineException(e.code, e.message)) }
                readyWaiters.clear()
            }
            else -> Unit
        }
        _events.tryEmit(e)
    }



    override fun setViewport(rect: VideoRect?) {
        scope.launch {
            wantViewport = rect
            sendViewport()
        }
    }

    private suspend fun sendViewport() {
        if (destroyed) return
        val r = wantViewport
        if (r != null && (r.w <= 0 || r.h <= 0)) return
        if (sentViewport == r) return
        sentViewport = r
        send(NativeCommand.Viewport(r))
    }

    private suspend fun send(cmd: NativeCommand): Any? = try {
        backend.invoke(cmd)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val ev = PlayerEvent.Error("internal", "原生播放器命令失败 (${cmd.name}): ${e.message}", fatal = false)
        _events.tryEmit(ev)
        null
    }

    private fun fire(cmd: NativeCommand) {
        scope.launch { send(cmd) }
    }



    override suspend fun load(opts: PlayerLoadOptions) = withContext(confined) {
        if (destroyed) throw EngineException("aborted", "已销毁", fatal = false)
        clockValue = PlayerClock.empty(now()).copy(buffering = true, rate = clockValue.rate)
        _tracks.value = null
        pendingAudio = null
        pendingSubtitle = null
        hasPendingSubtitle = false

        pendingSecondary = wantSecondary != null
        frame = Frame(done = false, ready = false, basePosMs = maxOf(0.0, (opts.startMs ?: 0L).toDouble()))

        readyWaiters.forEach { it.completeExceptionally(EngineException("aborted", "superseded by a newer load", fatal = false)) }
        readyWaiters.clear()
        val ready = CompletableDeferred<Unit>()
        readyWaiters += ready
        loadProgressed = false
        var commandDone = false
        try {
            withTimeout(loadTimeoutMs) {
                try {
                    backend.invoke(NativeCommand.Load(opts))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    readyWaiters.remove(ready)
                    throw EngineException(nativeErrorCode(e) ?: "internal", "原生播放器加载失败: ${e.message}")
                }
                commandDone = true
                sentViewport = UNSENT
                sendViewport()

                if (wantShaders.isNotEmpty()) send(NativeCommand.Shaders(wantShaders))

                if (!wantSubStyle.isDefault) send(NativeCommand.SubStyle(wantSubStyle))
                if (!wantAudioFx.isOff) send(NativeCommand.AudioFx(wantAudioFx))
                if (wantVideoOff) send(NativeCommand.VideoOff(true))
                ready.await()
            }
        } catch (e: TimeoutCancellationException) {

            if (commandDone && !ready.isCompleted && (loadProgressed || receiving()) &&
                withTimeoutOrNull(loadSlowGraceMs) { ready.await() } != null
            ) return@withContext
            readyWaiters.remove(ready)
            throw EngineException("load_timeout", "原生播放器加载超时")
        }
    }


    private suspend fun receiving(): Boolean = try {
        backend.loadReceiving()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        false
    }

    override suspend fun play() = withContext(confined) {
        expect = Expect(paused = false, until = now() + commandGraceMs)
        clockValue = reanchor(clockValue, now()) { it.copy(paused = false) }
        send(NativeCommand.Play)
        Unit
    }

    override fun pause() {
        scope.launch {
            expect = Expect(paused = true, until = now() + commandGraceMs)
            clockValue = reanchor(clockValue, now()) { it.copy(paused = true) }
            send(NativeCommand.Pause)
        }
    }

    override suspend fun seek(ms: Long) = withContext(confined) {
        val dur = clockValue.durationMs
        val target = maxOf(0.0, if (dur > 0) minOf(ms.toDouble(), dur) else ms.toDouble())
        clockValue = reanchor(clockValue, now()) { it.copy(positionMs = target) }
        send(NativeCommand.Seek(target))
        Unit
    }

    override fun setRate(rate: Double) {
        scope.launch {
            clockValue = reanchor(clockValue, now()) { it.copy(rate = rate) }
            send(NativeCommand.Rate(rate))
        }
    }

    override fun setVolume(volume01: Double) = fire(NativeCommand.Volume(volume01.coerceIn(0.0, 1.0)))

    override fun setMuted(muted: Boolean) = fire(NativeCommand.Mute(muted))

    override fun setSubtitleDelay(ms: Long) = fire(NativeCommand.SubDelay(ms.toDouble()))

    override fun setAspect(mode: AspectMode) = fire(NativeCommand.Aspect(mode))

    override fun setScrubbing(on: Boolean) {


        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            if (destroyed) return@launch
            try {
                backend.setScrubbing(on)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
    }





    private fun resolveTrack(id: String): String? {
        val m = TRACK_ORDINAL.find(id) ?: return id
        val n = m.groupValues[2].toInt()
        val t = _tracks.value ?: return null
        return when (m.groupValues[1]) {
            "a" -> t.audio.getOrNull(n)?.id
            "x" -> t.subtitle.filter { it.external }.getOrNull(n)?.id
            else -> t.subtitle.filter { !it.external }.getOrNull(n)?.id
        }
    }

    private fun flushPending() {
        if (pendingSecondary) applySecondary()
        pendingAudio?.let { a ->
            resolveTrack(a)?.let { id ->
                pendingAudio = null
                fire(NativeCommand.Audio(id))
            }
        }
        if (hasPendingSubtitle) {
            val s = pendingSubtitle ?: return
            resolveTrack(s)?.let { id ->
                hasPendingSubtitle = false
                pendingSubtitle = null
                fire(NativeCommand.Subtitle(id))
            }
        }
    }

    override fun selectAudio(trackId: String) {
        scope.launch {
            val id = resolveTrack(trackId)
            if (id == null) pendingAudio = trackId
            else {
                pendingAudio = null
                send(NativeCommand.Audio(id))
            }
        }
    }

    override fun selectSubtitle(trackId: String?) {
        scope.launch {
            if (trackId == null) {
                hasPendingSubtitle = false
                pendingSubtitle = null
                send(NativeCommand.Subtitle(null))
                return@launch
            }
            val id = resolveTrack(trackId)
            if (id == null) {
                hasPendingSubtitle = true
                pendingSubtitle = trackId
            } else {
                hasPendingSubtitle = false
                pendingSubtitle = null
                send(NativeCommand.Subtitle(id))
            }
        }
    }



    override suspend fun captureFrame(): FrameSnapshot? = withContext(confined) {
        if (destroyed || snapshotFailures >= 2) return@withContext null
        try {
            val raw = withTimeout(snapshotTimeoutMs) { backend.invoke(NativeCommand.Snapshot) }
            val snap = raw as? FrameSnapshot
            if (snap == null) snapshotFailures++
            snap
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            snapshotFailures++
            null
        } catch (e: Exception) {

            when (nativeErrorCode(e)) {
                "invalid_command" -> snapshotFailures += 2
                "no_session" -> Unit
                else -> snapshotFailures++
            }
            null
        }
    }






    private suspend fun sampleFrame(maxWidth: Int): ImageBitmap? = withContext(confined) {
        if (destroyed || !frame.ready) return@withContext null
        try {
            val raw = withTimeout(snapshotTimeoutMs) { backend.invoke(NativeCommand.FrameSample(maxWidth)) }
            (raw as? FrameSnapshot)?.image
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            null
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun whenFirstFrame(timeoutMs: Long): Boolean {
        val w = withContext(confined) {
            if (frame.done) null else CompletableDeferred<Unit>().also { frameWaiters += it }
        } ?: return true
        val ok = withTimeoutOrNull(timeoutMs) { w.await() } != null
        if (!ok) withContext(confined) { frameWaiters.remove(w) }
        return ok
    }

    private fun markFirstFrame() {
        if (frame.done) return
        frame.done = true
        frameWaiters.forEach { it.complete(Unit) }
        frameWaiters.clear()
    }

    override fun bufferedMs(): Long = bufferedMs.toLong()

    override suspend fun stats(): EngineStats? = if (destroyed) null else try {
        withTimeoutOrNull(1_500) { backend.sampleStats() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }

    override fun debugInfo(): EngineDebugInfo {
        val v = videoSize
        return EngineDebugInfo(
            engine = if (id == EngineId.Mpv) "mpv (native)" else "ExoPlayer (native)",
            videoWidth = v?.width,
            videoHeight = v?.height,
            fps = v?.fps,
            bufferedAheadMs = maxOf(0.0, bufferedMs - clockValue.positionMs),
        )
    }

    override suspend fun destroy() {
        val first = withContext(confined) {
            if (destroyed) return@withContext false
            destroyed = true
            _throughput.value = null
            readyWaiters.forEach { it.completeExceptionally(EngineException("aborted", "已销毁", fatal = false)) }
            readyWaiters.clear()
            frameWaiters.forEach { it.complete(Unit) }
            frameWaiters.clear()
            unsubscribe()
            true
        }
        if (!first) return
        try {
            backend.invoke(NativeCommand.Destroy)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
        scope.cancel()
    }

    private companion object {
        val TRACK_ORDINAL = Regex("^([asx]):(\\d+)$")
        val UNSENT = Any()
    }
}
