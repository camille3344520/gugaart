package com.gugaart.ui.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.TvBoxSource
import com.gugaart.tvbox.TvCategory
import com.gugaart.tvbox.TvFilter
import com.gugaart.tvbox.TvHome
import com.gugaart.tvbox.TvPage
import com.gugaart.tvbox.TvVod
import com.gugugaga.app.AppGraph
import com.gugugaga.app.settings.SecretsStore
import com.gugugaga.danmaku.match.TmdbClient
import com.gugugaga.danmaku.match.TmdbSearchHit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource














enum class TvBoxRegion(val label: String) {
    Home("国内"),
    Abroad("国外");

    val other: TvBoxRegion get() = if (this == Home) Abroad else Home
}


internal object TvBoxRegionPick {
    var now: TvBoxRegion by mutableStateOf(TvBoxRegion.Home)
        private set


    var chosen: Boolean by mutableStateOf(false)
        private set

    fun pick(region: TvBoxRegion) {
        now = region
        chosen = true
    }

    internal fun resetForTest() {
        now = TvBoxRegion.Home
        chosen = false
    }
}



private val HOME_PLACE = Regex("(?i)大陆|大陸|内地|中国|中國|国产|國產|国内|华语|香港|台湾|臺灣|台灣|澳门|港台|港澳|(?<![a-z])(?:china|hong ?kong|taiwan|cn|hk|tw)(?![a-z])|^[港台]$")
private val ABROAD_PLACE = Regex(
    "(?i)欧美|日韩|美国|美國|英国|英國|韩国|韓國|日本|泰国|法国|德国|意大利|西班牙|俄罗斯|苏联|印度|加拿大|澳大利亚|新西兰|新加坡|马来|越南|菲律宾|巴西|墨西哥|阿根廷|" +
        "瑞典|丹麦|挪威|芬兰|冰岛|荷兰|比利时|瑞士|奥地利|波兰|捷克|匈牙利|希腊|葡萄牙|土耳其|伊朗|以色列|爱尔兰|南非|埃及|海外|国外|外国|" +
        "(?<![a-z])(?:usa?|uk|japan|korea|thailand|france|germany|india|jp|kr|th)(?![a-z])|^[日韩美英泰法德]$",
)


internal fun tvboxRegionOfArea(area: String?): TvBoxRegion? {
    val s = area?.trim().orEmpty()
    if (s.isEmpty()) return null
    val home = HOME_PLACE.find(s)?.range?.first
    val abroad = ABROAD_PLACE.find(s)?.range?.first
    return when {
        home == null && abroad == null -> null
        abroad == null || home != null && home <= abroad -> TvBoxRegion.Home
        else -> TvBoxRegion.Abroad
    }
}

private val HOME_SHELF = Regex("国产|國產|国剧|大陆|内地|华语|港剧|台剧|港台|港澳|香港|台湾|国漫|国创|国内|国综|中国|央视|短剧")
private val ABROAD_SHELF = Regex("(?i)欧美|美剧|英剧|韩剧|日剧|泰剧|日韩|韩日|韩国|日本|美国|英国|泰国|海外|国外|外剧|外语|日漫|番剧|新番|美漫|韩综|日综|韩影|日影|好莱坞|网飞|netflix|hbo|disney|马泰")


internal fun tvboxRegionOfCategory(name: String?): TvBoxRegion? {
    val s = name ?: return null
    val home = HOME_SHELF.containsMatchIn(s)
    val abroad = ABROAD_SHELF.containsMatchIn(s)
    return if (home == abroad) null else if (home) TvBoxRegion.Home else TvBoxRegion.Abroad
}

private fun Char.hangul() = this in '\uac00'..'\ud7af'
private fun Char.kana() = this in '\u3041'..'\u30fa'

private val HAN_WORD = Regex("[\u4e00-\u9fff]{2,6}")


private const val NOT_PLACE = "版区源线站播映"
private val BETWEEN = Regex("""[\s/／|｜·,，、]+""")


