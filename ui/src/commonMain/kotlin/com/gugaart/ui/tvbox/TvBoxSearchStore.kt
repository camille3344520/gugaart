package com.gugaart.ui.tvbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxQuality
import com.gugaart.tvbox.TvBoxSite
import com.gugaart.tvbox.TvBoxSiteKind
import com.gugaart.tvbox.TvBoxSource
import com.gugaart.tvbox.TvBoxSpiders
import com.gugaart.tvbox.TvVod
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

























const val TVBOX_SEARCH_TIMEOUT_MS = 20_000L


private const val HTTP_SEARCHES = 6






internal suspend fun tvboxSearchSites(
    sites: List<Pair<TvBoxSite, TvBoxSource?>>,
    keyword: String,
    timeoutMs: Long,
    onSite: suspend (TvBoxSite, List<TvVod>?) -> Unit,
) {
    val httpGate = Semaphore(HTTP_SEARCHES)
    val jarGate = Semaphore(TvBoxSpiders.MAX_CONCURRENT_SEARCHES)
    coroutineScope {
        for ((site, source) in sites) launch {
            val gate = if (site.kind == TvBoxSiteKind.SpiderJar) jarGate else httpGate
            val list = gate.withPermit {
                try {
                    source?.searchWithin(keyword, timeoutMs)?.list
                } catch (e: CancellationException) {

                    currentCoroutineContext().ensureActive()
                    null
                } catch (_: Exception) {
                    null
                }
            }
            onSite(site, list)
        }
    }
}







private fun keyWords(vararg stems: String): Regex = Regex(
    stems.joinToString("|") { s -> "(?:${s.first().uppercaseChar()}|(?<![A-Za-z])${s.first()})(?i:${s.drop(1)})" },
)


private val NOT_FILM_KEY = keyWords("music", "ktv", "book", "tingshu", "novel", "comic", "live", "sport", "children", "kid", "push", "webdav", "fake")


private val NOT_FILM_NAME = Regex(
    """音乐|歌|听书|有声|小说|评书|漫画|直播|虎牙|斗鱼|体育|赛事|(?<![全环星地寰月])球|少儿|儿童|幼儿|推送|占位|公告|通知|ktv|webdav""",
    RegexOption.IGNORE_CASE,
)


internal fun tvboxFilmSearchSite(site: TvBoxSite): Boolean {
    val s = site.key + " " + site.name
    return !NOT_FILM_KEY.containsMatchIn(s) && !NOT_FILM_NAME.containsMatchIn(s)
}


internal enum class TvBoxSearchRole {

    Film,


    Netdisk,


    Backup,
}

private val BACKUP_SITE_KEY = keyWords("bili", "duanju", "manju", "douyin", "kuaishou", "youtube")
private val BACKUP_SITE_NAME = Regex("""哔哩|b站|短剧|漫剧|抖音|快手""", RegexOption.IGNORE_CASE)
private val NETDISK_SITE_KEY = keyWords("pan", "quark", "baidu", "aliyun", "alipan")
private val NETDISK_SITE_NAME = Regex("""盘|夸克|百度|阿里|天翼|(?<![A-Za-z])UC(?![A-Za-z])""")


internal fun tvboxSearchRole(site: TvBoxSite): TvBoxSearchRole {
    val s = site.key + " " + site.name
    return when {
        BACKUP_SITE_KEY.containsMatchIn(s) || BACKUP_SITE_NAME.containsMatchIn(s) -> TvBoxSearchRole.Backup
        site.kind == TvBoxSiteKind.PanSearch || NETDISK_SITE_KEY.containsMatchIn(s) || NETDISK_SITE_NAME.containsMatchIn(s) -> TvBoxSearchRole.Netdisk
        else -> TvBoxSearchRole.Film
    }
}


private val NETDISK_TEXT = Regex("""夸克|百度|阿里|天翼|网盘|云盘|(?i:quark|baidu|aliyun|alipan)|(?<![A-Za-z])UC(?![A-Za-z])|(?<![0-9])115(?![0-9])""")







