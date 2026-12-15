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

/*
 * TVBox 全站搜索（主理人 2026-12-01：「站点搜索很慢」「搜索出来的线路只要点进去，返回来又要重新搜索」
 * 「没有资源要会自动换资源，用户肯定希望点开就能看的」）。电视、手机共用这一份；电脑版不带 TVBox，没接。
 *
 *  - 快、一站一站出：每个站一回答就并进结果，不等别的站；每站只等 [TVBOX_SEARCH_TIMEOUT_MS]（详情 / 播放的时限不变）；
 *    jar 爬虫同时 [TvBoxSpiders.MAX_CONCURRENT_SEARCHES] 个、别的同时 [HTTP_SEARCHES] 个，排队的不开始算时间。
 *  - 只问影视站（12-02 主理人搜「谷雨」：「搜出来乱七八糟的，完全没办法用」）：音乐、听书、直播、体育、少儿、推送、webdav、
 *    占位的站不搜（[tvboxFilmSearchSite]，走 [TvBoxHub.searchSites]）。
 *  - 只留相干的：清洗后的片名里没有搜的词（几个词 = 每个词都要有）的不要——「喜剧之王单口季」、歌手名、「夸克 (82)」这种文件夹。
 *    解说 / 混剪 / 一口气看完这种不是片子本身：不并进片子的卡，单独一张排最后。
 *  - 合并：各站「同名 + 同季 + 同年」的结果合成一张卡，卡上写「N 个来源 · 4K · 2026」。
 *    同名 = 片名键（TvBoxMatch 的清洗片名，再去掉空格标点）；网盘分享的长名字以搜的词开头、后面跟着年份 / 规格 / 更新状态
 *    （「谷雨 (2026) 4K HQ HDR…」「谷雨更新30集超前点播4K…」「【国剧】谷雨.全集」）= 就是这部片（[tvboxAnchorTitle]）。
 *    年份不知道（空 / "0"）的：同名只有一个年份时并进去；有几个年份（重名的不同的片）时单独一张。
 *    排序：片名和搜的词一样的在前 → 清晰度高的在前 → 来源多的在前 → 先到的在前；只有解说 / B 站 / 短剧的卡排最后。
 *  - 点开一张卡：清晰度最高的那个来源（主理人：「你要播放比如夸克的、百度的，按清晰度排名，比如标了 4K 的、臻彩、真彩的」，
 *    [com.gugaart.tvbox.TvBoxQuality]；一样高的：网盘 → 有年份 → 有海报 → 先到的），B 站这类、短剧 / 漫剧站只当最后的备用；
 *    其余按同样的顺序登记给播放器（[TvBoxAlternatives]），这个来源放不了时播放器自己换下一个。
 *  - 留着：搜索在应用的协程里跑（不跟着页面走）；结果、进度、网格滚到哪、焦点在哪张卡都记在这里。
 *    从详情 / 播放器回来原样还在，不重搜；10 分钟内再搜同一个词只补失败的站；换一个词 = 停掉上一次（没回的站下次搜同一个词时接着搜）。
 *    只在内存里。
 */

/** 全站搜索每个站等多久（只管搜索）。 */
const val TVBOX_SEARCH_TIMEOUT_MS = 20_000L

/** 采集站 / T4 / 盘搜同时搜几个（jar 爬虫另算）。 */
private const val HTTP_SEARCHES = 6

/**
 * 并发搜一组站：jar 爬虫同时最多 [TvBoxSpiders.MAX_CONCURRENT_SEARCHES] 个、别的最多 [HTTP_SEARCHES] 个，排队的不开始算时间；
 * 每个站回了就交给 [onSite]（出错 / 超时 / 没有数据源 = null），不等别的站。时限走 [TvBoxSource.searchWithin]。
 * [sites] 里的数据源要在调用方线程上先取好（[TvBoxHub.source] 的缓存不是线程安全的）。
 */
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
                    // 真被取消（换了词 / 应用退出）往外抛；站点里面自己的超时之类 = 这一站没回应（不然进度永远差一个）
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

/* ------------------------------------------------------------------ 搜哪些站 */

/**
 * key 里的英文词：大写字母开头（驼峰的一段：`MusicAi163`、`LiveAiHuYa`、`MusicAiIKtv`、`DuanJuAi…`；后面的字母不管大小写），
 * 或小写开头、前面不是字母（`push_agent`、`webdav`、`bilibili`）。「Olive」「Japan」这种词中间的不算。
 */
