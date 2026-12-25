package com.gugugaga.player.apple

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cstr
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.withContext
import mpv.MPV_EVENT_AUDIO_RECONFIG
import mpv.MPV_EVENT_END_FILE
import mpv.MPV_EVENT_FILE_LOADED
import mpv.MPV_EVENT_NONE
import mpv.MPV_EVENT_PLAYBACK_RESTART
import mpv.MPV_EVENT_PROPERTY_CHANGE
import mpv.MPV_EVENT_SHUTDOWN
import mpv.MPV_EVENT_START_FILE
import mpv.MPV_EVENT_VIDEO_RECONFIG
import mpv.MPV_FORMAT_DOUBLE
import mpv.MPV_FORMAT_FLAG
import mpv.MPV_FORMAT_INT64
import mpv.MPV_FORMAT_STRING
import mpv.mpv_command
import mpv.mpv_create
import mpv.mpv_error_string
import mpv.mpv_event_end_file
import mpv.mpv_event_property
import mpv.mpv_free
import mpv.mpv_get_property_string
import mpv.mpv_initialize
import mpv.mpv_observe_property
import mpv.mpv_set_option_string
import mpv.mpv_set_property_string
import mpv.mpv_terminate_destroy
import mpv.mpv_wait_event
import mpv.mpv_wakeup
import platform.Foundation.NSLock
import platform.Foundation.NSThread







@OptIn(ExperimentalForeignApi::class, DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
internal class CinteropMpvClient : MpvClient {
    private val handle: CPointer<cnames.structs.mpv_handle> = mpv_create() ?: throw MpvClientException(-2, "mpv_create failed")
    private val lock = NSLock()
    private var alive = true
    private var initialized = false
    private val channel = Channel<MpvEvent>(Channel.UNLIMITED)
    override val events: Flow<MpvEvent> = channel.receiveAsFlow()

    private inline fun <T> locked(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }

    private fun message(code: Int): String = mpv_error_string(code)?.toKString() ?: "error $code"

    override fun setOption(name: String, value: String) {
        val r = locked { if (!alive) -3 else mpv_set_option_string(handle, name, value) }
        if (r < 0) throw MpvClientException(r, "option $name: ${message(r)}")
    }

    override fun initialize() {
        val r = locked { if (!alive) -3 else mpv_initialize(handle) }
        if (r < 0) throw MpvClientException(r, "mpv_initialize: ${message(r)}")
        initialized = true
        CoroutineScope(loopThread).launch { runLoop() }
    }

    override suspend fun command(vararg args: String) {
        val r = offMain {
            locked {
                if (!alive) return@locked -3
                memScoped {
                    val argv = allocArray<CPointerVar<ByteVar>>(args.size + 1)
                    for ((i, a) in args.withIndex()) argv[i] = a.cstr.ptr
                    argv[args.size] = null
                    mpv_command(handle, argv)
                }
            }
        }
        if (r < 0) throw MpvClientException(r, "${args.firstOrNull()}: ${message(r)}")
    }





    fun <T> withHandle(block: (CPointer<cnames.structs.mpv_handle>) -> T): T? = locked { if (alive) block(handle) else null }

    override suspend fun getProperty(name: String): String? = offMain { getPropertyNow(name) }


    fun getPropertyNow(name: String): String? = locked {
        if (!alive) return@locked null
        val p = mpv_get_property_string(handle, name) ?: return@locked null
        try {
            p.toKString()
        } finally {
            mpv_free(p)
        }
    }

    override fun setProperty(name: String, value: String): Boolean {
        if (NSThread.isMainThread) {

            CoroutineScope(Dispatchers.IO).launch { locked { if (alive) mpv_set_property_string(handle, name, value) } }
            return true
        }
        return locked { alive && mpv_set_property_string(handle, name, value) >= 0 }
    }

    override fun observe(name: String, format: MpvFormat) {
        val f = when (format) {
            MpvFormat.String -> MPV_FORMAT_STRING
            MpvFormat.Flag -> MPV_FORMAT_FLAG
            MpvFormat.Int64 -> MPV_FORMAT_INT64
            MpvFormat.Double -> MPV_FORMAT_DOUBLE
        }
        locked { if (alive) mpv_observe_property(handle, 0u, name, f) }
    }


    override suspend fun still(maxWidth: Int): MpvStill? = null

    override fun destroy() {
        val wasInitialized = locked {
            if (!alive) return
            alive = false
            initialized
        }
        if (!wasInitialized) {
            mpv_terminate_destroy(handle)
            channel.close()
            return
        }

        mpv_wakeup(handle)
    }

    private fun runLoop() {
        try {
            while (locked { alive }) {
                val ev = mpv_wait_event(handle, 0.5)?.pointed ?: continue
                val id = ev.event_id
                if (id == MPV_EVENT_NONE) continue
                val out: MpvEvent? = when (id) {
                    MPV_EVENT_SHUTDOWN -> MpvEvent.Shutdown
                    MPV_EVENT_START_FILE -> MpvEvent.StartFile
                    MPV_EVENT_FILE_LOADED -> MpvEvent.FileLoaded
                    MPV_EVENT_END_FILE -> ev.data?.reinterpret<mpv_event_end_file>()?.pointed.let { e ->
                        MpvEvent.EndFile(endReason(e?.reason?.toInt() ?: -1), e?.error ?: 0)
                    }
                    MPV_EVENT_PLAYBACK_RESTART -> MpvEvent.PlaybackRestart
                    MPV_EVENT_VIDEO_RECONFIG -> MpvEvent.VideoReconfig
                    MPV_EVENT_AUDIO_RECONFIG -> MpvEvent.AudioReconfig
                    MPV_EVENT_PROPERTY_CHANGE -> ev.data?.reinterpret<mpv_event_property>()?.pointed?.let { p ->
                        val name = p.name?.toKString() ?: return@let null
                        val data = p.data
                        val v: Any? = if (data == null) null else when (p.format) {
                            MPV_FORMAT_STRING -> data.reinterpret<CPointerVar<ByteVar>>().pointed.value?.toKString()
                            MPV_FORMAT_FLAG -> data.reinterpret<IntVar>().pointed.value != 0
                            MPV_FORMAT_INT64 -> data.reinterpret<LongVar>().pointed.value
                            MPV_FORMAT_DOUBLE -> data.reinterpret<DoubleVar>().pointed.value
                            else -> null
                        }
                        MpvEvent.Property(name, v)
                    }
                    else -> null
                }
                if (out != null) channel.trySend(out)
                if (id == MPV_EVENT_SHUTDOWN) break
            }
        } finally {
            locked { alive = false }
            mpv_terminate_destroy(handle)
            channel.close()
        }
    }

    private fun endReason(r: Int) = when (r) {
        0 -> EndReason.Eof
        2 -> EndReason.Stop
        3 -> EndReason.Quit
        4 -> EndReason.Error
        5 -> EndReason.Redirect
        else -> EndReason.Other
    }

    private suspend fun <T> offMain(block: () -> T): T = if (NSThread.isMainThread) withContext(Dispatchers.IO) { block() } else block()

    private companion object {

        val loopThread get() = newSingleThreadContext("gugu-mpv-events")
    }
}