data class TvBoxGroup(
    val id: String,

    val name: String,
    val year: Int?,
    val members: List<TvVod>,
    val sources: Int,

    val picVod: TvVod?,

    val exact: Boolean,

    val first: Int,

    val merged: Boolean,

    val tier: Int = 1,

    val low: Boolean = false,
) {
    val best: TvVod get() = members.first()


    fun note(siteName: (String) -> String?): String =
        listOfNotNull(
            if (sources > 1) "$sources 个源" else siteName(best.siteKey),
            TvBoxQuality.label(tier)?.takeIf { tier >= 3 },
            year?.toString(),
        ).joinToString(" · ")
}


internal data class TvBoxHit(
    val vod: TvVod,
    val siteOrder: Int,
    val seq: Int,
    val role: TvBoxSearchRole = TvBoxSearchRole.Film,
) {

    internal var memo: Pair<String, TvBoxEntry>? = null
}





internal data class TvBoxHitFacts(val key: String, val season: Int, val year: Int?, val title: String = key, val clip: Boolean = false)


internal class TvBoxQuery(val raw: String) {
    val season: Int
    val key: String
    val words: List<String>

    init {
        val f = tvboxTitleFacts(raw.trim())
        var title = f.title
        val tail = TRAILING_YEAR.find(title)
        if (tail != null && tail.range.first > 0) title = title.substring(0, tail.range.first)
        season = f.season
        key = tvboxTitleKey(title)
        words = title.split(SPACES).filterNot { YEAR_ONLY.matches(it) }.map(::tvboxTitleKey).filter { it.isNotEmpty() }
    }
}

private val YEAR_IN = Regex("""(?<![0-9])((?:19|20)\d{2})(?![0-9])""")
private val YEAR_ONLY = Regex("""(?:19|20)\d{2}""")
private val SPACES = Regex("""\s+""")
private val TRAILING_YEAR = Regex("""[\s._·-]+((?:19|20)\d{2})$""")


private val TRAILING_ALL = Regex("""[\s.·_-]*(?:全集|全剧集|合集)$""")


private val SEASON_TEXT = Regex("""第\s*[0-9一二三四五六七八九十]+\s*[季部]|(?i)\bS\d{1,2}\b""")


internal fun tvboxTitleKey(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }



private const val CLIP_WORDS = """解说|混剪|一口气|速看|速览|分钟看|分钟讲|带你看|吐槽|盘点|解读|影评|剧评|预告|花絮|片花|彩蛋|名场面|二创|鬼畜|精剪|reaction"""


private val CLIP = Regex("""(?<![含附带加+＋])(?:$CLIP_WORDS)|(?<![A-Za-z])(?:cut|mv|ost)(?![A-Za-z])""", RegexOption.IGNORE_CASE)


private val CLIP_TAG = Regex("""(?:$CLIP_WORDS|cut|mv|ost)\S{0,3}""", RegexOption.IGNORE_CASE)
private val BRACKETED = Regex("""【[^】]*】|\[[^\]]*]|[（(][^）)]*[）)]""")


internal fun tvboxIsClip(name: String): Boolean {
    if (CLIP.containsMatchIn(name.replace(BRACKETED, " "))) return true
    return BRACKETED.findAll(name).any { CLIP_TAG.matches(it.value.substring(1, it.value.length - 1).trim()) }
}




private val LEAD_KIND = Regex("""^\s*(?:电视剧|连续剧|网剧|剧集|国剧|美剧|英剧|韩剧|日剧|泰剧|港剧|台剧|短剧|电影|动漫|动画片|动画|日漫|国漫|番剧|新番|综艺|纪录片)\s*[:：·\-]?\s*(?=[《「『【\[])""")


private val REQUEST = Regex("""^\s*(?:求片|求资源|求)""")

private val LEAD_TAG = Regex("""^\s*(?:【([^】]*)】|\[([^\]]*)]|《([^》]*)》|「([^」]*)」|『([^』]*)』)""")


