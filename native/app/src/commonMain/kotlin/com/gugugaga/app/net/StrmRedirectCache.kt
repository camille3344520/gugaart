package com.gugugaga.app.net

import com.gugugaga.core.currentTimeMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock


const val STRM_REDIRECT_AHEAD_TTL_MS: Long = 3 * 60_000L











class StrmRedirectCache(
    private val hop: suspend (url: String, headers: Map<String, String>, proxy: String?) -> String? = { u, h, p -> resolveRedirectOnce(u, h, p) },
    private val ttlMs: Long = STRM_REDIRECT_AHEAD_TTL_MS,
    private val clock: () -> Long = ::currentTimeMillis,
    private val max: Int = 4,
) {
    private data class Key(val url: String, val headers: Map<String, String>, val proxy: String?)

    private class Answer(val target: String, val at: Long)

    private val ahead = LinkedHashMap<Key, Answer>()
    private val lock = Mutex()


    var reused = 0
        private set






    suspend fun resolveAhead(url: String, headers: Map<String, String>, proxy: String?): String? {
        val target = hop(url, headers, proxy)
        lock.withLock {
            val k = Key(url, headers, proxy)
            ahead.remove(k)
            ahead[k] = Answer(target ?: url, clock())
            while (ahead.size > max) ahead.remove(ahead.keys.first())
        }
        return target
    }





    suspend fun resolve(url: String, headers: Map<String, String>, proxy: String?): String? {
        val kept = lock.withLock {
            val a = ahead.remove(Key(url, headers, proxy))
            a?.takeIf { clock() - it.at <= ttlMs }?.also { reused++ }
        }
        return kept?.target ?: hop(url, headers, proxy)
    }


    suspend fun clear() = lock.withLock { ahead.clear() }
}
