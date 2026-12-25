package com.gugugaga.nativeapp.player

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.gugugaga.app.player.FrameSnapshot
import com.gugugaga.app.player.NativeCommand
import com.gugugaga.app.player.NativeCommandException
import com.gugugaga.app.player.NativePlayerBackend
import com.gugugaga.app.player.PlayerEvent
import com.gugugaga.core.EngineId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.resume





class AndroidEngineHost(
    val context: Context,
    val layer: VideoLayer,




    val passthrough: () -> Boolean = { true },
    val defaultUserAgent: String = DEFAULT_ANDROID_USER_AGENT,
) {
    private val backends = LinkedHashSet<AndroidBackend>()







    internal var subStyle: com.gugugaga.app.player.SubtitleStyle? = null





    val exoPreloader: ExoPreloader by lazy { ExoPreloader(context, passthrough, defaultUserAgent) }

    internal fun activate(b: AndroidBackend) {
        for (other in backends.toList()) if (other !== b) other.releaseCore()
        backends += b
    }

    internal fun detach(b: AndroidBackend) {
        backends -= b
    }

    private val live: List<PlayerCore> get() = backends.mapNotNull { it.coreOrNull }


    val isPlayingVideo: Boolean get() = backends.filter { !it.audioOnlyOn }.mapNotNull { it.coreOrNull }.any { it.isPlaying }


    val videoAspect: Float get() = live.firstOrNull { it.isPlaying }?.videoAspect ?: live.firstOrNull()?.videoAspect ?: 0f





    fun snapshot(maxWidth: Int, done: (Bitmap?) -> Unit) {
        val c = live.firstOrNull()
        if (c == null) done(null) else c.snapshot(maxWidth, done)
    }



    fun pauseAllForBackground() = backends.filter { !it.audioOnlyOn }.mapNotNull { it.coreOrNull }.forEach { it.pauseForBackground() }


    val audioOnlyActive: Boolean get() = backends.any { it.audioOnlyOn && it.coreOrNull != null }


    fun releaseAll() {
        for (b in backends.toList()) b.releaseCore()
        backends.clear()
        layer.show(null)
        exoPreloader.release()
    }

    companion object {

        const val DEFAULT_ANDROID_USER_AGENT = com.gugugaga.app.net.STRM_DEFAULT_UA
    }
}






class AndroidBackend(private val host: AndroidEngineHost, override val engineId: EngineId) : NativePlayerBackend {
    private val listeners = CopyOnWriteArrayList<(PlayerEvent) -> Unit>()
    private var core: PlayerCore? = null
    private var destroyed = false

    private var audioFx: com.gugugaga.app.player.AudioBoost? = null

    internal var audioOnlyOn = false
        private set


    override val sampleIntervalMs: Long get() = 120L

    internal val coreOrNull: PlayerCore? get() = core


    override val secondarySubtitles: Boolean get() = engineId == EngineId.Mpv

    override val audioEffects: Boolean get() = true

    override val audioDialogue: Boolean get() = engineId != EngineId.Mpv
    override val videoOff: Boolean get() = true

    override fun onEvent(listener: (PlayerEvent) -> Unit): () -> Unit {
        listeners += listener
        return { listeners -= listener }
    }


    private var seekAtMs = 0L
    private var seekTargetMs = -1L
    private var seekFirstPos = -1.0



    private var scrubbing = false
    private var scrubStartAtMs = -1L
    private var releaseAtMs = -1L
    private var resumedDuringDrag: String? = null

    private fun emit(e: PlayerEvent) {
        if (seekTargetMs >= 0 && e is PlayerEvent.Clock) {
            val now = android.os.SystemClock.elapsedRealtime()
            val c = e.clock
            val near = kotlin.math.abs(c.positionMs - seekTargetMs) <= 15_000
            if (near && seekFirstPos < 0) seekFirstPos = c.positionMs
            if (!c.paused && !c.buffering && near && c.positionMs >= seekFirstPos + 200) {
                val line = "[perf] seek engine=${engineId.name.lowercase()} to=${seekTargetMs / 1000}s resumed=${now - seekAtMs}ms"
                when {
                    scrubbing -> resumedDuringDrag = line

                    scrubStartAtMs in 0..seekAtMs && releaseAtMs >= scrubStartAtMs && seekAtMs <= releaseAtMs + 1_000 ->
                        android.util.Log.i(PLAYER_TAG, "$line afterRelease=${maxOf(0L, now - releaseAtMs)}ms")
                    else -> android.util.Log.i(PLAYER_TAG, line)
                }
                seekTargetMs = -1
            } else if (now - seekAtMs > 60_000) {
                seekTargetMs = -1
            }
        }
        for (l in listeners) l(e)
    }

    private fun newCore(): PlayerCore = when (engineId) {
        EngineId.Exoplayer -> ExoCore(host.context, host.layer, ::emit, host.passthrough(), host.defaultUserAgent, host.exoPreloader)
        EngineId.Vlc -> if (VlcCore.isSupported()) VlcCore(host.context, host.layer, ::emit, host.defaultUserAgent, host.passthrough()) else throw NativeCommandException("engine_unavailable", "libVLC unsupported")
        EngineId.Mpv -> MpvCore(host.context, host.layer, ::emit, host.defaultUserAgent, host.passthrough())
        EngineId.Web -> throw NativeCommandException("engine_unavailable", "no web core in the native app")
    }

