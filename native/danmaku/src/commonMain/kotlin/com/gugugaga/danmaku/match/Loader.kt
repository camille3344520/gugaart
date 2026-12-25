package com.gugugaga.danmaku.match

import com.gugugaga.danmaku.DanmakuItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive







enum class DanmakuPhase { Idle, Unconfigured, Matching, Loading, Ready, Ambiguous, None, Empty, Unrecognized, Busy, Failed }

data class DanmakuState(
    val phase: DanmakuPhase = DanmakuPhase.Idle,

    val title: String? = null,

    val episode: String? = null,
    val source: String? = null,
    val count: Int? = null,

    val candidates: List<MatchCandidate> = emptyList(),
    val explain: List<String> = emptyList(),
    val error: String? = null,
    val fromBinding: Boolean = false,
)

val INITIAL_DANMAKU = DanmakuState()

sealed interface DanmakuEvent {
    data object Unconfigured : DanmakuEvent
    data object Matching : DanmakuEvent
    data class Loading(val result: MatchResult) : DanmakuEvent
    data class Ready(val result: MatchResult, val count: Int) : DanmakuEvent
    data class Ambiguous(val result: MatchResult, val candidates: List<MatchCandidate>) : DanmakuEvent
    data class NoMatch(val result: MatchResult) : DanmakuEvent
    data class Empty(val result: MatchResult) : DanmakuEvent

    data class Unrecognized(val result: MatchResult) : DanmakuEvent

    data class Busy(val result: MatchResult? = null) : DanmakuEvent
    data class Failed(val error: String) : DanmakuEvent
    data object Reset : DanmakuEvent





    data class Cached(val title: String?, val episode: String?, val source: String?, val count: Int, val fromBinding: Boolean) : DanmakuEvent
}


fun matchedTitleOf(r: MatchResult): String? {
    val best = r.best ?: return null
    return if (best.year != null && best.year != 0) "${best.base} (${best.year})" else best.base.ifEmpty { best.title }
}


fun matchedEpisodeOf(r: MatchResult): String? {
    val ep = r.episode ?: return null
    return if (r.identity.kind == "tv") "第${ep.requestedEpisode}集" else null
}

private fun workInfo(state: DanmakuState, r: MatchResult): DanmakuState = state.copy(
    title = matchedTitleOf(r) ?: state.title,
    source = r.best?.source ?: state.source,
    episode = matchedEpisodeOf(r) ?: state.episode,
    fromBinding = if (r.fromBinding) true else state.fromBinding,
)

fun danmakuReducer(state: DanmakuState, e: DanmakuEvent): DanmakuState = when (e) {
    DanmakuEvent.Reset -> INITIAL_DANMAKU
    DanmakuEvent.Unconfigured -> INITIAL_DANMAKU.copy(phase = DanmakuPhase.Unconfigured)
    DanmakuEvent.Matching -> INITIAL_DANMAKU.copy(phase = DanmakuPhase.Matching)
    is DanmakuEvent.Loading -> workInfo(INITIAL_DANMAKU.copy(phase = DanmakuPhase.Loading, explain = e.result.explain), e.result)
    is DanmakuEvent.Ready -> workInfo(INITIAL_DANMAKU.copy(phase = DanmakuPhase.Ready, count = e.count, explain = e.result.explain, candidates = e.result.candidates.take(3)), e.result)
    is DanmakuEvent.Ambiguous -> INITIAL_DANMAKU.copy(phase = DanmakuPhase.Ambiguous, candidates = e.candidates, explain = e.result.explain)
    is DanmakuEvent.NoMatch -> INITIAL_DANMAKU.copy(phase = DanmakuPhase.None, explain = e.result.explain)
    is DanmakuEvent.Empty -> workInfo(INITIAL_DANMAKU.copy(phase = DanmakuPhase.Empty, explain = e.result.explain, candidates = e.result.candidates.take(3)), e.result)
    is DanmakuEvent.Unrecognized -> workInfo(INITIAL_DANMAKU.copy(phase = DanmakuPhase.Unrecognized, explain = e.result.explain, candidates = e.result.candidates.take(3)), e.result)
    is DanmakuEvent.Busy -> (if (e.result != null) workInfo(state, e.result) else state).copy(phase = DanmakuPhase.Busy)
    is DanmakuEvent.Failed -> state.copy(phase = DanmakuPhase.Failed, error = e.error)
    is DanmakuEvent.Cached -> INITIAL_DANMAKU.copy(phase = DanmakuPhase.Ready, title = e.title, episode = e.episode, source = e.source, count = e.count, fromBinding = e.fromBinding)
}