internal fun tvboxRegionInRemarks(remarks: String?): TvBoxRegion? =
    tvboxRegionOfArea(remarks.orEmpty().split(BETWEEN).filter { w -> HAN_WORD.matches(w) && w.none { it in NOT_PLACE } }.joinToString(" "))


internal fun tvboxRegionOf(v: TvVod): TvBoxRegion? =
    tvboxRegionOfArea(v.area) ?: tvboxRegionInRemarks(v.remarks) ?: TvBoxRegion.Abroad.takeIf { v.name.any(Char::hangul) || v.name.count(Char::kana) >= 2 }

private val HOME_SPEECH = Regex("粤语|国粤|国产")
private val ABROAD_SPEECH = Regex("日语|英语|韩语|泰语|印地语|法语|德语|俄语|西班牙语|原声")
private val WITH_SUBTITLES = Regex("中字|中英|双字|双语")


internal fun tvboxSpeechOf(v: TvVod): TvBoxRegion? {
    val said = v.name + " " + v.remarks.orEmpty()
    return if (HOME_SPEECH.containsMatchIn(said)) TvBoxRegion.Home else if (ABROAD_SPEECH.containsMatchIn(said)) TvBoxRegion.Abroad else null
}


internal fun tvboxRegionGuess(v: TvVod): TvBoxRegion {
    val speech = tvboxSpeechOf(v)
    return when {
        speech != null -> speech
        WITH_SUBTITLES.containsMatchIn(v.name + " " + v.remarks.orEmpty()) -> TvBoxRegion.Abroad
        v.name.any { it in 'a'..'z' || it in 'A'..'Z' } && v.name.none { it in '\u4e00'..'\u9fff' } -> TvBoxRegion.Abroad
        else -> TvBoxRegion.Home
    }
}

private val HOME_LANGUAGES = setOf("zh", "cn", "yue", "bo", "ug")
private val HOME_COUNTRIES = setOf("CN", "HK", "TW", "MO")

internal fun tvboxRegionOfHit(h: TmdbSearchHit): TvBoxRegion? = when {
    h.originCountry.any { it in HOME_COUNTRIES } || h.originalLanguage in HOME_LANGUAGES -> TvBoxRegion.Home
    h.originCountry.isEmpty() && h.originalLanguage.isNullOrBlank() -> null
    else -> TvBoxRegion.Abroad
}






internal class TvBoxSide(val region: TvBoxRegion?, val torn: Boolean = false, val dated: Boolean = false)


private fun about(year: Int?, h: TmdbSearchHit): Boolean = TvBoxIdentities.yearOf(h.date)?.let { year == null || kotlin.math.abs(it - year) <= 1 } != false


private fun sameYear(year: Int, same: List<Pair<TmdbSearchHit, Boolean>>): Pair<List<Pair<TmdbSearchHit, Boolean>>, Boolean> {
    fun off(h: TmdbSearchHit) = TvBoxIdentities.yearOf(h.date)?.let { it - year }
    for (gap in 0..1) same.filter { (h, _) -> off(h)?.let { kotlin.math.abs(it) == gap } == true }.let { if (it.isNotEmpty()) return it to true }
    same.filter { (h, series) -> series && off(h)?.let { it < 0 } == true }.let { if (it.isNotEmpty()) return it to false }
    return same.filter { (h, _) -> off(h) == null } to false
}








