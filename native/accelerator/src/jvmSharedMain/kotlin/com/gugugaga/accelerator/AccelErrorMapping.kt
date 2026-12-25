package com.gugugaga.accelerator

import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import kotlin.coroutines.cancellation.CancellationException


internal fun Throwable.toAccelException(): AccelException = when (this) {
    is AccelException -> this
    is CancellationException -> AccelException(AccelErrorCode.Aborted, "aborted", cause = this)
    is SocketTimeoutException -> AccelException(AccelErrorCode.Timeout, message ?: "timeout", retryable = true, cause = this)
    is InterruptedIOException ->
        if (message?.contains("timeout", ignoreCase = true) == true) {
            AccelException(AccelErrorCode.Timeout, message ?: "timeout", retryable = true, cause = this)
        } else {
            AccelException(AccelErrorCode.Aborted, "aborted", cause = this)
        }
    is IOException ->
        if (message == "Canceled") {
            AccelException(AccelErrorCode.Aborted, "aborted", cause = this)
        } else {
            AccelException(AccelErrorCode.Network, message ?: javaClass.simpleName, retryable = true, cause = this)
        }
    else -> AccelException(AccelErrorCode.Internal, message ?: javaClass.simpleName, cause = this)
}

internal enum class ChunkStatusClass { Ok, Expired, Changed, Retry, RangeIgnored, Fatal }


internal fun classifyChunkStatus(status: Int): ChunkStatusClass = when {
    status == 206 -> ChunkStatusClass.Ok
    status == 200 -> ChunkStatusClass.RangeIgnored
    status == 401 || status == 403 || status == 404 || status == 410 -> ChunkStatusClass.Expired
    status in 300..399 -> ChunkStatusClass.Expired
    status == 416 -> ChunkStatusClass.Changed
    status == 408 || status == 425 || status == 429 || status >= 500 -> ChunkStatusClass.Retry
    else -> ChunkStatusClass.Fatal
}