private fun keyWords(vararg stems: String): Regex = Regex(
    stems.joinToString("|") { s -> "(?:${s.first().uppercaseChar()}|(?<![A-Za-z])${s.first()})(?i:${s.drop(1)})" },
)

/** 一看就不是影视站的 key：音乐 / KTV、书 / 听书 / 小说 / 漫画、直播、体育、少儿、推送、webdav、假站。 */
private val NOT_FILM_KEY = keyWords("music", "ktv", "book", "tingshu", "novel", "comic", "live", "sport", "children", "kid", "push", "webdav", "fake")

/** 一看就不是影视站的名字（「全球」「环球」「星球」里的「球」不算）。 */
private val NOT_FILM_NAME = Regex(
    """音乐|歌|听书|有声|小说|评书|漫画|直播|虎牙|斗鱼|体育|赛事|(?<![全环星地寰月])球|少儿|儿童|幼儿|推送|占位|公告|通知|ktv|webdav""",
    RegexOption.IGNORE_CASE,
)

/** 全站搜索问不问这个站：key / 名字一看就不是影视（音乐、听书、直播、体育、少儿、推送、webdav、假站）的不问。纯函数，有单测。 */
internal fun tvboxFilmSearchSite(site: TvBoxSite): Boolean {
    val s = site.key + " " + site.name
    return !NOT_FILM_KEY.containsMatchIn(s) && !NOT_FILM_NAME.containsMatchIn(s)
}

/** 一个站在搜索结果里算哪一类。 */
internal enum class TvBoxSearchRole {
    /** 影视站。 */
    Film,

    /** 网盘搜索（结果是分享）：清晰度一样高时先开它。 */
    Netdisk,

    /** B 站这类（详情要它自己的 cookie，常打不开）、短剧 / 漫剧站：只当最后的备用，从不当主来源。 */
    Backup,
}

private val BACKUP_SITE_KEY = keyWords("bili", "duanju", "manju", "douyin", "kuaishou", "youtube")
private val BACKUP_SITE_NAME = Regex("""哔哩|b站|短剧|漫剧|抖音|快手""", RegexOption.IGNORE_CASE)
private val NETDISK_SITE_KEY = keyWords("pan", "quark", "baidu", "aliyun", "alipan")
private val NETDISK_SITE_NAME = Regex("""盘|夸克|百度|阿里|天翼|(?<![A-Za-z])UC(?![A-Za-z])""")

/** 站点在搜索里算哪一类（看 key / 名字 / 类型）。纯函数，有单测。 */
internal fun tvboxSearchRole(site: TvBoxSite): TvBoxSearchRole {
    val s = site.key + " " + site.name
    return when {
        BACKUP_SITE_KEY.containsMatchIn(s) || BACKUP_SITE_NAME.containsMatchIn(s) -> TvBoxSearchRole.Backup
        site.kind == TvBoxSiteKind.PanSearch || NETDISK_SITE_KEY.containsMatchIn(s) || NETDISK_SITE_NAME.containsMatchIn(s) -> TvBoxSearchRole.Netdisk
        else -> TvBoxSearchRole.Film
    }
}

/** 分享名 / 备注里写了是哪家网盘（「Quark 未知大小」「夸克」「百度」）。 */
private val NETDISK_TEXT = Regex("""夸克|百度|阿里|天翼|网盘|云盘|(?i:quark|baidu|aliyun|alipan)|(?<![A-Za-z])UC(?![A-Za-z])|(?<![0-9])115(?![0-9])""")

/* ------------------------------------------------------------------ 合并 */

/**
 * 合并后的一张卡。[members] 按「先开哪个」排好（第一个 = 点开的那个）；[sources] = 几个站。
 * [id] = 最早到的那一条（站点 + 片子 id），新结果进来、重排时不变（电视的焦点、返回时落回的卡认它）。
 */
