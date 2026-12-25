package com.gugugaga.app.player

import androidx.compose.ui.graphics.ImageBitmap
import com.gugugaga.core.EngineId
import com.gugugaga.core.PlayerLoadOptions
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.TimeSource
















interface PlayerEngine {
    val id: EngineId


    val events: SharedFlow<PlayerEvent>


    val clock: StateFlow<PlayerClock>


    val tracks: StateFlow<PlayerTracks?>


    val canSwitchAudio: Boolean






    suspend fun load(opts: PlayerLoadOptions)
    suspend fun play()
    fun pause()
    suspend fun seek(ms: Long)
    fun setRate(rate: Double)

    fun setVolume(volume01: Double)
    fun setMuted(muted: Boolean)
    fun selectAudio(trackId: String)

    fun selectSubtitle(trackId: String?)
    fun setSubtitleDelay(ms: Long)
    fun setAspect(mode: AspectMode)





    fun setScrubbing(on: Boolean) {}





    fun setViewport(rect: VideoRect?)





    suspend fun captureFrame(): FrameSnapshot?






    val frameSource: VideoFrameSource? get() = null






    val watchdogClock: (() -> Double)? get() = null





    val throughput: StateFlow<Double?>? get() = null






    val shaders: ShaderControl? get() = null






    val secondarySubtitle: SecondarySubtitleControl? get() = null






    val subtitleStyle: SubtitleStyleControl? get() = null


    val audioBoost: AudioBoostControl? get() = null


    val audioOnly: AudioOnlyControl? get() = null


    suspend fun whenFirstFrame(timeoutMs: Long): Boolean


    fun bufferedMs(): Long

    fun debugInfo(): EngineDebugInfo





    suspend fun stats(): EngineStats? = null


    suspend fun destroy()
}






fun interface ShaderControl {
    fun set(paths: List<String>)
}






fun interface SecondarySubtitleControl {
    fun select(trackId: String?)
}





data class PlayerClock(
    val positionMs: Double,
    val durationMs: Double,
    val rate: Double,
    val paused: Boolean,
    val buffering: Boolean,
    val sampledAt: Double,
) {
    companion object {

        fun empty(now: Double) = PlayerClock(0.0, 0.0, 1.0, paused = true, buffering = false, sampledAt = now)
    }
}


data class PlayerTrack(
    val id: String,

    val type: String,
    val label: String,
    val lang: String? = null,
    val codec: String? = null,
    val channels: Int? = null,
    val isDefault: Boolean = false,
    val selected: Boolean = false,
    val external: Boolean = false,
)

data class PlayerTracks(val audio: List<PlayerTrack>, val subtitle: List<PlayerTrack>, val video: List<PlayerTrack>)

data class VideoSize(val width: Int, val height: Int, val fps: Double? = null)


data class VideoRect(val x: Int, val y: Int, val w: Int, val h: Int)


enum class AspectMode(val id: String) { Contain("contain"), Cover("cover"), Fill("fill"), Ratio16x9("16:9"), Ratio4x3("4:3") }


class FrameSnapshot(val image: ImageBitmap, val width: Int, val height: Int)


sealed interface PlayerEvent {
    data class Ready(val durationMs: Double) : PlayerEvent
    data object Play : PlayerEvent
    data object Pause : PlayerEvent
    data class Buffering(val buffering: Boolean) : PlayerEvent
    data object Ended : PlayerEvent
    data class Error(val code: String, val message: String, val fatal: Boolean) : PlayerEvent

    data class Clock(val clock: PlayerClock, val bufferedMs: Double? = null) : PlayerEvent
    data class Tracks(val tracks: PlayerTracks) : PlayerEvent
    data class Seeked(val positionMs: Double) : PlayerEvent
    data class VideoSizeChanged(val size: VideoSize) : PlayerEvent

    data class SourceSwitching(val generation: Int, val positionMs: Double) : PlayerEvent

    data class FirstFrame(val generation: Int, val positionMs: Double, val width: Int?, val height: Int?, val switched: Boolean) : PlayerEvent
}


class EngineException(val code: String, message: String, val fatal: Boolean = true) : Exception(message)

data class EngineDebugInfo(
    val engine: String,
    val videoWidth: Int? = null,
    val videoHeight: Int? = null,
    val fps: Double? = null,
    val bufferedAheadMs: Double? = null,
    val extra: Map<String, String> = emptyMap(),
)


data class EngineStats(

    val hardware: Boolean? = null,

    val decoder: String? = null,

    val droppedFrames: Long? = null,

    val displayHz: Double? = null,
)


fun mpvStats(hwdecCurrent: String?, frameDrops: String?, decoderDrops: String?, displayFps: String?): EngineStats {
    val hw = hwdecCurrent?.trim()?.trim('"')
    val drops = listOfNotNull(frameDrops?.trim()?.toDoubleOrNull(), decoderDrops?.trim()?.toDoubleOrNull())
    return EngineStats(
        hardware = hw?.let { it.isNotEmpty() && it != "no" },
        decoder = hw?.takeIf { it.isNotEmpty() && it != "no" },
        droppedFrames = if (drops.isEmpty()) null else drops.sum().toLong().coerceAtLeast(0),
        displayHz = displayFps?.trim()?.toDoubleOrNull()?.takeIf { it > 0 },
    )
}





fun isHardwareCodecName(name: String): Boolean {
    val n = name.lowercase()
    if (n.startsWith("omx.google.") || n.startsWith("c2.android.") || ".sw." in n || n.endsWith(".sw")) return false
    if (n.startsWith("ffmpeg") || n.startsWith("lib") || "ffmpeg" in n) return false
    return true
}


object PlayerTime {
    private val origin = TimeSource.Monotonic.markNow()


    fun now(): Double = origin.elapsedNow().inWholeMicroseconds / 1000.0
}





fun extrapolate(clock: PlayerClock, now: Double, maxExtrapolateMs: Double = 2000.0): Double {
    if (clock.paused || clock.buffering) return clock.positionMs
    val dt = maxOf(0.0, minOf(now - clock.sampledAt, maxExtrapolateMs))
    val pos = clock.positionMs + dt * clock.rate
    return if (clock.durationMs > 0) minOf(pos, clock.durationMs) else pos
}


fun reanchor(clock: PlayerClock, now: Double, patch: (PlayerClock) -> PlayerClock = { it }): PlayerClock =
    patch(clock.copy(positionMs = extrapolate(clock, now), sampledAt = now))
