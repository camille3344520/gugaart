package com.gugugaga.danmaku

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext











object DanmakuCompute {

    const val OFF_THREAD_MIN: Int = 1_500


    const val OFF_THREAD_MIN_BYTES: Int = 96 * 1024


    fun heavy(size: Int, bytes: Boolean = false): Boolean = size >= if (bytes) OFF_THREAD_MIN_BYTES else OFF_THREAD_MIN

    suspend inline fun <T> run(heavy: Boolean, crossinline block: () -> T): T =
        if (heavy) withContext(Dispatchers.Default) { block() } else block()
}
