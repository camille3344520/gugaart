package com.gugaart.ui.tvbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.TvBoxPanCenter
import com.gugaart.tvbox.TvBoxQuality
import com.gugaart.tvbox.TvEpisode
import com.gugaart.tvbox.TvVodDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeoutOrNull

/*
 * 一部片一份选集（主理人 2026-12-02：「不要随机只进一个网盘……有些线路进去只有从第三集开始，第一集没地方看呢？先按所有集先排好序，
 * 自动可以选正常的播放」「按清晰度排名，比如标了 4K 的、臻彩、真彩的，这种才是用户需要的」）。
 *
 *  - 合成：打开的这个来源的所有线路 + 搜索页合并卡登记的同一部片的别的来源（[TvBoxAlternatives]，最多 [TvBoxWorks.MAX_ALTS] 个），
 *    按集号（[tvboxEpisodeNumber]）对齐成第 1…N 集；哪条线路都没有的那一集照样排着、灰掉（「没有资源」）；
 *    预告 / 花絮 / 彩蛋这类不混进正片，排在最后；网盘分享链接（要开目录的那种）不算集，单独放（[TvBoxEpisodeList.shares]）。
 *  - 每一集自动挑线路（[tvboxRankCandidates]）：清晰度档次（[TvBoxQuality.tier]）→ 同档里网盘已登的 → 不用网盘的 → 不知道登没登的 → 没登的网盘
 *    → 再同档：和上一集同一个来源同一条线路 → 原来的顺序；这一轮放不了的（[TvBoxLineHealth]）排在后面。详情页锁了一条线路 = 那条先试。
 *  - 路由：`TvBoxRef.episodeNo(n)`（id 里多一个 `n`）；播放器的选集面板、自动下一集也是这一份（TvBoxPlayerClient.getEpisodes），
 *    第 2 集放完接第 3 集，第 3 集在别的线路 / 别的站上也一样接。
 * 纯函数部分有单测（TvBoxEpisodesTest）。
 */

/** 一条线路是谁：来源（详情页那一级的 routeId）+ 第几条线路。锁线路、「和上一集同一条」都比它。 */
data class TvBoxLineKey(val source: String, val line: Int)

/** 这部片的一个来源：[ref] = 这个来源详情页那一级；[siteName] = 站点名（线路的说法用）。 */
data class TvBoxOrigin(val ref: TvBoxRef, val detail: TvVodDetail, val siteName: String = "")

/** 某一集在某个来源某条线路上的那一个。[order] = 原来的先后（来源 → 线路 → 第几个），排序的最后一档。 */
data class TvBoxCandidate(
    /** 来源（详情页那一级）。 */
    val source: TvBoxRef,
    val line: Int,
    /** 这条线路里的第几个。 */
    val index: Int,
    val flag: String,
    /** 站点给的集名。 */
    val name: String,
    val url: String,
    /** 清晰度档次（[TvBoxQuality.tier]：线路名 + 片名 + 备注 + 集名）。 */
    val tier: Int,
    val pan: SpiderPan?,
    val order: Int,
) {
    val key: TvBoxLineKey get() = TvBoxLineKey(source.routeId, line)

    /** 指定线路的路由（预告花絮用；正片走 [TvBoxRef.episodeNo]）。 */
    val play: TvBoxRef get() = source.play(line, index)
}

/** 合成选集里的一集；[candidates] 空 = 哪条线路都没有（灰掉，「没有资源」）。 */
data class TvBoxUnifiedEpisode(val number: Int, val label: String, val candidates: List<TvBoxCandidate>) {
    val missing: Boolean get() = candidates.isEmpty()
}

/** 详情页「线路」里的一条（锁定用）。[share] 不为 null = 这条是网盘分享：点了打开分享的目录，不锁。 */
data class TvBoxLineChoice(
    val key: TvBoxLineKey,
    val source: TvBoxRef,
    val line: Int,
    /** 「花卷 · 夸克原画 · 4K」。 */
    val label: String,
    /** 这条线路的正片集数。 */
    val count: Int,
    val tier: Int,
    val share: TvBoxCandidate? = null,
)

