package com.gugugaga.desktop.mpv






enum class MpvErrorCode(val wire: String) {

    MpvNotFound("mpv_not_found"),

    NoWindow("no_window"),

    SpawnFailed("spawn_failed"),

    MpvExited("mpv_exited"),

    PlaybackError("mpv_playback_error"),
    LoadTimeout("load_timeout"),
    InvalidUrl("invalid_url"),
    InvalidCommand("invalid_command"),

    NoSession("no_session"),

    Aborted("aborted"),
    ;

    override fun toString(): String = wire
}

class MpvException(val code: MpvErrorCode, val reason: String) : Exception("[${code.wire}] $reason")


data class MpvTrack(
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


sealed interface MpvEvent {
    data class Ready(val durationMs: Long) : MpvEvent
    data object Play : MpvEvent
    data object Pause : MpvEvent
    data class Buffering(val buffering: Boolean) : MpvEvent
    data object Ended : MpvEvent
    data class Error(val code: MpvErrorCode, val message: String, val fatal: Boolean) : MpvEvent

    data class Clock(val positionMs: Long, val durationMs: Long, val rate: Double, val paused: Boolean, val buffering: Boolean, val wallClockMs: Long) : MpvEvent
    data class Tracks(val audio: List<MpvTrack>, val subtitle: List<MpvTrack>, val video: List<MpvTrack>) : MpvEvent
    data class Seeked(val positionMs: Long) : MpvEvent
    data class VideoSize(val width: Int, val height: Int, val fps: Double?) : MpvEvent

    data class SourceSwitching(val generation: Int, val positionMs: Long) : MpvEvent

    data class FirstFrame(val generation: Int, val positionMs: Long, val width: Int?, val height: Int?, val switched: Boolean) : MpvEvent
}


sealed interface MpvTransportCommand {
    data object Play : MpvTransportCommand
    data object Pause : MpvTransportCommand
    data class Seek(val ms: Double) : MpvTransportCommand
    data class Rate(val rate: Double) : MpvTransportCommand
    data class Volume(val volume: Double) : MpvTransportCommand
    data class Mute(val muted: Boolean) : MpvTransportCommand
    data class Audio(val id: String) : MpvTransportCommand

    data class Subtitle(val id: String?) : MpvTransportCommand

    data class SecondarySubtitle(val id: String?) : MpvTransportCommand
    data class SubDelay(val ms: Double) : MpvTransportCommand

    data class Shaders(val paths: List<String>) : MpvTransportCommand





    data class SubStyle(val props: List<Pair<String, String>>) : MpvTransportCommand

    data class AudioFilter(val af: String) : MpvTransportCommand

    data class Aspect(val mode: String) : MpvTransportCommand
}

data class MpvLoadResult(val generation: Int, val switched: Boolean, val pid: Long?)

data class MpvSnapshot(val jpeg: ByteArray, val width: Int, val height: Int)
