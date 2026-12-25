package com.gugaart.desktop.mac

import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer













internal interface MacFullscreen {

    fun isFullScreen(handle: Long): Boolean?


    fun toggle(handle: Long)


    object System : MacFullscreen {
        private val objc by lazy { NativeLibrary.getInstance("objc") }
        private val msgSend by lazy { objc.getFunction("objc_msgSend") }
        private val sels = java.util.concurrent.ConcurrentHashMap<String, Pointer>()
        private fun sel(name: String): Pointer = sels.getOrPut(name) { objc.getFunction("sel_registerName").invokePointer(arrayOf<Any>(name)) }


        private const val FULL_SCREEN_MASK = 1L shl 14

        override fun isFullScreen(handle: Long): Boolean? = runCatching {
            if (handle == 0L) return null
            (msgSend.invokeLong(arrayOf<Any>(Pointer(handle), sel("styleMask"))) and FULL_SCREEN_MASK) != 0L
        }.getOrNull()

        override fun toggle(handle: Long) {
            if (handle == 0L) return

            val f: Function = msgSend
            f.invokeVoid(arrayOf<Any?>(Pointer(handle), sel("performSelectorOnMainThread:withObject:waitUntilDone:"), sel("toggleFullScreen:"), null, 0))
        }
    }
}






internal class FullscreenRequests(
    private val settleMs: Long = SETTLE_MS,
    private val now: () -> Long = java.lang.System::currentTimeMillis,
) {
    private var sentAt = Long.MIN_VALUE / 2


    fun request(on: Boolean, actual: Boolean): Boolean {
        val t = now()
        if (t - sentAt < settleMs) return false
        if (on == actual) return false
        sentAt = t
        return true
    }

    companion object {
        const val SETTLE_MS = 1_200L
    }
}