internal fun tvboxSideOfHits(title: String, year: Int?, movies: List<TmdbSearchHit>, shows: List<TmdbSearchHit> = emptyList(), film: Boolean? = null, strict: Boolean = false): TvBoxSide? {
    val key = tvboxTitleKey(title)
    if (key.isEmpty()) return null
    val hits = movies.map { it to false } + shows.map { it to true }
    val named = hits.filter { (h, _) -> tvboxTitleKey(h.name) == key || tvboxTitleKey(h.originalName) == key }
    if (named.isNotEmpty()) {
        val kind = named.filter { (_, series) -> film == null || film != series }

        if (kind.isEmpty()) return TvBoxSide(null, torn = film == true)
        val (fits, dated) = if (year == null) kind to false else sameYear(year, kind)
        val left = fits.ifEmpty { if (strict) emptyList() else kind }
        val region = left.mapNotNull { (h, _) -> tvboxRegionOfHit(h) }.distinct().singleOrNull()
        return TvBoxSide(region, torn = region == null, dated = dated && region != null)
    }
    val all = hits.map { it.first }
    val near = pickTvBoxTmdbHit(title, year, all) ?: all.firstOrNull { h ->
        val k = tvboxTitleKey(h.name)
        minOf(k.length, key.length) >= 3 && (k in key || key in k) && (!strict || about(year, h))
    }
    return near?.let(::tvboxRegionOfHit)?.let { TvBoxSide(it) }
}

internal fun tvboxRegionOfHits(title: String, year: Int?, hits: List<TmdbSearchHit>): TvBoxRegion? = tvboxSideOfHits(title, year, hits)?.region


private val LATIN_NAME = Regex("""(?<![A-Za-z0-9])[A-Za-z][A-Za-z0-9'’.:&!-]*(?:\s+[A-Za-z0-9&'’.:!-]+)+(?![\p{L}\p{N}])|(?<![\p{L}\p{N}])[A-Za-z]{6,}(?![\p{L}\p{N}])""")
private val RELEASE_WORDS = setOf(
    "web", "dl", "webdl", "webrip", "bluray", "remux", "hdr", "hdr10", "sdr", "dv", "uhd", "fhd", "hd", "bd", "tc", "ts", "aac", "ac3", "ddp", "dts", "atmos", "flac", "hevc", "avc",
    "x264", "x265", "h264", "h265", "fps", "complete", "season", "episode", "ep", "dolby", "vision", "netflix", "disney", "hulu", "amazon", "iqiyi", "youku", "tencent", "bilibili", "trailer", "imax", "movie", "part", "vol",
)





internal fun tvboxLatinName(v: TvVod): String? {
    if (v.name.none { it in '\u4e00'..'\u9fff' }) return null
    return sequenceOf(v.name, v.remarks.orEmpty()).flatMap { LATIN_NAME.findAll(it) }
        .map { m -> m.value.split(BLANKS).takeWhile { !releaseWord(it) }.joinToString(" ") }
        .firstOrNull { n -> (' ' in n || n.length >= 6) && n.split(' ').any { w -> w.count { it in 'a'..'z' || it in 'A'..'Z' } >= 3 } }
}

private val BLANKS = Regex("\\s+")
private val NOT_WORD = Regex("[^a-z0-9]+")
private val RELEASE_CODE = Regex("""\d+[kp]|s\d+(?:e\d+)?|e\d+""")
private fun releaseWord(w: String): Boolean = w.lowercase().split(NOT_WORD).any { it in RELEASE_WORDS || RELEASE_CODE.matches(it) }





internal fun tvboxRegionOfAll(title: String, hits: List<TmdbSearchHit>): TvBoxRegion? =
    if (tvboxTitleKey(title).length < 5) null else hits.take(5).mapNotNull(::tvboxRegionOfHit).distinct().singleOrNull()

private val TAIL_YEAR = Regex("""(.*[\u4e00-\u9fff]{2})\s*((?:19[5-9]|20[0-3])[0-9])""")


internal fun tvboxWithoutTailYear(title: String): Pair<String, Int>? =
    TAIL_YEAR.matchEntire(title.trim())?.let { it.groupValues[1] to it.groupValues[2].toInt() }

private val TAIL_WORD = Regex("""(.{3,}?)[\s:：·—-]*(?:续篇|续集|续作|新篇|新章|完结篇|最终[章季]|特别篇|番外篇?|剧场版|真人版|重制版|修复版|终极版|导演剪辑版|加长版|未删减版|完整版)""")


