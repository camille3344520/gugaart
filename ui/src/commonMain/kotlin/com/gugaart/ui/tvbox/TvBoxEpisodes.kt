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
import com.gugaart.tvbox.TvBoxSite
import com.gugaart.tvbox.TvEpisode
import com.gugaart.tvbox.TvVodDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeoutOrNull

















data class TvBoxLineKey(val source: String, val line: Int)


data class TvBoxOrigin(val ref: TvBoxRef, val detail: TvVodDetail, val siteName: String = "")


data class TvBoxCandidate(

    val source: TvBoxRef,
    val line: Int,

    val index: Int,
    val flag: String,

    val name: String,
    val url: String,

    val tier: Int,
    val pan: SpiderPan?,
    val order: Int,
) {
    val key: TvBoxLineKey get() = TvBoxLineKey(source.routeId, line)


    val play: TvBoxRef get() = source.play(line, index)
}


data class TvBoxUnifiedEpisode(val number: Int, val label: String, val candidates: List<TvBoxCandidate>) {
    val missing: Boolean get() = candidates.isEmpty()
}


data class TvBoxLineChoice(
    val key: TvBoxLineKey,
    val source: TvBoxRef,
    val line: Int,

    val label: String,

    val count: Int,
    val tier: Int,
    val share: TvBoxCandidate? = null,
)


data class TvBoxEpisodeList(

    val episodes: List<TvBoxUnifiedEpisode>,

    val extras: List<TvBoxCandidate>,
    val lines: List<TvBoxLineChoice>,

    val shares: List<TvBoxCandidate>,
) {
    fun episode(n: Int): TvBoxUnifiedEpisode? = episodes.firstOrNull { it.number == n }


    val playable: List<TvBoxUnifiedEpisode> get() = episodes.filter { !it.missing }

    fun line(key: TvBoxLineKey?): TvBoxLineChoice? = key?.let { k -> lines.firstOrNull { it.key == k } }

    companion object {
        val EMPTY = TvBoxEpisodeList(emptyList(), emptyList(), emptyList(), emptyList())
    }
}


internal fun tvboxIsShare(url: String): Boolean = com.gugaart.tvbox.pan.PanLinks.parse(url) != null






internal fun tvboxLineNumbers(eps: List<TvEpisode>): List<Int?> {
    val regular = eps.map { !EXTRA_EPISODE.containsMatchIn(it.name) && !tvboxIsShare(it.url) }
    val single = regular.count { it } == 1
    var k = 0
    return eps.mapIndexed { i, e ->
        if (!regular[i]) return@mapIndexed null
        val n = if (single) tvboxEpisodeMarked(e.name)?.let { tvboxWithPart(it, e.name) } ?: 1 else tvboxEpisodeKey(e.name, k)
        k++
        n
    }
}

private val FILE_EXT = Regex("""\.(mp4|mkv|ts|avi|mov|flv|m2ts|webm|rmvb|wmv|mpg|mpeg|m3u8)$""", RegexOption.IGNORE_CASE)


private val FILE_SIZE = Regex("""[\[【(（]\s*[0-9]+(\.[0-9]+)?\s*(?:[KMGT]i?B|[MG])\s*[\]】)）]""", RegexOption.IGNORE_CASE)


private val FILE_TAIL = Regex("""\.(mp4|mkv|ts|avi|mov|flv|m2ts|webm|rmvb|wmv|mpg|mpeg|m3u8)(?=$|[\s\[【(（|]).*$""", RegexOption.IGNORE_CASE)


internal fun tvboxFileTitle(raw: String): String =
    raw.replace(FILE_SIZE, " ").trim().replace(FILE_TAIL, "").trim(' ', '-', '_', '·', '|', '\u3000').ifEmpty { raw.trim() }.let(::datedEpisode)

private val DATE_NAME = Regex("""^(20[0-9]{2})[-./年]?(0[1-9]|1[0-2])[-./月]?(0[1-9]|[12][0-9]|3[01])日?\s*期?\s*[（(]?\s*([上中下])?\s*[)）]?$""")


