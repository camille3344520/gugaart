package com.gugugaga.nativeapp.player

import com.gugugaga.core.PlayerLoadOptions






data class PreloadKey(val url: String, val headers: Map<String, String>, val hls: Boolean, val startMs: Long) {
    override fun toString(): String = "PreloadKey(start=${startMs / 1000}s, hls=$hls, headers=${headers.keys.sorted()})"

    companion object {
        fun of(opts: PlayerLoadOptions): PreloadKey =
            PreloadKey(opts.url, opts.headers.orEmpty(), opts.isHls == true || looksLikeHls(opts.url), (opts.startMs ?: 0L).coerceAtLeast(0L))
    }
}











class PreloadBook<T : Any>(private val ttlMs: Long) {
    class Entry<T>(val key: PreloadKey, val value: T, val at: Long) {
        var failed = false
        var readyAt = -1L
    }


    class Take<T>(val value: T?, val release: List<T>, val why: String, val ageMs: Long = -1, val ready: Boolean = false)

    var pending: Entry<T>? = null
        private set
    private val handed = ArrayList<T>()


    fun put(key: PreloadKey, value: T, now: Long): T? {
        val old = pending
        pending = Entry(key, value, now)
        return old?.value
    }


    fun cancel(): T? {
        val old = pending
        pending = null
        return old?.value
    }


    fun markReady(value: T, now: Long) {
        pending?.takeIf { it.value === value && it.readyAt < 0 }?.readyAt = now
    }


    fun markFailed(value: T) {
        pending?.takeIf { it.value === value }?.failed = true
    }


    fun take(key: PreloadKey, now: Long): Take<T> {
        val p = pending ?: return Take(null, emptyList(), "none")
        if (p.key != key) return Take(null, emptyList(), "other")
        pending = null
        if (p.failed) return Take(null, listOf(p.value), "failed")
        if (now - p.at > ttlMs) return Take(null, listOf(p.value), "expired")
        handed += p.value
        return Take(p.value, emptyList(), "hit", ageMs = now - p.at, ready = p.readyAt >= 0)
    }


    fun retire(keep: T?): List<T> {
        val kept = handed.firstOrNull { it === keep }
        val out = handed.filter { it !== keep }
        handed.clear()
        if (kept != null) handed += kept
        return out
    }
}