internal fun tvboxWithoutTailWord(title: String): String? = TAIL_WORD.matchEntire(title.trim())?.groupValues?.get(1)

private val FILM_REMARKS = Regex("(?i)(?<![a-z])(?:hd|tc|ts|bd|web|dvd|remux)|[48]k|1080p|2160p|蓝光|高清|超清|抢先|正片|上映")


internal fun tvboxLooksFilm(v: TvVod): Boolean = !tvboxLooksSeries(null, v.remarks) && FILM_REMARKS.containsMatchIn(v.remarks.orEmpty())

private val SURE_FILM = Regex("(?i)(?<![a-z])(?:hd|tc|ts|bd)(?![a-z])|抢先|上映|院线")


internal fun tvboxIsFilm(v: TvVod, film: Boolean): Boolean? =
    if (tvboxLooksSeries(null, v.remarks)) false else if (film || SURE_FILM.containsMatchIn(v.remarks.orEmpty())) true else null




internal class TvBoxAreas(val key: String, val home: List<String>, val abroad: List<String>) {
    fun of(region: TvBoxRegion) = if (region == TvBoxRegion.Home) home else abroad
}

private val AREA_KEYS = setOf("area", "region", "country", "diqu")

private val AREA_NAME = Regex("地区|地域|国家|区域|产地")


internal fun tvboxIsAreaFilter(key: String, name: String): Boolean = key.lowercase() in AREA_KEYS || AREA_NAME.containsMatchIn(name)


internal fun tvboxAreas(filters: List<TvFilter>?): TvBoxAreas? {
    val f = filters?.firstOrNull { tvboxIsAreaFilter(it.key, it.name) } ?: return null
    val sides = f.options.filter { it.value.isNotBlank() }.groupBy({ tvboxRegionOfArea(it.name) ?: tvboxRegionOfArea(it.value) }, { it.value })
    val home = sides[TvBoxRegion.Home].orEmpty().distinct().take(3)
    val abroad = sides[TvBoxRegion.Abroad].orEmpty().distinct().take(5)
    return if (home.isEmpty() || abroad.isEmpty()) null else TvBoxAreas(f.key, home, abroad)
}


internal fun tvboxInterleave(lists: List<List<TvVod>>): List<TvVod> {
    val seen = HashSet<String>()
    val out = ArrayList<TvVod>()
    for (i in 0 until (lists.maxOfOrNull { it.size } ?: 0)) for (l in lists) l.getOrNull(i)?.let { if (seen.add(it.id)) out += it }
    return out
}





internal class TvBoxAreaPager(private val key: String, values: List<String>, private val ask: suspend (filters: Map<String, String>, page: Int) -> TvPage) {
    private class Cursor(val value: String, var next: Int = 1, var done: Boolean = false)

    private val cursors = values.map { Cursor(it) }
    var ignored: Boolean = false
        private set


    suspend fun next(page: Int): TvPage = coroutineScope {
        val live = cursors.filter { !it.done }
        var error: Exception? = null
        val jobs = live.map { c ->
            async {
                try {
                    ask(mapOf(key to c.value), c.next)
                } catch (e: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    null
                } catch (e: Exception) {
                    error = e
                    null
                }
            }
        }
        kotlinx.coroutines.selects.select<Unit> { for (j in jobs) j.onAwait { } }
        withTimeoutOrNull(GRACE_MS) { for (j in jobs) j.await() }

        if (jobs.none { it.isCompleted && it.await() != null }) for (j in jobs) if (j.await() != null) break
        val lists = ArrayList<List<TvVod>>()
        for ((c, j) in live.zip(jobs)) {
            if (!j.isCompleted) {
                j.cancel()
                continue
            }
            val got = j.await() ?: continue
            lists += got.list
            c.done = got.list.isEmpty() || c.next >= got.pageCount
            c.next++
        }
        if (lists.isEmpty()) throw error ?: IllegalStateException("站点无响应")
        if (page == 1) {
            val heads = lists.filter { it.isNotEmpty() }.map { l -> l.take(6).map { it.id } }
            ignored = heads.isEmpty() || heads.size > 1 && heads.toSet().size == 1
        }
        TvPage(tvboxInterleave(lists), page, if (cursors.all { it.done }) page else page + 1, 0)
    }