/** 一部片合成好的选集。 */
data class TvBoxEpisodeList(
    /** 正片，按集号排；缺的集也在（[TvBoxUnifiedEpisode.missing]）。 */
    val episodes: List<TvBoxUnifiedEpisode>,
    /** 预告 / 花絮 / 彩蛋……（同名的只留第一个）。 */
    val extras: List<TvBoxCandidate>,
    val lines: List<TvBoxLineChoice>,
    /** 网盘分享链接（要开目录，不能直接放）。 */
    val shares: List<TvBoxCandidate>,
) {
    fun episode(n: Int): TvBoxUnifiedEpisode? = episodes.firstOrNull { it.number == n }

    /** 有资源的那些（播放器的选集、自动下一集用这一串）。 */
    val playable: List<TvBoxUnifiedEpisode> get() = episodes.filter { !it.missing }

    fun line(key: TvBoxLineKey?): TvBoxLineChoice? = key?.let { k -> lines.firstOrNull { it.key == k } }

    companion object {
        val EMPTY = TvBoxEpisodeList(emptyList(), emptyList(), emptyList(), emptyList())
    }
}

/** 网盘分享链接（夸克 / UC / 阿里的 `/s/…`）：开分享的目录，不当一集放（详情页原来就这么分）。 */
internal fun tvboxIsShare(url: String): Boolean = com.gugaart.tvbox.pan.PanLinks.parse(url) != null

/**
 * 一条线路里每一个在合成选集里是第几集：预告花絮 / 分享链接 = null。
 * 只有一集正片的线路：明写了集号（E03、第3集）就是那一集，否则（「正片」「HD中字」「流浪地球2」）当第 1 集——电影的各条线路都对到一起。
 */
internal fun tvboxLineNumbers(eps: List<TvEpisode>): List<Int?> {
    val regular = eps.map { !EXTRA_EPISODE.containsMatchIn(it.name) && !tvboxIsShare(it.url) }
    val single = regular.count { it } == 1
    var k = 0
    return eps.mapIndexed { i, e ->
        if (!regular[i]) return@mapIndexed null
        val n = if (single) tvboxEpisodeMarked(e.name) ?: 1 else tvboxEpisodeNumber(e.name, k)
        k++
        n
    }
}

private val FILE_EXT = Regex("""\.(mp4|mkv|ts|avi|mov|flv|m2ts|webm|rmvb|wmv|mpg|mpeg|m3u8)$""", RegexOption.IGNORE_CASE)

private val EXTRA_NOISE = Regex("""[第集\s._\-·]""")
private val LEADING_ZEROS = Regex("""(?<![0-9])0+(?=[0-9])""")

/** 花絮去重用：「番外第01集」「番外01」「番外1」「番外01集」是同一个（12-02 宝珠的花絮列了 18 个）。 */
internal fun tvboxExtraKey(name: String): String =
    name.trim().replace(FILE_EXT, "").lowercase().replace(EXTRA_NOISE, "").replace(LEADING_ZEROS, "")

