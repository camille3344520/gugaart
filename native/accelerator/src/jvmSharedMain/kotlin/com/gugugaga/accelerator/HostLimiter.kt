package com.gugugaga.accelerator

import java.net.ConnectException

























internal class HostLimiter(initialLimit: Int? = null) {

    var limit: Int? = initialLimit
        @Synchronized get
        private set


    var streaming = 0
        @Synchronized get
        private set

    var overloads = 0
        @Synchronized get
        private set

    private var okStreak = 0
    private var lastDecreaseAt = Long.MIN_VALUE / 2
    private var lastIncreaseAt = Long.MIN_VALUE / 2
    private var probing = false

    private var proven = initialLimit ?: 0

    private var overloadsSinceDone = 0
    var probeWaitMs = PROBE_WAIT_MIN_MS
        @Synchronized get
        private set

    @Volatile var lastUsedAt = 0L





    var throttled = false
        @Synchronized get
        @Synchronized set


    var singleBps = 0.0
        @Synchronized get
        @Synchronized set


    var bestConnections: Int? = null
        @Synchronized get
        @Synchronized set


    @Synchronized
    fun allowed(threads: Int): Int = maxOf(1, minOf(threads, limit ?: threads))


    @Synchronized
    fun opened() {
        streaming++
        if (streaming > proven) {
            proven = streaming
            if (limit != null) limit = maxOf(1, proven)
        }
    }


    @Synchronized
    fun closed() {
        streaming = maxOf(0, streaming - 1)
    }





    @Synchronized
    fun onOverload(now: Long): Boolean {
        overloads++
        if (streaming <= 0) return false
        val was = limit
        overloadsSinceDone++
        if (overloadsSinceDone > maxOf(4, 2 * (was ?: streaming))) {

            proven = maxOf(0, streaming)
            overloadsSinceDone = 0
        }
        limit = maxOf(1, proven)

        if (probing) probeWaitMs = minOf(PROBE_WAIT_MAX_MS, probeWaitMs * 2)
        probing = false
        okStreak = 0
        lastDecreaseAt = now
        return true
    }


    @Synchronized
    fun onBlockDone(now: Long, threads: Int) {
        overloadsSinceDone = 0
        val l = limit ?: return
        okStreak++
        if (l >= threads) {
            probing = false
            return
        }
        if (okStreak >= l && now - lastDecreaseAt >= probeWaitMs && now - lastIncreaseAt >= probeWaitMs) {
            limit = l + 1
            okStreak = 0
            lastIncreaseAt = now
            probing = true
        }
    }

    companion object {
        const val PROBE_WAIT_MIN_MS = 5_000L
        const val PROBE_WAIT_MAX_MS = 60_000L
    }
}


internal class HostLimits(val ttlMs: Long = 10 * 60_000L, private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private val map = HashMap<String, HostLimiter>()

    @Synchronized
    fun of(host: String): HostLimiter {
        val now = clock()
        map.entries.removeIf { it.value.streaming == 0 && now - it.value.lastUsedAt > ttlMs }
        return map.getOrPut(host.lowercase()) { HostLimiter() }.also { it.lastUsedAt = now }
    }

    @Synchronized
    fun peek(host: String): HostLimiter? = map[host.lowercase()]
}


internal fun isOverloadSignal(err: AccelException): Boolean =
    err.status == 503 || err.status == 429 || err.cause is ConnectException || isResetCause(err.cause)


private fun isResetCause(t: Throwable?): Boolean {
    var c = t
    var depth = 0
    while (c != null && depth++ < 4) {
        if (c is java.net.SocketException && c.message?.contains("reset", ignoreCase = true) == true) return true
        c = c.cause
    }
    return false
}


internal fun hostOf(url: String): String? = try {
    java.net.URI(url).host?.trim('[', ']')?.lowercase()
} catch (_: Exception) {
    null
}