    internal fun releaseCore() {
        core?.release()
        core = null
    }

    override suspend fun invoke(cmd: NativeCommand): Any? {
        if (cmd == NativeCommand.Snapshot) return still(SNAPSHOT_MAX_WIDTH)

        if (cmd is NativeCommand.FrameSample) return still(cmd.maxWidth.coerceIn(32, SNAPSHOT_MAX_WIDTH))
        return withContext(Dispatchers.Main.immediate) {
            if (destroyed && cmd != NativeCommand.Destroy) throw NativeCommandException("aborted", "destroyed")
            try {
                run(cmd)
            } catch (e: CoreException) {
                throw NativeCommandException(e.code, e.message ?: e.code)
            }
        }
    }

    override suspend fun setScrubbing(on: Boolean) = withContext(Dispatchers.Main.immediate) {
        if (destroyed) return@withContext
        val now = android.os.SystemClock.elapsedRealtime()
        if (on) {
            scrubbing = true
            scrubStartAtMs = now
            releaseAtMs = -1
            resumedDuringDrag = null
        } else if (scrubbing) {
            scrubbing = false
            releaseAtMs = now
            resumedDuringDrag?.let { android.util.Log.i(PLAYER_TAG, "$it afterRelease=0ms") }
            resumedDuringDrag = null
        }
        core?.setScrubbing(on)
        Unit
    }


    override suspend fun sampleThroughput(): Double? = withContext(Dispatchers.Main.immediate) { core?.throughputBps() }


    override suspend fun sampleStats(): com.gugugaga.app.player.EngineStats? = withContext(Dispatchers.Main.immediate) {
        val c = core ?: return@withContext null
        val got = kotlinx.coroutines.withTimeoutOrNull(1_000) {
            kotlinx.coroutines.suspendCancellableCoroutine<com.gugugaga.app.player.EngineStats?> { cont ->
                c.stats { s -> if (cont.isActive) cont.resumeWith(Result.success(s)) }
            }
        }
        val hz = runCatching { host.layer.root.display?.refreshRate?.toDouble() }.getOrNull()?.takeIf { it > 0 }
        val s = got ?: com.gugugaga.app.player.EngineStats()
        (if (s.displayHz == null && hz != null) s.copy(displayHz = hz) else s).takeIf { it != com.gugugaga.app.player.EngineStats() }
    }

    private fun run(cmd: NativeCommand): Any? {
        when (cmd) {
            is NativeCommand.Load -> {
                host.activate(this)

                val c = core ?: newCore().also { n ->
                    core = n
                    host.subStyle?.let(n::setSubtitleStyle)
                    audioFx?.let(n::setAudioBoost)
                    if (audioOnlyOn) n.setVideoOff(true)
                }
                c.load(cmd.opts)
            }
            is NativeCommand.SubStyle -> {
                host.subStyle = cmd.style
                core?.setSubtitleStyle(cmd.style)
            }
            is NativeCommand.AudioFx -> {
                audioFx = cmd.boost
                core?.setAudioBoost(cmd.boost)
            }
            is NativeCommand.VideoOff -> {
                audioOnlyOn = cmd.off
                core?.setVideoOff(cmd.off)
            }
            NativeCommand.Destroy -> {
                destroyed = true
                releaseCore()
                host.detach(this)
                listeners.clear()
            }

            is NativeCommand.Viewport -> host.layer.setViewport(cmd.rect)
            else -> {
                val c = core ?: return null
                when (cmd) {
                    NativeCommand.Play -> c.play()
                    NativeCommand.Pause -> c.pause()
                    is NativeCommand.Seek -> {
                        seekAtMs = android.os.SystemClock.elapsedRealtime()
                        seekTargetMs = cmd.ms.toLong()
                        seekFirstPos = -1.0
                        c.seek(cmd.ms.toLong())
                    }
                    is NativeCommand.Rate -> c.setRate(cmd.rate)
                    is NativeCommand.Volume -> c.setVolume(cmd.volume)
                    is NativeCommand.Mute -> c.setMuted(cmd.muted)
                    is NativeCommand.Audio -> c.selectAudio(cmd.id)
                    is NativeCommand.Subtitle -> c.selectSubtitle(cmd.id)
                    is NativeCommand.SubDelay -> c.setSubtitleDelay(cmd.ms.toLong())
                    is NativeCommand.Shaders -> c.setShaders(cmd.paths)
                    is NativeCommand.SecondarySubtitle -> c.selectSecondarySubtitle(cmd.id)
                    is NativeCommand.Aspect -> c.setAspect(cmd.mode)
                    else -> Unit
                }
            }
        }
        return null
    }





    private suspend fun still(maxWidth: Int): FrameSnapshot? {
        val bmp: Bitmap = withContext(Dispatchers.Main.immediate) {
            val c = core ?: throw NativeCommandException("no_session", "nothing loaded")
            suspendCancellableCoroutine<Bitmap?> { cont -> c.snapshot(maxWidth) { b -> if (cont.isActive) cont.resume(b) else b?.recycle() } }
        } ?: return null
        return FrameSnapshot(bmp.asImageBitmap(), bmp.width, bmp.height)
    }

    private companion object {
        const val SNAPSHOT_MAX_WIDTH = 960
    }
}
