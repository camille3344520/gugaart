package com.gugugaga.desktop.vlc

import com.gugugaga.desktop.mpv.MpvErrorCode
import com.gugugaga.desktop.mpv.MpvEvent
import com.gugugaga.desktop.mpv.MpvException
import com.gugugaga.desktop.mpv.MpvLoadOptions
import com.gugugaga.desktop.mpv.MpvTrack
import com.gugugaga.desktop.mpv.VideoHostLike
import com.gugugaga.desktop.mpv.Viewport
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class VlcEngineConfig(
    val host: () -> VideoHostLike?,
    val locate: () -> VlcLocation? = { locateVlc() },
    val emit: (MpvEvent) -> Unit,
    val wallClock: () -> Long = System::currentTimeMillis,
)





class VlcWindowsEngine(
    private val cfg: VlcEngineConfig,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private var vlcInstance: Pointer? = null
    private var mediaPlayer: Pointer? = null
    private var pollJob: Job? = null

    private var currentUrl: String? = null
    private var durationMs: Long = 0L
    private var isPaused = false
    private var isBuffering = false
    private var playbackSpeed = 1.0
    private var hasFirstFrame = false

    val isAvailable: Boolean get() = cfg.locate() != null





    @Volatile
    var subtitleOptions: List<String> = emptyList()






    @Volatile
    var audioOptions: List<String> = emptyList()
    private var instanceOptions: List<String> = emptyList()

    private fun wantedOptions(): List<String> = subtitleOptions + audioOptions

    fun prewarm() {
        if (vlcInstance != null) return
        val loc = cfg.locate() ?: return
        runCatching {
            val lib = LibVlcLoader.load(loc.dir)
            val args = vlcArgs()
            vlcInstance = lib.libvlc_new(args.size, args)
        }
    }

    suspend fun load(opts: MpvLoadOptions) = withContext(Dispatchers.IO) {
        destroy()
        hasFirstFrame = false
        currentUrl = opts.url
        isPaused = false
        isBuffering = true

        val loc = cfg.locate() ?: throw MpvException(MpvErrorCode.MpvNotFound, "未检测到可用的 VLC 安装 (libvlc.dll)")
        val host = cfg.host() ?: throw MpvException(MpvErrorCode.NoWindow, "视频画板窗口不可用")

        val lib = LibVlcLoader.load(loc.dir)
        var instance = vlcInstance
        if (instance != null && instanceOptions != wantedOptions()) {

            runCatching { lib.libvlc_release(instance) }
            instance = null
            vlcInstance = null
        }
        if (instance == null) {
            val args = vlcArgs()
            instance = lib.libvlc_new(args.size, args)
                ?: throw MpvException(MpvErrorCode.SpawnFailed, "初始化 LibVLC 失败: ${lib.libvlc_errmsg()}")
            vlcInstance = instance
        }

        val media = if (opts.url.startsWith("http://") || opts.url.startsWith("https://")) {
            lib.libvlc_media_new_location(instance, opts.url)
        } else {
            lib.libvlc_media_new_path(instance, opts.url)
        } ?: throw MpvException(MpvErrorCode.PlaybackError, "创建 VLC 媒体源失败")


        for ((k, v) in opts.headers) {
            lib.libvlc_media_add_option(media, ":http-header=$k: $v")
        }
        val startSec = (opts.startMs ?: 0L) / 1000L
        if (startSec > 0) {
            lib.libvlc_media_add_option(media, ":start-time=$startSec")
        }

        val player = lib.libvlc_media_player_new_from_media(media)
            ?: run {
                lib.libvlc_media_release(media)
                throw MpvException(MpvErrorCode.PlaybackError, "创建 VLC MediaPlayer 失败")
            }
        lib.libvlc_media_release(media)
        mediaPlayer = player


        val hwnd = host.hwnd
        if (hwnd != 0L) {
            lib.libvlc_media_player_set_hwnd(player, Pointer.createConstant(hwnd))
        }

        if (opts.volume != null) {
            lib.libvlc_audio_set_volume(player, (opts.volume * 100).toInt().coerceIn(0, 100))
        }
        if (opts.speed != null) {
            playbackSpeed = opts.speed
            lib.libvlc_media_player_set_rate(player, playbackSpeed.toFloat())
        }
        if (opts.mute == true) {
            lib.libvlc_audio_set_mute(player, 1)
        }

        lib.libvlc_media_player_play(player)
        startPolling(lib, player)
    }

    private fun startPolling(lib: LibVlcLibrary, player: Pointer) {
        pollJob?.cancel()
        pollJob = scope.launch {
            val px = IntByReference()
            val py = IntByReference()
            while (isActive) {
                delay(200)
                val state = lib.libvlc_media_player_get_state(player)

                if (state == 7) {
                    val err = lib.libvlc_errmsg() ?: "VLC 播放发生错误"
                    cfg.emit(MpvEvent.Error(MpvErrorCode.PlaybackError, err, fatal = true))
                    break
                }
                if (state == 6) {
                    cfg.emit(MpvEvent.Ended)
                    break
                }

                val nowBuffering = (state == 2)
                if (nowBuffering != isBuffering) {
                    isBuffering = nowBuffering
                    cfg.emit(MpvEvent.Buffering(isBuffering))
                }

                val len = lib.libvlc_media_player_get_length(player)
                if (len > 0 && len != durationMs) {
                    durationMs = len
                    cfg.emit(MpvEvent.Ready(durationMs))
                }

                val time = lib.libvlc_media_player_get_time(player).coerceAtLeast(0L)
                if (!hasFirstFrame && state == 3 && time >= 0) {
                    hasFirstFrame = true
                    var w = 1920
                    var h = 1080
                    if (lib.libvlc_video_get_size(player, 0, px, py) == 0 && px.value > 0 && py.value > 0) {
                        w = px.value
                        h = py.value
                    }
                    cfg.emit(MpvEvent.FirstFrame(generation = 1, positionMs = time, width = w, height = h, switched = false))
                    emitTracks(lib, player)
                }

                val playing = lib.libvlc_media_player_is_playing(player) == 1
                isPaused = !playing && state == 4
                cfg.emit(
                    MpvEvent.Clock(
                        positionMs = time,
                        durationMs = durationMs,
                        rate = playbackSpeed,
                        paused = isPaused,
                        buffering = isBuffering,
                        wallClockMs = cfg.wallClock(),
                    )
                )
            }
        }
    }

    private fun emitTracks(lib: LibVlcLibrary, player: Pointer) {
        val audioCount = lib.libvlc_audio_get_track_count(player)
        val spuCount = lib.libvlc_video_get_spu_count(player)
        val currentAudio = lib.libvlc_audio_get_track(player)
        val currentSpu = lib.libvlc_video_get_spu(player)

        val audios = (1 until audioCount).map { id ->
            MpvTrack(
                id = id.toString(),
                type = "audio",
                label = "音频音轨 #$id",
                isDefault = id == 1,
                selected = id == currentAudio,
            )
        }
        val subs = (1 until spuCount).map { id ->
            MpvTrack(
                id = id.toString(),
                type = "subtitle",
                label = "字幕轨 #$id",
                isDefault = id == 1,
                selected = id == currentSpu,
            )
        }
        cfg.emit(MpvEvent.Tracks(audios, subs, emptyList()))
    }

    fun play() {
        val player = mediaPlayer ?: return
        val loc = cfg.locate() ?: return
        val lib = LibVlcLoader.load(loc.dir)
        lib.libvlc_media_player_play(player)
        isPaused = false
        cfg.emit(MpvEvent.Play)
    }

    fun pause() {
        val player = mediaPlayer ?: return
        val loc = cfg.locate() ?: return
        val lib = LibVlcLoader.load(loc.dir)
        lib.libvlc_media_player_pause(player)
        isPaused = true
        cfg.emit(MpvEvent.Pause)
    }

    fun seek(ms: Long) {
        val player = mediaPlayer ?: return
        val loc = cfg.locate() ?: return
        val lib = LibVlcLoader.load(loc.dir)
        lib.libvlc_media_player_set_time(player, ms.coerceAtLeast(0L))
        cfg.emit(MpvEvent.Seeked(ms))
    }

    fun setRate(rate: Double) {
        playbackSpeed = rate.coerceIn(0.25, 4.0)
        val player = mediaPlayer ?: return
        val loc = cfg.locate() ?: return
        val lib = LibVlcLoader.load(loc.dir)
        lib.libvlc_media_player_set_rate(player, playbackSpeed.toFloat())
    }

    fun setVolume(volume: Double) {
        val player = mediaPlayer ?: return
        val loc = cfg.locate() ?: return
        val lib = LibVlcLoader.load(loc.dir)
        val vol = (volume * 100.0).toInt().coerceIn(0, 100)
        lib.libvlc_audio_set_volume(player, vol)
    }

    fun setMuted(muted: Boolean) {
        val player = mediaPlayer ?: return
        val loc = cfg.locate() ?: return
        val lib = LibVlcLoader.load(loc.dir)
        lib.libvlc_audio_set_mute(player, if (muted) 1 else 0)
    }

    fun selectAudio(id: String) {
        val trackId = id.toIntOrNull() ?: return
        val player = mediaPlayer ?: return
        val loc = cfg.locate() ?: return
        val lib = LibVlcLoader.load(loc.dir)
        lib.libvlc_audio_set_track(player, trackId)
    }

    fun selectSubtitle(id: String?) {
        val player = mediaPlayer ?: return
        val loc = cfg.locate() ?: return
        val lib = LibVlcLoader.load(loc.dir)
        val spuId = id?.toIntOrNull() ?: -1
        lib.libvlc_video_set_spu(player, spuId)
    }

    fun setSubtitleDelay(ms: Long) {
        val player = mediaPlayer ?: return
        val loc = cfg.locate() ?: return
        val lib = LibVlcLoader.load(loc.dir)
        lib.libvlc_video_set_spu_delay(player, ms * 1000L)
    }

    fun setAspect(mode: String) {

    }

    fun setViewport(v: Viewport) {
        cfg.host()?.setViewport(v)
    }

    fun destroy() {
        pollJob?.cancel()
        pollJob = null
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            val loc = cfg.locate()
            if (loc != null) {
                runCatching {
                    val lib = LibVlcLoader.load(loc.dir)
                    lib.libvlc_media_player_stop(player)
                    lib.libvlc_media_player_release(player)
                }
            }
        }
    }

    fun shutdown() {
        destroy()
        val instance = vlcInstance
        vlcInstance = null
        if (instance != null) {
            val loc = cfg.locate()
            if (loc != null) {
                runCatching {
                    val lib = LibVlcLoader.load(loc.dir)
                    lib.libvlc_release(instance)
                }
            }
        }
    }

    private fun vlcArgs(): Array<String> = (baseArgs() + wantedOptions().also { instanceOptions = it }).toTypedArray()

    private fun baseArgs(): List<String> = listOf(
        "--no-video-title-show",
        "--no-sub-autodetect-file",
        "--network-caching=30000",
        "--file-caching=10000",
        "--live-caching=10000",
        "--clock-synchro=0",
        "--avcodec-hw=any",
        "--no-osd",
        "--no-stats",
        "--drop-late-frames",
        "--skip-frames",
    )
}


val VLC_NO_PASSTHROUGH: List<String> = listOf("--no-spdif", "--mmdevice-passthrough=0")
