package com.gugaart.ui.tvbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import com.gugaart.tvbox.TvVodDetail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.withTimeoutOrNull










internal object TvBoxElsewhere {
    data class Progress(val done: Int, val total: Int)


    private val empty = HashMap<String, Long>()

    private val running = mutableStateMapOf<String, Progress>()


    fun progress(ref: TvBoxRef): Progress? = ref.item.routeId.let { k -> running[k].takeIf { k !in early || k in awaited } }


    private val early = mutableStateMapOf<String, Deferred<Boolean>>()
    private val awaited = mutableStateMapOf<String, Unit>()





    fun ahead(scope: CoroutineScope, ref: TvBoxRef) {
        val key = ref.item.routeId
        if (key in early) return
        val job = scope.async { runCatching { look(ref) }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else false } }
        early[key] = job
        job.invokeOnCompletion { if (early[key] === job) early.remove(key) }
    }


    fun early(ref: TvBoxRef): Boolean = ref.item.routeId in early


    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun await(ref: TvBoxRef): Boolean {
        val key = ref.item.routeId
        val job = early[key] ?: return false
        awaited[key] = Unit
        try {
            job.join()
        } finally {
            awaited.remove(key)
        }
        return !job.isCancelled && job.getCompleted()
    }


    fun drop(ref: TvBoxRef) {
        early[ref.item.routeId]?.cancel()
    }





    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun more(ref: TvBoxRef): Boolean {
        val job = early[ref.item.routeId]
        if (job != null) {
            await(ref)
            if (!job.isCancelled) return job.getCompleted()
        }
        return look(ref)
    }

    private suspend fun look(ref: TvBoxRef): Boolean {
        val work = ref.item
        val key = work.routeId
        val now = com.gugugaga.core.currentTimeMillis()
        if (empty[key]?.let { now < it } == true) return false
        val before = TvBoxAlternatives.of(work)
        val got = find(work, before, MORE_MS)
        val found = TvBoxAlternatives.registered(work)
        if (got != null || found.isNotEmpty()) TvBoxAlternatives.register(work, listOfNotNull(got?.first) + found + before)
        if (got == null) empty[key] = com.gugugaga.core.currentTimeMillis() + EMPTY_MS
        return got != null
    }

    internal fun forget(gone: (TvBoxRef) -> Boolean) = empty.keys.forgetWorks(gone)

    internal fun clear() {
        early.values.toList().forEach { it.cancel() }
        early.clear()
        awaited.clear()
        running.clear()
        empty.clear()
    }


    suspend fun find(ref: TvBoxRef, tried: Collection<TvBoxRef>, maxMs: Long = MAX_MS): Pair<TvBoxRef, TvVodDetail>? {
        val work = ref.item
        if (PanPlace.parse(work.site) != null || work.site.startsWith(LIVE_SITE)) return null
        val config = TvBoxHub.config(work.sub) ?: return null
        if (tvboxSettingsSite(TvBoxWorks.siteName(work))) return null
        val called = TvBoxFavorites.nameOf(work) ?: return null
        val name = tvboxHeroTitle(called).takeIf { tvboxTitleKey(it).isNotEmpty() } ?: return null
        val year = TvBoxFavorites.yearOf(work, called)
        val sites = TvBoxHub.searchSites(config).ifEmpty { return null }
        val key = work.routeId
        val helper = CoroutineScope(Dispatchers.Default + SupervisorJob(currentCoroutineContext().job))
        try {
            val run = TvBoxSearchStore.quietly(helper, work.sub, name, sites) { s -> TvBoxHub.source(work.sub, config, s.key) }
            val asked = HashSet(tried.map { it.item })
            asked += work
            fun fresh(): Pair<TvBoxGroup, List<TvBoxRef>>? {
                val group = tvboxElsewhereGroup(run.groups, year) ?: return null
                return group.members.map { TvBoxRef(work.sub, it.siteKey, it.id) }.filter { it !in asked }.takeIf { it.isNotEmpty() }?.let { group to it }
            }
            return withTimeoutOrNull(maxMs) {
                var settled = false
                while (true) {
                    val at = Progress(run.done, run.total)
                    if (running[key] != at) running[key] = at
                    if (fresh() == null) {
                        if (run.finished) break
                        delay(LOOK_MS)
                        continue
                    }

                    if (!settled && !run.finished) delay(SETTLE_MS)
                    settled = true
                    val (group, refs) = fresh() ?: continue
                    registerTvBoxGroup(work, group)

                    TvBoxAlternatives.register(work, TvBoxAlternatives.registered(work) + tried)
                    val batch = refs.take(BATCH)
                    val got = TvBoxDetails.firstDetail(batch.first(), { batch }, BATCH, TRY_MS, fetch = TvBoxDetails::load)
                    got.second?.let { return@withTimeoutOrNull got.first to it }
                    asked += batch
                }
                null
            }
        } finally {
            helper.cancel()
            running.remove(key)
        }
    }

    private const val LOOK_MS = 150L
    private const val SETTLE_MS = 1_200L
    private const val BATCH = 4
    private const val TRY_MS = 12_000L
    private const val MAX_MS = 40_000L


    private const val MORE_MS = 25_000L
    private const val EMPTY_MS = 60_000L
}


internal fun tvboxSeeking(itemId: String): String? =
    TvBoxRef.parse(itemId)?.let(TvBoxElsewhere::progress)?.let { "正在查找其他站点 · ${it.done} / ${it.total}" }





internal fun tvboxElsewhereGroup(groups: List<TvBoxGroup>, year: Int?): TvBoxGroup? {
    val same = groups.filter { it.exact && it.merged && !it.low }
    if (year != null) return same.firstOrNull { it.year != null && kotlin.math.abs(it.year - year) <= 1 } ?: same.firstOrNull { it.year == null }
    return if (same.mapNotNull { it.year }.distinct().size > 1) null else same.firstOrNull()
}

internal fun TvVodDetail.hasEpisodes(): Boolean = lines.any { it.episodes.isNotEmpty() }





@Composable
internal fun TvBoxMoveWhenOnTop(ref: TvBoxRef, to: TvBoxRef?) {
    if (to == null) return
    val nav = com.gugugaga.app.ui.LocalGraph.current.nav
    val mine = (nav.route as? com.gugugaga.app.nav.Route.Item)?.id?.let(TvBoxRef::parse)?.item == ref.item
    LaunchedEffect(to, mine) { if (mine) nav.replace(com.gugugaga.app.nav.Route.Item(to.routeId)) }
}
