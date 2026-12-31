package com.gugaart.ui.player

import androidx.compose.runtime.mutableStateMapOf
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.core.DanmakuMatchInput
import com.gugugaga.danmaku.match.DanmakuAnime
import com.gugugaga.danmaku.match.DanmakuPhase
import com.gugugaga.danmaku.match.MatchCandidate
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
























object DanmakuSeasonGuard {

    private val inputs = mutableStateMapOf<String, DanmakuMatchInput>()


    private val facts = HashMap<String, SeasonFacts>()
    private val checked = HashSet<String>()
    private val blocked = HashMap<String, String>()


    private val corrected = HashSet<String>()


    var userChose: String? = null
        set(v) {
            field = v
            DanmakuFinder.forget(v)
        }

    fun record(itemId: String, input: DanmakuMatchInput, seasonFacts: SeasonFacts? = null) {
        inputs[itemId] = input
        if (seasonFacts != null) facts[itemId] = seasonFacts
    }


    fun known(itemId: String?): Boolean = itemId != null && itemId in inputs


    fun targetSeason(itemId: String?): Int? = itemId?.let { inputs[it] }?.takeIf { it.kind == "episode" && !it.isSpecial }?.seasonNumber


    fun seasonFacts(itemId: String?): SeasonFacts? = itemId?.let { facts[it] }


    fun status(itemId: String?): String? = itemId?.let { blocked[it] ?: DanmakuFinder.status(it) }





    fun seasonKey(itemId: String?): SeasonKey? {
        val input = itemId?.let { inputs[it] } ?: return null
        val season = targetSeason(itemId) ?: return null
        val f = facts[itemId]
        if (season < 1 || (season < 2 && (f?.lastSeason ?: 1) < 2)) return null
        return SeasonKey(input.title, season, f)
    }






    fun manualQuery(itemId: String?): String? = seasonKey(itemId)?.let { danmakuSeasonQuery(it.series, it.season, it.facts?.name) }
        ?: itemId?.takeIf { com.gugaart.ui.tvbox.TvBoxRef.isTvBox(it) }?.let { inputs[it]?.title?.trim()?.takeIf { t -> t.isNotEmpty() } }


    suspend fun check(d: PlayerDanmaku, itemId: String?): Boolean {

        if (DanmakuLinks.holds(itemId)) return false

        if (itemId != null && DanmakuFinder.after(d, itemId)) return true
        val st = d.state
        if (itemId == null || st.phase != DanmakuPhase.Ready || userChose == itemId || itemId in corrected) return false
        val input = inputs[itemId] ?: return false
        val season = targetSeason(itemId) ?: return false
        val f = facts[itemId]

        if (season < 1 || (season < 2 && (f?.lastSeason ?: 1) < 2)) return false
        val matched = st.title ?: return false
        if ("$itemId|$matched" in checked) return false
        if (!wrongSeason(matched, input.title, season, f?.year, f?.lastSeason)) return false


        val named = danmakuSeasonQuery(input.title, season, f?.name).takeIf { !genericSeasonName(f?.name, input.title) }
        val queries = (listOfNotNull(named) + seasonQueries(input.title, season) + listOfNotNull(input.title, input.originalTitle)).distinct()
        val hits = queries
            .flatMap { q -> runCatching { d.search(q) }.getOrDefault(emptyList()) }
            .distinctBy { it.animeId }

        currentCoroutineContext().ensureActive()
        if (userChose == itemId || d.state.phase != DanmakuPhase.Ready || d.state.title != matched) return false
        checked.add("$itemId|$matched")
        val right = pickSeasonEntry(hits, input.title, season, input.episodeNumber ?: 1, f?.year, f?.episodes, f?.lastSeason)
        if (right != null) {
            corrected.add(itemId)
            if (!DanmakuFinder.adopt(d, itemId, candidateOf(right))) d.pickManual(right)
            return true
        }

        blocked[itemId] = "暂无第 ${season} 季的弹幕"
        d.loadItems(emptyList())
        return true
    }


    internal fun trust(itemId: String) {
        corrected.add(itemId)
        blocked.remove(itemId)
    }

    internal fun inputOf(itemId: String): DanmakuMatchInput? = inputs[itemId]


    fun reset() {
        inputs.clear()
        facts.clear()
        checked.clear()
        blocked.clear()
        corrected.clear()
        userChose = null
    }
}