private val ALIAS_AFTER = Regex("""^\s*[/／]""")


private const val ANCHOR_SEPARATORS = " \t.·・-_|/:：,，、~～—!！?？+"





private val ANCHOR_TAIL = Regex(
    "^(?:" +
        """[(\[（【《{「『<]|(?:19|20)\d{2}(?![0-9])|\d+\s*[-~～至到]\s*\d+|\d+\s*[集话話期]|""" +
        """更新|更至|更\s*\d|全\s*\d|全\s*[集剧话話期季]|全[一二三四五六七八九十百]+[集话話期]|共\s*\d|""" +
        """第\s*[0-9一二三四五六七八九十百零]+\s*[集话話期季部]|已完结|完结|已完|连载|超前|抢先|点播|""" +
        """4k|8k|2160p|1080[pi]|720p|uhd|hdr|edr|hq|\d{2}帧|\d{2}\s*fps|10bit|高码|杜比|dolby|臻彩|真彩|蓝光|原画|超清|高清|""" +
        """国语|粤语|国粤|中字|双语|中英|英语|日语|韩语|内封|内嵌|无删|未删|删减|完整版|加长|导演|正片|无广告|""" +
        """web-?dl|webrip|(?:web|bd|hd|ts|tc)(?![a-z])|mp4|mkv|合集|全集|全剧集|附|含""" +
        ")",
    RegexOption.IGNORE_CASE,
)







internal fun tvboxAnchorTitle(name: String, queryKey: String): String? {
    if (queryKey.isEmpty()) return null

    var head = LEAD_KIND.replace(name.trim(), "")
    repeat(4) {
        val m = LEAD_TAG.find(head) ?: return@repeat
        val quote = m.groups[3] != null || m.groups[4] != null || m.groups[5] != null
        val inner = (1..5).firstNotNullOfOrNull { m.groups[it]?.value }.orEmpty()
        val rest = head.substring(m.range.last + 1)
        head = if (quote || tvboxTitleKey(inner).contains(queryKey)) inner + rest else rest
    }
    var i = 0
    var k = 0
    while (k < queryKey.length && i < head.length) {
        val c = head[i]
        if (c.isLetterOrDigit()) {
            if (c.lowercaseChar() != queryKey[k]) return null
            k++
        }
        i++
    }
    if (k < queryKey.length) return null
    val after = head.substring(i).trimStart { it.isWhitespace() || it in ANCHOR_SEPARATORS }

    if (after.isNotEmpty() && !ANCHOR_TAIL.containsMatchIn(after) && !ALIAS_AFTER.containsMatchIn(head.substring(i))) return null
    return head.substring(0, i).trim().trim { !it.isLetterOrDigit() }.ifEmpty { null }
}


private val FIELD = Regex(
    "(?:中国)?(?:大陆|内地|香港|台湾|国产|港台|欧美|美国|英国|韩国|日本|泰国|法国|德国|印度|海外)|" +
        "(?:国产|国|港|台|美|英|韩|日|泰)剧|电视剧|连续剧|网剧|短剧|电影|动漫|动画|番剧|综艺|纪录片|剧集|(?:19|20)\\d{2}",
)





internal fun tvboxFieldTitle(name: String, queryKey: String): String? {
    if (queryKey.isEmpty()) return null
    val cells = name.trim().split(SPACES)
    val lead = cells.takeWhile { FIELD.matches(it) }.size
    if (lead == 0) return null
    var key = ""
    for (i in lead until cells.size) {
        key += tvboxTitleKey(cells[i])
        if (key == queryKey) return cells.subList(lead, i + 1).joinToString(" ").trim { !it.isLetterOrDigit() }
        if (!queryKey.startsWith(key)) return null
    }
    return null
}







internal fun tvboxHitFacts(v: TvVod, query: String = ""): TvBoxHitFacts = tvboxHitFacts(v, TvBoxQuery(query))