    private companion object {
        const val GRACE_MS = 2_500L
    }
}




internal object TvBoxRegions {
    private class Answer(val side: TvBoxSide)


    private data class Ask(val title: String, val year: Int?, val film: Boolean?, val latin: String?, val strict: Boolean)

    private val lock = Mutex()
    private val gate = Semaphore(8)
    private val answers = HashMap<Ask, Answer>()
    private val busy = HashMap<Ask, Deferred<Answer?>>()
    private var misses = 0
    private var restUntil: TimeMark? = null
    private var client: TmdbClient? = null
    private var readAt: TimeMark? = null


    @kotlin.concurrent.Volatile
    private var told: Map<String, Pair<TvBoxRegion, Int?>> = emptyMap()

    fun learn(name: String, area: String?, year: String? = null) {
        val region = tvboxRegionOfArea(area) ?: return
        val facts = tvboxTitleFacts(tvboxPosterQuery(name))
        val said = region to (tvboxYear(year) ?: facts.year)
        if (facts.title.isBlank() || told[facts.title] == said) return
        told = (if (told.size >= 400) emptyMap() else told) + (facts.title to said)
    }


    private fun toldOf(title: String, year: Int?): TvBoxRegion? =
        told[title]?.takeIf { (_, y) -> y == null || year == null || kotlin.math.abs(y - year) <= 1 }?.first


    internal var answerForTest: (suspend (String) -> TvBoxRegion?)? = null

    internal fun resetForTest() {
        answerForTest = null
        answers.clear()
        busy.clear()
        misses = 0
        restUntil = null
        client = null
        readAt = null
        told = emptyMap()
    }

    private fun askOf(v: TvVod, film: Boolean): Ask {
        val latin = tvboxLatinName(v)
        val facts = tvboxTitleFacts(tvboxPosterQuery(if (latin == null) v.name else v.name.replace(latin, " ")))
        val written = tvboxYear(v.year) ?: YEAR_IN_BRACKETS.find(v.name)?.groupValues?.get(1)?.toInt() ?: tvboxTitleFacts(v.remarks.orEmpty()).year
        val kind = tvboxIsFilm(v, film)
        return Ask(facts.title, written ?: facts.year, kind, latin, strict = kind == true && written != null)
    }

    private val YEAR_IN_BRACKETS = Regex("""[（(\[【]\s*((?:19|20)\d{2})\s*[）)\]】]""")


    suspend fun of(g: AppGraph, v: TvVod, film: Boolean): TvBoxSide? {
        val key = askOf(v, film)
        if (key.title.isBlank()) return null
        toldOf(key.title, key.year)?.let { return TvBoxSide(it, dated = true) }
        val job = lock.withLock {
            answers[key]?.let { return it.side }
            if (restUntil?.hasNotPassedNow() == true) return null
            busy.getOrPut(key) { g.scope.async(Dispatchers.Default) { gate.withPermit { fetch(g, key) } } }
        }
        val got = job.await()
        lock.withLock {
            if (busy.remove(key) != null) {
                if (got != null) {
                    answers[key] = got
                    misses = 0
                } else if (++misses >= 3) {
                    misses = 0
                    restUntil = TimeSource.Monotonic.markNow() + 3.minutes
                }
            }
        }
        return got?.side
    }