private val CN_DIGITS = mapOf('一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)


fun cnNumber(s: String): Int? {
    s.toIntOrNull()?.let { return it }
    if (s.isEmpty()) return null
    if (s == "十") return 10
    val ten = s.indexOf('十')
    if (ten < 0) return if (s.length == 1) CN_DIGITS[s[0]] else null
    val hi = if (ten == 0) 1 else CN_DIGITS[s[0]] ?: return null
    val lo = if (ten == s.length - 1) 0 else CN_DIGITS[s[ten + 1]] ?: return null
    return hi * 10 + lo
}


fun cnNumeral(n: Int): String {
    val d = "零一二三四五六七八九"
    return when {
        n < 10 -> d[n].toString()
        n == 10 -> "十"
        n < 20 -> "十" + d[n % 10]
        n < 100 -> d[n / 10] + "十" + (if (n % 10 == 0) "" else d[n % 10].toString())
        else -> n.toString()
    }
}

private val SEASON_PATTERNS = listOf(
    Regex("""第\s*([0-9一二两三四五六七八九十]+)\s*[季期部]"""),
    Regex("""(?i)season\s*([0-9]+)"""),
    Regex("""(?i)(?:^|[^a-z0-9])s([0-9]{1,2})(?:[^0-9]|$)"""),
    Regex("""(?i)([0-9]+)(?:st|nd|rd|th)\s*season"""),
)

private val EN_ORDINALS = listOf(
    "first", "second", "third", "fourth", "fifth", "sixth",
    "seventh", "eighth", "ninth", "tenth", "eleventh", "twelfth",
)


private val ORDINAL_STAGE = Regex(
    """(?i)(first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|eleventh|twelfth)\s*(?:stage|season)\b""",
)


private val FINAL_MARK = Regex("""(?i)\bfinal\s*(?:stage|season)\b|最终[季部期]|完结季|终季""")


sealed class SeasonWord {
    data class Num(val n: Int) : SeasonWord()
    object Final : SeasonWord()
}


fun seasonWordOf(title: String): SeasonWord? {
    for (p in SEASON_PATTERNS) p.find(title)?.groupValues?.get(1)?.let { cnNumber(it) }?.let { return SeasonWord.Num(it) }
    ORDINAL_STAGE.find(title)?.groupValues?.get(1)?.let { w ->
        EN_ORDINALS.indexOf(w.lowercase()).takeIf { it >= 0 }?.let { return SeasonWord.Num(it + 1) }
    }
    if (FINAL_MARK.containsMatchIn(title)) return SeasonWord.Final
    return null
}


fun danmakuSeasonOf(title: String, lastSeason: Int? = null): Int? = when (val w = seasonWordOf(title)) {
    is SeasonWord.Num -> w.n
    SeasonWord.Final -> lastSeason
    null -> null
}


fun danmakuCore(title: String, dropSeason: Boolean = true): String {
    var s = title.replace(Regex("""\s*from\s+\S+\s*$"""), "").replace(Regex("""【[^】]*】"""), "").replace(Regex("""\s*[(（]\d{4}[)）]"""), "")
    if (dropSeason) {
        for (p in SEASON_PATTERNS) s = s.replace(p, " ")
        s = s.replace(ORDINAL_STAGE, " ").replace(FINAL_MARK, " ")
    }
    return s.trim()
}


private fun danmakuTitleOnly(title: String): String = title.replace(Regex("""\s*[(（]\d{4}[)）]\s*$"""), "")


fun normTitle(s: String): String = buildString {
    for (ch in s) {
        val c = if (ch in '！'..'～') (ch - 0xFEE0) else ch
        if (c.isLetterOrDigit()) append(c.lowercaseChar())
    }
}

private val TITLE_YEAR = Regex("""[(（]\s*(\d{4})\s*[)）]""")


fun danmakuTitleYear(title: String): Int? =
    TITLE_YEAR.find(title)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 1800 }


private val TAIL_NUMERALS = mapOf(
    "二" to 2, "三" to 3, "四" to 4, "五" to 5, "六" to 6, "七" to 7, "八" to 8, "九" to 9, "十" to 10,
    "ii" to 2, "iii" to 3, "iv" to 4, "vi" to 6, "ⅱ" to 2, "ⅲ" to 3, "ⅳ" to 4, "ⅴ" to 5,
)