data class TvBoxGroup(
    val id: String,
    /** 卡上的片名：清洗过的（网盘分享的长名字只留片名）。 */
    val name: String,
    val year: Int?,
    val members: List<TvVod>,
    val sources: Int,
    /** 海报用哪一条的图：按 [members] 的顺序第一张不空的；都没有 = null。 */
    val picVod: TvVod?,
    /** 片名（和季）和搜的词一样。 */
    val exact: Boolean,
    /** 最早到的那一条的到达序号。 */
    val first: Int,
    /** false = 动作条目 / 文件夹 / 跳转搜索：不和别的合并，点开照原来那样。 */
    val merged: Boolean,
    /** 主来源（[best]）的清晰度档次（[com.gugaart.tvbox.TvBoxQuality.tier]）。 */
    val tier: Int = 1,
    /** 只有解说 / 混剪，或只有 B 站这类、短剧站的结果：排最后。 */
    val low: Boolean = false,
) {
    val best: TvVod get() = members.first()

    /** 卡片第二行：「6 个来源 · 4K · 2026」；只有一个来源时写站名；清晰度只写原画及以上。 */
    fun note(siteName: (String) -> String?): String =
        listOfNotNull(
            if (sources > 1) "$sources 个来源" else siteName(best.siteKey),
            TvBoxQuality.label(tier)?.takeIf { tier >= 3 },
            year?.toString(),
        ).joinToString(" · ")
}

/** 一个站搜到的一条：[siteOrder] = 站点在订阅里的位置，[seq] = 到达顺序，[role] = 这个站算哪一类。 */
internal data class TvBoxHit(
    val vod: TvVod,
    val siteOrder: Int,
    val seq: Int,
    val role: TvBoxSearchRole = TvBoxSearchRole.Film,
) {
    /** 合并时看的东西算一次就记住（每回一个站就要把全部结果重排一次）：搜的词 → 结果。 */
    internal var memo: Pair<String, TvBoxEntry>? = null
}

/**
 * 一条结果合并时看的东西：片名键 + 季 + 年（不知道 = null）；[title] = 卡上写的片名；
 * [clip] = 解说 / 混剪 / 一口气看完这类（不是片子本身，不和片子合并）。
 */
internal data class TvBoxHitFacts(val key: String, val season: Int, val year: Int?, val title: String = key, val clip: Boolean = false)

/** 搜的词规整好：片名（去掉季、年、清晰度这些）的键、季、每个词的键（「相干」要每个词都有）。 */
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

/** 片名末尾的「.全集 / 全剧集 / 合集」：「谷雨街后巷.全集」=「谷雨街后巷」。 */
private val TRAILING_ALL = Regex("""[\s.·_-]*(?:全集|全剧集|合集)$""")

/** 卡上补回季（清洗片名把「第二季」去掉了）。同 tvboxTitleFacts 认季的写法。 */
private val SEASON_TEXT = Regex("""第\s*[0-9一二三四五六七八九十]+\s*[季部]|(?i)\bS\d{1,2}\b""")

