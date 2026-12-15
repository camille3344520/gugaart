package com.gugaart.ui.tvbox

import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.TvBoxPanCenter
import com.gugaart.tvbox.TvBoxParser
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

/*
 * 用我们自己的播放器放 TVBox 的片子（plan-tvbox.md）：上游播放器只认 [PlayerClient] 这一层（离线下载也是这么接的，download/OfflinePlayback.kt），
 * 这里给 TVBox 写一层：
 * - 条目：播放器路由里的 id 是 [TvBoxRef]——合成选集的第 N 集（`TvBoxRef.episodeNo`，详情页点的都是这种，线路放的时候挑，TvBoxEpisodes.kt），
 *   或者某条线路的第几个（旧写法：网盘目录、直播、预告花絮、旧的观看记录）；`getItem` 拼一个假的 BaseItemDto（片名、第几集、所属的「剧」= 这部片的详情页）；
 * - 协商：站点的 `play()` 拿地址 → 要网页解析的走订阅里的解析接口（JSON 型）→ 直接放（带站点要的请求头）；
 * - 选集：合成选集（有资源的那些集，第 2 集放完接第 3 集，不管第 3 集在哪条线路）；旧写法 = 这一条线路的所有集；
 * - 回报：不连任何服务器，只记本机的观看位置（[TvBoxHistory]）。
 */