/** 合成：[origins] 第一个是打开的那个来源，其余按登记的顺序。纯函数。 */
fun buildTvBoxEpisodeList(origins: List<TvBoxOrigin>, expected: Int? = null): TvBoxEpisodeList {
    val byNo = HashMap<Int, MutableList<TvBoxCandidate>>()
    val extras = ArrayList<TvBoxCandidate>()
    val extraKeys = HashSet<String>()
    val shares = ArrayList<TvBoxCandidate>()
    val lines = ArrayList<TvBoxLineChoice>()
    val names = ArrayList<String>()
    val votes = ArrayList<Int>()
    val zeroLines = HashSet<TvBoxLineKey>()
    var order = 0
    for (o in origins) {
        val d = o.detail
        val src = o.ref.item
        val sourceId = src.routeId
        var largestNumber = 0
        for ((li, l) in d.lines.withIndex()) {
            val numbers = tvboxLineNumbers(l.episodes)
            val lineTier = TvBoxQuality.tier(l.flag, d.name, d.remarks)
            // 线路名认出来的网盘整条线路都是它，不用每一集再认一遍
            val flagPan = SpiderPan.detect(l.flag)
            val pan = flagPan ?: SpiderPan.detect(null, l.episodes.firstOrNull()?.url)
            var share: TvBoxCandidate? = null
            for ((ei, e) in l.episodes.withIndex()) {
                val c = TvBoxCandidate(
                    source = src, line = li, index = ei, flag = l.flag, name = e.name, url = e.url,
                    tier = TvBoxQuality.tier(l.flag, d.name, d.remarks, e.name),
                    pan = flagPan ?: SpiderPan.detect(null, e.url) ?: pan,
                    order = order++,
                )
                val n = numbers[ei]
                when {
                    n == null && tvboxIsShare(e.url) -> {
                        shares += c
                        if (share == null) share = c
                    }
                    n == null -> if (extraKeys.add(tvboxExtraKey(e.name))) extras += c
                    else -> {
                        if (n == 0) zeroLines += TvBoxLineKey(sourceId, li)
                        largestNumber = maxOf(largestNumber, n)
                        byNo.getOrPut(n) { ArrayList() } += c
                        names += e.name
                    }
                }
            }
            val count = numbers.count { it != null }
            val q = TvBoxQuality.label(lineTier)?.takeIf { label -> !l.flag.contains(label, ignoreCase = true) }
            lines += TvBoxLineChoice(
                key = TvBoxLineKey(sourceId, li),
                source = src,
                line = li,
                label = listOfNotNull(o.siteName.trim().takeIf { it.isNotEmpty() }, l.flag.trim().ifEmpty { "线路 ${li + 1}" }, q).joinToString(" · "),
                count = count,
                tier = lineTier,
                share = share?.takeIf { count == 0 },
            )
        }
        // 复用已解析的集号，不为统计上限第二遍扫描所有线路。
        if (expected == null || expected <= 0) {
            val total = tvboxTotalEpisodes(d.remarks) ?: tvboxTotalEpisodes(d.name) ?: largestNumber.takeIf { it >= 3 }
            if (total != null) votes += total
        }
    }
    // 有正片时把第 0 集放到花絮里，保持原始播放索引；只有第 0 集时仍能从播放按钮打开。
    if (zeroLines.isNotEmpty() && byNo.keys.any { it > 0 }) {
        for (c in byNo.remove(0).orEmpty()) {
            if (extraKeys.add(tvboxExtraKey(c.name))) extras += c
        }
        for (i in lines.indices) {
            val line = lines[i]
            if (line.key in zeroLines) lines[i] = line.copy(count = line.count - 1)
        }
    }
    // 集数上限（主理人 12-02「谷雨就 30 集，怎么显示 50 多集了」）：TMDB 这一季的集数；没有就用各站写的「全30集 / 更新至第30集」里至少两家都这么写的最大那个（+2 容新集）
    val cap = expected?.takeIf { it > 0 } ?: tvboxVotedEpisodes(votes)?.let { it + 2 }
    if (cap != null) byNo.keys.filter { it > cap }.forEach { byNo.remove(it) }
    val present = byNo.keys.sorted()
    if (present.isEmpty()) return TvBoxEpisodeList(emptyList(), extras.take(MAX_EXTRAS), lines, shares)
    val unit = when {
        names.count { it.contains('期') } * 2 > names.size -> "期"
        names.count { it.contains('话') || it.contains('話') } * 2 > names.size -> "话"
        else -> "集"
    }
    val lo = if (present.first() <= 0) present.first() else 1
    val hi = present.last()
    // 集号连得上（缺的不超过有的那么多）：补齐 1…N、缺的灰掉；连不上（综艺的日期期号「20251201期」）：只列有的、用站点给的名字
    val dense = hi <= MAX_EPISODE && hi - lo + 1 <= present.size * 2 + 2
    val numbers = if (dense) (lo..hi).toList() else present
    val episodes = numbers.map { n ->
        val cands = byNo[n].orEmpty().sortedBy { it.order }
        val label = if (dense || cands.isEmpty()) {
            "第 $n $unit"
        } else {
            cands.first().name.replace(FILE_EXT, "").trim().ifEmpty { "第 $n $unit" }
        }
        TvBoxUnifiedEpisode(n, label, cands)
    }
    return TvBoxEpisodeList(episodes, extras.take(MAX_EXTRAS), lines, shares)
}