internal fun tvboxHitFacts(v: TvVod, q: TvBoxQuery): TvBoxHitFacts {
    val f = tvboxTitleFacts(v.name)
    val listYear = v.year?.let { YEAR_IN.find(it)?.groupValues?.get(1)?.toIntOrNull() }
    if (tvboxIsClip(v.name)) {

        val key = tvboxTitleKey(v.name).ifEmpty { v.name.trim() }
        return TvBoxHitFacts(key, f.season, listYear ?: f.year, v.name.trim(), clip = true)
    }
    val anchored = tvboxAnchorTitle(v.name, q.key) ?: tvboxFieldTitle(v.name, q.key)
    var nameYear: Int? = null
    val title: String
    if (anchored != null) {
        title = anchored
    } else {
        var t = f.title
        val tail = TRAILING_YEAR.find(t)
        if (tail != null && tail.range.first > 0) {
            nameYear = tail.groupValues[1].toInt()
            t = t.substring(0, tail.range.first)
        }
        title = t.replace(TRAILING_ALL, "").ifEmpty { t }
    }
    if (nameYear == null) nameYear = f.year?.takeIf { y -> !title.contains(y.toString()) }
    val key = tvboxTitleKey(title).ifEmpty { tvboxTitleKey(v.name) }.ifEmpty { v.name.trim() }
    var shown = title.trim().ifEmpty { v.name.trim() }
    if (f.season != 1) SEASON_TEXT.find(v.name)?.value?.let { s -> if (!shown.contains(s)) shown = "$shown $s" }
    return TvBoxHitFacts(key, f.season, listYear ?: nameYear, shown)
}


internal class TvBoxEntry(val hit: TvBoxHit, val facts: TvBoxHitFacts, val tier: Int, val netdisk: Boolean, val relevant: Boolean) {
    val backup: Boolean get() = hit.role == TvBoxSearchRole.Backup
}

private fun TvBoxHit.entry(q: TvBoxQuery): TvBoxEntry {
    memo?.let { (raw, e) -> if (raw == q.raw) return e }
    val v = vod
    val facts = tvboxHitFacts(v, q)
    val relevant = v.id.startsWith("msearch:") ||
        !(REQUEST.containsMatchIn(v.name) && !q.raw.trim().startsWith("求")) && (if (facts.clip) tvboxTitleKey(v.name) else facts.key).let { k -> q.words.all { it in k } }
    val netdisk = role == TvBoxSearchRole.Netdisk || v.isFolder || v.id.startsWith("ps:") || tvboxFieldTitle(v.name, q.key) != null || NETDISK_TEXT.containsMatchIn(v.name + " " + v.remarks.orEmpty())
    return TvBoxEntry(this, facts, TvBoxQuality.tier(v.name, v.remarks), netdisk, relevant).also { memo = q.raw to it }
}




private val PICK = compareBy<TvBoxEntry>(
    { if (it.backup) 1 else 0 },


    { if (it.netdisk) 1 else 0 },
    { -it.tier },
    { if (it.facts.year != null) 0 else 1 },
    { if (it.hit.vod.pic.isNullOrBlank()) 1 else 0 },
    { it.hit.seq },
    { it.hit.siteOrder },
)


private val CARD_ORDER = compareBy<TvBoxGroup> { it.low }
    .thenByDescending { it.exact }
    .thenByDescending { it.tier }
    .thenByDescending { it.sources }
    .thenBy { it.first }