/** 详情页读到的片子（播放器直接用，不再问一次站点）。键 = 这部片的 [TvBoxRef.routeId]。 */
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

    /** 搜索卡上清洗过的片名（「谷雨」，不是网盘分享的长名字）：TMDB 查身份、详情页标题用。 */
    private val workTitles = LinkedHashMap<String, String>()

    fun rememberTitle(ref: TvBoxRef, title: String?) {
        val t = title?.trim()?.takeIf { it.isNotEmpty() } ?: return
        workTitles.remove(ref.item.routeId)
        workTitles[ref.item.routeId] = t
        while (workTitles.size > 200) workTitles.remove(workTitles.keys.first())
    }

    fun titleOf(ref: TvBoxRef): String? = workTitles[ref.item.routeId]

    /** 详情页 / 播放器上写的片名：TMDB 确认的剧名 → 搜索卡上的片名 → 站点给的。 */
    fun displayTitle(ref: TvBoxRef, d: TvVodDetail): String = TvBoxIdentities.of(ref)?.name ?: titleOf(ref) ?: d.name

    fun put(ref: TvBoxRef, d: TvVodDetail) {
        cache[ref.item.routeId] = d
        while (cache.size > 80) cache.remove(cache.keys.first())
    }

    fun get(ref: TvBoxRef): TvVodDetail? = cache[ref.item.routeId]

    internal fun clear() {
        cache.clear()
        cardNames.clear()
        nowLine.clear()
        unified.clear()
        TvBoxWorks.clear()
    }

    /** 每部片正在放的线路（播放器的选集面板用，旧写法）。 */
    val nowLine = HashMap<String, Int>()

    /** 每部片正在放的是不是合成选集的一集（选集面板列合成选集还是一条线路）。 */
    val unified = HashMap<String, Boolean>()

    /**
     * 主理人 12-02「还是没办法找到」：搜索卡挑的主来源打不开（盘搜站「没有解析到 123 网盘链接」、站点没回应、一条线路都没有），
     * 主来源先试 1.2 秒，慢时再问一个备用来源。谁先给出有效选集就用谁，剩余来源在详情页继续补。
     * 最多试 [maxTries] 个，每个 [perTryMs]。都不行 = detail 为 null + 最后一个原因。
     */
    suspend fun loadFirstWorking(ref: TvBoxRef, maxTries: Int = 10, perTryMs: Long = 15_000): Triple<TvBoxRef, TvVodDetail?, String?> {
        val primary = ref.item
        val run = TvBoxSearchStore.current
        fun choices(): List<TvBoxRef> {
            run?.groupFor(primary)?.let { registerTvBoxGroup(primary, it) }
            return listOf(primary) + TvBoxAlternatives.of(primary)
        }
        val result = withTimeoutOrNull(25_000L) {
            firstDetail(primary, ::choices, maxTries, perTryMs, ::load)
        } ?: return Triple(primary, null, "站点没有回应")
        val used = result.first
        if (result.second != null && used != primary) {
            TvBoxAlternatives.register(used, choices())
            if (run?.opened == primary) run.opened = used
            knownName(primary)?.let { rememberName(used, it) }
            titleOf(primary)?.let { rememberTitle(used, it) }
        }
        return result
    }

    /** 同时最多两个请求。只取消本轮的未完成请求，返回键取消整个页面时不再问下一个站。 */
    internal suspend fun firstDetail(
        primary: TvBoxRef,
        choices: () -> List<TvBoxRef>,
        maxTries: Int,
        perTryMs: Long,
        fetch: suspend (TvBoxRef) -> TvVodDetail?,
    ): Triple<TvBoxRef, TvVodDetail?, String?> = coroutineScope {
        val pending = linkedMapOf<TvBoxRef, Deferred<Triple<TvBoxRef, TvVodDetail?, String?>>>()
        val tried = HashSet<TvBoxRef>()
        var why = "站点上找不到这部片"
        fun start(ref: TvBoxRef) {
            tried += ref
            pending[ref] = async {
                try {
                    val detail = withTimeoutOrNull(perTryMs) { fetch(ref) }
                    when {
                        detail == null -> Triple(ref, null, "站点没有回应")
                        detail.lines.none { it.episodes.isNotEmpty() } -> Triple(ref, null, "站点没给能放的线路")
                        else -> Triple(ref, detail, null)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Triple(ref, null, e.message ?: "站点出错了")
                }
            }
        }
        if (maxTries > 0) start(primary)
        try {
            while (pending.isNotEmpty()) {
                if (tried.size == 1 && maxTries > 1) {
                    // 只限等候时间，主来源继续执行。
                    withTimeoutOrNull(1_200L) { pending.getValue(primary).join() }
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

    /** 缓存里有就用；没有问站点。详情没给片名时退回列表卡片记住的名字，都没有才用 id。 */
    suspend fun load(ref: TvBoxRef): TvVodDetail {
        get(ref)?.let { return it }
        // 网盘的目录：目录里的视频 = 选集（TvBoxPan.kt）
        if (PanPlace.parse(ref.site) != null) {
            return PanFolders.detailOf(ref)?.also { put(ref, it) } ?: throw fail("目录还没打开，回网盘页再点一次")
        }
        // 直播频道：频道表在内存里（TvBoxLive.kt），拼成一部只有几条线路的「片」
        if (ref.site.startsWith(LIVE_SITE)) {
            return TvBoxLives.detailOf(ref)?.also { put(ref, it) } ?: throw fail("频道表还没取到，回直播页再点一次")
        }
        val config = TvBoxHub.config(ref.sub) ?: throw fail("订阅还没读好")
        val source = TvBoxHub.source(ref.sub, config, ref.site) ?: throw fail("这个站点在这台上用不了")
        val d0 = source.detail(ref.vod) ?: throw EmbyException(EmbyException.Kind.NotFound, "站点上找不到这部片")
        val d = if (d0.name.isBlank() || d0.name == d0.id || d0.name == ref.vod) {
            knownName(ref)?.let { d0.copy(name = it) } ?: d0
        } else {
            d0
        }
        put(ref, d)
        return d
    }
}

internal fun fail(text: String) = EmbyException(EmbyException.Kind.Network, text)

/** 第几集：委托到 LPD 的稳健解析（[tvboxEpisodeNumber]，认 E01/EP01/第01集，忽略体积/清晰度等）。 */
internal fun episodeNumberOf(name: String, index: Int): Int = tvboxEpisodeNumber(name, index)

class TvBoxPlayerClient : PlayerClient {
    private suspend fun episode(ref: TvBoxRef): Triple<TvVodDetail, Int, Int> {
        val d = TvBoxDetails.load(ref)
        val line = (ref.line ?: 0).coerceIn(0, (d.lines.size - 1).coerceAtLeast(0))
        val eps = d.lines.getOrNull(line)?.episodes ?: throw fail("这部片没有可以放的线路")
        val ep = (ref.episode ?: 0).coerceIn(0, (eps.size - 1).coerceAtLeast(0))
        if (eps.isEmpty()) throw fail("这条线路是空的")
        return Triple(d, line, ep)
    }

    private fun itemOf(ref: TvBoxRef, d: TvVodDetail, line: Int, ep: Int): BaseItemDto {
        val eps = d.lines[line].episodes
        val e = eps[ep]
        // 只有一集、但站点分类 / 备注看得出是剧（国产剧、更新至1集）：当剧的第 1 集，不当电影去配弹幕（2026-12-02）
        val series = eps.size > 1 || tvboxLooksSeries(d.typeName, d.remarks)
        val pos = TvBoxHistory.positionMs(ref.play(line, ep))
        // LPD：片名去版本标签（谷雨（真彩）→谷雨）、季号从「第X季/SX」取、集号认 E01/第01集、年份兜底从片名取
        val w = workFacts(ref, d)
        return BaseItemDto(
            id = ref.play(line, ep).routeId,
            name = if (series) e.name else w.title,
            type = if (series) "Episode" else "Movie",
            seriesName = if (series) w.title else null,
            seriesId = if (series) ref.item.routeId else null,
            indexNumber = if (series) tvboxEpisodeNumber(e.name, ep) else null,
            parentIndexNumber = if (series) w.season else null,
            overview = d.content,
            // 站点年份只认真的年份（有的站点给 "0" / 空，旧写法拿到 0 就不再看片名里的年份了）
            productionYear = w.year,
            providerIds = w.providerIds,
            // 站点分类（「动漫」让弹幕匹配按动画打分）；网盘 / 直播不给
            genres = tvboxGenres(d.typeName),
            userData = pos?.let { UserItemDataDto(playbackPositionTicks = it * 10_000) },
        )
    }

    private class WorkFacts(val title: String, val season: Int, val year: Int?, val providerIds: Map<String, String?>)

    /**
     * 给弹幕 / 字幕的剧名、季、年、编号（主理人 12-02：「只用剧集名字……先经过 tmdb 确认」）：TMDB 确认过的身份 → 搜索卡上的片名 → 站点给的片名清洗。
     * 不用网盘里的文件名。
     */
    private fun workFacts(ref: TvBoxRef, d: TvVodDetail): WorkFacts {
        val id = TvBoxIdentities.of(ref)
        val facts = tvboxTitleFacts(TvBoxDetails.titleOf(ref) ?: d.name)
        return WorkFacts(
            title = id?.name ?: facts.title,
            season = id?.season ?: facts.season,
            year = id?.year ?: tvboxYear(d.year) ?: facts.year,
            providerIds = id?.let { mapOf("Tmdb" to it.tmdbId.toString()) } ?: emptyMap(),
        )
    }

    /** 播放器直接从记录打开（没经过详情页）：顺手查一次 TMDB 身份（最多等 4 秒，查不到照旧）。 */
    private suspend fun ensureIdentity(ref: TvBoxRef, d: TvVodDetail) {
        if (TvBoxIdentities.of(ref) != null || PanPlace.parse(ref.site) != null || ref.site.startsWith(LIVE_SITE)) return
        val title = TvBoxDetails.titleOf(ref) ?: tvboxCleanTitle(d.name).ifEmpty { d.name }
        val series = d.lines.any { it.episodes.size > 1 } || tvboxLooksSeries(d.typeName, d.remarks)
        kotlinx.coroutines.withTimeoutOrNull(4_000) {
            TvBoxIdentities.resolve(ref.item, title, tvboxYear(d.year) ?: tvboxTitleFacts(d.name).year, series, tvboxTitleFacts(title).season.takeIf { it > 0 } ?: 1)
        }
    }

    override suspend fun getItem(itemId: String): BaseItemDto {
        val ref = TvBoxRef.parse(itemId) ?: throw fail("不是 TVBox 的条目")
        TvBoxDetails.get(ref)?.let { ensureIdentity(ref, it) }
        TvBoxDetails.unified[ref.item.routeId] = isUnified(ref)
        if (isUnified(ref)) {
            val u = unified(ref)
            return unifiedItemOf(ref, u.detail, u.list, u.episode)
        }
        val (d, line, ep) = episode(ref)
        return itemOf(ref, d, line, ep)
    }

    /** 合成选集的一集（不是网盘目录、不是直播）。 */
    private fun isUnified(ref: TvBoxRef): Boolean = ref.no != null && PanPlace.parse(ref.site) == null && !ref.site.startsWith(LIVE_SITE)

    private class Unified(val detail: TvVodDetail, val list: TvBoxEpisodeList, val episode: TvBoxUnifiedEpisode)

    /**
     * 第 [TvBoxRef.no] 集：先用手上有的来源合成；这一集没有资源、或者锁定的线路在还没读的来源上，再把还没读的别的来源读进来。
     * 找不到也给一个空的（preparePlayback 去说「没有资源」）。
     */
    private suspend fun unified(ref: TvBoxRef): Unified {
        val d = TvBoxDetails.load(ref)
        val n = ref.no ?: 1
        val origins = TvBoxWorks.cached(ref.item, d)
        var list = TvBoxWorks.buildAsync(origins, TvBoxWorks.expected(ref.item))
        val lock = TvBoxHistory.lockOf(ref.item)
        val lockUnread = lock != null && origins.none { it.ref.routeId == lock.source }
        if ((list.episode(n)?.missing != false || lockUnread) && TvBoxWorks.pending(ref.item).isNotEmpty()) list = TvBoxWorks.buildAsync(TvBoxWorks.loadAll(ref.item, d), TvBoxWorks.expected(ref.item))
        return Unified(d, list, list.episode(n) ?: TvBoxUnifiedEpisode(n, "第 $n 集", emptyList()))
    }

    private fun unifiedItemOf(ref: TvBoxRef, d: TvVodDetail, list: TvBoxEpisodeList, ep: TvBoxUnifiedEpisode): BaseItemDto {
        val work = ref.item
        val id = work.episodeNo(ep.number)
        // 合成的正片不止一集、或者站点分类 / 备注看得出是剧：当剧的一集（集号 = 合成选集的集号，弹幕按它配）
        val series = list.episodes.size > 1 || tvboxLooksSeries(d.typeName, d.remarks)
        val pos = TvBoxHistory.positionMs(id)
        val w = workFacts(work, d)
        return BaseItemDto(
            id = id.routeId,
            name = if (series) ep.label else w.title,
            type = if (series) "Episode" else "Movie",
            seriesName = if (series) w.title else null,
            seriesId = if (series) work.routeId else null,
            indexNumber = if (series) ep.number else null,
            parentIndexNumber = if (series) w.season else null,
            overview = d.content,
            productionYear = w.year,
            providerIds = w.providerIds,
            genres = tvboxGenres(d.typeName),
            userData = pos?.let { UserItemDataDto(playbackPositionTicks = it * 10_000) },
        )
    }

    /**
     * 合成选集的一集怎么放（主理人 2026-12-02）：这一集的各条线路按 [tvboxRankCandidates] 排（锁定的先 → 清晰度 → 网盘登没登 → 和上一集同一条）；
     * 排第一的要网盘而没登、用户没按过「换一条线路」→ 弹那一家的扫码；否则一条条试，拿到地址就放。手上的来源都不行，再把没读的别的来源读进来接着试。
     */
    private suspend fun prepareUnified(ref: TvBoxRef, prefs: PlaybackPrefs): ResolvedPlayback {
        val work = ref.item
        val u = unified(ref)
        val d = u.detail
        val n = u.episode.number
        val item = unifiedItemOf(ref, d, u.list, u.episode)
        TvBoxDetails.unified[work.routeId] = true
        TvBoxPlaying.clear(prefs.itemId)
        val auto = TvBoxLineHealth.takeAutoRetry(ref)
        val skipLogin = auto || SpiderPanPrompt.skips(ref)
        SpiderPanPrompt.clear()
        val http = TvBoxHub.http
        var status: Map<SpiderPan, Boolean>? = null
        var asked = false
        val lock = TvBoxHistory.lockOf(work)
        val last = TvBoxHistory.of(work)?.lineKey
        val tried = HashSet<String>()
        val reasons = ArrayList<String>()
        var count = 0
        var best = true
        var firstFailed: TvBoxCandidate? = null
        var firstNeed: TvBoxCandidate? = null
        var list = u.list
        for (round in 0..1) {
            if (round == 1) {
                // 手上的来源都不行：还没读的别的来源读进来，新多出来的线路接着试
                if (TvBoxWorks.pending(work).isEmpty()) break
                list = TvBoxWorks.buildAsync(TvBoxWorks.loadAll(work, d), TvBoxWorks.expected(work))
            }
            val cands = list.episode(n)?.candidates.orEmpty()
            if (cands.isEmpty()) continue
            if (!asked && cands.any { it.pan != null }) {
                asked = true
                status = TvBoxPanCenter.status(http)
            }
            val ranked = tvboxRankCandidates(cands, status, last, lock) { c -> TvBoxLineHealth.isBad(work, n, c.source, c.line) }
            for (c in ranked) {
                if (!tried.add(c.source.routeId + "|" + c.line + "|" + c.index)) continue
                // 起播后出错的自动重试：放不了的那几条不再试
                if (auto && TvBoxLineHealth.isBad(work, n, c.source, c.line)) continue
                val first = best
                best = false
                val pan = c.pan
                if (pan != null && status?.get(pan) == false) {
                    if (firstNeed == null) firstNeed = c
                    if (first && !skipLogin) {
                        val others = ranked.size > 1 || TvBoxWorks.pending(work).isNotEmpty()
                        SpiderPanPrompt.ask(SpiderPanPrompt.Ask(prefs.itemId, pan, c.line, canSwitch = others))
                        throw fail("这条线路要${pan.label}登录")
                    }
                    continue
                }
                val cfg = TvBoxHub.config(c.source.sub) ?: continue
                val source = TvBoxHub.source(c.source.sub, cfg, c.source.site) ?: continue
                count++
                val got = resolveLine(source, cfg, c.flag, c.url)
                if (got.play != null) {
                    TvBoxPlaying.set(prefs.itemId, TvBoxPlaying.Now(c.source, c.line, n, count - 1, c.index))
                    val failed = firstFailed
                    when {
                        failed != null -> TvBoxPlayNotice.say("「${lineName(work, failed)}」放不了，换到「${lineName(work, c)}」")
                        // 锁的那条线路在（详情页显示着它）却没有这一集：说一声；那条线路已经不在了 = 详情页显示「自动」，不说
                        lock != null && c.key != lock && list.line(lock) != null -> TvBoxPlayNotice.say("锁定的线路没有这一集，换到「${lineName(work, c)}」")
                    }
                    return tvboxResolve(item, prefs, got.play.url, got.play.headers)
                }
                if (firstFailed == null) firstFailed = c
                reasons += got.reason
                TvBoxLineHealth.markBad(work, n, c.source, c.line)
                // 爬虫自己说了「没登录 / 没配 Cookie」而配置中心问不到：也当要登录
                if (pan != null && firstNeed == null && needsPanCenter(c.flag, got.reason)) firstNeed = c
            }
        }
        firstNeed?.let { c ->
            val pan = c.pan ?: return@let
            SpiderPanPrompt.ask(SpiderPanPrompt.Ask(prefs.itemId, pan, c.line, canSwitch = false))
            throw fail(if (count == 0) "这条线路要${pan.label}登录" else "试了 $count 条线路都放不了，剩下的要${pan.label}登录")
        }
        if (count == 0 && list.episode(n)?.missing != false) throw fail("这一集没有资源")
        throw fail(if (count <= 1) reasons.firstOrNull() ?: "站点没给播放地址" else "试了 $count 条线路都没拿到地址")
    }

    /** 提示里线路的说法：这部片自己的线路 = 线路名；别的站的 = 「站名 · 线路名」。 */
    private fun lineName(work: TvBoxRef, c: TvBoxCandidate): String =
        if (c.source.routeId == work.routeId) c.flag else listOf(TvBoxWorks.siteName(c.source), c.flag).filter { it.isNotBlank() }.joinToString(" · ")

    override suspend fun preparePlayback(prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback {
        val ref = TvBoxRef.parse(prefs.itemId) ?: throw fail("不是 TVBox 的条目")
        if (isUnified(ref)) return prepareUnified(ref, prefs)
        TvBoxDetails.unified[ref.item.routeId] = false
        val (d, line, ep) = episode(ref)
        // 内存里记一下正在放哪条线路（选集面板列这一条）
        TvBoxDetails.nowLine[ref.item.routeId] = line
        // 网盘：取这个文件的流（原画优先；夸克 / UC 的分享先存进网盘，用户在目录页点过「存进去再放」）
        if (PanPlace.parse(ref.site) != null) {
            val s = PanFolders.streams(ref, ep).firstOrNull() ?: throw fail("网盘没给播放地址")
            return tvboxResolve(itemOf(ref, d, line, ep), prefs, s.url, s.headers)
        }
        val config = TvBoxHub.config(ref.sub) ?: throw fail("订阅还没读好")
        if (ref.site.startsWith(LIVE_SITE)) {
            return tvboxResolve(itemOf(ref, d, line, ep), prefs, d.lines[line].episodes[ep].url, headersFor(config, d.lines[line].episodes[ep].url))
        }
        val source = TvBoxHub.source(ref.sub, config, ref.site) ?: throw fail("这个站点在这台上用不了")
        val item = itemOf(ref, d, line, ep)
        val epNo = tvboxEpisodeNumber(d.lines[line].episodes[ep].name, ep)
        // 「点开就能看」（主理人 2026-12-01）：点的那条先试；要网盘而没登 → 弹那家的扫码；拿不到地址 → 换下一条、再换别的站的同一集
        TvBoxPlaying.clear(prefs.itemId)
        val auto = TvBoxLineHealth.takeAutoRetry(ref)
        val skipLogin = auto || SpiderPanPrompt.skips(ref)
        SpiderPanPrompt.clear()
        val http = TvBoxHub.http
        val panStatus = if (d.lines.any { l -> SpiderPan.detect(l.flag, l.episodes.firstOrNull()?.url) != null }) TvBoxPanCenter.status(http) else null
        var firstNeed: Pair<Int, SpiderPan>? = null
        val reasons = ArrayList<String>()
        var tried = 0
        for (li in lineOrder(d, line, panStatus)) {
            val eps = d.lines[li].episodes
            val ei = if (li == line) ep else episodeIndexFor(eps, epNo, ep) ?: continue
            if ((li != line || auto) && TvBoxLineHealth.isBad(ref, epNo, ref, li)) continue
            val flag = d.lines[li].flag
            val raw = eps[ei].url
            val pan = SpiderPan.detect(flag, raw)
            if (pan != null && panStatus?.get(pan) == false) {
                if (firstNeed == null) firstNeed = li to pan
                if (li == line && !skipLogin) {
                    SpiderPanPrompt.ask(SpiderPanPrompt.Ask(prefs.itemId, pan, li, canSwitch = d.lines.size > 1 || TvBoxAlternatives.of(ref).isNotEmpty()))
                    throw fail("这条线路要${pan.label}登录")
                }
                continue
            }
            tried++
            val got = resolveLine(source, config, flag, raw)
            if (got.play != null) {
                TvBoxDetails.nowLine[ref.item.routeId] = li
                TvBoxPlaying.set(prefs.itemId, TvBoxPlaying.Now(ref, li, epNo, if (li == line) 0 else 1))
                if (li != line) TvBoxPlayNotice.say("「${d.lines[line].flag}」放不了，换到「$flag」")
                return tvboxResolve(item, prefs, got.play.url, got.play.headers)
            }
            reasons += got.reason
            TvBoxLineHealth.markBad(ref, epNo, ref, li)
            // 爬虫自己说了「没登录 / 没配 Cookie」而配置中心问不到：也当要登录
            if (pan != null && firstNeed == null && needsPanCenter(flag, got.reason)) firstNeed = li to pan
        }
        // 这个来源都不行：搜索页合并卡登记的别的站，放同一集
        for (alt in TvBoxAlternatives.of(ref)) {
            val altCfg = TvBoxHub.config(alt.sub) ?: continue
            val altSrc = TvBoxHub.source(alt.sub, altCfg, alt.site) ?: continue
            val ad = try {
                TvBoxDetails.load(alt)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            val altStatus = panStatus ?: if (ad.lines.any { l -> SpiderPan.detect(l.flag, l.episodes.firstOrNull()?.url) != null }) TvBoxPanCenter.status(http) else null
            for (li in lineOrder(ad, 0, altStatus)) {
                val eps = ad.lines[li].episodes
                val ei = episodeIndexFor(eps, epNo, ep) ?: continue
                if (TvBoxLineHealth.isBad(ref, epNo, alt, li)) continue
                val flag = ad.lines[li].flag
                val raw = eps[ei].url
                val pan = SpiderPan.detect(flag, raw)
                if (pan != null && altStatus?.get(pan) == false) continue
                tried++
                val got = resolveLine(altSrc, altCfg, flag, raw)
                if (got.play != null) {
                    TvBoxPlaying.set(prefs.itemId, TvBoxPlaying.Now(alt, li, epNo, 1))
                    TvBoxPlayNotice.say("这个站放不了，换到「${altCfg.sites.firstOrNull { it.key == alt.site }?.name ?: alt.site}」")
                    return tvboxResolve(item, prefs, got.play.url, got.play.headers)
                }
                reasons += got.reason
                TvBoxLineHealth.markBad(ref, epNo, alt, li)
            }
        }
        firstNeed?.let { (li, pan) ->
            SpiderPanPrompt.ask(SpiderPanPrompt.Ask(prefs.itemId, pan, li, canSwitch = false))
            throw fail(if (tried == 0) "这条线路要${pan.label}登录" else "试了 $tried 条线路都放不了，剩下的要${pan.label}登录")
        }
        throw fail(if (tried <= 1) reasons.firstOrNull() ?: "站点没给播放地址" else "试了 $tried 条线路都没拿到地址")
    }

    private class Got(val play: com.gugaart.tvbox.TvPlay?, val reason: String)

    /** 一条线路要地址：站点 `play()` → 要网页解析的走订阅里的解析接口。拿不到 = [Got.play] 为 null + 原因。 */
    private suspend fun resolveLine(source: com.gugaart.tvbox.TvBoxSource, config: com.gugaart.tvbox.TvBoxConfig, flag: String, raw: String): Got {
        var play = try {
            source.play(flag, raw)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return Got(null, "站点没给播放地址")
        }
        // 爬虫没给地址：它自己说了原因（「还没有配置夸克 Cookie」这类）就照说
        if (play.url.isBlank()) {
            // 原生扫码框仍在前台时交给 TvBoxSpiderWaitState。继续遍历会同时弹多张码，或在扫码时换源。
            if (com.gugaart.tvbox.TvBoxSpiders.isDialogOpen) throw fail("等待扫码登录")
            return Got(null, play.message ?: "站点没给播放地址")
        }
        if (play.needParse || play.jx) {
            play = TvBoxParser.resolve(play, config.parses, TvBoxHub.http) ?: return Got(null, "这条线路要网页解析，这台还放不了")
        }
        return Got(play, "")
    }

    override fun createReporter(scope: CoroutineScope, resolved: ResolvedPlayback, getState: () -> PlaybackState): PlaybackReporting =
        TvBoxReporter(scope, resolved.itemId, getState)

    override suspend fun stopTranscoding(playSessionId: String) {}

    override suspend fun getEpisodes(seriesId: String): List<BaseItemDto> {
        val ref = TvBoxRef.parse(seriesId) ?: return emptyList()
        val d = TvBoxDetails.load(ref)
        // 放的是合成选集的一集：选集面板 / 上一集下一集 = 合成选集里有资源的那些集（别的来源没读完的这里读完）
        if (TvBoxDetails.unified[ref.item.routeId] == true) {
            val list = TvBoxWorks.buildAsync(TvBoxWorks.loadAll(ref.item, d), TvBoxWorks.expected(ref.item))
            return list.playable.map { unifiedItemOf(ref.item.episodeNo(it.number), d, list, it) }
        }
        // 选集面板列的是「正在放的那条线路」：从路由 id 里拿不到线路，用最近一次播放记下的
        val line = (TvBoxDetails.nowLine[ref.item.routeId] ?: TvBoxHistory.lastLine(ref.item) ?: 0).coerceIn(0, (d.lines.size - 1).coerceAtLeast(0))
        val eps = d.lines.getOrNull(line)?.episodes.orEmpty()
        return eps.indices.map { i -> itemOf(ref.item, d, line, i) }
    }

    override suspend fun setFavorite(itemId: String, favorite: Boolean): UserItemDataDto = UserItemDataDto(isFavorite = favorite)

    override fun streamHeaders(): Map<String, String> = emptyMap()
}

/** 线路试的顺序：点的那条先，其余不用网盘 / 网盘已登的排前、问不到的居中、没登的最后（同档保持原顺序）。 */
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

/** 别的线路里的「同一集」：按集号对；对不上而只有一集（电影）就用它。 */
internal fun episodeIndexFor(eps: List<com.gugaart.tvbox.TvEpisode>, episodeNo: Int, fallback: Int): Int? {
    if (eps.isEmpty()) return null
    eps.indices.firstOrNull { tvboxEpisodeNumber(eps[it].name, it) == episodeNo }?.let { return it }
    if (eps.size == 1) return 0
    return null
}

/** 饭太硬的这两种线路由插件弹原生扫码框。取消后不要引导去其他插件的配置中心。 */
internal fun needsPanCenter(flag: String, reason: String?): Boolean =
    "夸父" !in flag && "优汐" !in flag && looksLikeLogin(reason)

/** 爬虫的话像是「没登录 / 没配 Cookie」。 */
internal fun looksLikeLogin(reason: String?): Boolean {
    val r = reason?.lowercase() ?: return false
    return listOf("登录", "登陆", "cookie", "扫码", "未配置", "token", "授权").any { it in r }
}

/** 订阅里按主机名配的请求头（`*.example.com` 通配）。 */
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

/** 纯函数：一个直接能放的地址 → 协商结果（照 download/OfflinePlayback.kt 的 offlineResolve，换成网络地址 + 站点要的请求头）。 */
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

/**
 * 是不是 HLS（FIX5）：除了路径以 `.m3u8` 结尾，还要认出两种 TVBox 常见写法——
 *  - 地址的查询串里带着 `.m3u8`（采集站 `getM3u8?...url=xxx.m3u8`、爬虫本地代理 `proxy?do=m3u8&url=<编码后的 .m3u8>`）；
 *  - FongMi 本地代理显式标了 `do=m3u8`。
 * 不认出来的话 ExoPlayer 会按普通文件去嗅探，m3u8 文本直接报「无法识别的输入格式」。
 */
private val HLS_EXT = Regex("\\.m3u8(?![a-z0-9])")
private val HLS_DO = Regex("[?&]do=m3u8(?:&|$)")

internal fun tvboxIsHls(url: String): Boolean {
    val lower = url.lowercase()
    if (HLS_EXT.containsMatchIn(lower)) return true
    if (HLS_DO.containsMatchIn(lower)) return true
    return false
}

/** 回报：只记本机（TVBox 没有服务器记进度）；放着的时候每 10 秒记一次。 */
private class TvBoxReporter(private val scope: CoroutineScope, private val itemId: String, private val getState: () -> PlaybackState) : PlaybackReporting {
    private var beat: Job? = null

    private fun record(positionMs: Long?) {
        val ref = TvBoxRef.parse(itemId) ?: return
        val ms = positionMs ?: runCatching { getState().positionMs }.getOrNull() ?: return
        TvBoxHistory.record(ref, ms)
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
    }

    override suspend fun pause() = record(null)
    override suspend fun resume() {}
    override suspend fun stop(failed: Boolean, positionMs: Long?) {
        beat?.cancel()
        record(positionMs)
    }
}