/** 各来源说这部片一共几集：备注 / 片名里的「全30集」「更新至第30集」，没写就看它自己列了几集（至少 3 集才算数）；至少两家一样的里面取最大。 */
private fun tvboxVotedEpisodes(votes: List<Int>): Int? =
    votes.groupingBy { it }.eachCount().filter { it.value >= 2 }.keys.maxOrNull()

/** 这一集只有没登的网盘有：返回那家（排第一的那条的），角标 / 点了弹它的扫码；有不用登录的线路、或者不知道登没登 = null。 */
internal fun tvboxEpisodeNeeds(e: TvBoxUnifiedEpisode, status: Map<SpiderPan, Boolean>?): SpiderPan? {
    if (status == null || e.candidates.isEmpty()) return null
    if (e.candidates.any { c -> c.pan == null || status[c.pan] != false }) return null
    return e.candidates.maxByOrNull { it.tier }?.pan
}

/** 选集下面那一句：「第 5、8 集只在百度网盘」（多家就各说一句；没有 = null）。 */
internal fun tvboxNeedsNote(needs: Map<Int, SpiderPan?>): String? {
    val by = needs.entries.filter { it.value != null }.groupBy({ it.value!! }, { it.key })
    if (by.isEmpty()) return null
    return by.entries.joinToString("；") { (p, ns) ->
        val list = ns.sorted()
        val shown = if (list.size > 6) list.take(6).joinToString("、") + " 等 ${list.size} 集" else list.joinToString("、") + " 集"
        "第 ${shown}只在${p.label}"
    }
}

/** 角标上的网盘短名。 */
internal fun tvboxPanShort(p: SpiderPan): String = when (p) {
    SpiderPan.Quark -> "夸克"
    SpiderPan.UC -> "UC"
    SpiderPan.Baidu -> "百度"
    SpiderPan.Pan115 -> "115"
    SpiderPan.Tianyi -> "天翼"
    SpiderPan.Yidong -> "移动"
    SpiderPan.Pan123 -> "123"
    SpiderPan.Thunder -> "迅雷"
    SpiderPan.GuangYa -> "光鸭"
}

private const val MAX_EPISODE = 3000
private const val MAX_EXTRAS = 40

/** 网盘线路的登录档：已登 0 → 不用网盘 1 → 不知道 2 → 没登 3。 */
internal fun tvboxLoginRank(pan: SpiderPan?, status: Map<SpiderPan, Boolean>?): Int = when {
    pan == null -> 1
    status?.get(pan) == true -> 0
    status?.get(pan) == false -> 3
    else -> 2
}

/**
 * 一集的线路按「先试哪条」排：锁定的那条最先；放不了的（[isBad]）放后面；网盘已登 → 不用网盘 → 不知道 → 没登；同档里清晰度高的先；
 * 再同档：和上一集同一条（[last]）；最后按原来的顺序。纯函数，有单测。
 */
internal fun tvboxRankCandidates(
    cands: List<TvBoxCandidate>,
    status: Map<SpiderPan, Boolean>?,
    last: TvBoxLineKey? = null,
    lock: TvBoxLineKey? = null,
    isBad: (TvBoxCandidate) -> Boolean = { false },
): List<TvBoxCandidate> = cands.sortedWith(
    compareBy<TvBoxCandidate>(
        { if (lock != null && it.key == lock) 0 else 1 },
        { if (isBad(it)) 1 else 0 },
        // 主理人 12-02：「要先检查用户登录了哪些盘，比如登录了夸克优先展示夸克的资源」——已登的网盘先，再比清晰度
        { tvboxLoginRank(it.pan, status) },
        { -it.tier },
        { if (last != null && it.key == last) 0 else 1 },
        { it.order },
    ),
)