enum class BadgeTone { Neutral, Info, Success, Warning, Danger }

class Badge(val text: String, val tone: BadgeTone, val actionable: Boolean)


private fun grouped(n: Int): String = n.toString().reversed().chunked(3).joinToString(",").reversed()


fun badgeOf(s: DanmakuState): Badge {
    val head = listOfNotNull(s.title, s.episode).filter { it.isNotEmpty() }.joinToString(" · ")
    return when (s.phase) {
        DanmakuPhase.Idle -> Badge("弹幕未加载", BadgeTone.Neutral, true)
        DanmakuPhase.Unconfigured -> Badge("未配置弹幕服务器", BadgeTone.Neutral, false)
        DanmakuPhase.Matching -> Badge("弹幕匹配中…", BadgeTone.Info, false)
        DanmakuPhase.Loading -> Badge("${head.ifEmpty { "弹幕" }} · 加载中…", BadgeTone.Info, false)
        DanmakuPhase.Ready -> Badge(head + (if (s.count != null) " · ${grouped(s.count)} 条" else ""), BadgeTone.Success, true)
        DanmakuPhase.Ambiguous -> Badge("弹幕有歧义 · 点击选择", BadgeTone.Warning, true)
        DanmakuPhase.None -> Badge("无弹幕匹配 · 点击手动搜索", BadgeTone.Neutral, true)
        DanmakuPhase.Empty -> Badge("$head · 该集暂无弹幕", BadgeTone.Warning, true)

        DanmakuPhase.Unrecognized -> Badge(DANMAKU_UNRECOGNIZED, BadgeTone.Warning, true)

        DanmakuPhase.Busy -> Badge("弹幕服务器正在准备弹幕…", BadgeTone.Info, false)
        DanmakuPhase.Failed -> {
            val why = s.error?.trim().orEmpty()
            Badge(if (why.isEmpty()) "弹幕加载失败 · 点击重试" else "弹幕加载失败：$why · 点击重试", BadgeTone.Danger, true)
        }
    }
}


interface MatcherPort {
    suspend fun match(input: MatchInput, run: MatchRunOptions = MatchRunOptions()): MatchResult






    suspend fun loadComments(
        input: MatchInput,
        result: MatchResult?,
        localKey: String? = null,
        reSearch: Boolean = true,
    ): LoadedComments






    suspend fun cachedEpisode(localKey: String): CachedEpisodeComments? = null


    suspend fun clearLocalComments() {}

    suspend fun bind(result: MatchResult, candidate: MatchCandidate, by: String = "user")
    suspend fun bindAnime(result: MatchResult, anime: DanmakuAnime)
    suspend fun searchAnime(keyword: String): List<DanmakuAnime>
}

fun DanmakuMatcher.asPort(): MatcherPort {
    val m = this
    return object : MatcherPort {
        override suspend fun match(input: MatchInput, run: MatchRunOptions) = m.match(input, run)
        override suspend fun loadComments(input: MatchInput, result: MatchResult?, localKey: String?, reSearch: Boolean) =
            m.loadComments(input, result = result, localKey = localKey, reSearch = reSearch)
        override suspend fun cachedEpisode(localKey: String) = m.cachedEpisode(localKey)
        override suspend fun clearLocalComments() { m.clearLocalComments() }
        override suspend fun bind(result: MatchResult, candidate: MatchCandidate, by: String) { m.bind(result, candidate, by) }
        override suspend fun bindAnime(result: MatchResult, anime: DanmakuAnime) { m.bindAnime(result.bindingKey, anime) }
        override suspend fun searchAnime(keyword: String) = m.searchAnime(keyword)
    }
}


