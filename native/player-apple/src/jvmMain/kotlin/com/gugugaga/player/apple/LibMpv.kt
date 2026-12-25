package com.gugugaga.player.apple

import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.StringArray






internal object LibMpv {
    const val FORMAT_NONE = 0
    const val FORMAT_STRING = 1
    const val FORMAT_FLAG = 3
    const val FORMAT_INT64 = 4
    const val FORMAT_DOUBLE = 5

    const val EVENT_NONE = 0
    const val EVENT_SHUTDOWN = 1
    const val EVENT_LOG_MESSAGE = 2
    const val EVENT_START_FILE = 6
    const val EVENT_END_FILE = 7
    const val EVENT_FILE_LOADED = 8
    const val EVENT_VIDEO_RECONFIG = 17
    const val EVENT_AUDIO_RECONFIG = 18
    const val EVENT_SEEK = 20
    const val EVENT_PLAYBACK_RESTART = 21
    const val EVENT_PROPERTY_CHANGE = 22

    @Volatile private var loaded: NativeLibrary? = null


    @Synchronized
    fun load(path: String) {
        if (loaded != null) return
        val lib = NativeLibrary.getInstance(path)
        Native.register(LibMpv::class.java, lib)

        NativeLibrary.getInstance("System").getFunction("setlocale").invokePointer(arrayOf<Any>(LC_NUMERIC, "C"))
        stripProxyEnv()
        loaded = lib
    }










    fun stripProxyEnv() {
        val unsetenv = NativeLibrary.getInstance("System").getFunction("unsetenv")
        for (name in PROXY_ENV) for (n in listOf(name, name.uppercase())) unsetenv.invokeInt(arrayOf<Any>(n))
    }

    val PROXY_ENV = listOf("http_proxy", "https_proxy", "all_proxy", "ftp_proxy", "no_proxy")

    private const val LC_NUMERIC = 4

    @JvmStatic external fun mpv_client_api_version(): Long
    @JvmStatic external fun mpv_create(): Pointer?
    @JvmStatic external fun mpv_initialize(ctx: Pointer): Int
    @JvmStatic external fun mpv_terminate_destroy(ctx: Pointer)
    @JvmStatic external fun mpv_set_option_string(ctx: Pointer, name: String, data: String): Int
    @JvmStatic external fun mpv_set_property_string(ctx: Pointer, name: String, data: String): Int
    @JvmStatic external fun mpv_get_property_string(ctx: Pointer, name: String): Pointer?
    @JvmStatic external fun mpv_free(data: Pointer)
    @JvmStatic external fun mpv_command(ctx: Pointer, args: Pointer): Int
    @JvmStatic external fun mpv_command_async(ctx: Pointer, userdata: Long, args: Pointer): Int
    @JvmStatic external fun mpv_observe_property(ctx: Pointer, userdata: Long, name: String, format: Int): Int
    @JvmStatic external fun mpv_wait_event(ctx: Pointer, timeout: Double): Pointer
    @JvmStatic external fun mpv_wakeup(ctx: Pointer)
    @JvmStatic external fun mpv_request_log_messages(ctx: Pointer, minLevel: String): Int
    @JvmStatic external fun mpv_error_string(error: Int): String?
    @JvmStatic external fun mpv_command_ret(ctx: Pointer, args: Pointer, result: Pointer): Int
    @JvmStatic external fun mpv_free_node_contents(node: Pointer)

    const val FORMAT_NODE_MAP = 8
    const val FORMAT_BYTE_ARRAY = 9


    const val NODE_SIZE = 16L

    fun command(ctx: Pointer, vararg args: String): Int = mpv_command(ctx, StringArray(args, "UTF-8"))

    fun getString(ctx: Pointer, name: String): String? {
        val p = mpv_get_property_string(ctx, name) ?: return null
        try {
            return p.getString(0, "UTF-8")
        } finally {
            mpv_free(p)
        }
    }
}
