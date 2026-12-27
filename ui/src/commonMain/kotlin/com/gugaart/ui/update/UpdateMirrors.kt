package com.gugaart.ui.update

import com.gugugaga.app.update.RangeResult
import com.gugugaga.app.update.parseReleaseInfo
import com.gugugaga.app.update.parseSignedManifest
import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import com.gugugaga.core.TransportResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout



























object UpdateMirrors {

    const val CHECK_ATTEMPT_MS = 7_000L


    const val DOWNLOAD_ATTEMPT_MS = 20_000L


    const val VERIFIED_GRACE_MS = 1_500L

    private const val RAW = "https://raw.githubusercontent.com/"
    private const val GITHUB = "https://github.com/"


    fun alternates(url: String): List<String> = cachedMirrors(url) + liveMirrors(url)


    fun liveMirrors(url: String): List<String> =
        if (url.startsWith(RAW) || url.startsWith(GITHUB)) listOf("https://gh-proxy.com/$url", "https://ghproxy.net/$url") else emptyList()


    fun cachedMirrors(url: String): List<String> {
        if (!url.startsWith(RAW)) return emptyList()

        val parts = url.removePrefix(RAW).split('/', limit = 4)
        return if (parts.size == 4) listOf("https://cdn.jsdelivr.net/gh/${parts[0]}/${parts[1]}@${parts[2]}/${parts[3]}") else emptyList()
    }

    private sealed interface Event<out T> {
        class Answer<out T>(val primary: Boolean, val result: Result<T>, val rank: Int?) : Event<T>
        data object GraceOver : Event<Nothing>
    }










    suspend fun <T : Any> freshest(
        primary: List<String>,
        fallback: List<String>,
        attemptMs: Long,
        graceMs: Long,
        rank: (T) -> Int?,
        block: suspend (String) -> T,
    ): T = coroutineScope {
        val events = Channel<Event<T>>(Channel.UNLIMITED)
        val all = primary.map { it to true } + fallback.map { it to false }
        val jobs = all.map { (u, isPrimary) ->
            launch {
                val r = try {
                    Result.success(withTimeout(attemptMs) { block(u) })
                } catch (e: TimeoutCancellationException) {

                    currentCoroutineContext().ensureActive()
                    Result.failure<T>(UpdateAttemptTimeout("update request timed out: $u"))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure<T>(e)
                }
                val score = r.getOrNull()?.let { v -> try { rank(v) } catch (_: Exception) { null } }
                events.send(Event.Answer(isPrimary, r, score))
            }
        }
        val answers = ArrayList<Event.Answer<T>>()
        var grace: Job? = null
        var graceOver = false
        while (answers.size < all.size) {
            val primaryVerified = answers.any { it.primary && it.rank != null }
            val primaryDone = answers.count { it.primary } == primary.size
            if (primaryVerified && (primaryDone || graceOver)) break
            if (!primaryVerified && primaryDone && answers.any { !it.primary && it.rank != null }) break
            when (val e = events.receive()) {
                is Event.GraceOver -> graceOver = true
                is Event.Answer -> {
                    answers += e
                    if (grace == null && e.primary && e.rank != null) grace = launch { delay(graceMs); events.send(Event.GraceOver) }
                }
            }
        }
        jobs.forEach { it.cancel() }
        grace?.cancel()
        pick(answers)
    }

    private fun <T : Any> pick(answers: List<Event.Answer<T>>): T {
        answers.filter { it.primary && it.rank != null }.maxByOrNull { it.rank!! }?.let { return it.result.getOrThrow() }
        answers.firstOrNull { !it.primary && it.rank != null }?.let { return it.result.getOrThrow() }
        (answers.firstOrNull { it.primary && it.result.isSuccess } ?: answers.firstOrNull { it.result.isSuccess })?.let { return it.result.getOrThrow() }
        throw answers.lastOrNull()?.result?.exceptionOrNull() ?: IllegalStateException("no update url")
    }





    suspend fun <T> firstOk(urls: List<String>, attemptMs: Long, ok: (T) -> Boolean, block: suspend (String) -> T): T {
        var lastValue: T? = null
        var lastError: Throwable? = null
        for (u in urls) {
            val v = try {
                withTimeout(attemptMs) { block(u) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = UpdateAttemptTimeout("update request timed out: $u")
                continue
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                continue
            }
            if (ok(v)) return v
            lastValue = v
        }
        lastValue?.let { return it }
        throw lastError ?: IllegalStateException("no update url")
    }
}








class DownloadLines(private val attemptMs: Long = UpdateMirrors.DOWNLOAD_ATTEMPT_MS) {
    private var file: String? = null


    private var order: List<String> = emptyList()


    private val gave = LinkedHashSet<String>()


    private var next = 0L

    suspend fun get(primary: String, from: Long, toInclusive: Long, fetch: suspend (String) -> RangeResult): RangeResult {
        if (file != primary) {
            file = primary
            order = listOf(primary) + UpdateMirrors.alternates(primary)
            gave.clear()
        } else if (from < next) {

            order = order.filter { it !in gave } + order.filter { it in gave }
            gave.clear()
        }
        val r = UpdateMirrors.firstOk(order, attemptMs, { it.second.ok }) { u -> u to piece(fetch(u), from, toInclusive) }
        if (r.second.ok) {
            order = listOf(r.first) + order.filter { it != r.first }
            gave += r.first
            next = from + r.second.bytes!!.size
        }
        return r.second
    }

    companion object {

        fun piece(r: RangeResult, from: Long, toInclusive: Long): RangeResult {
            if (!r.ok) return r
            val bytes = r.bytes!!
            val want = toInclusive - from + 1
            return when {
                r.total != null && r.total!! <= toInclusive -> wrong(r)

                r.status == 206 && r.start == from && bytes.size in 1..want -> r
                r.status == 206 && r.start == null && bytes.size.toLong() == want -> r
                r.status == 200 && bytes.size > toInclusive ->
                    RangeResult(206, r.total, bytes.copyOfRange(from.toInt(), toInclusive.toInt() + 1), start = from)
                else -> wrong(r)
            }
        }

        private fun wrong(r: RangeResult) = RangeResult(r.status, r.total, null, problem = "下载线路返回的内容不正确")
    }
}


class UpdateAttemptTimeout(message: String) : RuntimeException(message)








class UpdateCheckTransport(
    private val delegate: Transport,
    private val attemptMs: Long = UpdateMirrors.CHECK_ATTEMPT_MS,
    private val graceMs: Long = UpdateMirrors.VERIFIED_GRACE_MS,
    private val publicKeyB64: String = GithubUpdate.PUBLIC_KEY,
    private val verify: (payload: String, signatureB64: String, publicKeyB64: String) -> Boolean = Ed25519::verifyManifest,
) : Transport {
    override suspend fun execute(req: TransportRequest): TransportResponse =
        UpdateMirrors.freshest(
            primary = listOf(req.url) + UpdateMirrors.liveMirrors(req.url),
            fallback = UpdateMirrors.cachedMirrors(req.url),
            attemptMs = attemptMs,
            graceMs = graceMs,
            rank = ::verifiedVersionCode,
        ) { u -> delegate.execute(TransportRequest(u, req.method, req.headers, req.body, req.timeoutMs)) }


    fun verifiedVersionCode(res: TransportResponse): Int? {
        if (res.status != 200) return null
        val signed = parseSignedManifest(res.text) ?: return null
        if (!verify(signed.payload, signed.signatureB64, publicKeyB64)) return null
        return parseReleaseInfo(signed.payload)?.versionCode
    }
}