    private suspend fun fetch(g: AppGraph, asked: Ask): Answer? {
        answerForTest?.let { return Answer(TvBoxSide(it(asked.title))) }
        val film = asked.film
        return try {
            val c = clientOf(g) ?: return null
            withTimeoutOrNull(ASK_MS) {

                suspend fun search(t: String, movies: Boolean, shows: Boolean): Pair<List<TmdbSearchHit>, List<TmdbSearchHit>> {
                    val other = if (movies && shows) async { runCatching { c.searchTv(t, null) } } else null
                    val m = if (movies) c.searchMovie(t, null) else emptyList()
                    return m to if (other != null) other.await().getOrThrow() else if (shows) c.searchTv(t, null) else emptyList()
                }

                suspend fun ask(t: String, y: Int?, strict: Boolean): TvBoxSide? {
                    var (m, s) = search(t, film != false, film != true)
                    tvboxSideOfHits(t, y, m, s, film, strict)?.let { return it }
                    if (film == true) s = c.searchTv(t, null) else if (film == false) m = c.searchMovie(t, null)
                    if (film != null) tvboxSideOfHits(t, y, m, s, film, strict)?.let { return it }
                    val all = if (film == false) s + m else m + s
                    return tvboxRegionOfAll(t, if (strict) all.filter { about(y, it) } else all)?.let { TvBoxSide(it) }
                }

                suspend fun askLatin(name: String): TvBoxSide? {
                    val (m, s) = search(name, film != false, film != true)
                    val side = tvboxSideOfHits(name, asked.year, m, s, film, asked.strict)?.takeIf { it.region != null } ?: tvboxSideOfHits(asked.title, asked.year, m, s, film, asked.strict)
                    return side?.region?.let { TvBoxSide(it, dated = true) }
                }
                Answer(
                    asked.latin?.let { askLatin(it) } ?: ask(asked.title, asked.year, asked.strict) ?: tvboxWithoutTailYear(asked.title)?.let { (t, y) -> ask(t, y, false) }
                        ?: tvboxWithoutTailWord(asked.title)?.let { ask(it, null, false) } ?: TvBoxSide(null),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun clientOf(g: AppGraph): TmdbClient? {
        if (readAt?.let { it.elapsedNow() < 1.minutes } != true) {
            client = SecretsStore(g.deps.secure, g.deps.debug.defaultSecrets).load().tmdbToken?.takeIf { it.isNotBlank() }?.let(::tvboxTmdbClient)
            readAt = TimeSource.Monotonic.markNow()
        }
        return client
    }

    private const val ASK_MS = 6_000L
}








internal class TvBoxRegionShelf(private val g: AppGraph, private val source: () -> TvBoxSource?, private val home: () -> TvHome?) {
    private val pagers = HashMap<String, TvBoxAreaPager>()

    suspend fun fetch(key: String, page: Int): TvPage {
        val tid = plain(key)
        val region = regionOf(key)
        val choice = choiceOf(key)
        val h = home()

        if (region != null && tid.isEmpty()) return TvPage(h?.list.orEmpty(), 1, 1, h?.list?.size ?: 0)
        val s = source() ?: throw IllegalStateException("本设备不支持此站点")
        val areas = if (region == null || nameOf(tid)?.let(::tvboxRegionOfCategory) != null) null else tvboxAreas(h?.filters?.get(tid))
        if (areas != null && region != null) {
            if (page == 1) pagers[key] = TvBoxAreaPager(areas.key, areas.of(region)) { f, p -> s.category(tid, p, choice + f) }
            val pager = pagers[key]
            if (pager != null && !pager.ignored) {
                val got = pager.next(page)
                if (!pager.ignored) return got
            }
        }
        return s.category(tid, page, choice)
    }







    suspend fun sift(key: String, vods: List<TvVod>, part: (List<TvVod>) -> Unit): List<TvVod> {
        val region = regionOf(key) ?: return vods
        val tid = plain(key)
        val name = nameOf(tid)
        if (tvboxMenuList(vods) || tvboxRegionOfCategory(name) != null || pagers[key]?.ignored == false) return vods
        val film = name != null && Regex("电影|影片|剧场").containsMatchIn(name)
        val out = ArrayList<TvVod>()
        val unsure = ArrayList<TvVod>()
        coroutineScope {
            val asks = vods.map { v ->
                when {

                    bothSides(v, vods) || tvboxRegionOf(v) != null -> null
                    else -> async { TvBoxRegions.of(g, v, film) }
                }
            }
            val began = TimeSource.Monotonic.markNow()
            suspend fun answered(ask: Deferred<TvBoxSide?>, until: Long): Boolean {
                val left = until - began.elapsedNow().inWholeMilliseconds
                if (!ask.isCompleted && left > 0) withTimeoutOrNull(left) { ask.join() }
                return ask.isCompleted
            }
            fun put(v: TvVod, side: TvBoxRegion?) {
                if (bothSides(v, vods) || (side ?: tvboxRegionGuess(v)) == region) out += v
            }
            var knows = false
            fun answer(v: TvVod, side: TvBoxSide?) {
                if (side?.region != null || side?.torn == true) knows = true
                val speech = tvboxSpeechOf(v)
                val clash = side?.region != null && !side.dated && speech != null && speech != side.region
                val lost = side?.region == null && speech == null && (side?.torn == true || film || tvboxLooksFilm(v)) && tvboxRegionGuess(v) == TvBoxRegion.Home
                if (clash || lost) unsure += v else put(v, side?.region)
            }
            var shown = false
            fun show(enough: Int) {
                if (shown || out.size < enough) return
                shown = true
                part(out.toList())
            }
            val later = ArrayList<Int>()
            for ((i, v) in vods.withIndex()) {
                val ask = asks[i]
                when {
                    ask == null -> put(v, tvboxRegionOf(v))
                    answered(ask, SIFT_MS) -> answer(v, ask.await())
                    else -> later += i
                }
                if (i < vods.lastIndex) show(PART)
            }
            if (later.isNotEmpty() && later.size == asks.count { it != null }) {
                out.clear()
                unsure.clear()
                for (v in vods) put(v, tvboxRegionOf(v))
            } else for (i in later) {
                show(ROW)
                val ask = asks[i] ?: continue
                if (answered(ask, if (shown) REST_MS else HARD_MS)) answer(vods[i], ask.await()) else put(vods[i], null)
            }

            if (knows || region == TvBoxRegion.Home) out += unsure

            for (ask in asks) ask?.cancel()
        }
        return out
    }

    private fun bothSides(v: TvVod, all: List<TvVod>) = !v.opensDetail && !tvboxFilmFolder(v, all)

    private fun nameOf(tid: String): String? = home()?.categories?.firstOrNull { it.id == tid }?.name

    companion object {
        private const val MARK = "\u0002"
        private const val CHOICE = "\u0003"


        private const val SIFT_MS = 3_500L
        private const val HARD_MS = 6_500L
        private const val REST_MS = 12_000L
        private const val PART = 14
        private const val ROW = 7


        fun key(tid: String, region: TvBoxRegion?, choice: Map<String, String> = emptyMap()): String =
            tid + (if (region != null) MARK + region.name else "") + (if (choice.isNotEmpty()) CHOICE + tvboxFilterText(choice) else "")
        fun plain(key: String): String = key.substringBefore(CHOICE).substringBefore(MARK)
        fun regionOf(key: String): TvBoxRegion? = key.substringBefore(CHOICE).substringAfter(MARK, "").let { n -> TvBoxRegion.entries.firstOrNull { it.name == n } }
        fun choiceOf(key: String): Map<String, String> = tvboxFilterOf(key.substringAfter(CHOICE, ""))
    }
}


internal fun tvboxSplits(home: TvHome?, drive: Boolean): Boolean {
    if (home == null || drive || tvboxMenuList(home.list)) return false
    if (home.list.isEmpty() && home.categories.isEmpty()) return false
    val sides = home.categories.map { tvboxRegionOfCategory(it.name) }.toSet()
    return sides.isEmpty() || null in sides || sides.size > 1
}


internal fun tvboxShelves(categories: List<TvCategory>, region: TvBoxRegion): List<TvCategory> =
    categories.filter { c -> tvboxRegionOfCategory(c.name).let { it == null || it == region } }