const val DANMAKU_TOTAL_BUDGET_MS = 60_000L






const val DANMAKU_MATCH_BUDGET_MS = DANMAKU_TOTAL_BUDGET_MS - DANMAKU_COMMENT_TIMEOUT_MS


const val DANMAKU_SLOW_AFTER_MS = 8_000L


const val DANMAKU_SLOW_MESSAGE = "弹幕服务器响应太慢"






val DANMAKU_RETRY_DELAYS_MS: List<Long> = listOf(2_000L, 5_000L, 10_000L)


const val DANMAKU_RETRY_ATTEMPTS = 3







internal fun isRetryable(e: Throwable): Boolean {
    if (e is TimeoutCancellationException) return true
    if (e is CommentTimeoutError) return true
    if (e is DanmakuUnavailableError) return true
    if (e is HttpError) {
        val st = e.status
        return st >= 500 || st == 408
    }
    return isTransient(e)
}


internal fun retryDelayMs(attempt: Int): Long = DANMAKU_RETRY_DELAYS_MS.getOrElse(attempt) { DANMAKU_RETRY_DELAYS_MS.last() }


internal const val NOT_FOUND_REASON = "服务器返回 404（认不出这一集）"

private fun statusOf(e: Throwable): Int? = (e as? HttpError)?.status







internal fun isTransient(e: Throwable): Boolean {
    if (e is DanmakuUnavailableError) return false
    if (e is CommentTimeoutError) return false
    val st = statusOf(e)
    return st == null || st >= 500 || st == 408
}

class RunOptions(val ignoreBinding: Boolean = false, val refresh: Refresh = Refresh.None, val forcePicker: Boolean = false)










