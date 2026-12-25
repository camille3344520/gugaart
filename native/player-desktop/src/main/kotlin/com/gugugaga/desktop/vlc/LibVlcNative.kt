package com.gugugaga.desktop.vlc

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.ptr.IntByReference
import java.io.File




interface LibVlcLibrary : Library {
    fun libvlc_new(argc: Int, argv: Array<String>?): Pointer?
    fun libvlc_release(instance: Pointer)

    fun libvlc_media_new_location(instance: Pointer, mrl: String): Pointer?
    fun libvlc_media_new_path(instance: Pointer, path: String): Pointer?
    fun libvlc_media_add_option(media: Pointer, options: String)
    fun libvlc_media_release(media: Pointer)

    fun libvlc_media_player_new_from_media(media: Pointer): Pointer?
    fun libvlc_media_player_release(player: Pointer)
    fun libvlc_media_player_set_hwnd(player: Pointer, drawable: Pointer)

    fun libvlc_media_player_play(player: Pointer): Int
    fun libvlc_media_player_pause(player: Pointer)
    fun libvlc_media_player_stop(player: Pointer)
    fun libvlc_media_player_is_playing(player: Pointer): Int
    fun libvlc_media_player_get_time(player: Pointer): Long
    fun libvlc_media_player_set_time(player: Pointer, timeMs: Long)
    fun libvlc_media_player_get_length(player: Pointer): Long
    fun libvlc_media_player_get_state(player: Pointer): Int
    fun libvlc_media_player_get_rate(player: Pointer): Float
    fun libvlc_media_player_set_rate(player: Pointer, rate: Float): Int

    fun libvlc_audio_get_volume(player: Pointer): Int
    fun libvlc_audio_set_volume(player: Pointer, volume: Int): Int
    fun libvlc_audio_get_mute(player: Pointer): Int
    fun libvlc_audio_set_mute(player: Pointer, status: Int)

    fun libvlc_video_get_size(player: Pointer, num: Int, px: IntByReference, py: IntByReference): Int
    fun libvlc_video_get_spu(player: Pointer): Int
    fun libvlc_video_set_spu(player: Pointer, i_spu: Int): Int
    fun libvlc_video_set_spu_delay(player: Pointer, i_delay: Long): Int
    fun libvlc_audio_get_track(player: Pointer): Int
    fun libvlc_audio_set_track(player: Pointer, i_track: Int): Int
    fun libvlc_audio_get_track_count(player: Pointer): Int
    fun libvlc_video_get_spu_count(player: Pointer): Int
    fun libvlc_errmsg(): String?
}

object LibVlcLoader {
    @Volatile
    private var instance: LibVlcLibrary? = null

    fun load(vlcDir: File): LibVlcLibrary {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }

            runCatching {
                com.sun.jna.Function.getFunction("kernel32", "SetDllDirectoryW").invoke(arrayOf(vlcDir.absolutePath))
            }
            val dllFile = File(vlcDir, "libvlc.dll")
            val lib = Native.load(dllFile.absolutePath, LibVlcLibrary::class.java)
            instance = lib
            return lib
        }
    }
}