/** 合并用的片名：小写，只留字母和数字（汉字算字母）——「雾港来信 · 特别篇」和「雾港来信特别篇」是一个。 */
internal fun tvboxTitleKey(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

/* ---- 解说 / 混剪 ---- */

private const val CLIP_WORDS = """解说|混剪|一口气|速看|速览|分钟看|分钟讲|带你看|吐槽|盘点|解读|影评|剧评|预告|花絮|片花|彩蛋|名场面|二创|鬼畜|精剪|reaction"""

/** 括号外的解说词（「含花絮」「附彩蛋」这种是说分享里带了什么，不算；只写「看完」的也不算：分享名常写「一次看完」）。 */
private val CLIP = Regex("""(?<![含附带加+＋])(?:$CLIP_WORDS)|(?<![A-Za-z])(?:cut|mv|ost)(?![A-Za-z])""", RegexOption.IGNORE_CASE)

/** 括号里整个就是解说词：「谷雨（解说）」「【预告片】」。 */
private val CLIP_TAG = Regex("""(?:$CLIP_WORDS|cut|mv|ost)\S{0,3}""", RegexOption.IGNORE_CASE)
private val BRACKETED = Regex("""【[^】]*】|\[[^\]]*]|[（(][^）)]*[）)]""")

/** 解说 / 混剪 / 一口气看完 / 速看 / reaction / 预告花絮这类：说的是这部片，但不是片子本身。纯函数，有单测。 */
internal fun tvboxIsClip(name: String): Boolean {
    if (CLIP.containsMatchIn(name.replace(BRACKETED, " "))) return true
    return BRACKETED.findAll(name).any { CLIP_TAG.matches(it.value.substring(1, it.value.length - 1).trim()) }
}

/* ---- 以搜的词开头的长名字 ---- */

/** 开头的标签：【国剧】【动漫】[4K]（里面没有搜的词 = 丢掉；有 = 留下里面的字，「【谷雨】1-30全」）；书名号《》「」『』只去掉记号。 */
private val LEAD_KIND = Regex("""^\s*(?:电视剧|连续剧|网剧|剧集|国剧|美剧|英剧|韩剧|日剧|泰剧|港剧|台剧|电影|动漫|动画|番剧|综艺|纪录片)\s*[:：·\-]?\s*(?=[《「『【\[])""")

/** 求片的帖子（「求谷雨」「求资源 谷雨」）：不是这部片本身。 */
private val REQUEST = Regex("""^\s*(?:求片|求资源|求)""")

private val LEAD_TAG = Regex("""^\s*(?:【([^】]*)】|\[([^\]]*)]|《([^》]*)》|「([^」]*)」|『([^』]*)』)""")

/** 片名后面紧跟斜杠 = 后面是别名（「宝珠/ 宝珠之驯夫记」「Silent Storm / 谷雨」）。 */
private val ALIAS_AFTER = Regex("""^\s*[/／]""")

/** 片名和后面的东西之间的分隔。 */
private const val ANCHOR_SEPARATORS = " \t.·・-_|/:：,，、~～—!！?？+"

/**
 * 片名后面跟着这些 = 还是这部片：括号（版本：真彩 / 4K / 国语 / 2026…）、年份、集数范围、更新状态、规格、语言、版本。
 * 「特别篇」「街后巷」「冬至」「2」（续集）不在里面 = 别的片。
 */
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

/**
 * 网盘分享这种长名字认片：去掉开头的标签后以搜的词开头（空格标点不算），后面什么都没有，或跟着 [ANCHOR_TAIL] 里的东西
 * = 这条就是搜的那部片，返回卡上写的片名（名字里和搜的词对上的那一段）；不是 = null。
 * 「谷雨 (2026) 4K HQ HDR 60帧率…」「《谷雨》2026 已完结 - 共 30 集」「谷雨更新30集超前点播4K」「【国剧】谷雨.全集」「谷雨（真彩）」→「谷雨」；
 * 「谷雨街后巷」「谷雨冬至」「倾世锦鳞谷雨来」→ null。纯函数，有单测。
 */
internal fun tvboxAnchorTitle(name: String, queryKey: String): String? {
    if (queryKey.isEmpty()) return null
    // 「电视剧《谷雨》30集全」「国剧【谷雨】」：书名号 / 括号前面的类别词去掉（主理人 12-02 截图里没并上的那张）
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
    // 「宝珠/ 宝珠之驯夫记」：斜杠后面是别名，还是这部片（12-02 宝珠搜出来单列了一张）
    if (after.isNotEmpty() && !ANCHOR_TAIL.containsMatchIn(after) && !ALIAS_AFTER.containsMatchIn(head.substring(i))) return null
    return head.substring(0, i).trim().trim { !it.isLetterOrDigit() }.ifEmpty { null }
}

/* ---- 一条结果 ---- */

/**
 * 一条结果的片名键 / 季 / 年 / 卡上的片名。年：列表给的（`"0"` / 空 = 不知道）→ 片名里括号或末尾的年份（片名本身就是年份的「2046」不算）。
 * 给了 [query]：以搜的词开头的长名字认成这部片（[tvboxAnchorTitle]）；解说 / 混剪不认（[TvBoxHitFacts.clip]）。
 */
internal fun tvboxHitFacts(v: TvVod, query: String = ""): TvBoxHitFacts = tvboxHitFacts(v, TvBoxQuery(query))

internal fun tvboxHitFacts(v: TvVod, q: TvBoxQuery): TvBoxHitFacts {
    val f = tvboxTitleFacts(v.name)
    val listYear = v.year?.let { YEAR_IN.find(it)?.groupValues?.get(1)?.toIntOrNull() }
    if (tvboxIsClip(v.name)) {
        // 解说：卡上照原样写（「一口气看完！【谷雨】！」清洗后只剩「一口气看完」），键用原名
        val key = tvboxTitleKey(v.name).ifEmpty { v.name.trim() }
        return TvBoxHitFacts(key, f.season, listYear ?: f.year, v.name.trim(), clip = true)
    }
    val anchored = tvboxAnchorTitle(v.name, q.key)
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

/** 一条结果合并、排序时看的全部东西（算一次记在 [TvBoxHit.memo]）。 */
internal class TvBoxEntry(val hit: TvBoxHit, val facts: TvBoxHitFacts, val tier: Int, val netdisk: Boolean, val relevant: Boolean) {
    val backup: Boolean get() = hit.role == TvBoxSearchRole.Backup
}

private fun TvBoxHit.entry(q: TvBoxQuery): TvBoxEntry {
    memo?.let { (raw, e) -> if (raw == q.raw) return e }
    val v = vod
    val facts = tvboxHitFacts(v, q)
    val relevant = v.id.startsWith("msearch:") ||
        !(REQUEST.containsMatchIn(v.name) && !q.raw.trim().startsWith("求")) && (if (facts.clip) tvboxTitleKey(v.name) else facts.key).let { k -> q.words.all { it in k } }
    val netdisk = role == TvBoxSearchRole.Netdisk || v.id.startsWith("ps:") || NETDISK_TEXT.containsMatchIn(v.name + " " + v.remarks.orEmpty())
    return TvBoxEntry(this, facts, TvBoxQuality.tier(v.name, v.remarks), netdisk, relevant).also { memo = q.raw to it }
}

/**
 * 先开哪个（主理人 12-02：按清晰度）：B 站这类 / 短剧站最后 → 清晰度高的 → 网盘 → 有年份 → 有海报 → 先到的 → 订阅里靠前的。
 */
private val PICK = compareBy<TvBoxEntry>(
    { if (it.backup) 1 else 0 },
    // 主来源用影视站（选集全、打得开）；网盘分享的 4K 线路照样并进选集，每一集按「已登的网盘 → 清晰度」挑（TvBoxEpisodes）。
    // 主理人 12-02 截图：盘搜站当主来源，打不开 / 只有一两个文件 / 集号乱（58 集）
    { if (it.netdisk) 1 else 0 },
    { -it.tier },
    { if (it.facts.year != null) 0 else 1 },
    { if (it.hit.vod.pic.isNullOrBlank()) 1 else 0 },
    { it.hit.seq },
    { it.hit.siteOrder },
)

/** 卡的顺序：解说 / 只有备用站的最后 → 片名和搜的词一样 → 清晰度高 → 来源多 → 先到。 */
private val CARD_ORDER = compareBy<TvBoxGroup> { it.low }
    .thenByDescending { it.exact }
    .thenByDescending { it.tier }
    .thenByDescending { it.sources }
    .thenBy { it.first }

/**
 * 各站的结果（[hits]，任意顺序）→ 只留相干的、合并、排好序的卡。纯函数，有单测。
 * 一条相干的都没有（搜的是演员名这种，片名里本来就没有）= 都留着，免得什么都不出。
 */
internal fun tvboxGroupHits(query: String, hits: List<TvBoxHit>): List<TvBoxGroup> {
    val q = TvBoxQuery(query)
    val out = ArrayList<TvBoxGroup>()
    val entries = hits.sortedBy { it.seq }.map { it.entry(q) }
    val anyRelevant = entries.any { it.relevant && !it.hit.vod.id.startsWith("msearch:") }
    // 能合并的按「片名键 + 季」分桶（桶按第一条到达的先后）；解说另分，不和片子并
    val buckets = LinkedHashMap<String, MutableList<TvBoxEntry>>()
    for (e in entries) {
        if (anyRelevant && !e.relevant) continue
        val h = e.hit
        val v = h.vod
        if (v.isAction || v.isFolder || v.id.startsWith("msearch:")) {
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
            // 同名几个年份：差一年以内算一部（有的站写拍摄年、有的写播出年：宝珠 2025 / 2026）；差得多 = 不是一部片，一个年份一张。
            // 不知道年份的（网盘分享多半没写）并进来源最多的那张（12-02 宝珠搜出来「宝珠 · 盘库」「宝珠 · 观影」各单列了一张）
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
        // 封面：影视站（有年份的先）的图；盘搜 / B站 的多半是站点图标（主理人 12-02 截图里那张动漫图）——没有影视站的图就让 TMDB 按片名 + 年份补
        picVod = sorted.filter { !it.hit.vod.pic.isNullOrBlank() && it.hit.role == TvBoxSearchRole.Film && !it.netdisk }
            .minByOrNull { if (it.facts.year != null) 0 else 1 }?.hit?.vod,
        exact = exact,
        first = first.seq,
        merged = true,
        // 卡上写的清晰度 = 这张卡里能拿到的最高档（主来源现在是影视站，4K 多在网盘分享里），B 站不算
        tier = entries.filter { !it.backup }.maxOfOrNull { it.tier } ?: top.tier,
        // 备用站排在最后：第一个都是备用 = 全是
        low = top.facts.clip || top.backup,
    )
}

/**
 * 界面上的顺序：[frozen]（用户正在结果里挑）时已经排出来的卡不挪，新卡接在后面；不然就是 [sorted]。
 * 电视上焦点在卡上时卡片乱跳 = 焦点跟着卡跑到屏幕外。纯函数，有单测。
 */
internal fun tvboxStableOrder(shown: List<String>, sorted: List<String>, frozen: Boolean): List<String> {
    if (!frozen || shown.isEmpty()) return sorted
    val now = sorted.toHashSet()
    val kept = shown.filter { it in now }
    val keptSet = kept.toHashSet()
    return kept + sorted.filter { it !in keptSet }
}

/* ------------------------------------------------------------------ 一次搜索 */

/** 一次搜索（一个词 × 一组站点）。界面读 [groups] / [done] / [total]；位置（[focusId]、[scrollIndex] …）由界面写回。 */
class TvBoxSearchRun internal constructor(
    val subId: String,
    val query: String,
    val sites: List<TvBoxSite>,
    internal val startedAt: Long,
) {
    val total: Int get() = sites.size

    /** 回了的站数（有结果、没结果、出错、超时都算）。 */
    var done by mutableIntStateOf(0)
        private set

    /** 合并、排好序的卡（每回一个有结果的站换一次）。 */
    var groups by mutableStateOf<List<TvBoxGroup>>(emptyList())
        private set

    val finished: Boolean get() = done >= total

    /** 用户正在结果里挑（电视：焦点在卡上；回到输入框 = false）：卡片不重排。 */
    var browsing by mutableStateOf(false)

    /** 最后有焦点 / 点开的那张卡。 */
    var focusId: String? = null

    /** 网格滚到哪：第一个看得见的格子 + 偏移。 */
    var scrollIndex = 0
    var scrollOffset = 0

    internal var job: Job? = null
    internal var opened: TvBoxRef? = null

    /** 匹配点开时的那一个条目，避免迟到的同名异年剧串到正在看的剧里。 */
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

    /** 还没回的站（[TvBoxSearchStore] 的锁里调）。 */
    internal fun pending(retryFailures: Boolean): List<TvBoxSite> {
        if (retryFailures) {
            failed.clear()
            failedCount = 0
            done = answered.size
        }
        return sites.filter { it.key !in answered && it.key !in failed }
    }

    /** 一个站回了（[list] = null：出错 / 超时）。只在 [TvBoxSearchStore] 的锁里调。 */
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

    /** 界面用的顺序（见 [tvboxStableOrder]）；记住这一次排出来的样子，下一次在它的基础上挪。 */
    fun ordered(frozen: Boolean): List<TvBoxGroup> {
        val all = groups
        val order = tvboxStableOrder(shown, all.map { it.id }, frozen)
        shown = order
        val byId = all.associateBy { it.id }
        return order.mapNotNull { byId[it] }
    }
}

/** 搜索的结果和进行中的搜索（见文件头）。界面线程调 [search] / [peek]。 */
object TvBoxSearchStore {
    /** 同一个词多久之内直接用上一次的结果。 */
    const val FRESH_MS = 10 * 60_000L

    /** 留几次（新的在后，多了丢最旧的）。 */
    private const val KEEP = 8

    internal var siteTimeoutMs = TVBOX_SEARCH_TIMEOUT_MS
    internal var clock: () -> Long = { com.gugugaga.core.currentTimeMillis() }

    internal fun knownTitles(subId: String): List<String> = runs.asReversed()
        .filter { it.subId == subId }.flatMap { run -> run.groups.filter { it.merged && !it.low }.take(30).map { it.name } }

    /** 最后一次 [search] 的那一次。 */
    var current: TvBoxSearchRun? by mutableStateOf(null)
        private set

    private val runs = ArrayList<TvBoxSearchRun>()
    private val lock = Mutex()

    private fun same(r: TvBoxSearchRun, subId: String, query: String, sites: List<TvBoxSite>) =
        r.subId == subId && r.query == query && r.sites == sites

    /** 10 分钟内搜过同一个词（同一个订阅、同一组站点）的那一次；没有 = null。只看，不开始搜。 */
    fun peek(subId: String, query: String, sites: List<TvBoxSite>): TvBoxSearchRun? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val now = clock()
        return runs.lastOrNull { same(it, subId, q, sites) && now - it.startedAt < FRESH_MS }
    }

    /**
     * 搜 [query]：10 分钟内搜过 = 还是那一次（上次没回的站接着搜，已经回了的不再问）；不然新开一次。
     * 别的词正在搜 = 停掉它。搜索在 [scope]（应用的协程）里跑，离开页面不停。[sourceOf] 在这里（界面线程）就调完。
     */
    fun search(scope: CoroutineScope, subId: String, query: String, sites: List<TvBoxSite>, sourceOf: (TvBoxSite) -> TvBoxSource?): TvBoxSearchRun {
        val q = query.trim()
        val run = peek(subId, q, sites) ?: TvBoxSearchRun(subId, q, sites, clock())
        runs.remove(run)
        runs += run
        while (runs.size > KEEP) runs.removeAt(0).job?.cancel()
        current?.takeIf { it !== run }?.job?.cancel()
        current = run
        if (run.job?.isActive != true && (!run.finished || run.failedCount > 0)) {
            val sources = sites.associate { it.key to sourceOf(it) }
            val timeout = siteTimeoutMs
            run.job = scope.launch {
                val todo = lock.withLock { run.pending(retryFailures = true) }
                tvboxSearchSites(todo.map { it to sources[it.key] }, q, timeout) { s, list -> lock.withLock { run.accept(s, list) } }
            }
        }
        return run
    }

    /** 测试用。 */
    internal fun reset() {
        for (r in runs) r.job?.cancel()
        runs.clear()
        current = null
        siteTimeoutMs = TVBOX_SEARCH_TIMEOUT_MS
        clock = { com.gugugaga.core.currentTimeMillis() }
    }
}

/* ------------------------------------------------------------------ 页面用 */

/** [term] 的那一次搜索：10 分钟内搜过 = 第一帧就有结果（从详情回来不闪、焦点落得回去）；没有词 = null。 */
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
        // 返回时不重搜；用户按「搜」即使没改字也会重新问上次失败的站。
        if (submission == 0 && run?.finished == true) return@LaunchedEffect
        run = TvBoxSearchStore.search(g.scope, subId, q, sites) { s -> TvBoxHub.source(subId, config, s.key) }
    }
    return run
}