internal fun tvboxGroupHits(query: String, hits: List<TvBoxHit>): List<TvBoxGroup> {
    val q = TvBoxQuery(query)
    val out = ArrayList<TvBoxGroup>()
    val entries = hits.sortedBy { it.seq }.map { it.entry(q) }
    val anyRelevant = entries.any { it.relevant && !it.hit.vod.id.startsWith("msearch:") }

    val buckets = LinkedHashMap<String, MutableList<TvBoxEntry>>()
    for (e in entries) {
        if (anyRelevant && !e.relevant) continue
        val h = e.hit
        val v = h.vod

        if (v.isAction || v.isFolder && (q.key.isEmpty() || e.facts.key != q.key) || v.id.startsWith("msearch:")) {
            out += TvBoxGroup(
                id = "x:${v.siteKey}|${v.id}", name = v.name, year = null, members = listOf(v), sources = 1,
                picVod = v.takeIf { !it.pic.isNullOrBlank() }, exact = false, first = h.seq, merged = false,
                tier = e.tier, low = e.backup,
            )
            continue
        }
        val f = e.facts
        buckets.getOrPut((if (f.clip) "clip|" else "") + f.key + "#" + f.season) { ArrayList() } += e
    }
    for (list in buckets.values) {
        val f0 = list.first().facts
        val exact = !f0.clip && q.key.isNotEmpty() && f0.key == q.key && f0.season == q.season
        val years = list.mapNotNull { it.facts.year }.distinct()
        if (years.size <= 1) {
            out += group(years.firstOrNull(), list, exact)
        } else {


            val count = years.associateWith { y -> list.count { it.facts.year == y } }
            val clusters = ArrayList<MutableList<Int>>()
            for (y in years.sortedByDescending { count[it] }) {
                clusters.firstOrNull { c -> c.any { kotlin.math.abs(it - y) <= 1 } }?.add(y) ?: clusters.add(mutableListOf(y))
            }
            val biggest = clusters.maxByOrNull { c -> c.sumOf { count[it] ?: 0 } }
            val unknown = list.filter { it.facts.year == null }
            for (c in clusters) {
                out += group(c.first(), list.filter { it.facts.year in c } + if (c === biggest) unknown else emptyList(), exact)
            }
        }
    }
    return out.sortedWith(CARD_ORDER)
}





internal fun tvboxSearchParts(groups: List<TvBoxGroup>): Pair<List<TvBoxGroup>, List<TvBoxGroup>> =
    if (groups.any { it.exact && !it.low }) groups.partition { !it.low } else groups to emptyList()

private fun group(year: Int?, entries: List<TvBoxEntry>, exact: Boolean): TvBoxGroup {
    val sorted = entries.sortedWith(PICK)
    val first = entries.minBy { it.hit.seq }.hit
    val top = sorted.first()
    return TvBoxGroup(
        id = "g:${first.vod.siteKey}|${first.vod.id}",
        name = top.facts.title,
        year = year,
        members = sorted.map { it.hit.vod },
        sources = sorted.map { it.hit.vod.siteKey }.distinct().size,


        picVod = sorted.filter { !it.hit.vod.pic.isNullOrBlank() && it.hit.role == TvBoxSearchRole.Film && (!it.netdisk || it.hit.vod.isFolder) }
            .minByOrNull { if (it.hit.vod.isFolder) 2 else if (it.facts.year != null) 0 else 1 }?.hit?.vod,
        exact = exact,
        first = first.seq,
        merged = true,

        tier = entries.filter { !it.backup }.maxOfOrNull { it.tier } ?: top.tier,

        low = top.facts.clip || top.backup,
    )
}





internal fun tvboxStableOrder(shown: List<String>, sorted: List<String>, frozen: Boolean): List<String> {
    if (!frozen || shown.isEmpty()) return sorted
    val now = sorted.toHashSet()
    val kept = shown.filter { it in now }
    val keptSet = kept.toHashSet()
    return kept + sorted.filter { it !in keptSet }
}