/** 一部片的来源怎么来：打开的那个（详情缓存）+ 登记的别的来源（[TvBoxAlternatives]，最多 [MAX_ALTS] 个）。播放器和详情页共用。 */
internal object TvBoxWorks {
    const val MAX_ALTS = 12

    /** 读失败的别的来源：一分钟里不再等它（播放器换集时不要每次都卡在同一个坏站上）。 */
    private val failed = HashMap<String, Long>()

    internal fun clear() {
        failed.clear()
        clearMemo()
    }

    fun siteName(ref: TvBoxRef): String = TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == ref.site }?.name.orEmpty()

    fun origin(ref: TvBoxRef, d: TvVodDetail) = TvBoxOrigin(ref.item, d, siteName(ref))

    fun alternatives(work: TvBoxRef): List<TvBoxRef> = TvBoxAlternatives.of(work).take(MAX_ALTS)

    /** 现在手上有的：打开的那个 + 缓存里已经有的别的来源（按登记的顺序）。 */
    fun cached(work: TvBoxRef, main: TvVodDetail? = TvBoxDetails.get(work)): List<TvBoxOrigin> {
        val d = main ?: return emptyList()
        return listOf(origin(work, d)) + alternatives(work).mapNotNull { a -> TvBoxDetails.get(a)?.let { origin(a, it) } }
    }

    /** 还有没读、也不是刚失败过的别的来源。 */
    fun pending(work: TvBoxRef): List<TvBoxRef> {
        val now = com.gugugaga.core.currentTimeMillis()
        return alternatives(work).filter { a -> TvBoxDetails.get(a) == null && (failed[a.routeId]?.let { now - it > 60_000 } ?: true) }
    }

    /** 读一个别的来源的详情（进缓存）；读不到 = null，记一下一分钟里不再等它。 */
    suspend fun loadOne(a: TvBoxRef, timeoutMs: Long): TvVodDetail? {
        val d = try {
            withTimeoutOrNull(timeoutMs) { TvBoxDetails.load(a) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (d == null) failed[a.routeId] = com.gugugaga.core.currentTimeMillis() else failed.remove(a.routeId)
        return d
    }

    /** 还没读的别的来源一起去读（每个最多等 [timeoutMs]），返回读完之后手上的全部。 */
    suspend fun loadAll(work: TvBoxRef, main: TvVodDetail, timeoutMs: Long = 15_000): List<TvBoxOrigin> {
        val todo = pending(work)
        if (todo.isNotEmpty()) coroutineScope { todo.map { a -> async { loadOne(a, timeoutMs) } }.awaitAll() }
        return cached(work, main)
    }

    /** 缓存里现有的来源合成的选集（不问站点）。 */
    fun list(work: TvBoxRef): TvBoxEpisodeList = TvBoxDetails.get(work)?.let { build(cached(work.item, it), expected(work)) } ?: TvBoxEpisodeList.EMPTY

    /** 同 [list]，合成在后台线程（来源在调用的线程上取，详情缓存不跨线程读）。播放器那边用。 */
    suspend fun listAsync(work: TvBoxRef): TvBoxEpisodeList {
        val d = TvBoxDetails.get(work) ?: return TvBoxEpisodeList.EMPTY
        return buildAsync(cached(work.item, d), expected(work))
    }

    /** TMDB 确认的这一季集数（没确认 = null）。 */
    fun expected(work: TvBoxRef): Int? = TvBoxIdentities.of(work)?.episodes

    /*
     * 合成选集记住最近几次（同一批详情对象 + 同一个集数上限 = 同一个结果）：详情页、播放器起播、每 10 秒记一次看到哪、弹幕都要它，
     * 线路多的片（宝珠 63 条线路）每次重算在电视上就是一两百毫秒。
     */
    private class Memo(val routeIds: List<String>, val details: List<TvVodDetail>, val expected: Int?, val value: TvBoxEpisodeList)

    private var memos: List<Memo> = emptyList()

    private fun recall(origins: List<TvBoxOrigin>, expected: Int?): TvBoxEpisodeList? = memos.firstOrNull { m ->
        m.expected == expected && m.details.size == origins.size &&
            origins.indices.all { i -> origins[i].detail === m.details[i] && origins[i].ref.routeId == m.routeIds[i] }
    }?.value

    private fun remember(origins: List<TvBoxOrigin>, expected: Int?, value: TvBoxEpisodeList): TvBoxEpisodeList {
        memos = (listOf(Memo(origins.map { it.ref.routeId }, origins.map { it.detail }, expected, value)) + memos).take(4)
        return value
    }

    /** [buildTvBoxEpisodeList]，算过的直接给。 */
    fun build(origins: List<TvBoxOrigin>, expected: Int?): TvBoxEpisodeList =
        recall(origins, expected) ?: remember(origins, expected, buildTvBoxEpisodeList(origins, expected))

    /** [build]，没算过的放到后台线程算（播放器 / 弹幕在主线程上调，别卡住电视）。 */
    suspend fun buildAsync(origins: List<TvBoxOrigin>, expected: Int?): TvBoxEpisodeList =
        recall(origins, expected) ?: remember(origins, expected, withContext(Dispatchers.Default) { buildTvBoxEpisodeList(origins, expected) })

    internal fun clearMemo() {
        memos = emptyList()
    }
}

/** 详情页的选集：先用打开的这个来源合成，别的来源在后台读（最多 6 个），读到一个并进来一个，不挡页面。 */
@Stable
internal class TvBoxWorkState(val work: TvBoxRef, val main: TvVodDetail) {
    var origins: List<TvBoxOrigin> by mutableStateOf(TvBoxWorks.cached(work, main))
    var loading by mutableStateOf(true)
    var fetching by mutableStateOf(true)
    var list by mutableStateOf(TvBoxEpisodeList.EMPTY)
    /** 爬虫那边各家网盘登没登（TvBoxPanCenter）；问不到 = null。登好了会重问（TvBoxHub.contentTick）。 */
    var status: Map<SpiderPan, Boolean>? by mutableStateOf(null)
}

@Composable
internal fun rememberTvBoxWork(ref: TvBoxRef, d: TvVodDetail): TvBoxWorkState {
    val st = remember(ref.item, d) { TvBoxWorkState(ref.item, d) }
    // 先查登了哪些网盘（主理人 12-02）；网盘登好了（contentTick）再查一次
    LaunchedEffect(st, TvBoxHub.contentTick) { st.status = TvBoxPanCenter.status(TvBoxHub.http) }
    // 先经 TMDB 确认这部片（剧名 / 年份 / 这一季几集）：选集只排到那么多集，弹幕 / 字幕用这个剧名（TvBoxIdentity.kt）
    LaunchedEffect(st) {
        val title = TvBoxDetails.titleOf(st.work) ?: tvboxCleanTitle(st.main.name).ifEmpty { st.main.name }
        val series = st.main.lines.any { it.episodes.size > 1 } || tvboxTotalEpisodes(st.main.remarks)?.let { it > 1 } == true
        val year = st.main.year?.let { Regex("(19|20)\\d{2}").find(it)?.value?.toIntOrNull() } ?: tvboxTitleFacts(st.main.name).year
        TvBoxIdentities.resolve(st.work, title, year, series, tvboxTitleFacts(title).season.takeIf { it > 0 } ?: 1)
    }
    // 首批先显示。后续合并只取最新的一批，在后台算好才替换，方向键不用等慢站。
    LaunchedEffect(st) {
        snapshotFlow { Triple(st.origins, TvBoxWorks.expected(st.work), st.fetching) }.conflate().collect { (origins, expected, fetching) ->
            st.list = TvBoxWorks.buildAsync(origins, expected)
            st.loading = fetching
        }
    }
    LaunchedEffect(st) {
        // 用户常在前几个站刚回时就进详情，后到的来源也要补进来。每条只请求一次，不取消正在读的详情。
        val run = TvBoxSearchStore.current
        val requested = HashSet<TvBoxRef>()
        val limit = kotlinx.coroutines.sync.Semaphore(4)
        var active = 0
        snapshotFlow { run?.groupFor(st.work) }.collect { group ->
            if (group != null) registerTvBoxGroup(st.work, group)
            st.origins = TvBoxWorks.cached(st.work, st.main)
            val todo = TvBoxWorks.pending(st.work).filter { requested.add(it) }
            active += todo.size
            st.fetching = active > 0
            for (a in todo) launch {
                try {
                    val detail = limit.withPermit { TvBoxWorks.loadOne(a, 20_000) }
                    if (detail != null) st.origins = TvBoxWorks.cached(st.work, st.main)
                } finally {
                    st.fetching = --active > 0
                }
            }
        }
    }
    return st
}

/* ------------------------------------------------------------------ 详情页（电视 / 手机共用的那一半） */

/** 接着看哪一集：观看记录的集号（旧记录按线路算）在合成选集里、有资源；没有 = null。 */
internal fun tvboxResumeEpisode(list: TvBoxEpisodeList, watch: TvBoxWatch?, d: TvVodDetail): TvBoxUnifiedEpisode? {
    val w = watch ?: return null
    val n = TvBoxHistory.episodeNoOf(w, d) ?: return null
    return list.episode(n)?.takeIf { !it.missing }
}

/** 「线路：自动」那一格的字：锁了而那条线路在 = 它的说法；否则「自动」。 */
internal fun tvboxLockLabel(list: TvBoxEpisodeList, lock: TvBoxLineKey?): String = list.line(lock)?.takeIf { it.share == null }?.label ?: "自动"

/** 打开的这个来源只有网盘分享（盘搜的结果）：「播放」照旧打开分享的目录。 */
internal fun tvboxShareOnly(d: TvVodDetail): Boolean =
    d.lines.isNotEmpty() && d.lines.all { l -> l.episodes.isNotEmpty() && l.episodes.all { tvboxIsShare(it.url) } }

/** 点合成选集的第 [n] 集：线路放的时候自动挑；上次看到的位置按集号接。 */
internal fun playTvBoxEpisode(g: com.gugugaga.app.AppGraph, work: TvBoxRef, n: Int) {
    val id = work.item.episodeNo(n)
    g.nav.navigate(com.gugugaga.app.nav.Route.Play(id.routeId, startMs = TvBoxHistory.positionMs(id)))
}

/** 点指定的那一个（预告花絮）；网盘分享 = 打开分享的目录。 */
internal fun playTvBoxCandidate(g: com.gugugaga.app.AppGraph, c: TvBoxCandidate) {
    com.gugaart.tvbox.pan.PanLinks.parse(c.url)?.let { share ->
        openPanShare(g, share, g.scope)
        return
    }
    g.nav.navigate(com.gugugaga.app.nav.Route.Play(c.play.routeId, startMs = TvBoxHistory.positionMs(c.play)))
}

/** 「线路」里挑了一条：分享 = 打开目录（不锁）；别的 = 锁定它；null = 回到自动。 */
internal fun pickTvBoxLine(g: com.gugugaga.app.AppGraph, work: TvBoxRef, c: TvBoxLineChoice?) {
    val share = c?.share
    if (share != null) playTvBoxCandidate(g, share) else TvBoxHistory.setLock(work, c?.key)
}

/** 「播放 / 接着看」按钮：字和点了去哪。[canPlay] = false 时没有按钮。 */
internal class TvBoxPlayButton(val label: String, val canPlay: Boolean, val onClick: (com.gugugaga.app.AppGraph) -> Unit)

internal fun tvboxPlayButton(work: TvBoxRef, d: TvVodDetail, list: TvBoxEpisodeList, resume: TvBoxUnifiedEpisode?): TvBoxPlayButton {
    if (tvboxShareOnly(d)) {
        val share = list.shares.firstOrNull { it.source.routeId == work.item.routeId }
        return TvBoxPlayButton("播放", share != null) { g -> share?.let { playTvBoxCandidate(g, it) } }
    }
    val first = list.playable.firstOrNull()
    val label = when {
        resume != null && list.episodes.size > 1 -> "接着看 " + resume.label
        resume != null -> "接着看"
        else -> "播放"
    }
    val target = resume ?: first
    return TvBoxPlayButton(label, target != null) { g -> target?.let { playTvBoxEpisode(g, work, it.number) } }
}
