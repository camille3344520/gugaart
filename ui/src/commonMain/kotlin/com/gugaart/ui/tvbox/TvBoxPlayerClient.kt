package com.gugaart.ui.tvbox

import com.gugaart.tvbox.SpiderCallLimit
import com.gugaart.tvbox.SpiderJarSource
import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxPanCenter
import com.gugaart.tvbox.TvBoxParser
import com.gugaart.tvbox.TvBoxProbe
import com.gugaart.tvbox.TvBoxSource
import com.gugaart.tvbox.TvPlay
import com.gugaart.tvbox.TvVodDetail
import com.gugugaga.app.player.PlaybackReporting
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyException
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.PlayMethod
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.PlaybackInfoResponse
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.core.PlaybackState
import com.gugugaga.core.ResolveContext
import com.gugugaga.core.ResolvedCandidate
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.UrlContext
import com.gugugaga.core.UserItemDataDto
import com.gugugaga.core.resolvePlayback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext














object TvBoxDetails {
    private val cache = LinkedHashMap<String, TvVodDetail>()
    private val cardNames = LinkedHashMap<String, String>()

    fun rememberName(ref: TvBoxRef, name: String?) {
        val clean = name?.trim()?.takeIf { it.isNotEmpty() && it != ref.vod } ?: return
        val key = ref.item.routeId
        cardNames.remove(key)
        cardNames[key] = clean
        while (cardNames.size > 200) cardNames.remove(cardNames.keys.first())
    }

    internal fun knownName(ref: TvBoxRef): String? = cardNames[ref.item.routeId]


    private val workTitles = LinkedHashMap<String, String>()

    fun rememberTitle(ref: TvBoxRef, title: String?) {
        val t = title?.trim()?.takeIf { it.isNotEmpty() } ?: return
        workTitles.remove(ref.item.routeId)
        workTitles[ref.item.routeId] = t
        while (workTitles.size > 200) workTitles.remove(workTitles.keys.first())
    }

    fun titleOf(ref: TvBoxRef): String? = workTitles[ref.item.routeId]


    fun displayTitle(ref: TvBoxRef, d: TvVodDetail): String = TvBoxIdentities.of(ref)?.shown ?: titleOf(ref) ?: d.name

    fun put(ref: TvBoxRef, d: TvVodDetail) {
        TvBoxRegions.learn(d.name, d.area, d.year)

        if (!d.hasEpisodes()) return
        cache[ref.item.routeId] = d
        while (cache.size > 80) cache.remove(cache.keys.first())
    }

    fun get(ref: TvBoxRef): TvVodDetail? = cache[ref.item.routeId]





    internal fun forget(gone: (TvBoxRef) -> Boolean) {
        for (keys in listOf(cache.keys, flights.keys, cardNames.keys, workTitles.keys, nowLine.keys, unified.keys)) keys.forgetWorks(gone)
        TvBoxElsewhere.forget(gone)
        TvBoxCardArt.forget(gone)
        TvBoxWorks.clear()
        TvBoxFolders.forget(gone)
        TvBoxAlternatives.forget(gone)
        TvBoxIdentities.forget(gone)
        TvBoxLineHealth.forget(gone)
    }

    internal fun clear() {
        cache.clear()
        flights.clear()
        cardNames.clear()
        workTitles.clear()
        TvBoxElsewhere.clear()
        TvBoxCardArt.clear()
        nowLine.clear()
        unified.clear()
        TvBoxWorks.clear()
        TvBoxFolders.clear()
    }


    val nowLine = HashMap<String, Int>()


    val unified = HashMap<String, Boolean>()






    suspend fun loadFirstWorking(ref: TvBoxRef, maxTries: Int = 10, perTryMs: Long = 15_000): Triple<TvBoxRef, TvVodDetail?, String?> {
        val primary = ref.item
        val run = TvBoxSearchStore.current
        fun choices(): List<TvBoxRef> {
            run?.groupFor(primary)?.let { registerTvBoxGroup(primary, it) }
            return listOf(primary) + TvBoxAlternatives.of(primary)
        }
        var result = withTimeoutOrNull(25_000L) {
            firstDetail(primary, ::choices, maxTries, perTryMs, fetch = ::load)
        } ?: Triple(primary, null, "站点无响应")
        if (result.second == null) TvBoxElsewhere.find(primary, choices())?.let { (at, d) -> result = Triple(at, d, null) }
        val used = result.first
        if (result.second != null && used != primary) {
            TvBoxAlternatives.register(used, choices())
            if (run?.opened == primary) run.opened = used
            knownName(primary)?.let { rememberName(used, it) }
            titleOf(primary)?.let { rememberTitle(used, it) }
        }
        return result
    }