class DanmakuLoader(
    private val scope: CoroutineScope,
    private val matcher: MatcherPort,

    private val getInput: suspend () -> MatchInput,
    private val onState: (DanmakuState) -> Unit,




    private val onItems: suspend (List<DanmakuItem>) -> Unit,

    private val totalBudgetMs: Long = DANMAKU_TOTAL_BUDGET_MS,

    private val slowAfterMs: Long = DANMAKU_SLOW_AFTER_MS,

    private val matchBudgetMs: Long = DANMAKU_MATCH_BUDGET_MS,

    private val sleep: suspend (Long) -> Unit = { delay(it) },




    private val localKey: String? = null,




    private val log: (String) -> Unit = {},

    private val perf: (String) -> Unit = {},
) {
    var state: DanmakuState = INITIAL_DANMAKU
        private set
    var result: MatchResult? = null
        private set
    private var job: Job? = null
    private var gen = 0
    private var input: MatchInput? = null
    private var disposed = false





    private var researched = false





    private var retries = 0







    private suspend fun waitRetry(g: Int, why: String): Boolean {
        if (retries >= DANMAKU_RETRY_ATTEMPTS) return false
        val delayMs = retryDelayMs(retries)
        retries++
        log("弹幕：第 $retries 次自动重试（${delayMs / 1000} 秒后）：$why")
        sleep(delayMs)
        return alive(g)
    }





    private fun recordReSearch() {
        if (!researched) {
            researched = true
            if (retries < DANMAKU_RETRY_ATTEMPTS) {
                retries++
                log("弹幕：第 $retries 次自动重试（立即，重新搜索）：缓存的匹配取不到弹幕")
            }
        }
    }

    private fun dispatch(e: DanmakuEvent) {
        if (disposed) return
        state = danmakuReducer(state, e)
        onState(state)
    }

    private fun begin(): Int {
        job?.cancel()
        return ++gen
    }

    private fun alive(g: Int) = !disposed && g == gen





    private suspend fun <T> attempt(g: Int, block: suspend () -> T): T {
        val slow = scope.launch {
            sleep(slowAfterMs)
            if (alive(g) && (state.phase == DanmakuPhase.Matching || state.phase == DanmakuPhase.Loading)) {
                dispatch(DanmakuEvent.Busy())
            }
        }
        return try {
            withTimeout(totalBudgetMs) {
                block()
            }
        } finally {
            slow.cancel()
        }
    }


    fun run(opts: RunOptions = RunOptions()) {
        val g = begin()
        researched = false
        retries = 0
        job = scope.launch {



            val tCache = kotlin.time.TimeSource.Monotonic.markNow()
            val hit = if (!opts.ignoreBinding && !opts.forcePicker) cachedFor() else null
            if (hit != null) {
                val total = tCache.elapsedNow().inWholeMilliseconds
                perf("danmaku phases cache hit total=${total}ms read=${hit.readMs}ms decode=${hit.decodeMs}ms map=${hit.mapMs}ms binding+other=${(total - hit.readMs - hit.decodeMs - hit.mapMs).coerceAtLeast(0)}ms items=${hit.count}")
                if (!alive(g)) return@launch
                dispatch(DanmakuEvent.Cached(hit.title, hit.episode, hit.source, hit.count, hit.fromBinding))
                onItems(hit.items)
                return@launch
            }
            dispatch(DanmakuEvent.Matching)
            runOnce(opts, g)
        }
    }


    private suspend fun cachedFor(): CachedEpisodeComments? {
        val key = localKey?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            matcher.cachedEpisode(key)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }


    fun repick() = run(RunOptions(ignoreBinding = true, refresh = Refresh.All, forcePicker = true))

    private suspend fun runOnce(opts: RunOptions, g: Int) {
        val r = try {
            attempt(g) {
                val inp = input ?: getInput().also { input = it }
                if (!alive(g)) return@attempt null
                val tMatch = kotlin.time.TimeSource.Monotonic.markNow()
                withTimeoutOrNull(matchBudgetMs) {
                    matcher.match(inp, MatchRunOptions(ignoreBinding = opts.ignoreBinding, refresh = opts.refresh))
                }.also { perf("danmaku phases match=${tMatch.elapsedNow().inWholeMilliseconds}ms") }
            }
        } catch (e: CancellationException) {

            if (!currentCoroutineContext().isActive) throw e
            if (e is TimeoutCancellationException) {
                if (!alive(g)) return
                if (waitRetry(g, DANMAKU_SLOW_MESSAGE)) return runOnce(opts, g)
                if (!alive(g)) return
                dispatch(DanmakuEvent.Failed(DANMAKU_SLOW_MESSAGE))
                return
            }
            throw e
        } catch (e: Exception) {
            if (!alive(g)) return
            if (isRetryable(e) && waitRetry(g, danmakuFailureText(e))) return runOnce(opts, g)
            if (!alive(g)) return
            dispatch(DanmakuEvent.Failed(danmakuFailureText(e)))
            return
        }
        if (!alive(g)) return
        if (r == null) {

            if (waitRetry(g, DANMAKU_SLOW_MESSAGE)) return runOnce(opts, g)
            if (!alive(g)) return
            dispatch(DanmakuEvent.Failed(DANMAKU_SLOW_MESSAGE))
            return
        }
        result = r
        apply(r, g, opts.forcePicker)
    }

    private suspend fun apply(r: MatchResult, g: Int, forcePicker: Boolean = false) {
        if (forcePicker && r.candidates.isNotEmpty()) {
            dispatch(DanmakuEvent.Ambiguous(r, r.candidates.take(3)))
            return
        }
        when (r.status) {
            MatchStatus.None -> dispatch(DanmakuEvent.NoMatch(r))
            MatchStatus.Ambiguous -> dispatch(DanmakuEvent.Ambiguous(r, r.candidates.take(3)))



            MatchStatus.Matched -> {
                if (r.episode == null && !r.fromCache) {
                    dispatch(DanmakuEvent.Empty(r))
                    return
                }
                fetchComments(r, g)
            }
        }
    }

    private suspend fun fetchComments(r: MatchResult, g: Int, announce: Boolean = true) {

        if (announce) dispatch(DanmakuEvent.Loading(r))
        try {
            val tComments = kotlin.time.TimeSource.Monotonic.markNow()
            val out = attempt(g) {
                matcher.loadComments(
                    input!!,
                    r,
                    localKey,
                    reSearch = !researched && retries < DANMAKU_RETRY_ATTEMPTS,
                )
            }
            perf("danmaku phases comments(download+parse+local store)=${tComments.elapsedNow().inWholeMilliseconds}ms")
            if (!alive(g)) return
            result = out.result
            if (out.reSearched) recordReSearch()
            val comments = out.comments
            if (comments == null) {
                dispatch(DanmakuEvent.Empty(out.result))
                return
            }




            if (comments.notFound) {
                if (waitRetry(g, NOT_FOUND_REASON)) return fetchComments(out.result, g, announce = false)
                if (!alive(g)) return
                dispatch(DanmakuEvent.Unrecognized(out.result))
                return
            }




            if (comments.items.isEmpty()) {
                onItems(emptyList())
                dispatch(DanmakuEvent.Empty(out.result))
                return
            }
            onItems(comments.items)
            dispatch(DanmakuEvent.Ready(out.result, comments.items.size))
        } catch (e: CancellationException) {
            if (!currentCoroutineContext().isActive) throw e
            if (e is TimeoutCancellationException) {
                if (!alive(g)) return
                if (waitRetry(g, DANMAKU_SLOW_MESSAGE)) return fetchComments(r, g, announce = false)
                if (!alive(g)) return
                dispatch(DanmakuEvent.Failed(DANMAKU_SLOW_MESSAGE))
                return
            }
            throw e
        } catch (e: ReSearchedDownloadError) {


            if (!alive(g)) return
            result = e.result
            recordReSearch()
            val cause = e.cause ?: e
            val why = danmakuFailureText(cause)
            if (isRetryable(cause) && waitRetry(g, why)) return fetchComments(e.result, g, announce = false)
            if (!alive(g)) return
            dispatch(DanmakuEvent.Failed(why))
        } catch (e: Exception) {
            if (!alive(g)) return





            val why = danmakuFailureText(e)
            if (isRetryable(e) && waitRetry(g, why)) return fetchComments(r, g, announce = false)
            if (!alive(g)) return
            dispatch(DanmakuEvent.Failed(why))
        }
    }





    fun pick(candidate: MatchCandidate) {
        val g = begin()
        researched = false
        retries = 0
        job = scope.launch {
            dispatch(DanmakuEvent.Matching)
            val again = try {
                attempt(g) {
                    val inp = input ?: getInput().also { input = it }
                    val r = result ?: matcher.match(inp, MatchRunOptions()).also { result = it }
                    matcher.bind(r, candidate, "user")
                    matcher.match(inp, MatchRunOptions())
                }
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                if (e is TimeoutCancellationException) {
                    if (alive(g)) dispatch(DanmakuEvent.Failed(DANMAKU_SLOW_MESSAGE))
                    return@launch
                }
                throw e
            } catch (e: Exception) {
                if (alive(g)) dispatch(DanmakuEvent.Failed(danmakuFailureText(e)))
                return@launch
            }
            if (!alive(g)) return@launch
            result = again
            appliedAfterPick(again, g)
        }
    }


    suspend fun search(keyword: String): List<DanmakuAnime> = matcher.searchAnime(keyword)

    fun pickManual(anime: DanmakuAnime) {
        val g = begin()
        researched = false
        retries = 0
        job = scope.launch {
            dispatch(DanmakuEvent.Matching)
            val again = try {
                attempt(g) {
                    val inp = input ?: getInput().also { input = it }
                    val r = result ?: matcher.match(inp, MatchRunOptions()).also { result = it }
                    matcher.bindAnime(r, anime)
                    matcher.match(inp, MatchRunOptions())
                }
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                if (e is TimeoutCancellationException) {
                    if (alive(g)) dispatch(DanmakuEvent.Failed(DANMAKU_SLOW_MESSAGE))
                    return@launch
                }
                throw e
            } catch (e: Exception) {
                if (alive(g)) dispatch(DanmakuEvent.Failed(danmakuFailureText(e)))
                return@launch
            }
            if (!alive(g)) return@launch
            result = again
            appliedAfterPick(again, g)
        }
    }


    private suspend fun appliedAfterPick(r: MatchResult, g: Int) = apply(r, g)


    fun dispose() {
        disposed = true
        job?.cancel()
    }
}