private fun datedEpisode(name: String): String =
    DATE_NAME.matchEntire(name)?.let { m -> "${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]} 期 ${m.groupValues[4]}".trim() } ?: name

private val EXTRA_NOISE = Regex("""[第集\s._\-·]""")
private val LEADING_ZEROS = Regex("""(?<![0-9])0+(?=[0-9])""")


internal fun tvboxExtraKey(name: String): String =
    name.trim().replace(FILE_EXT, "").lowercase().replace(EXTRA_NOISE, "").replace(LEADING_ZEROS, "")


fun buildTvBoxEpisodeList(origins: List<TvBoxOrigin>, expected: Int? = null): TvBoxEpisodeList {
    val byNo = HashMap<Int, MutableList<TvBoxCandidate>>()
    val extras = ArrayList<TvBoxCandidate>()
    val extraKeys = HashSet<String>()
    val shares = ArrayList<TvBoxCandidate>()
    val lines = ArrayList<TvBoxLineChoice>()
    val names = ArrayList<String>()
    val votes = ArrayList<Int>()

    val zeroLines = ArrayList<TvBoxLineKey>()
    var order = 0
    for (o in origins) {
        val d = o.detail
        val src = o.ref.item
        val sourceId = src.routeId
        var largestNumber = 0
        for ((li, l) in d.lines.withIndex()) {
            val numbers = tvboxLineNumbers(l.episodes)

            val version = tvboxVersionOf(l.flag)?.let { TvBoxQuality.tier(it) }?.takeIf { it != 1 }
            val lineTier = version ?: TvBoxQuality.tier(l.flag, d.name, d.remarks)

            val flagPan = SpiderPan.detect(l.flag)
            val pan = flagPan ?: SpiderPan.detect(null, l.episodes.firstOrNull()?.url)
            var share: TvBoxCandidate? = null
            for ((ei, e) in l.episodes.withIndex()) {
                val c = TvBoxCandidate(
                    source = src, line = li, index = ei, flag = l.flag, name = e.name, url = e.url,
                    tier = version ?: TvBoxQuality.tier(l.flag, d.name, d.remarks, e.name),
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
                        if (tvboxPlainNumber(n) == 0) zeroLines += TvBoxLineKey(sourceId, li)
                        largestNumber = maxOf(largestNumber, tvboxPlainNumber(n))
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

        if (expected == null || expected <= 0) {
            val total = tvboxTotalEpisodes(d.remarks) ?: tvboxTotalEpisodes(d.name) ?: largestNumber.takeIf { it >= 3 }
            if (total != null) votes += total
        }
    }

    if (zeroLines.isNotEmpty() && byNo.keys.any { tvboxPlainNumber(it) > 0 }) {
        for (n in byNo.keys.filter { tvboxPlainNumber(it) == 0 }.sorted()) for (c in byNo.remove(n).orEmpty()) {
            if (extraKeys.add(tvboxExtraKey(c.name))) extras += c
        }
        for (i in lines.indices) {
            val line = lines[i]
            val zero = zeroLines.count { it == line.key }
            if (zero > 0) lines[i] = line.copy(count = line.count - zero)
        }
    }

    val cap = expected?.takeIf { it > 0 } ?: tvboxVotedEpisodes(votes)?.let { it + 2 }

    val counted = byNo.keys.mapTo(HashSet(), ::tvboxPlainNumber)
    if (cap != null && counted.count { it in 1..cap } * 3 >= counted.size) byNo.keys.filter { tvboxPlainNumber(it) > cap }.forEach { byNo.remove(it) }
    val present = byNo.keys.sortedBy(::tvboxOrder)
    if (present.isEmpty()) return TvBoxEpisodeList(emptyList(), extras.take(MAX_EXTRAS), lines, shares)
    val unit = when {
        names.count { it.contains('期') } * 2 > names.size -> "期"
        names.count { it.contains('话') || it.contains('話') } * 2 > names.size -> "话"
        else -> "集"
    }

    val parts = present.groupBy(::tvboxPlainNumber)
    val plain = parts.keys.toList()
    val lo = if (plain.first() <= 0) plain.first() else 1
    val hi = plain.last()

    val whole = hi <= MAX_EPISODE && hi - lo + 1 <= plain.size * 2 + 2

    val from = if (whole) lo else plain.first().takeIf { it > 1 && unit != "期" && hi <= MAX_EPISODE && hi - it + 1 <= plain.size * 2 + 2 }
    val dense = from != null
    val numbers = if (from != null) (from..hi).flatMap { parts[it] ?: listOf(it) } else present
    val episodes = numbers.map { n ->
        val cands = byNo[n].orEmpty().sortedBy { it.order }
        val no = tvboxPlainNumber(n)

        val marked = cands.firstOrNull { tvboxPartWritten(it.name, no) != null }
        val part = tvboxPartOf(n).takeIf { it > 0 } ?: 0.takeIf { marked != null || parts[no].orEmpty().size > 1 }
        val numbered = tvboxNumberLabel(n, unit, part)
        val own = (marked ?: cands.firstOrNull())?.name.orEmpty()

        val shown = tvboxFileTitle(own)
        val label = if (whole || own.isEmpty() || SXE_NAME.containsMatchIn(shown) && !HAN.containsMatchIn(shown)) {
            numbered
        } else {
            shown.takeIf { t -> t.isNotEmpty() && !(dense && t.all { it.isDigit() }) } ?: numbered
        }
        TvBoxUnifiedEpisode(n, label, cands)
    }
    return TvBoxEpisodeList(episodes, extras.take(MAX_EXTRAS), lines, shares)
}


private fun tvboxVotedEpisodes(votes: List<Int>): Int? =
    votes.groupingBy { it }.eachCount().filter { it.value >= 2 }.keys.maxOrNull()


internal fun tvboxEpisodeNeeds(e: TvBoxUnifiedEpisode, status: Map<SpiderPan, Boolean>?): SpiderPan? {
    if (status == null || e.candidates.isEmpty()) return null
    if (e.candidates.any { c -> c.pan == null || status[c.pan] != false }) return null
    return e.candidates.maxByOrNull { it.tier }?.pan
}


internal fun tvboxNeedsNote(needs: Map<Int, SpiderPan?>): String? {
    val by = needs.entries.filter { it.value != null }.groupBy({ it.value!! }, { it.key })
    if (by.isEmpty()) return null
    return by.entries.joinToString("；") { (p, ns) ->

        val list = ns.sortedBy(::tvboxOrder).map { n -> tvboxNumberLabel(n).removePrefix("第 ").replace(" 集", "") }
        val shown = if (list.size > 6) list.take(6).joinToString("、") + " 等 ${list.size} 集" else list.joinToString("、") + " 集"
        "第 ${shown}需登录${p.label}"
    }
}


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


private val SXE_NAME = Regex("""(?i)(?<![a-z])(?:S\d{1,2}\s*)?E[P]?\.?\s*\d{1,4}(?![0-9])""")
private val HAN = Regex("[\u4e00-\u9fa5]")

private const val MAX_EPISODE = 3000
private const val MAX_EXTRAS = 40


internal fun tvboxLoginRank(pan: SpiderPan?, status: Map<SpiderPan, Boolean>?): Int = when {
    pan == null -> 1
    status?.get(pan) == true -> 0
    status?.get(pan) == false -> 3
    else -> 2
}






internal fun tvboxRankCandidates(
    cands: List<TvBoxCandidate>,
    status: Map<SpiderPan, Boolean>?,
    last: TvBoxLineKey? = null,
    lock: TvBoxLineKey? = null,
    again: (TvBoxCandidate) -> Boolean = TvBoxHistory::playedLast,
    isBad: (TvBoxCandidate) -> Boolean = { false },
): List<TvBoxCandidate> {
    val resumed = cands.firstOrNull { tvboxLoginRank(it.pan, status) < 3 && again(it) }
    return cands.map { it to tvboxChineseSubs(it.flag, it.name) }.sortedWith(
        compareBy<Pair<TvBoxCandidate, Boolean?>>(
            { (c) -> if (lock != null && c.key == lock) 0 else 1 },
            { (c) -> if (isBad(c)) 1 else 0 },
            { (c) -> if (c === resumed && !isBad(c)) 0 else 1 },

            { (c) -> tvboxLoginRank(c.pan, status) },

            { (_, subs) -> if (subs == false) 1 else 0 },
            { (c) -> -c.tier },
            { (c) -> if (last != null && c.key == last) 0 else 1 },
            { (_, subs) -> if (subs == true) 0 else 1 },
            { (c) -> c.order },
        ),
    ).map { it.first }
}


internal object TvBoxWorks {
    const val MAX_ALTS = 12


    private val failed = HashMap<String, Long>()

    internal fun clear() {
        failed.clear()
        clearMemo()
    }


    fun siteOf(ref: TvBoxRef): TvBoxSite? = TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == ref.site }


    fun siteName(ref: TvBoxRef): String {
        val config = TvBoxHub.config(ref.sub) ?: return ""
        return config.sites.firstOrNull { it.key == ref.site }?.name?.takeIf { it.isNotBlank() }?.let { TvBoxNames.of(config).display(it) }.orEmpty()
    }

    fun origin(ref: TvBoxRef, d: TvVodDetail) = TvBoxOrigin(ref.item, d, siteName(ref))

    fun alternatives(work: TvBoxRef): List<TvBoxRef> = TvBoxAlternatives.of(work).take(MAX_ALTS)


    fun cached(work: TvBoxRef, main: TvVodDetail? = TvBoxDetails.get(work)): List<TvBoxOrigin> =
        listOfNotNull(main?.let { origin(work, it) }) + alternatives(work).mapNotNull { a -> TvBoxDetails.get(a)?.let { origin(a, it) } }


    fun pending(work: TvBoxRef): List<TvBoxRef> {
        val now = com.gugugaga.core.currentTimeMillis()
        return alternatives(work).filter { a -> TvBoxDetails.get(a) == null && (failed[a.routeId]?.let { now - it > 60_000 } ?: true) }
    }





    suspend fun loadOne(a: TvBoxRef, timeoutMs: Long, limit: Int = MAX_ALTS): TvVodDetail? {
        TvBoxDetails.get(a)?.let { return it }
        val key = a.routeId
        val before = failed[key]
        val leave = takeTurn(limit)
        try {

            TvBoxDetails.get(a)?.let { return it }
            if (failed[key] != before) return null
            return coroutineScope {
                val slow = launch {
                    delay(SLOW_MS)
                    while (!playing()) delay(TURN_MS)
                    leave()
                }
                ask(a, timeoutMs).also { slow.cancel() }
            }
        } finally {
            leave()
        }
    }

    private suspend fun ask(a: TvBoxRef, timeoutMs: Long): TvVodDetail? {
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


    private val asking = MutableStateFlow(0)


    private const val SLOW_MS = 3_000L


    private const val TURN_MS = 500L


    private fun playing(): Boolean {
        val trying = TvBoxTries.now
        if (trying?.resolving == true) return false
        val id = trying?.takeIf { com.gugugaga.core.currentTimeMillis() - it.startedAtMs < 60_000 }?.itemId ?: TvBoxHistory.beating() ?: return false
        return TvBoxPlaying.of(id) != null
    }






    private suspend fun takeTurn(limit: Int): () -> Unit {
        while (true) {
            val n = asking.value
            if (n < (if (playing()) 1 else limit)) {
                if (asking.compareAndSet(n, n + 1)) break
                continue
            }

            withTimeoutOrNull(TURN_MS) { asking.first { it < n } }
        }
        val holding = MutableStateFlow(true)
        return { if (holding.compareAndSet(expect = true, update = false)) asking.update { it - 1 } }
    }


    fun list(work: TvBoxRef): TvBoxEpisodeList {
        val origins = cached(work.item)
        return if (origins.isEmpty()) TvBoxEpisodeList.EMPTY else build(origins, expected(work))
    }


    suspend fun listAsync(work: TvBoxRef): TvBoxEpisodeList {
        val origins = cached(work.item)
        return if (origins.isEmpty()) TvBoxEpisodeList.EMPTY else buildAsync(origins, expected(work))
    }


    fun expected(work: TvBoxRef): Int? = TvBoxIdentities.of(work)?.episodes





    private class Memo(val routeIds: List<String>, val details: List<TvVodDetail>, val expected: Int?, val value: TvBoxEpisodeList)

    private var memos: List<Memo> = emptyList()

    internal fun recall(origins: List<TvBoxOrigin>, expected: Int?): TvBoxEpisodeList? = memos.firstOrNull { m ->
        m.expected == expected && m.details.size == origins.size &&
            origins.indices.all { i -> origins[i].detail === m.details[i] && origins[i].ref.routeId == m.routeIds[i] }
    }?.value

    private fun remember(origins: List<TvBoxOrigin>, expected: Int?, value: TvBoxEpisodeList): TvBoxEpisodeList {
        memos = (listOf(Memo(origins.map { it.ref.routeId }, origins.map { it.detail }, expected, value)) + memos).take(4)
        return value
    }


    fun build(origins: List<TvBoxOrigin>, expected: Int?): TvBoxEpisodeList =
        recall(origins, expected) ?: remember(origins, expected, buildTvBoxEpisodeList(origins, expected))


    suspend fun buildAsync(origins: List<TvBoxOrigin>, expected: Int?): TvBoxEpisodeList =
        recall(origins, expected) ?: remember(origins, expected, withContext(Dispatchers.Default) { buildTvBoxEpisodeList(origins, expected) })

    internal fun clearMemo() {
        memos = emptyList()
    }
}


@Stable
internal class TvBoxWorkState(val work: TvBoxRef, val main: TvVodDetail) {
    var origins: List<TvBoxOrigin> by mutableStateOf(TvBoxWorks.cached(work, main))
    var loading by mutableStateOf(true)
    var fetching by mutableStateOf(true)

    var list by mutableStateOf(TvBoxWorks.recall(origins, TvBoxWorks.expected(work)) ?: TvBoxEpisodeList.EMPTY)

    var status: Map<SpiderPan, Boolean>? by mutableStateOf(null)
}

@Composable
internal fun rememberTvBoxWork(ref: TvBoxRef, d: TvVodDetail): TvBoxWorkState {
    val st = remember(ref.item, d) { TvBoxWorkState(ref.item, d) }

    LaunchedEffect(st, TvBoxHub.contentTick) { st.status = TvBoxPanCenter.status(TvBoxHub.http) }

    LaunchedEffect(st) {
        val title = TvBoxDetails.titleOf(st.work) ?: tvboxCleanTitle(st.main.name).ifEmpty { st.main.name }
        val series = tvboxSeriesLike(st.main)
        val year = st.main.year?.let { Regex("(19|20)\\d{2}").find(it)?.value?.toIntOrNull() } ?: tvboxTitleFacts(st.main.name).year
        TvBoxIdentities.resolve(st.work, title, year, series, tvboxSeasonIn(title, st.main.name))
    }

    LaunchedEffect(st) {
        snapshotFlow { Triple(st.origins, TvBoxWorks.expected(st.work), st.fetching) }.conflate().collect { (origins, expected, fetching) ->
            st.list = TvBoxWorks.buildAsync(origins, expected)
            st.loading = fetching
        }
    }
    LaunchedEffect(st) {

        val run = TvBoxSearchStore.current
        val requested = HashSet<TvBoxRef>()
        var active = 0
        snapshotFlow { run?.groupFor(st.work) }.collect { group ->
            if (group != null) registerTvBoxGroup(st.work, group)
            st.origins = TvBoxWorks.cached(st.work, st.main)
            val todo = TvBoxWorks.pending(st.work).filter { requested.add(it) }
            active += todo.size
            st.fetching = active > 0
            for (a in todo) launch {
                try {
                    if (TvBoxWorks.loadOne(a, 20_000, limit = 4) != null) st.origins = TvBoxWorks.cached(st.work, st.main)
                } finally {
                    st.fetching = --active > 0
                }
            }
        }
    }
    return st
}







internal fun tvboxResumeEpisode(list: TvBoxEpisodeList, watch: TvBoxWatch?, d: TvVodDetail): TvBoxUnifiedEpisode? {
    val w = watch ?: return null
    val n = TvBoxHistory.episodeNoOf(w, d) ?: return null
    if (w.done) {
        list.playable.firstOrNull { tvboxOrder(it.number) > tvboxOrder(n) }?.let { return it }
        if (list.episodes.size <= 1) return null
    }
    return list.episode(n)?.takeIf { !it.missing }
}


internal fun tvboxLockLabel(list: TvBoxEpisodeList, lock: TvBoxLineKey?): String = list.line(lock)?.takeIf { it.share == null }?.label ?: "自动"


internal fun tvboxShareOnly(d: TvVodDetail): Boolean =
    d.lines.isNotEmpty() && d.lines.all { l -> l.episodes.isNotEmpty() && l.episodes.all { tvboxIsShare(it.url) } }


internal fun playTvBoxEpisode(g: com.gugugaga.app.AppGraph, work: TvBoxRef, n: Int) {
    val id = work.item.episodeNo(n)
    g.nav.navigate(com.gugugaga.app.nav.Route.Play(id.routeId, startMs = TvBoxHistory.positionMs(id)))
}


internal fun playTvBoxCandidate(g: com.gugugaga.app.AppGraph, c: TvBoxCandidate) {
    com.gugaart.tvbox.pan.PanLinks.parse(c.url)?.let { share ->
        openPanShare(g, share, g.scope)
        return
    }
    g.nav.navigate(com.gugugaga.app.nav.Route.Play(c.play.routeId, startMs = TvBoxHistory.positionMs(c.play)))
}


internal fun pickTvBoxLine(g: com.gugugaga.app.AppGraph, work: TvBoxRef, c: TvBoxLineChoice?) {
    val share = c?.share
    if (share != null) playTvBoxCandidate(g, share) else TvBoxHistory.setLock(work, c?.key)
}


internal fun tvboxStartsLate(list: TvBoxEpisodeList): Boolean {
    val first = list.playable.firstOrNull() ?: return false
    return list.episodes.size > 1 && tvboxPlainNumber(first.number) in 2..MAX_EPISODE && !ISSUE_LABEL.containsMatchIn(first.label)
}


private val ISSUE_LABEL = Regex("""期|(19|20)\d{2}\D?\d{2}\D?\d{2}""")


@Composable
internal fun rememberTvBoxLateStart(work: TvBoxWorkState?, resume: TvBoxUnifiedEpisode?): Boolean {
    val late = work != null && work.fetching && resume == null && tvboxStartsLate(work.list)
    var patient by remember(work) { mutableStateOf(true) }
    if (late && patient) LaunchedEffect(work) {
        kotlinx.coroutines.delay(LATE_START_MS)
        patient = false
    }
    return late && patient
}

private const val LATE_START_MS = 12_000L


internal class TvBoxPlayButton(val label: String, val canPlay: Boolean, val onClick: (com.gugugaga.app.AppGraph) -> Unit)

internal fun tvboxPlayButton(work: TvBoxRef, d: TvVodDetail, list: TvBoxEpisodeList, resume: TvBoxUnifiedEpisode?): TvBoxPlayButton {
    if (tvboxShareOnly(d)) {
        val share = list.shares.firstOrNull { it.source.routeId == work.item.routeId }
        return TvBoxPlayButton("播放", share != null) { g -> share?.let { playTvBoxCandidate(g, it) } }
    }
    val first = list.playable.firstOrNull()
    val label = when {
        resume != null && list.episodes.size > 1 -> "续看 " + resume.label
        resume != null -> "续看"

        first != null && tvboxStartsLate(list) -> "播放 " + first.label
        else -> "播放"
    }
    val target = resume ?: first
    return TvBoxPlayButton(label, target != null) { g -> target?.let { playTvBoxEpisode(g, work, it.number) } }
}