    internal suspend fun firstDetail(
        primary: TvBoxRef,
        choices: () -> List<TvBoxRef>,
        maxTries: Int,
        perTryMs: Long,
        headStartMs: Long = 1_200L,
        fetch: suspend (TvBoxRef) -> TvVodDetail?,
    ): Triple<TvBoxRef, TvVodDetail?, String?> = coroutineScope {
        val pending = linkedMapOf<TvBoxRef, Deferred<Triple<TvBoxRef, TvVodDetail?, String?>>>()
        val tried = HashSet<TvBoxRef>()
        var why = "站点未收录此影片"
        fun start(ref: TvBoxRef) {
            tried += ref
            pending[ref] = async {
                try {
                    val detail = withTimeoutOrNull(perTryMs) { fetch(ref) }
                    when {
                        detail == null -> Triple(ref, null, "站点无响应")
                        detail.lines.none { it.episodes.isNotEmpty() } -> Triple(ref, null, "站点未提供可播放线路")
                        else -> Triple(ref, detail, null)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Triple(ref, null, e.message ?: "站点访问失败")
                }
            }
        }
        if (maxTries > 0) start(primary)
        try {
            while (pending.isNotEmpty()) {
                if (tried.size == 1 && maxTries > 1) {

                    withTimeoutOrNull(headStartMs) { pending.getValue(primary).join() }
                }
                while (pending.size < 2 && tried.size < maxTries && pending.values.none { it.isCompleted }) {
                    val next = choices().firstOrNull { it !in tried } ?: break
                    start(next)
                }
                val answer = select<Triple<TvBoxRef, TvVodDetail?, String?>> {
                    for (request in pending.values) request.onAwait { it }
                }
                pending.remove(answer.first)
                if (answer.second != null) return@coroutineScope answer
                why = answer.third ?: why
                if (pending.isEmpty() && tried.size < maxTries) {
                    choices().firstOrNull { it !in tried }?.let(::start)
                }
            }
            Triple(primary, null, why)
        } finally {
            pending.values.forEach { it.cancel() }
        }
    }


    internal class Opened(val owner: TvBoxRef, val detail: TvVodDetail)





    internal suspend fun open(ref: TvBoxRef, prefer: List<String?> = emptyList()): Opened {
        val primary = ref.item
        get(primary)?.takeIf { it.hasEpisodes() }?.let { return Opened(primary, it) }
        suspend fun elsewhere(tried: List<TvBoxRef>) = TvBoxElsewhere.find(primary, tried)?.let { (at, d) -> Opened(at, d) }
        val others = if (PanPlace.parse(primary.site) != null || primary.site.startsWith(LIVE_SITE)) emptyList() else {
            TvBoxWorks.alternatives(primary).sortedBy { a -> prefer.indexOf(a.routeId).let { if (it < 0) Int.MAX_VALUE else it } }
        }
        for (a in others) get(a)?.takeIf { it.hasEpisodes() }?.let { return Opened(a, it) }
        val silent = TvBoxWorks.siteName(primary).ifBlank { "站点" } + "无响应"
        if (others.isEmpty()) {
            val mine = try {
                loadPlainly(primary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return elsewhere(emptyList()) ?: throw e
            }
            return if (mine.hasEpisodes()) Opened(primary, mine) else elsewhere(emptyList()) ?: Opened(primary, mine)
        }
        val got = withTimeoutOrNull(25_000L) {
            firstDetail(primary, { listOf(primary) + others }, maxTries = 10, perTryMs = 15_000L, headStartMs = TvBoxTries.lineMs) { a ->
                if (a == primary) load(a) else TvBoxWorks.loadOne(a, 15_000L) ?: throw fail(silent)
            }
        }
        return got?.second?.let { Opened(got.first, it) } ?: elsewhere(others) ?: throw fail(silent)
    }


    internal suspend fun loadPlainly(ref: TvBoxRef): TvVodDetail = try {
        load(ref)
    } catch (e: CancellationException) {
        throw e
    } catch (e: EmbyException) {
        throw e
    } catch (_: Exception) {
        throw fail(TvBoxWorks.siteName(ref.item).ifBlank { "站点" } + "无响应")
    }


    private val flights = HashMap<String, CompletableDeferred<Result<TvVodDetail>?>>()


    suspend fun load(ref: TvBoxRef): TvVodDetail {
        val key = ref.item.routeId
        while (true) {
            get(ref)?.let { return it }

            val other = flights[key] ?: break
            other.await()?.let { return it.getOrThrow() }
        }
        val mine = CompletableDeferred<Result<TvVodDetail>?>()
        flights[key] = mine
        try {
            return fetchDetail(ref) { flights[key] === mine }.also { mine.complete(Result.success(it)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mine.complete(Result.failure(e))
            throw e
        } finally {
            if (flights[key] === mine) flights.remove(key)
            mine.complete(null)
        }
    }


    private suspend fun fetchDetail(ref: TvBoxRef, wanted: () -> Boolean): TvVodDetail {

        if (PanPlace.parse(ref.site) != null) {
            return PanFolders.detailOf(ref)?.also { put(ref, it) } ?: throw fail("目录未加载，请返回网盘页重试")
        }

        if (ref.site.startsWith(LIVE_SITE)) {
            return TvBoxLives.detailOf(ref)?.also { put(ref, it) } ?: throw fail("频道列表未加载，请返回直播页重试")
        }
        val config = TvBoxHub.config(ref.sub) ?: throw fail("订阅尚未加载")
        val source = TvBoxHub.source(ref.sub, config, ref.site) ?: throw fail("本设备不支持此站点")

        val title = titleOf(ref) ?: knownName(ref)
        val inside = if (TvBoxFolders.has(ref)) TvBoxFolders.detailOf(ref, source, title) else null
        val asked = inside ?: source.detail(ref.vod)
        val spider = config.sites.firstOrNull { it.key == ref.site }?.kind == com.gugaart.tvbox.TvBoxSiteKind.SpiderJar
        val d0 = asked?.takeIf { d -> !spider || TvBoxFolders.has(ref) || d.lines.any { it.episodes.isNotEmpty() } }
            ?: (if (spider && !TvBoxFolders.has(ref)) TvBoxFolders.detailOf(ref, source, title) else null)
            ?: asked
            ?: throw EmbyException(EmbyException.Kind.NotFound, "站点未收录此影片")
        val d = if (d0.name.isBlank() || d0.name == d0.id || d0.name == ref.vod) {
            knownName(ref)?.let { d0.copy(name = it) } ?: d0
        } else {
            d0
        }.let { raw -> tvboxSplitVersions(raw).also { tvboxUnsplitNote(raw, it)?.let(TvBoxIdentities::note) } }
        if (wanted()) put(ref, d)
        return d
    }
}

internal fun fail(text: String) = EmbyException(EmbyException.Kind.Network, text)


internal fun episodeNumberOf(name: String, index: Int): Int = tvboxEpisodeNumber(name, index)


internal fun tvboxTmdbIds(id: TvBoxIdentity, series: Boolean): Map<String, String?> =
    if ((id.kind == "tv") == series) mapOf("Tmdb" to id.tmdbId.toString()) else emptyMap()


internal fun tvboxSeasonIn(title: String, raw: String): Int = tvboxTitleFacts(title).season.takeIf { it > 1 } ?: tvboxTitleFacts(raw).season.coerceAtLeast(1)


internal suspend fun tvboxRecognise(ref: TvBoxRef, d: TvVodDetail) {
    if (TvBoxIdentities.of(ref) != null || PanPlace.parse(ref.site) != null || ref.site.startsWith(LIVE_SITE)) return
    val title = TvBoxDetails.titleOf(ref) ?: tvboxCleanTitle(d.name).ifEmpty { d.name }
    val series = tvboxSeriesLike(d)
    kotlinx.coroutines.withTimeoutOrNull(4_000) {
        TvBoxIdentities.resolve(ref.item, title, tvboxYear(d.year) ?: tvboxTitleFacts(d.name).year, series, tvboxSeasonIn(title, d.name))
    }
}






suspend fun tvboxIdentified(itemId: String, item: BaseItemDto): BaseItemDto {
    val ref = TvBoxRef.parse(itemId) ?: return item
    if (item.providerIds.isEmpty()) tvboxRecognise(ref, TvBoxDetails.get(ref) ?: return item)
    val id = TvBoxIdentities.of(ref) ?: return item
    val series = item.type == "Episode"
    val ids = tvboxTmdbIds(id, series)
    return when {
        ids.isEmpty() -> item
        !series -> item.copy(providerIds = ids)
        else -> item.copy(providerIds = ids, parentIndexNumber = id.season, indexNumber = item.indexNumber?.let(id::numberOf))
    }
}





suspend fun tvboxKnownItem(client: PlayerClient, itemId: String): BaseItemDto {
    val item = client.getItem(itemId)
    val known = tvboxIdentified(itemId, item)
    return if (item.providerIds.isEmpty() && known.providerIds.isNotEmpty()) tvboxIdentified(itemId, client.getItem(itemId)) else known
}

class TvBoxPlayerClient(

    private val anyAddress: Boolean = false,
) : PlayerClient {
    private fun address(url: String): String? = if (anyAddress) url else tvboxWebAddress(url)

    private suspend fun episode(ref: TvBoxRef): Triple<TvVodDetail, Int, Int> {
        val d = TvBoxDetails.loadPlainly(ref)
        val line = (ref.line ?: 0).coerceIn(0, (d.lines.size - 1).coerceAtLeast(0))
        val eps = d.lines.getOrNull(line)?.episodes ?: throw fail("此影片暂无可播放的线路")
        val ep = (ref.episode ?: 0).coerceIn(0, (eps.size - 1).coerceAtLeast(0))
        if (eps.isEmpty()) throw fail("此线路暂无内容")
        return Triple(d, line, ep)
    }

    private fun itemOf(ref: TvBoxRef, d: TvVodDetail, line: Int, ep: Int): BaseItemDto {
        val eps = d.lines[line].episodes
        val e = eps[ep]

        val series = eps.size > 1 || tvboxLooksSeries(d.typeName, d.remarks)
        val pos = TvBoxHistory.positionMs(ref.play(line, ep))

        val w = workFacts(ref, d, series)
        return BaseItemDto(
            id = ref.play(line, ep).routeId,
            name = if (series) e.name else w.title,
            type = if (series) "Episode" else "Movie",
            seriesName = if (series) w.title else null,
            seriesId = if (series) ref.item.routeId else null,
            indexNumber = if (series) tvboxEpisodeNumber(e.name, ep) else null,
            parentIndexNumber = if (series) w.season else null,
            overview = d.content,

            productionYear = w.year,
            providerIds = w.providerIds,

            genres = tvboxGenres(d.typeName),
            userData = userData(ref, pos),
        )
    }

    private fun userData(ref: TvBoxRef, positionMs: Long?): UserItemDataDto? {
        val kept = TvBoxFavorites.has(ref)
        return if (positionMs == null && !kept) null else UserItemDataDto(playbackPositionTicks = positionMs?.let { it * 10_000 }, isFavorite = kept)
    }

    private class WorkFacts(val title: String, val season: Int, val year: Int?, val providerIds: Map<String, String?>)





    private fun workFacts(ref: TvBoxRef, d: TvVodDetail, series: Boolean): WorkFacts {
        val id = TvBoxIdentities.of(ref)
        val facts = tvboxTitleFacts(TvBoxDetails.titleOf(ref) ?: d.name)
        return WorkFacts(
            title = id?.name ?: facts.title,
            season = id?.season ?: facts.season,
            year = id?.year ?: tvboxYear(d.year) ?: facts.year,
            providerIds = id?.let { tvboxTmdbIds(it, series) } ?: emptyMap(),
        )
    }

    override suspend fun getItem(itemId: String): BaseItemDto {
        val ref = TvBoxRef.parse(itemId) ?: throw fail("不是 TVBox 的条目")
        TvBoxDetails.get(ref)?.let { tvboxRecognise(ref, it) }
        TvBoxDetails.unified[ref.item.routeId] = isUnified(ref)
        if (isUnified(ref)) {
            val u = unifiedOrWhy(ref, itemId)
            return unifiedItemOf(ref, u.detail, u.list, u.episode)
        }
        val (d, line, ep) = episode(ref)
        return itemOf(ref, d, line, ep)
    }


    private fun isUnified(ref: TvBoxRef): Boolean = ref.no != null && PanPlace.parse(ref.site) == null && !ref.site.startsWith(LIVE_SITE)

    private class Unified(val detail: TvVodDetail, val list: TvBoxEpisodeList, val episode: TvBoxUnifiedEpisode)


    private fun originsOf(work: TvBoxRef): List<TvBoxOrigin> =
        (listOf(work.item) + TvBoxWorks.alternatives(work)).mapNotNull { a -> TvBoxDetails.get(a)?.let { TvBoxWorks.origin(a, it) } }

    private suspend fun combined(work: TvBoxRef): TvBoxEpisodeList = TvBoxWorks.buildAsync(originsOf(work), TvBoxWorks.expected(work))


    private suspend fun open(ref: TvBoxRef): TvVodDetail =
        TvBoxDetails.open(ref, listOf(TvBoxHistory.lockOf(ref.item)?.source, TvBoxHistory.of(ref.item)?.lineKey?.source)).detail




    private suspend fun readMore(work: TvBoxRef, parallel: Int, maxMs: Long, enough: suspend () -> Boolean) {
        withTimeoutOrNull(maxMs) {
            coroutineScope {
                val todo = ArrayDeque(TvBoxWorks.pending(work))
                val reading = ArrayList<Job>()
                try {
                    while (true) {
                        while (reading.size < parallel && todo.isNotEmpty()) {
                            val a = todo.removeFirst()
                            reading += launch { TvBoxWorks.loadOne(a, 15_000L) }
                        }
                        if (reading.isEmpty()) break
                        select<Unit> { for (j in reading) j.onJoin {} }
                        reading.removeAll { it.isCompleted }
                        if (enough()) break
                    }
                } finally {
                    reading.forEach { it.cancel() }
                }
            }
        }
    }





    private suspend fun unified(ref: TvBoxRef): Unified {
        val d = open(ref)
        val n = ref.no ?: 1
        val work = ref.item

        val last = TvBoxHistory.of(work)?.takeIf { it.no == n && it.smooth != false }?.src
        TvBoxWorks.pending(work).firstOrNull { it.routeId == last }?.let { TvBoxWorks.loadOne(it, LAST_WAIT_MS) }
        var list = combined(work)
        val wanted = (TvBoxLineHealth.first(work, n) ?: TvBoxHistory.lockOf(work))?.source
        fun lacking(l: TvBoxEpisodeList) = l.episode(n)?.missing != false || wanted != null && TvBoxWorks.pending(work).any { it.routeId == wanted }
        if (lacking(list)) {
            readMore(work, parallel = 4, maxMs = 15_000L) {
                list = combined(work)
                !lacking(list)
            }
        }

        val only = list.episodes.singleOrNull()?.takeIf { !it.missing && !tvboxSeriesLike(d) }
        return Unified(d, list, list.episode(n) ?: only?.let { TvBoxUnifiedEpisode(n, it.label, it.candidates) } ?: TvBoxUnifiedEpisode(n, tvboxNumberLabel(n), emptyList()))
    }


    private suspend fun unifiedOrWhy(ref: TvBoxRef, itemId: String, ticket: TvBoxTries.Ticket? = null): Unified = try {
        unified(ref)
    } catch (e: EmbyException) {
        ticket?.check()
        TvBoxPlaying.clear(itemId)
        TvBoxTries.unreachable(itemId, e.message ?: NO_ANSWER)
        throw e
    }

    private fun unifiedItemOf(ref: TvBoxRef, d: TvVodDetail, list: TvBoxEpisodeList, ep: TvBoxUnifiedEpisode): BaseItemDto {
        val work = ref.item
        val id = work.episodeNo(ep.number)

        val series = list.episodes.size > 1 || tvboxLooksSeries(d.typeName, d.remarks)
        val pos = TvBoxHistory.positionMs(id)
        val w = workFacts(work, d, series)
        return BaseItemDto(
            id = id.routeId,
            name = if (series) ep.label else w.title,
            type = if (series) "Episode" else "Movie",
            seriesName = if (series) w.title else null,
            seriesId = if (series) work.routeId else null,

            indexNumber = if (series) tvboxPlainNumber(ep.number) else null,
            parentIndexNumber = if (series) w.season else null,
            overview = d.content,
            productionYear = w.year,
            providerIds = w.providerIds,
            genres = tvboxGenres(d.typeName),
            userData = userData(ref, pos),
        )
    }


    private sealed interface Tried {
        class Address(val play: TvPlay) : Tried

        data object Skipped : Tried

        class None(val reason: String, val silent: Boolean, val said: String? = null) : Tried
    }





    private suspend fun tryLine(
        ticket: TvBoxTries.Ticket, work: TvBoxRef, epNo: Int, from: TvBoxRef, line: Int, name: String, pan: SpiderPan?,
        source: TvBoxSource, config: TvBoxConfig, flag: String, raw: String,
    ): Tried {
        val id = ticket.itemId
        val limit = if (pan == null) TvBoxTries.lineMs else null
        TvBoxLineHealth.name(work, epNo, from, line, name)

        val outer = if (limit != null && source is SpiderJarSource) limit + SPIDER_LOAD_MS else limit
        val key = TvBoxTries.key(from, line)
        val answer = TvBoxTries.ask(id, key, name, outer, ticket, gave = { it.play != null }) {
            resolveLine(source, config, flag, raw, limit) { TvBoxTries.answering(id, key, it) }
        }
        ticket.check()
        return when (answer) {
            is TvBoxTries.Answer.Got -> {
                val got = answer.value
                if (got.play != null) return Tried.Address(got.play)
                TvBoxTries.dropped(id)
                if (got.silent) TvBoxTries.mark(id, TvBoxTries.key(from, line), TvBoxTries.State.Silent)
                TvBoxLineHealth.passOver(work, epNo, from, line)
                Tried.None(got.reason, got.silent, got.said)
            }
            TvBoxTries.Answer.Silent -> {
                TvBoxLineHealth.passOver(work, epNo, from, line)
                Tried.None(NO_ANSWER, silent = true)
            }
            TvBoxTries.Answer.Skipped -> {
                TvBoxLineHealth.passOver(work, epNo, from, line)
                Tried.Skipped
            }
            TvBoxTries.Answer.TimeUp -> throw outOfTime(work, epNo, id)
        }
    }


    private fun outOfTime(work: TvBoxRef, epNo: Int, itemId: String): EmbyException {
        TvBoxLineHealth.goOn(work, epNo)
        TvBoxLineHealth.pickFailed(work, epNo, "无响应")
        TvBoxPlaying.clear(itemId)
        return fail(giveUp(itemId))
    }










    private suspend fun reuse(ticket: TvBoxTries.Ticket, work: TvBoxRef, epNo: Int, prefs: PlaybackPrefs, others: suspend () -> Boolean): TvPlay? {
        val h = TvBoxLineHealth.held(work, epNo) ?: return null
        val play = h.play ?: return null
        val now = TvBoxPlaying.of(prefs.itemId) ?: return null
        if (TvBoxTries.key(now.source, now.line) != h.key || TvBoxTries.clock() - h.sinceMs > KEEP_MS || h.lock != TvBoxHistory.lockOf(work)) return null
        if (TvBoxTries.opened?.invoke() == play.url) {
            val stuck = TvBoxTries.clock() - h.sinceMs >= SLOW_MS
            if (dead(ticket, play, stuck)) throw badAddress(work, epNo, prefs.itemId, h.source, h.line)
            val mine = listOfNotNull(h.lock, TvBoxLineHealth.picked(work, epNo)).any { TvBoxTries.key(it) == h.key }
            if (stuck && !mine && others()) {
                ticket.check()
                throw badAddress(work, epNo, prefs.itemId, h.source, h.line, TvBoxTries.State.Failed)
            }
        }
        TvBoxLineHealth.hold(work, epNo, h.source, h.line, play, prefs.engine)
        return play
    }


    private suspend fun canPlayInstead(pans: List<SpiderPan?>): Boolean {
        if (pans.isEmpty() || pans.any { it == null }) return pans.isNotEmpty()
        val status = TvBoxPanCenter.status(TvBoxHub.http)
        return pans.any { pan -> pan?.let { status?.get(it) } != false }
    }


    private suspend fun dead(ticket: TvBoxTries.Ticket, play: TvPlay, stuck: Boolean = false): Boolean {
        val v = TvBoxProbe.look(play.url, play.headers)
        ticket.check()
        return v == TvBoxProbe.Verdict.Dead || v == TvBoxProbe.Verdict.NoReply || v == TvBoxProbe.Verdict.NoData && stuck
    }

    private fun badAddress(work: TvBoxRef, epNo: Int, itemId: String, from: TvBoxRef, line: Int, state: TvBoxTries.State = TvBoxTries.State.Dead): EmbyException {
        TvBoxTries.mark(itemId, TvBoxTries.key(from, line), state)
        TvBoxTries.dropped(itemId)
        TvBoxLineHealth.markBad(work, epNo, from, line)
        return fail(if (state == TvBoxTries.State.Dead) "无法打开此线路" else "线路连接超时")
    }





    private suspend fun handOver(ticket: TvBoxTries.Ticket, work: TvBoxRef, epNo: Int, prefs: PlaybackPrefs, from: TvBoxRef, line: Int, now: TvBoxPlaying.Now, play: TvPlay): Boolean {
        val before = TvBoxLineHealth.held(work, epNo)?.takeIf { it.key == TvBoxTries.key(from, line) && it.engine != prefs.engine }
        val bad = before != null && dead(ticket, play)
        TvBoxPlaying.set(prefs.itemId, now)
        if (bad) throw badAddress(work, epNo, prefs.itemId, from, line)
        TvBoxLineHealth.hold(work, epNo, from, line, play, prefs.engine)
        return TvBoxLineHealth.handOver(work, epNo, from, line)
    }


    private fun keepPlaying(work: TvBoxRef, epNo: Int, itemId: String, why: String) {
        if (TvBoxLineHealth.pickFailed(work, epNo, why)) throw fail(giveUp(itemId))
    }






    private suspend fun prepareUnified(ref: TvBoxRef, prefs: PlaybackPrefs, ticket: TvBoxTries.Ticket): ResolvedPlayback {
        val work = ref.item
        val u = unifiedOrWhy(ref, prefs.itemId, ticket)
        ticket.check()
        val d = u.detail
        val n = u.episode.number
        val item = unifiedItemOf(ref, d, u.list, u.episode)
        TvBoxDetails.unified[work.routeId] = true
        val start = TvBoxLineHealth.start(work, n)
        suspend fun others(): Boolean {
            val now = TvBoxPlaying.of(prefs.itemId)
            return canPlayInstead(u.episode.candidates.filter { c -> c.key != now?.let { TvBoxLineKey(it.source.routeId, it.line) } && !TvBoxLineHealth.isBad(work, n, c.source, c.line) }.map { it.pan })
        }
        reuse(ticket, work, n, prefs, ::others)?.let { return tvboxResolve(item, prefs, it.url, it.headers) }
        TvBoxPlaying.clear(prefs.itemId)
        if (TvBoxTries.expired(prefs.itemId)) throw outOfTime(work, n, prefs.itemId)

        val auto = start.skipBad
        val skipLogin = auto || SpiderPanPrompt.skips(ref)
        SpiderPanPrompt.clear()
        val http = TvBoxHub.http
        var status: Map<SpiderPan, Boolean>? = null
        var asked = false

        val first = TvBoxLineHealth.first(work, n)
        val picked = TvBoxLineHealth.picked(work, n)
        val lock = TvBoxHistory.lockOf(work)
        val last = TvBoxHistory.of(work)?.lineKey
        val tried = HashSet<String>()
        val reasons = ArrayList<String>()
        val silent = LinkedHashSet<String>()
        var answered = false
        var count = 0
        var best = true
        var firstFailed: TvBoxCandidate? = null
        var firstNeed: TvBoxCandidate? = null
        val wantLogin = ArrayList<Pair<TvBoxRef, Int>>()
        var passed = false
        var list = u.list


        suspend fun tryAll(): ResolvedPlayback? {
            val cands = list.episode(n)?.candidates.orEmpty()
            if (cands.isEmpty()) return null
            if (!asked && cands.any { it.pan != null }) {
                asked = true
                status = TvBoxPanCenter.status(http)
                ticket.check()
            }
            val ranked = tvboxRankCandidates(cands, status, last, first ?: lock) { c -> TvBoxLineHealth.isBad(work, n, c.source, c.line) }
            TvBoxTries.plan(
                prefs.itemId,
                ranked.filter { c -> !(auto && TvBoxLineHealth.isBad(work, n, c.source, c.line)) && c.pan?.let { status?.get(it) } != false }.map { TvBoxTries.key(it.source, it.line) },
            )
            for (c in ranked) {
                if (!tried.add(c.source.routeId + "|" + c.line + "|" + c.index)) continue

                if (auto && TvBoxLineHealth.isBad(work, n, c.source, c.line)) continue
                if (TvBoxTries.expired(prefs.itemId)) throw outOfTime(work, n, prefs.itemId)
                val top = best
                best = false

                fun mine() = TvBoxLineHealth.picked(work, n) == c.key
                if (mine()) TvBoxLineHealth.name(work, n, c.source, c.line, lineName(work, c))

                if (top && picked != null && c.key != picked && TvBoxLineHealth.left(work, n) != null) {
                    list.line(picked)?.let { TvBoxLineHealth.name(work, n, it.source, it.line, it.label) }
                    keepPlaying(work, n, prefs.itemId, "暂无本集")
                }
                val pan = c.pan
                if (pan != null && status?.get(pan) == false) {
                    if (firstNeed == null) firstNeed = c
                    if (mine()) keepPlaying(work, n, prefs.itemId, "需登录${pan.label}")
                    if (top && (!skipLogin || mine())) {
                        val others = ranked.size > 1 || TvBoxWorks.pending(work).isNotEmpty()
                        SpiderPanPrompt.ask(SpiderPanPrompt.Ask(prefs.itemId, pan, c.line, canSwitch = others))
                        giveUp(prefs.itemId, pan = pan)
                        throw fail("此线路需登录${pan.label}")
                    }
                    continue
                }
                val cfg = TvBoxHub.config(c.source.sub) ?: continue
                val source = TvBoxHub.source(c.source.sub, cfg, c.source.site) ?: continue
                count++
                when (val got = tryLine(ticket, work, n, c.source, c.line, lineName(work, c), pan, source, cfg, c.flag, c.url)) {
                    Tried.Skipped -> {

                        if (mine()) keepPlaying(work, n, prefs.itemId, "切换失败")
                        passed = true
                    }
                    is Tried.Address -> {
                        val same = handOver(ticket, work, n, prefs, c.source, c.line, TvBoxPlaying.Now(c.source, c.line, n, count - 1, c.index), got.play)
                        val failed = firstFailed
                        val back = TvBoxLineHealth.takeNote(work, n)?.takeIf { c.key == first && !mine() }
                        when {

                            back != null -> TvBoxPlayNotice.say(back)

                            auto && same -> {}
                            failed != null -> TvBoxPlayNotice.say("「${lineName(work, failed)}」无法播放，已切换到「${lineName(work, c)}」")

                            auto || passed -> TvBoxPlayNotice.say("已切换到「${lineName(work, c)}」")

                            lock != null && c.key != lock && list.line(lock) != null -> TvBoxPlayNotice.say("锁定的线路暂无本集，已切换到「${lineName(work, c)}」")
                        }
                        return tvboxResolve(item, prefs, got.play.url, got.play.headers)
                    }
                    is Tried.None -> {
                        if (got.silent) silent += c.source.routeId else answered = true
                        if (firstFailed == null) firstFailed = c
                        reasons += got.reason

                        if (pan != null && needsPanCenter(c.flag, got.said)) {
                            wantLogin += c.source to c.line
                            if (firstNeed == null) firstNeed = c
                            if (mine()) keepPlaying(work, n, prefs.itemId, "需登录${pan.label}")
                        }
                        if (mine()) keepPlaying(work, n, prefs.itemId, "无法播放")
                    }
                }
            }
            return null
        }

        tryAll()?.let { return it }

        list = combined(work)
        tryAll()?.let { return it }


        suspend fun readRest(): ResolvedPlayback? {
            while (TvBoxWorks.pending(work).isNotEmpty()) {
                val before = list
                readMore(work, parallel = 4, maxMs = 15_000L) {
                    list = combined(work)
                    (list.episode(n)?.candidates?.size ?: 0) > (before.episode(n)?.candidates?.size ?: 0)
                }
                ticket.check()
                if (TvBoxTries.expired(prefs.itemId)) throw outOfTime(work, n, prefs.itemId)
                if (list === before) break
                tryAll()?.let { return it }
            }
            return null
        }
        readRest()?.let { return it }

        if (TvBoxLineHealth.left(work, n) == null) {
            TvBoxTries.renew(prefs.itemId)
            val more = TvBoxElsewhere.more(work)
            ticket.check()
            if (more) {
                TvBoxTries.renew(prefs.itemId)
                list = combined(work)
                tryAll()?.let { return it }
                readRest()?.let { return it }
            }
        }
        firstNeed?.let { c ->
            val pan = c.pan ?: return@let
            TvBoxLineHealth.needLogin(work, n, wantLogin)
            SpiderPanPrompt.ask(SpiderPanPrompt.Ask(prefs.itemId, pan, c.line, canSwitch = false))
            giveUp(prefs.itemId, pan = pan)
            throw fail(if (count == 0) "此线路需登录${pan.label}" else "已尝试 $count 条线路均无法播放，其余需登录${pan.label}")
        }
        if (auto && !start.armed && count == 0) {

            TvBoxLineHealth.restart(work, n)
            return prepareUnified(ref, prefs, ticket)
        }
        TvBoxLineHealth.spent(work, n)
        val quiet = silent.singleOrNull()?.takeIf { !answered && !passed && !auto }?.let { TvBoxRef.parse(it) }?.let(TvBoxWorks::siteName)
        val why = giveUp(prefs.itemId, missing = count == 0 && list.episode(n)?.missing != false, silent = quiet)
        throw fail(if (count == 1 && quiet == null) reasons.firstOrNull() ?: why else why)
    }


    private fun giveUp(itemId: String, missing: Boolean = false, pan: SpiderPan? = null, silent: String? = null): String {
        TvBoxPlayNotice.clear()
        return TvBoxTries.failed(itemId, missing, pan, silent)
    }


    private fun lineName(work: TvBoxRef, c: TvBoxCandidate): String =
        if (c.source.routeId == work.routeId) c.flag else listOf(TvBoxWorks.siteName(c.source), c.flag).filter { it.isNotBlank() }.joinToString(" · ")

    override suspend fun preparePlayback(prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback {
        val ref = TvBoxRef.parse(prefs.itemId) ?: throw fail("不是 TVBox 的条目")

        val ticket = TvBoxTries.start(prefs.itemId)
        var answered = false
        try {
            return TvBoxTries.negotiate(ticket) {
                if (isUnified(ref)) {

                    if (TvBoxTries.expired(prefs.itemId)) throw outOfTime(ref.item, ref.no ?: 1, prefs.itemId)
                    prepareUnified(ref, prefs, ticket)
                } else {
                    prepareLine(ref, prefs, ticket)
                }
            }.also { answered = true }
        } finally {
            TvBoxTries.close(ticket, stopped = !answered && TvBoxPlaying.of(prefs.itemId) == null)
        }
    }


    private suspend fun prepareLine(ref: TvBoxRef, prefs: PlaybackPrefs, ticket: TvBoxTries.Ticket): ResolvedPlayback {
        TvBoxDetails.unified[ref.item.routeId] = false
        val (d, line, ep) = episode(ref)
        ticket.check()

        TvBoxDetails.nowLine[ref.item.routeId] = line

        if (PanPlace.parse(ref.site) != null || ref.site.startsWith(LIVE_SITE)) TvBoxTries.untimed(prefs.itemId)

        if (PanPlace.parse(ref.site) != null) {
            val s = PanFolders.streams(ref, ep).firstOrNull() ?: throw fail("网盘未返回播放地址")
            return tvboxResolve(itemOf(ref, d, line, ep), prefs, address(s.url) ?: throw fail(NOT_WEB), s.headers)
        }
        val config = TvBoxHub.config(ref.sub) ?: throw fail("订阅尚未加载")
        if (ref.site.startsWith(LIVE_SITE)) {
            TvBoxLives.opened(ref.item)

            val from = TvBoxLives.startLine(ref.item.routeId, d.lines.size, line)
            val urls = d.lines.map { it.episodes.first().url }
            val li = TvBoxLives.aliveLine(ref.item.routeId, urls, line, { address(it) != null }) { TvBoxLives.headersOf(ref, config, it) }
            val url = urls[li]

            val at = address(url) ?: throw fail(NOT_WEB)
            ticket.check()
            TvBoxDetails.nowLine[ref.item.routeId] = li
            if (li != from) TvBoxPlayNotice.say("「${d.lines[from].flag}」无法播放，已切换到「${d.lines[li].flag}」")
            return tvboxResolve(itemOf(ref, d, line, ep), prefs, at, TvBoxLives.headersOf(ref, config, url))
        }
        val source = TvBoxHub.source(ref.sub, config, ref.site) ?: throw fail("本设备不支持此站点")
        val item = itemOf(ref, d, line, ep)
        val epNo = tvboxEpisodeKey(d.lines[line].episodes[ep].name, ep)

        val start = TvBoxLineHealth.start(ref, epNo)
        fun indexIn(li: Int): Int? = if (li == line) ep else episodeIndexFor(d.lines[li].episodes, epNo, ep)
        suspend fun others(): Boolean {
            val now = TvBoxPlaying.of(prefs.itemId)
            fun using(li: Int) = now != null && now.source.item == ref.item && now.line == li
            return canPlayInstead(d.lines.indices.filter { li -> indexIn(li) != null && !using(li) && !TvBoxLineHealth.isBad(ref, epNo, ref, li) }
                .map { li -> SpiderPan.detect(d.lines[li].flag, d.lines[li].episodes[indexIn(li)!!].url) })
        }
        reuse(ticket, ref, epNo, prefs, ::others)?.let { return tvboxResolve(item, prefs, it.url, it.headers) }
        TvBoxPlaying.clear(prefs.itemId)
        if (TvBoxTries.expired(prefs.itemId)) throw outOfTime(ref, epNo, prefs.itemId)

        val auto = start.skipBad
        val skipLogin = auto || SpiderPanPrompt.skips(ref)
        SpiderPanPrompt.clear()
        val http = TvBoxHub.http
        val panStatus = if (d.lines.any { l -> SpiderPan.detect(l.flag, l.episodes.firstOrNull()?.url) != null }) TvBoxPanCenter.status(http) else null
        var firstNeed: Pair<Int, SpiderPan>? = null
        val wantLogin = ArrayList<Pair<TvBoxRef, Int>>()
        val reasons = ArrayList<String>()
        var tried = 0

        val head = TvBoxLineHealth.first(ref, epNo)?.line?.takeIf { it in d.lines.indices } ?: line
        fun known(li: Int): Boolean = (li != head || auto) && TvBoxLineHealth.isBad(ref, epNo, ref, li)
        val order = lineOrder(d, head, panStatus)
        TvBoxTries.plan(prefs.itemId, linesToTry(d, ref, order, panStatus, ::indexIn, ::known))
        for (li in order) {
            val eps = d.lines[li].episodes
            val ei = indexIn(li) ?: continue
            if (known(li)) continue
            if (TvBoxTries.expired(prefs.itemId)) throw outOfTime(ref, epNo, prefs.itemId)
            val flag = d.lines[li].flag
            val raw = eps[ei].url
            val pan = SpiderPan.detect(flag, raw)
            fun mine() = TvBoxLineHealth.picked(ref, epNo)?.line == li
            if (mine()) TvBoxLineHealth.name(ref, epNo, ref, li, flag)
            if (pan != null && panStatus?.get(pan) == false) {
                if (firstNeed == null) firstNeed = li to pan
                if (mine()) keepPlaying(ref, epNo, prefs.itemId, "需登录${pan.label}")
                if (li == head && (!skipLogin || mine())) {
                    SpiderPanPrompt.ask(SpiderPanPrompt.Ask(prefs.itemId, pan, li, canSwitch = d.lines.size > 1 || TvBoxAlternatives.of(ref).isNotEmpty()))
                    giveUp(prefs.itemId, pan = pan)
                    throw fail("此线路需登录${pan.label}")
                }
                continue
            }
            tried++
            when (val got = tryLine(ticket, ref, epNo, ref, li, flag, pan, source, config, flag, raw)) {
                Tried.Skipped -> if (mine()) keepPlaying(ref, epNo, prefs.itemId, "切换失败")
                is Tried.Address -> {
                    val same = handOver(ticket, ref, epNo, prefs, ref, li, TvBoxPlaying.Now(ref, li, epNo, if (li == line) 0 else 1), got.play)
                    TvBoxDetails.nowLine[ref.item.routeId] = li
                    val back = TvBoxLineHealth.takeNote(ref, epNo)?.takeIf { li == head && !mine() }
                    when {
                        back != null -> TvBoxPlayNotice.say(back)
                        auto && same -> {}
                        mine() -> TvBoxPlayNotice.say("已切换到「$flag」")
                        li != line -> TvBoxPlayNotice.say("「${d.lines[line].flag}」无法播放，已切换到「$flag」")
                        auto -> TvBoxPlayNotice.say("已切换到「$flag」")
                    }
                    return tvboxResolve(item, prefs, got.play.url, got.play.headers)
                }
                is Tried.None -> {
                    reasons += got.reason

                    if (pan != null && needsPanCenter(flag, got.said)) {
                        wantLogin += ref to li
                        if (firstNeed == null) firstNeed = li to pan
                        if (mine()) keepPlaying(ref, epNo, prefs.itemId, "需登录${pan.label}")
                    }
                    if (mine()) keepPlaying(ref, epNo, prefs.itemId, "无法播放")
                }
            }
        }

        for (alt in TvBoxAlternatives.of(ref)) {
            if (TvBoxTries.expired(prefs.itemId)) throw outOfTime(ref, epNo, prefs.itemId)
            val altCfg = TvBoxHub.config(alt.sub) ?: continue
            val altSrc = TvBoxHub.source(alt.sub, altCfg, alt.site) ?: continue

            val ad = TvBoxDetails.get(alt) ?: if (TvBoxWorks.pending(ref).any { it == alt.item }) TvBoxWorks.loadOne(alt, 15_000L) else null
            ticket.check()
            if (ad == null) continue
            val altStatus = panStatus ?: if (ad.lines.any { l -> SpiderPan.detect(l.flag, l.episodes.firstOrNull()?.url) != null }) TvBoxPanCenter.status(http) else null
            val altName = altCfg.sites.firstOrNull { it.key == alt.site }?.name ?: alt.site
            fun altIndexIn(li: Int): Int? = episodeIndexFor(ad.lines[li].episodes, epNo, ep)
            fun altKnown(li: Int): Boolean = TvBoxLineHealth.isBad(ref, epNo, alt, li)
            val altOrder = lineOrder(ad, 0, altStatus)
            TvBoxTries.plan(prefs.itemId, linesToTry(ad, alt, altOrder, altStatus, ::altIndexIn, ::altKnown))
            for (li in altOrder) {
                val eps = ad.lines[li].episodes
                val ei = altIndexIn(li) ?: continue
                if (altKnown(li)) continue
                if (TvBoxTries.expired(prefs.itemId)) throw outOfTime(ref, epNo, prefs.itemId)
                val flag = ad.lines[li].flag
                val raw = eps[ei].url
                val pan = SpiderPan.detect(flag, raw)
                if (pan != null && altStatus?.get(pan) == false) continue
                tried++
                val name = listOf(altName, flag).filter { it.isNotBlank() }.joinToString(" · ")
                when (val got = tryLine(ticket, ref, epNo, alt, li, name, pan, altSrc, altCfg, flag, raw)) {
                    Tried.Skipped -> {}
                    is Tried.Address -> {
                        val same = handOver(ticket, ref, epNo, prefs, alt, li, TvBoxPlaying.Now(alt, li, epNo, 1), got.play)
                        if (!(auto && same)) TvBoxPlayNotice.say("站点无法播放，已切换到「$altName」")
                        return tvboxResolve(item, prefs, got.play.url, got.play.headers)
                    }
                    is Tried.None -> reasons += got.reason
                }
            }
        }
        firstNeed?.let { (li, pan) ->
            TvBoxLineHealth.needLogin(ref, epNo, wantLogin)
            SpiderPanPrompt.ask(SpiderPanPrompt.Ask(prefs.itemId, pan, li, canSwitch = false))
            giveUp(prefs.itemId, pan = pan)
            throw fail(if (tried == 0) "此线路需登录${pan.label}" else "已尝试 $tried 条线路均无法播放，其余需登录${pan.label}")
        }
        if (auto && !start.armed && tried == 0) {
            TvBoxLineHealth.restart(ref, epNo)
            return prepareLine(ref, prefs, ticket)
        }
        TvBoxLineHealth.spent(ref, epNo)
        val why = giveUp(prefs.itemId)
        throw fail(if (tried == 1) reasons.firstOrNull() ?: why else why)
    }


    private fun linesToTry(d: TvVodDetail, source: TvBoxRef, order: List<Int>, status: Map<SpiderPan, Boolean>?, index: (Int) -> Int?, known: (Int) -> Boolean): List<String> =
        order.filter { li ->
            val ei = index(li)
            ei != null && !known(li) && SpiderPan.detect(d.lines[li].flag, d.lines[li].episodes[ei].url)?.let { status?.get(it) } != false
        }.map { TvBoxTries.key(source, it) }

    private class Got(val play: TvPlay?, val reason: String, val silent: Boolean = false, val said: String? = null)






    private suspend fun resolveLine(source: TvBoxSource, config: TvBoxConfig, flag: String, raw: String, limitMs: Long?, onAsked: (limitMs: Long) -> Unit): Got {
        val limit = if (limitMs != null && source is SpiderJarSource) SpiderCallLimit(limitMs) { onAsked(limitMs) } else null
        var play = try {
            if (limit != null) withContext(limit) { source.play(tvboxSiteFlag(flag), raw) } else source.play(tvboxSiteFlag(flag), raw)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return if (limit != null && limit.leftMs() <= 50) Got(null, NO_ANSWER, silent = true) else Got(null, "站点未返回播放地址")
        }

        if (play.url.isBlank()) {

            if (com.gugaart.tvbox.TvBoxSpiders.isDialogOpen) throw fail("等待扫码登录")
            return Got(null, "站点未返回播放地址", said = play.message)
        }
        if (play.needParse || play.jx) {
            val asked = play
            play = if (limit == null) {
                TvBoxParser.resolve(asked, config.parses, TvBoxHub.http) ?: return Got(null, NEEDS_PAGE)
            } else {
                withTimeoutOrNull(limit.leftMs().coerceAtLeast(1)) { TvBoxParser.resolve(asked, config.parses, TvBoxHub.http) } ?: return Got(null, NEEDS_PAGE)
            }
        }
        val at = address(play.url) ?: return Got(null, NOT_WEB)
        return Got(play.copy(url = at), "")
    }

    override fun createReporter(scope: CoroutineScope, resolved: ResolvedPlayback, getState: () -> PlaybackState): PlaybackReporting =
        TvBoxReporter(scope, resolved.itemId, getState)

    override suspend fun stopTranscoding(playSessionId: String) {}

    override suspend fun getEpisodes(seriesId: String): List<BaseItemDto> {
        val ref = TvBoxRef.parse(seriesId) ?: return emptyList()

        if (TvBoxDetails.unified[ref.item.routeId] == true) {
            val work = ref.item
            val d = open(ref)
            var list = combined(work)



            val total = TvBoxWorks.expected(work)

            fun enough() = total != null && list.playable.distinctBy { tvboxPlainNumber(it.number) }.size >= total
            val series = list.episodes.size > 1 || tvboxLooksSeries(d.typeName, d.remarks)
            if (series && !enough() && TvBoxWorks.pending(work).isNotEmpty()) {
                readMore(work, parallel = 3, maxMs = EPISODES_WAIT_MS) {
                    list = combined(work)
                    enough()
                }
            }
            return list.playable.map { unifiedItemOf(work.episodeNo(it.number), d, list, it) }
        }
        val d = TvBoxDetails.load(ref)

        val line = (TvBoxDetails.nowLine[ref.item.routeId] ?: TvBoxHistory.lastLine(ref.item) ?: 0).coerceIn(0, (d.lines.size - 1).coerceAtLeast(0))
        val eps = d.lines.getOrNull(line)?.episodes.orEmpty()
        return eps.indices.map { i -> itemOf(ref.item, d, line, i) }
    }


    override suspend fun setFavorite(itemId: String, favorite: Boolean): UserItemDataDto {
        val ref = TvBoxRef.parse(itemId) ?: throw fail("不是 TVBox 的条目")
        if (!TvBoxFavorites.set(ref, favorite)) throw fail("直播和网盘目录不支持收藏")
        return UserItemDataDto(isFavorite = favorite)
    }

    override fun streamHeaders(): Map<String, String> = emptyMap()

    private companion object {

        const val SPIDER_LOAD_MS = 12_000L


        const val SLOW_MS = 20_000L


        const val KEEP_MS = 120_000L


        const val LAST_WAIT_MS = 3_000L


        const val EPISODES_WAIT_MS = 6_000L

        const val NO_ANSWER = "站点无响应"
        const val NEEDS_PAGE = "此线路需网页解析，本设备暂不支持"
        const val NOT_WEB = "线路地址本设备无法播放"
    }
}


internal fun lineOrder(d: TvVodDetail, first: Int, status: Map<SpiderPan, Boolean>?): List<Int> {
    fun rank(i: Int): Int {
        val l = d.lines[i]
        val pan = SpiderPan.detect(l.flag, l.episodes.firstOrNull()?.url) ?: return 0
        return when (status?.get(pan)) {
            true -> 0
            null -> 1
            false -> 2
        }
    }
    val rest = d.lines.indices.filter { it != first }.sortedBy { rank(it) }
    return if (first in d.lines.indices) listOf(first) + rest else rest
}


internal fun episodeIndexFor(eps: List<com.gugaart.tvbox.TvEpisode>, episodeNo: Int, fallback: Int): Int? {
    if (eps.isEmpty()) return null
    eps.indices.firstOrNull { tvboxEpisodeKey(eps[it].name, it) == episodeNo }?.let { return it }
    if (eps.size == 1 && tvboxPartOf(episodeNo) == 0 && tvboxPartOf(tvboxEpisodeKey(eps[0].name, 0)) == 0) return 0
    return null
}


internal fun needsPanCenter(flag: String, reason: String?): Boolean =
    "夸父" !in flag && "优汐" !in flag && looksLikeLogin(reason)


internal fun looksLikeLogin(reason: String?): Boolean {
    val r = reason?.lowercase() ?: return false
    return listOf("登录", "登陆", "cookie", "扫码", "未配置", "token", "授权").any { it in r }
}


internal fun headersFor(config: com.gugaart.tvbox.TvBoxConfig, url: String): Map<String, String> {
    val host = url.substringAfter("://", "").substringBefore('/').substringBefore(':').lowercase()
    val out = LinkedHashMap<String, String>()
    for (r in config.headers) {
        val h = r.host.lowercase()
        val hit = if (h.startsWith("*.")) host.endsWith(h.removePrefix("*")) || host == h.removePrefix("*.") else host == h
        if (hit) out.putAll(r.header)
    }
    return out
}







internal fun tvboxWebAddress(url: String): String? {
    val raw = url.trim()
    if (!raw.startsWith("http://", ignoreCase = true) && !raw.startsWith("https://", ignoreCase = true)) return null

    val colon = raw.indexOf(':')
    val u = raw.substring(0, colon).lowercase() + raw.substring(colon)
    val host = u.indexOf("//") + 2
    val rest = u.indexOfAny(charArrayOf('/', '?', '#'), host)
    if (u.substring(host, if (rest < 0) u.length else rest).any { it <= ' ' || it == '"' || it.code == 0x7F }) return null
    if (rest < 0) return u
    val query = u.indexOfAny(charArrayOf('?', '#'), rest)
    fun hex(i: Int) = i < u.length && u[i].digitToIntOrNull(16) != null
    val out = StringBuilder(u.substring(0, rest))
    var i = rest
    while (i < u.length) {
        val c = u[i]
        val n = if (c.isHighSurrogate() && i + 1 < u.length && u[i + 1].isLowSurrogate()) 2 else 1
        val plain = c.code in 0x21..0x7E && c !in "\"<>\\^`{|}" &&
            (c !in "[]" || query >= 0 && i >= query) && (c != '%' || hex(i + 1) && hex(i + 2))
        if (plain) {
            out.append(c)
        } else {
            for (b in u.substring(i, i + n).encodeToByteArray()) out.append('%').append(((b.toInt() and 0xFF) or 0x100).toString(16).substring(1).uppercase())
        }
        i += n
    }
    return out.toString()
}


fun tvboxResolve(item: BaseItemDto, prefs: PlaybackPrefs, url: String, headers: Map<String, String>): ResolvedPlayback {
    val source = MediaSourceInfo(
        id = item.id,
        protocol = "Http",
        path = url,
        isRemote = true,
        supportsDirectPlay = true,
        supportsDirectStream = false,
        supportsTranscoding = false,
        runTimeTicks = item.runTimeTicks,
    )
    val p = prefs.copy(mediaSourceId = source.id, forceTranscode = false, directOnly = false, preferStrmTarget = false)
    val r = resolvePlayback(
        PlaybackInfoResponse(mediaSources = listOf(source), playSessionId = "gugaart-tvbox-" + com.gugugaga.core.currentTimeMillis()),
        p,
        ResolveContext(UrlContext("http://tvbox.invalid")),
    )
    val hls = tvboxIsHls(url)
    return r.copy(
        mode = PlaybackMode.Direct,
        playMethod = PlayMethod.DirectPlay,
        url = url,
        headers = headers,
        isRemote = false,
        remoteUrl = null,
        remoteHeaders = null,
        strmTarget = null,
        candidates = listOf(ResolvedCandidate("emby", url, headers)),
        accelerate = false,
        isHls = hls,
        externalSubtitles = emptyList(),
        transcodeReasons = emptyList(),
        synthesizedUrl = false,
    )
}







private val HLS_EXT = Regex("\\.m3u8(?![a-z0-9])")
private val HLS_DO = Regex("[?&]do=m3u8(?:&|$)")

internal fun tvboxIsHls(url: String): Boolean {
    val lower = url.lowercase()
    if (HLS_EXT.containsMatchIn(lower)) return true
    if (HLS_DO.containsMatchIn(lower)) return true
    return false
}





private class TvBoxReporter(private val scope: CoroutineScope, private val itemId: String, private val getState: () -> PlaybackState) : PlaybackReporting {
    private var beat: Job? = null
    private var fill: Job? = null


    private val since = TvBoxHistory.removalsNow()





    private suspend fun markPlaying(n: TvBoxPlaying.Now?) {
        delay(UP_AFTER_MS)
        if (n == null || TvBoxPlaying.of(itemId) != n) return
        TvBoxRef.parse(itemId)?.let { TvBoxLineHealth.works(it, n.episodeNo, n.source, n.line) }
        TvBoxTries.done(itemId, TvBoxTries.key(n.source, n.line))
    }

    private suspend fun readTheRest() {
        val work = TvBoxRef.parse(itemId)?.takeIf { it.no != null && PanPlace.parse(it.site) == null && !it.site.startsWith(LIVE_SITE) }?.item ?: return
        delay(FILL_AFTER_MS - UP_AFTER_MS)

        if (TvBoxDetails.get(work) == null) TvBoxWorks.loadOne(work, 15_000L)
        for (a in TvBoxWorks.pending(work)) if (TvBoxDetails.get(a) == null) TvBoxWorks.loadOne(a, 15_000L)
    }

    private fun record(positionMs: Long?) {
        val ref = TvBoxRef.parse(itemId) ?: return
        val ms = positionMs ?: runCatching { getState().positionMs }.getOrNull() ?: return
        TvBoxHistory.record(ref, ms, since = since)
    }

    override suspend fun start() {
        record(null)
        beat?.cancel()
        beat = scope.launch {
            while (isActive) {
                delay(10_000)
                record(null)
            }
        }
        fill?.cancel()
        val n = TvBoxPlaying.of(itemId)
        fill = scope.launch {
            markPlaying(n)
            readTheRest()
        }
    }

    override suspend fun pause() = record(null)
    override suspend fun resume() {}
    override suspend fun stop(failed: Boolean, positionMs: Long?) {
        beat?.cancel()
        fill?.cancel()
        record(positionMs)
    }

    private companion object {
        const val UP_AFTER_MS = 1_000L
        const val FILL_AFTER_MS = 3_000L
    }
}