fun tailSeason(title: String, seriesTitle: String): Int? {
    val tail = titleTail(title, seriesTitle) ?: return null
    return tail.toIntOrNull()?.takeIf { it in 2..60 } ?: TAIL_NUMERALS[tail]
}


fun tailYear(title: String, seriesTitle: String): Int? = titleTail(title, seriesTitle)?.toIntOrNull()?.takeIf { it in 1990..2100 }

private fun titleTail(title: String, seriesTitle: String): String? {
    val series = normTitle(seriesTitle)
    val core = normTitle(danmakuCore(title))
    return if (series.isNotEmpty() && core.length > series.length && core.startsWith(series)) core.substring(series.length) else null
}


fun danmakuYearOf(a: DanmakuAnime): Int? =
    a.startDate.take(4).toIntOrNull()?.takeIf { it > 1800 } ?: danmakuTitleYear(a.title)


private val NON_TV_TYPE = Regex("""(?i)电影|剧场版|剧场|ova|oad|movie|film""")


private val NON_SEASON_TITLE = Regex("""(?i)extra\s*stage|battle\s*stage|legend|新剧场版|续作|别名|真人版""")


private val BRACKET_NON_TV = Regex("""(?i)【[^】]*(电影|剧场版|ova|oad|movie)[^】]*】""")





fun seasonExcluded(title: String, type: String, typeDescription: String, season: Int): Boolean {
    if (season == 0) return false
    return NON_TV_TYPE.containsMatchIn(type) || NON_TV_TYPE.containsMatchIn(typeDescription) ||
        BRACKET_NON_TV.containsMatchIn(title) || NON_SEASON_TITLE.containsMatchIn(title)
}








fun seasonTier(
    title: String,
    year: Int?,
    seriesTitle: String,
    season: Int,
    seasonYear: Int?,
    lastSeason: Int? = null,
): Int? {
    val series = normTitle(seriesTitle)
    val core = normTitle(danmakuCore(title))
    if (!core.startsWith(series)) return null
    val word = danmakuSeasonOf(title, lastSeason) ?: tailSeason(title, seriesTitle)
    if (word != null) return if (word != season) null else if (year != null && seasonYear != null && abs(year - seasonYear) >= 2) null else 2

    val aired = tailYear(title, seriesTitle) ?: year
    if (aired != null && seasonYear != null) {
        val d = aired - seasonYear
        return when {
            d == 0 -> 1
            abs(d) == 1 -> 0
            else -> null
        }
    }

    return if (core == series && season == 1) -1 else null
}






fun wrongSeason(matchedTitle: String, seriesTitle: String, season: Int, seasonYear: Int? = null, lastSeason: Int? = null): Boolean {
    val marked = danmakuSeasonOf(matchedTitle, lastSeason) ?: tailSeason(danmakuTitleOnly(matchedTitle), seriesTitle)
    if (marked != null) return marked != season
    if (seasonExcluded(matchedTitle, "", "", season)) return true
    if (seasonTier(matchedTitle, danmakuTitleYear(matchedTitle), seriesTitle, season, seasonYear, lastSeason) != null) return false
    return normTitle(danmakuCore(matchedTitle)) == normTitle(seriesTitle)
}


fun seasonQueries(seriesTitle: String, season: Int): List<String> =
    listOf("$seriesTitle 第${cnNumeral(season)}季", "$seriesTitle 第${season}季").distinct()


val DANMAKU_SOURCE_PRIORITY = listOf("bilibili", "tencent", "iqiyi", "youku", "mgtv", "dandan", "migu", "360")

private fun sourceRank(source: String, priority: List<String>): Int =
    priority.indexOf(source.lowercase()).takeIf { it >= 0 } ?: priority.size







