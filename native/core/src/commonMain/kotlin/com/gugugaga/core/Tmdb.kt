package com.gugugaga.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlin.concurrent.Volatile


















class TmdbUnreachable(message: String, val base: String, val reason: String = "连接失败") : Exception(message)

object TmdbHosts {

    const val PRIMARY = "https://api.tmdb.org/3"


    const val FALLBACK = "https://api.themoviedb.org/3"


    val OFFICIAL: List<String> = listOf(PRIMARY, FALLBACK)


    const val CONNECT_TIMEOUT_MS = 6_000L


    const val REQUEST_TIMEOUT_MS = 15_000L





    @Volatile
    var requestTimeoutMs: Long = REQUEST_TIMEOUT_MS





    @Volatile
    var attemptTimeoutMs: Long = 8_000L






    @Volatile
    var log: ((String) -> Unit)? = null


    fun hostOf(base: String): String = base.substringAfter("://").substringBefore("/").substringBefore("?")


    internal fun logLine(line: String) {
        val sink = log ?: return
        runCatching { sink(line) }
    }


    @Volatile
    private var working: String? = null

    fun workingHost(): String? = working


    fun remember(base: String) {
        if (base in OFFICIAL) working = base
    }


    fun reset() {
        working = null
    }





    fun normalize(raw: String?): String? {
        val v = raw?.trim()?.trimEnd('/').orEmpty()
        if (v.isEmpty()) return null
        val ok = Regex("""^https?://[^\s/?#"]+(/[^\s?#"]*)?$""", RegexOption.IGNORE_CASE).matches(v)
        return if (ok) v else null
    }


    fun mirror(raw: String?): String? = normalize(raw)?.takeUnless { it == PRIMARY || it == FALLBACK }


    fun base(raw: String?): String = mirror(raw) ?: PRIMARY






    fun bases(raw: String?): List<String> {
        mirror(raw)?.let { return listOf(it) }
        val remembered = working ?: return OFFICIAL
        return (listOf(remembered) + OFFICIAL).distinct()
    }
}















suspend fun <T> tmdbCall(mirror: String?, block: suspend (base: String, budgetMs: Long) -> T): T {
    val bases = TmdbHosts.bases(mirror)
    val ownMirror = TmdbHosts.mirror(mirror) != null

    val failed = ArrayList<Pair<String, String>>()
    var left = TmdbHosts.requestTimeoutMs.coerceAtLeast(1)
    var last: TmdbUnreachable? = null
    for ((index, base) in bases.withIndex()) {
        val remaining = bases.size - index

        val slice = if (remaining <= 1) left else minOf(left / remaining, TmdbHosts.attemptTimeoutMs).coerceAtLeast(1)
        var reason = "连接失败"
        try {
            val value = withTimeout(slice) { block(base, slice) }
            TmdbHosts.remember(base)
            if (failed.isNotEmpty()) logFailover(failed, base, ownMirror)
            return value
        } catch (e: TimeoutCancellationException) {

            currentCoroutineContext().ensureActive()
            last = TmdbUnreachable("TMDB 请求超时（${slice} ms）", base, reason = "超时")
            reason = "超时"
        } catch (e: TmdbUnreachable) {
            last = e
            reason = e.reason
        } catch (e: CancellationException) {
            throw e
        }
        failed += base to reason
        left = (left - slice).coerceAtLeast(0)
    }
    logAllFailed(failed, bases, ownMirror)
    throw last ?: TmdbUnreachable("TMDB 请求超时（${TmdbHosts.requestTimeoutMs} ms）", bases.lastOrNull() ?: TmdbHosts.PRIMARY, reason = "超时")
}


private fun logFailover(failed: List<Pair<String, String>>, base: String, ownMirror: Boolean) {

    if (ownMirror) return
    val dead = failed.joinToString("、") { TmdbHosts.hostOf(it.first) }
    TmdbHosts.logLine("TMDB 主机 ${TmdbHosts.hostOf(base)}（$dead 连接失败：${failed.last().second}）")
}


private fun logAllFailed(failed: List<Pair<String, String>>, bases: List<String>, ownMirror: Boolean) {
    val reason = failed.lastOrNull()?.second ?: "连接失败"
    if (ownMirror) {
        TmdbHosts.logLine("TMDB 镜像连接失败（$reason）")
        return
    }
    TmdbHosts.logLine("TMDB 连不上：${bases.joinToString("、") { TmdbHosts.hostOf(it) }}（$reason）")
}