class TvBoxSearchRun internal constructor(
    val subId: String,
    val query: String,
    val sites: List<TvBoxSite>,
    internal val startedAt: Long,
) {
    val total: Int get() = sites.size


    var done by mutableIntStateOf(0)
        private set


    var groups by mutableStateOf<List<TvBoxGroup>>(emptyList())
        private set

    val finished: Boolean get() = done >= total


    var browsing by mutableStateOf(false)


    var focusId: String? = null


    var scrollIndex = 0
    var scrollOffset = 0

    internal var job: Job? = null


    internal var quiet = false
    internal var opened: TvBoxRef? = null


    internal fun groupFor(work: TvBoxRef): TvBoxGroup? {
        if (opened != work || work.sub != subId) return null
        return groups.firstOrNull { group -> group.members.any { it.siteKey == work.site && it.id == work.vod } }
    }
    private val answered = HashSet<String>()
    private val failed = HashSet<String>()
    var failedCount by mutableIntStateOf(0)
        private set
    private val hits = ArrayList<TvBoxHit>()
    private var seq = 0
    private var shown: List<String> = emptyList()


    internal fun pending(retryFailures: Boolean): List<TvBoxSite> {
        if (retryFailures) {
            failed.clear()
            failedCount = 0
            done = answered.size
        }
        return sites.filter { it.key !in answered && it.key !in failed }
    }


    internal fun accept(site: TvBoxSite, list: List<TvVod>?) {
        if (site.key in answered || site.key in failed) return
        if (list == null) {
            failed += site.key
            failedCount = failed.size
            done = answered.size + failed.size
            return
        }
        val order = sites.indexOfFirst { it.key == site.key }.coerceAtLeast(0)
        val seen = HashSet<String>()
        val fresh = list
            .map { v -> if (v.siteKey.isEmpty()) v.copy(siteKey = site.key) else v }
            .filter { seen.add(it.siteKey + "|" + it.id) }
        answered += site.key
        val role = tvboxSearchRole(site)
        for (v in fresh) hits += TvBoxHit(v, order, seq++, role)
        if (fresh.isNotEmpty()) groups = tvboxGroupHits(query, hits)
        done = answered.size + failed.size
    }


    fun ordered(frozen: Boolean): List<TvBoxGroup> {
        val all = groups
        val order = tvboxStableOrder(shown, all.map { it.id }, frozen)
        shown = order
        val byId = all.associateBy { it.id }
        return order.mapNotNull { byId[it] }
    }
}


object TvBoxSearchStore {

    const val FRESH_MS = 10 * 60_000L


    private const val KEEP = 8

    internal var siteTimeoutMs = TVBOX_SEARCH_TIMEOUT_MS
    internal var clock: () -> Long = { com.gugugaga.core.currentTimeMillis() }

    internal fun knownTitles(subId: String): List<String> = runs.asReversed()
        .filter { it.subId == subId }.flatMap { run -> run.groups.filter { it.merged && !it.low }.take(30).map { it.name } }


    var current: TvBoxSearchRun? by mutableStateOf(null)
        private set

    private val runs = ArrayList<TvBoxSearchRun>()
    private val lock = Mutex()

    private fun same(r: TvBoxSearchRun, subId: String, query: String, sites: List<TvBoxSite>) =
        r.subId == subId && r.query == query && r.sites == sites


    fun peek(subId: String, query: String, sites: List<TvBoxSite>): TvBoxSearchRun? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val now = clock()
        return runs.lastOrNull { same(it, subId, q, sites) && now - it.startedAt < FRESH_MS }
    }





    fun search(scope: CoroutineScope, subId: String, query: String, sites: List<TvBoxSite>, sourceOf: (TvBoxSite) -> TvBoxSource?): TvBoxSearchRun =
        start(scope, subId, query, sites, front = true, sourceOf)


    internal fun quietly(scope: CoroutineScope, subId: String, query: String, sites: List<TvBoxSite>, sourceOf: (TvBoxSite) -> TvBoxSource?): TvBoxSearchRun =
        start(scope, subId, query, sites, front = false, sourceOf)

    private fun start(scope: CoroutineScope, subId: String, query: String, sites: List<TvBoxSite>, front: Boolean, sourceOf: (TvBoxSite) -> TvBoxSource?): TvBoxSearchRun {
        val q = query.trim()
        val run = peek(subId, q, sites) ?: TvBoxSearchRun(subId, q, sites, clock())
        runs.remove(run)
        runs += run
        while (runs.size > KEEP) runs.removeAt(0).job?.cancel()
        if (front) {
            current?.takeIf { it !== run }?.job?.cancel()
            current = run
        }

        val takeOver = front && run.quiet && run.job?.isActive == true
        if (takeOver) run.job?.cancel()
        if ((takeOver || run.job?.isActive != true) && (!run.finished || run.failedCount > 0)) {
            run.quiet = !front
            val sources = sites.associate { it.key to sourceOf(it) }
            val timeout = siteTimeoutMs
            run.job = scope.launch {
                val todo = lock.withLock { run.pending(retryFailures = true) }
                tvboxSearchSites(todo.map { it to sources[it.key] }, q, timeout) { s, list -> lock.withLock { run.accept(s, list) } }
            }
        }
        return run
    }


    internal fun reset() {
        for (r in runs) r.job?.cancel()
        runs.clear()
        current = null
        siteTimeoutMs = TVBOX_SEARCH_TIMEOUT_MS
        clock = { com.gugugaga.core.currentTimeMillis() }
    }
}