/** 合并卡的海报：组里第一张站点给的图（规整、登记请求头）；都没有 = 按片名查 TMDB 补（[rememberTvBoxPosterUrl]）。 */
@Composable
internal fun rememberTvBoxGroupPic(g: AppGraph, config: TvBoxConfig?, x: TvBoxGroup): String? {
    val v = x.picVod
    val pic = remember(v, config) { v?.let { tvboxPicUrl(it.pic, config?.sites?.firstOrNull { s -> s.key == it.siteKey }?.api) } }
    return rememberTvBoxPosterUrl(g, pic, x.name, x.year, "tv")
}

/** 点开合并卡要去哪：最好的那个来源 + 其余的（按「先开哪个」的顺序）。纯函数，有单测。 */
internal fun tvboxOpenPlan(subId: String, x: TvBoxGroup): Pair<TvBoxRef, List<TvBoxRef>> {
    val refs = x.members.map { TvBoxRef(subId, it.siteKey, it.id) }
    return refs.first() to refs.drop(1)
}

internal fun registerTvBoxGroup(work: TvBoxRef, group: TvBoxGroup) {
    val refs = group.members.map { vod ->
        val ref = TvBoxRef(work.sub, vod.siteKey, vod.id)
        TvBoxDetails.rememberName(ref, vod.name)
        TvBoxDetails.rememberTitle(ref, group.name)
        ref
    }
    TvBoxAlternatives.register(work, refs)
}

/** 点开一张合并卡：动作条目 / 跳转搜索照原来；别的打开最好的来源，其余登记给播放器换源（[TvBoxAlternatives]）。 */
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