fun pickSeasonEntry(
    hits: List<DanmakuAnime>,
    seriesTitle: String,
    season: Int,
    episode: Int,
    seasonYear: Int? = null,
    seasonEpisodes: Int? = null,
    lastSeason: Int? = null,
    sourcePriority: List<String> = DANMAKU_SOURCE_PRIORITY,
): DanmakuAnime? {
    val series = normTitle(seriesTitle)
    val scored = hits.mapNotNull { a ->
        if (seasonExcluded(a.title, a.type, a.typeDescription, season)) return@mapNotNull null
        val tier = seasonTier(a.title, danmakuYearOf(a), seriesTitle, season, seasonYear, lastSeason) ?: return@mapNotNull null

        val penalty = if (seasonEpisodes != null && seasonEpisodes > 0 && a.episodeCount > 0 && a.episodeCount * 2 < seasonEpisodes) 1 else 0
        a to (tier - penalty)
    }
    if (scored.isEmpty()) return null
    val best = scored.maxOf { it.second }
    val pool = scored.filter { it.second == best }.map { it.first }
    val exact = pool.filter { normTitle(danmakuCore(it.title)) == series }
    val candidates = exact.ifEmpty { pool }
    val ranked = candidates.sortedWith(
        compareByDescending<DanmakuAnime> { it.episodeCount >= episode }
            .thenByDescending { it.episodeCount }
            .thenBy { sourceRank(it.source, sourcePriority) }
            .thenBy { it.animeId },
    )
    val top = ranked.first()
    val second = ranked.getOrNull(1) ?: return top
    val sameWork = normTitle(danmakuCore(top.title)) == normTitle(danmakuCore(second.title)) && danmakuYearOf(top) == danmakuYearOf(second)
    if (!sameWork && abs(top.episodeCount - second.episodeCount) <= 3) return null
    return top
}











data class SeasonKey(val series: String, val season: Int, val facts: SeasonFacts? = null)

private val GENERIC_SEASON_NAME = Regex("""(?i)^(?:第\s*[0-9一二两三四五六七八九十]+\s*[季部期]|season\s*[0-9]+|s\s*[0-9]+|series\s*[0-9]+)$""")


fun genericSeasonName(name: String?, series: String = ""): Boolean {
    var n = name?.trim().orEmpty()
    val s = series.trim()
    if (s.isNotEmpty() && n.startsWith(s, ignoreCase = true)) n = n.substring(s.length).trim()
    return n.isEmpty() || GENERIC_SEASON_NAME.matches(n)
}





fun danmakuSeasonQuery(series: String, season: Int, seasonName: String?): String {
    val name = seasonName?.trim().orEmpty()
    if (!genericSeasonName(name, series)) return if (normTitle(name).startsWith(normTitle(series))) name else "$series $name"
    return "$series 第${cnNumeral(season)}季"
}


private fun seasonRankOf(title: String, year: Int?, type: String, typeDescription: String, k: SeasonKey): Int? {
    if (seasonExcluded(title, type, typeDescription, k.season)) return null
    return seasonTier(title, year, k.series, k.season, k.facts?.year, k.facts?.lastSeason)
}


private fun <T> seasonFirst(list: List<T>, k: SeasonKey?, rank: (T, SeasonKey) -> Int?): List<T> {
    if (k == null || list.size < 2) return list
    return list.mapIndexed { i, t -> Triple(t, rank(t, k), i) }
        .sortedWith(compareBy<Triple<T, Int?, Int>> { if (it.second == null) 1 else 0 }.thenByDescending { it.second ?: 0 }.thenBy { it.third })
        .map { it.first }
}


fun candidatesSeasonFirst(cands: List<MatchCandidate>, k: SeasonKey?): List<MatchCandidate> =
    seasonFirst(cands, k) { c, key -> if (c.eliminated) null else seasonRankOf(c.title, c.year, c.kind, c.typeLabel, key) }


fun hitsSeasonFirst(hits: List<DanmakuAnime>, k: SeasonKey?): List<DanmakuAnime> =
    seasonFirst(hits, k) { a, key -> seasonRankOf(a.title, danmakuYearOf(a), a.type, a.typeDescription, key) }





fun seasonAltQueries(cands: List<MatchCandidate>, k: SeasonKey?, main: String?, max: Int = 2): List<String> {
    if (k == null) return emptyList()
    val seen = hashSetOf(normTitle(k.series))
    main?.let { seen += normTitle(it) }
    return candidatesSeasonFirst(cands, k).asSequence()
        .filter { !it.eliminated && (seasonRankOf(it.title, it.year, it.kind, it.typeLabel, k) ?: -1) >= 1 }
        .map { c -> c.base.trim().ifEmpty { danmakuCore(c.title, dropSeason = false) } }
        .filter { it.isNotEmpty() && seen.add(normTitle(it)) }
        .take(max)
        .toList()
}