@Composable
internal fun rememberTvBoxSearch(g: AppGraph, subId: String, config: TvBoxConfig?, sites: List<TvBoxSite>, term: String, submission: Int): TvBoxSearchRun? {
    val q = term.trim()
    var run by remember(subId, q, sites) { mutableStateOf(TvBoxSearchStore.peek(subId, q, sites)) }
    LaunchedEffect(subId, q, sites, config, submission) {
        if (q.isEmpty()) {
            run = null
            return@LaunchedEffect
        }
        if (config == null) return@LaunchedEffect

        if (submission == 0 && run?.finished == true) return@LaunchedEffect
        run = TvBoxSearchStore.search(g.scope, subId, q, sites) { s -> TvBoxHub.source(subId, config, s.key) }
    }
    return run
}


@Composable
internal fun rememberTvBoxGroupPic(g: AppGraph, config: TvBoxConfig?, x: TvBoxGroup): String? {
    val v = x.picVod
    val pic = remember(v, config) { v?.let { tvboxPicUrl(it.pic, config?.sites?.firstOrNull { s -> s.key == it.siteKey }?.api) } }
    return rememberTvBoxPosterUrl(g, pic, x.name, x.year, "tv")
}


internal fun tvboxOpenPlan(subId: String, x: TvBoxGroup): Pair<TvBoxRef, List<TvBoxRef>> {
    val refs = x.members.map { TvBoxRef(subId, it.siteKey, it.id) }
    return refs.first() to refs.drop(1)
}

internal fun registerTvBoxGroup(work: TvBoxRef, group: TvBoxGroup) {
    val refs = group.members.map { vod ->
        val ref = TvBoxRef(work.sub, vod.siteKey, vod.id)
        TvBoxDetails.rememberName(ref, vod.name)
        TvBoxDetails.rememberTitle(ref, group.name)
        if (vod.isFolder) TvBoxFolders.note(ref)
        ref
    }
    TvBoxAlternatives.register(work, refs)
}


internal fun openTvBoxGroup(g: AppGraph, subId: String, config: TvBoxConfig?, run: TvBoxSearchRun?, x: TvBoxGroup) {
    run?.focusId = x.id
    val v = x.best
    when {
        v.isAction -> TvBoxActionState.trigger(
            vod = v,
            source = config?.let { TvBoxHub.source(subId, it, v.siteKey) },
            subId = subId,
            currentSiteKey = v.siteKey,
            scope = g.scope,
            nav = g.nav,
            onRefreshList = {},
            copyText = { text -> g.deps.copyText?.invoke(text) },
        )
        v.id.startsWith("msearch:") -> g.nav.navigate(Route.Search(v.name))
        else -> {
            val best = TvBoxRef(subId, v.siteKey, v.id)
            run?.opened = best
            registerTvBoxGroup(best, x)
            g.nav.navigate(Route.Item(best.routeId))
        }
    }
}
