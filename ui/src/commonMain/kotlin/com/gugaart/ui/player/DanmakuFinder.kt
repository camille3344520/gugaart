package com.gugaart.ui.player

import androidx.compose.runtime.mutableStateMapOf
import com.gugugaga.app.AppGraph
import com.gugugaga.app.danmakuUserAgent
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.core.DanmakuMatchInput
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.Transport
import com.gugugaga.core.platformHttpClient
import com.gugugaga.danmaku.match.DanmakuAnime
import com.gugugaga.danmaku.match.DanmakuApiClient
import com.gugugaga.danmaku.match.DanmakuEpisode
import com.gugugaga.danmaku.match.DanmakuPhase
import com.gugugaga.danmaku.match.Features
import com.gugugaga.danmaku.match.Mapping
import com.gugugaga.danmaku.match.MatchCandidate
import com.gugugaga.danmaku.match.MatchEpisode
import com.gugugaga.danmaku.match.MatchResult
import com.gugugaga.danmaku.match.MatchRunOptions
import com.gugugaga.danmaku.match.MatchStatus
import com.gugugaga.danmaku.match.MatcherPort
import com.gugugaga.danmaku.match.Refresh
import com.gugugaga.danmaku.match.TitleRelation
import com.gugugaga.danmaku.match.WorkKind
import com.gugugaga.danmaku.match.classifyKind
import com.gugugaga.danmaku.match.parseCandidateTitle
import com.gugugaga.danmaku.match.toMatchInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull


















internal interface DanmakuBook {
    suspend fun search(keyword: String): List<DanmakuAnime>


    suspend fun episodes(anime: DanmakuAnime): List<DanmakuEpisode>?
}


internal class DanmakuFound(val anime: DanmakuAnime, val pick: EpisodePick, val ownSeason: Boolean)


internal data class DanmakuAlias(val name: String, val season: Int?, val year: Int?, val exact: Boolean = false)

private val VARIETY = Regex("(?i)综艺|真人秀|脱口秀|选秀|访谈|reality|talk|game.?show|variety")
private val TITLE_TAIL = Regex("^(.*\\p{L}{2,}.*?)\\s*(\\d{1,4})$")


internal fun danmakuVariety(input: DanmakuMatchInput): Boolean = input.kind == "episode" && !input.isSpecial &&
    (input.genres.orEmpty().any { VARIETY.containsMatchIn(it) } || looksLikeIssue(input.episodeTitle))


internal fun danmakuWanted(input: DanmakuMatchInput, facts: SeasonFacts?): EpisodeWanted {
    val s = input.seasonNumber ?: 1
    val counts = input.seasonEpisodeCounts
    return EpisodeWanted(
        season = s,
        episode = input.episodeNumber ?: 1,
        title = input.episodeTitle,
        date = dayOf(input.premiereDate),
        count = counts?.get(s) ?: facts?.episodes,
        before = if (s <= 1) 0 else (1 until s).map { counts?.get(it) ?: return@map null }.let { l -> if (l.any { it == null }) null else l.sumOf { it!! } },
    )
}


internal fun danmakuAliases(input: DanmakuMatchInput, facts: SeasonFacts?): List<DanmakuAlias> {
    val s = input.seasonNumber ?: 1
    val year = facts?.year ?: input.seasonYears?.get(s) ?: (input.seriesYear.takeIf { s == 1 }) ?: input.year
    val names = listOfNotNull(input.title, input.originalTitle).map { it.trim() }.filter { normTitle(it).isNotEmpty() }.distinctBy { normTitle(it) }
    return buildList {
        for (n in names) add(DanmakuAlias(n, s, year))

        if (finalSeasonBase(input.title) != null) add(DanmakuAlias(input.title, null, year, exact = true))
        val own = facts?.name?.trim().orEmpty()
        if (own.isNotEmpty() && !genericSeasonName(own, input.title)) {
            if (normTitle(own).startsWith(normTitle(input.title))) add(DanmakuAlias(own, null, year, exact = true))
            else {
                add(DanmakuAlias(input.title + own, null, year, exact = true))
                if (normTitle(own).length >= 4) add(DanmakuAlias(own, null, year, exact = true))
            }
        }

        if (s == 1) TITLE_TAIL.find(input.title.trim())?.let { m ->
            val base = m.groupValues[1].trim()
            val n = m.groupValues[2].toInt()
            if (n in 2..30) add(DanmakuAlias(base, n, year))
            if (n in 1990..2100) add(DanmakuAlias(base, null, n))
        }
    }
}


internal fun danmakuEntryTier(a: DanmakuAnime, aliases: List<DanmakuAlias>, season: Int, lastSeason: Int?): Int? {
    if (seasonExcluded(a.title, a.type, a.typeDescription, season)) return null

    if (parseCandidateTitle(a.title).markers.any { m -> m.extra && aliases.none { normTitle(m.text) in normTitle(it.name) } }) return null
    val core = normTitle(danmakuCore(a.title))
    val whole = normTitle(danmakuCore(a.title, dropSeason = false))
    return aliases.mapNotNull { al ->
        val name = normTitle(al.name)
        when {
            al.exact -> 2.takeIf { core == name || whole == name }
            al.season != null -> seasonTier(a.title, danmakuYearOf(a), al.name, al.season, al.year, lastSeason)
                ?: (-2).takeIf { core == name && danmakuSeasonOf(a.title, lastSeason) == null }
            else -> 1.takeIf { core.startsWith(name) && danmakuSeasonOf(a.title, lastSeason) == null && (tailYear(a.title, al.name) ?: danmakuYearOf(a)) == al.year }
                ?: (-2).takeIf { core == name && danmakuSeasonOf(a.title, lastSeason) == null }
        }
    }.maxOrNull()
}


internal fun danmakuEntries(hits: List<DanmakuAnime>, aliases: List<DanmakuAlias>, season: Int, lastSeason: Int?, variety: Boolean): List<Pair<DanmakuAnime, Int>> {
    val names = aliases.map { normTitle(it.name) }.toSet()
    return hits.distinctBy { it.animeId }.mapNotNull { a -> danmakuEntryTier(a, aliases, season, lastSeason)?.let { a to it } }
        .sortedWith(
            compareByDescending<Pair<DanmakuAnime, Int>> { it.second }
                .thenByDescending { normTitle(danmakuCore(it.first.title)) in names }
                .thenByDescending { (classifyKind(it.first.type, it.first.typeDescription, parseCandidateTitle(it.first.title).typeLabel) == WorkKind.Variety) == variety }
                .thenBy { DANMAKU_SOURCE_PRIORITY.indexOf(it.first.source.lowercase()).let { i -> if (i < 0) 99 else i } }
                .thenByDescending { it.first.episodeCount }
                .thenBy { it.first.animeId },
        )
}




internal fun danmakuChains(hits: List<DanmakuAnime>, title: String): List<List<DanmakuAnime>> {
    val series = normTitle(title)
    class Part(val a: DanmakuAnime, val season: Int, val part: Int)
    val parts = hits.distinctBy { it.animeId }.mapNotNull { a ->
        if (seasonExcluded(a.title, a.type, a.typeDescription, 1)) return@mapNotNull null
        val info = parseCandidateTitle(a.title)
        if (info.markers.any { it.extra }) return@mapNotNull null
        val word = (seasonWordOf(a.title) as? SeasonWord.Num)?.n ?: tailSeason(a.title, title)

        val last = seasonWordOf(a.title) is SeasonWord.Final
        val core = normTitle(danmakuCore(a.title))

        if (core != series && tailSeason(a.title, title) == null && info.compact != series) return@mapNotNull null
        Part(a, if (last) FINAL_SEASON else word ?: 1, info.part ?: 1)
    }
    return parts.groupBy { it.a.source }.values.mapNotNull { mine ->
        val row = mine.sortedByDescending { it.a.episodeCount }.distinctBy { it.season to it.part }.sortedWith(compareBy({ it.season }, { it.part }))
        val out = ArrayList<Part>()
        for (p in row) {
            val prev = out.lastOrNull()
            val follows = if (prev == null) p.season == 1 && p.part == 1 else (p.season == prev.season && p.part == prev.part + 1) || ((p.season == prev.season + 1 || p.season == FINAL_SEASON) && p.part == 1)
            if (!follows) break
            out += p
        }
        out.map { it.a }.takeIf { it.size >= 2 }
    }.sortedWith(compareByDescending<List<DanmakuAnime>> { it.size }.thenBy { l -> DANMAKU_SOURCE_PRIORITY.indexOf(l[0].source.lowercase()).let { if (it < 0) 99 else it } })
}


private const val FINAL_SEASON = 99


internal fun finalSeasonBase(title: String): String? =
    if (seasonWordOf(title) is SeasonWord.Final) danmakuCore(title).trim(' ', '·', ':', '：', '-').takeIf { it.length >= 2 && it != title.trim() } else null


internal fun danmakuQueries(input: DanmakuMatchInput, facts: SeasonFacts?): List<String> {
    val s = input.seasonNumber ?: 1
    val base = danmakuAliases(input, facts).firstOrNull { !it.exact && it.season != s }
    val own = facts?.name?.takeIf { !genericSeasonName(it, input.title) }
    return buildList {
        if (own != null) add(danmakuSeasonQuery(input.title, s, own))
        if (s > 1) add(seasonQueries(input.title, s).first())
        base?.season?.let { add("${base.name} 第${cnNumeral(it)}季") }
        add(input.title)
        if (base != null) add(base.name)
        finalSeasonBase(input.title)?.let { add(it) }
        if (own != null && normTitle(own).length >= 4) add(own)
        input.originalTitle?.let { add(it) }
    }.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { normTitle(it) }.take(4)
}





internal suspend fun findDanmaku(
    input: DanmakuMatchInput,
    facts: SeasonFacts?,
    known: List<DanmakuAnime>,
    book: DanmakuBook,
    bound: DanmakuAnime? = null,
    only: Boolean = false,
    skip: Set<Long> = emptySet(),

    trace: (String) -> Unit = {},
): DanmakuFound? = coroutineScope {
    try {
        findDanmakuIn(this, input, facts, known, book, bound, only, skip, trace)
    } finally {

        coroutineContext.cancelChildren()
    }
}

private suspend fun findDanmakuIn(
    scope: CoroutineScope, input: DanmakuMatchInput, facts: SeasonFacts?, known: List<DanmakuAnime>, book: DanmakuBook,
    bound: DanmakuAnime?, only: Boolean, skip: Set<Long>, trace: (String) -> Unit,
): DanmakuFound? {
    val want = danmakuWanted(input, facts)
    val variety = danmakuVariety(input)
    val aliases = danmakuAliases(input, facts)
    val series = finalSeasonBase(input.title) ?: input.title
    val tried = HashSet(skip)
    var opened = 0

    var seasonSeen = false

    suspend fun open(a: DanmakuAnime, tier: Int): DanmakuFound? {

        if (!variety && want.season > 1 && tier < 1) return null
        if (opened >= 8 || !tried.add(a.animeId)) return null
        opened++
        val eps = book.episodes(a)?.takeIf { it.isNotEmpty() }
        if (eps == null) trace("条目「${a.title}」服务器打不开")
        if (eps == null) return null
        if (tier >= 1) seasonSeen = true
        val listed = issueListed(eps)
        val pick = if (variety || listed) pickIssue(eps, want) ?: (if (listed) null else pickInSeason(eps, want)) else pickInSeason(eps, want)
        val what = if (pick == null && variety) eps.take(40).joinToString(" / ") { it.title.replace("【${a.source}】", "").trim().take(26) } else "${eps.first().title} … ${eps.last().title}"
        trace("条目「${a.title}」${eps.size} 条（$what）→ ${pick?.let { it.episode.title + "，" + it.why } ?: "没有这一集"}")

        return pick?.takeIf { tier > -2 || it.byDay }?.let { DanmakuFound(a, it, ownSeason = tier > -2) }
    }

    if (bound != null) {
        open(bound, 2)?.let { return it }
    }
    if (only) return null
    val hits = ArrayList(known)
    for ((a, tier) in danmakuEntries(hits, aliases, want.season, facts?.lastSeason, variety).take(4)) open(a, tier)?.let { return it }

    val searches = danmakuQueries(input, facts).mapIndexed { n, q -> q to scope.async(start = if (n < 2) CoroutineStart.DEFAULT else CoroutineStart.LAZY) { runCatching { book.search(q) } } }
    for ((n, s) in searches.withIndex()) {

        if (n > 0 && seasonSeen && (variety || series == input.title)) break
        val (q, job) = s
        val got = job.await().getOrThrow()
        trace("搜「$q」→ ${got.size} 个${got.take(6).joinToString("") { "「${it.title}」" }}")
        val fresh = got.filter { n -> hits.none { it.animeId == n.animeId } }
        hits += fresh
        for ((a, tier) in danmakuEntries(fresh, aliases, want.season, facts?.lastSeason, variety).take(4)) open(a, tier)?.let { return it }
    }
    if (variety) return null


    val abs = absoluteOf(want) ?: return null
    if (want.season > 1) {
        val whole = hits.filter { normTitle(danmakuCore(it.title)) == normTitle(input.title) && seasonWordOf(it.title) == null && it.episodeCount >= abs }
        for (a in whole.sortedByDescending { it.episodeCount }.take(2)) {
            val eps = book.episodes(a) ?: continue
            pickInWhole(eps, want)?.let {
                trace("整部一条「${a.title}」从头数第 $abs 集 → ${it.episode.title}")
                return DanmakuFound(a, it, ownSeason = false)
            }
        }
    }

    if ((facts?.lastSeason ?: want.season) > want.season) return null
    for (chain in danmakuChains(hits, series).take(2)) {
        val loaded = ArrayList<List<DanmakuEpisode>>()
        for (a in chain.take(8)) {
            loaded += book.episodes(a) ?: break
            val hit = pickInChain(loaded, abs) ?: continue

            if (hit.first > 0 && want.count != null && want.season == 1 && want.count - regularCount(loaded[0]) in 0..2) return null
            trace("几季接起来从头数第 $abs 集（${chain.zip(loaded).joinToString("＋") { (c, e) -> "「${c.title}」${regularCount(e)}" }}）→ ${hit.second.episode.title}")
            return DanmakuFound(chain[hit.first], hit.second, ownSeason = false)
        }
    }
    return null
}


internal fun danmakuAskOrder(found: List<DanmakuFound>, input: DanmakuMatchInput, facts: SeasonFacts?): List<DanmakuFound> {
    val rank = danmakuEntries(found.map { it.anime }, danmakuAliases(input, facts), input.seasonNumber ?: 1, facts?.lastSeason, danmakuVariety(input)).map { it.first.animeId }
    return found.sortedBy { f -> rank.indexOf(f.anime.animeId).let { if (it < 0) rank.size else it } }
}


internal fun danmakuCloser(a: DanmakuAnime, b: DanmakuAnime, input: DanmakuMatchInput, facts: SeasonFacts?): Boolean {
    val aliases = danmakuAliases(input, facts)
    val names = aliases.map { normTitle(it.name) }.toSet()
    fun mark(x: DanmakuAnime): Int {
        val tier = danmakuEntryTier(x.copy(startDate = ""), aliases, input.seasonNumber ?: 1, facts?.lastSeason) ?: return Int.MIN_VALUE
        return tier * 2 + if (normTitle(danmakuCore(x.title)) in names) 1 else 0
    }
    return mark(a) > mark(b)
}


internal fun danmakuIdRefused(line: String): Boolean = "自动重试" in line && "返回 404" in line


internal fun danmakuKeptByUser(explain: List<String>): Boolean = explain.any { it.startsWith("绑定：用户手动选择") }


internal fun danmakuEntryAlive(explain: List<String>): Boolean = explain.any { it.startsWith("映射：") && "未命中" in it }


internal class DanmakuFinderSession(
    val matcher: suspend () -> MatcherPort?,
    val book: suspend () -> DanmakuBook?,
    val input: suspend (String) -> DanmakuMatchInput,
    val localKey: (String) -> String?,
    val log: (String) -> Unit,
    val scope: CoroutineScope,
    val trace: (String) -> Unit = {},

    val playing: () -> String?,
)

object DanmakuFinder {
    internal var session: DanmakuFinderSession? = null
        set(v) {
            if (v === field) return
            field = v

            searching?.let { (id, job) ->
                job.cancel()
                if (id !in done) notes.remove(id)
            }
        }


    private val notes = mutableStateMapOf<String, String>()
    private val done = HashSet<String>()


    private val shown = HashSet<String>()


    private val hollow = HashSet<String>()


    private var searching: Pair<String, Job>? = null


    private var refused: String? = null

    fun status(itemId: String): String? = notes[itemId]


    fun showing(d: PlayerDanmaku, itemId: String?): Boolean = d.items.isNotEmpty() && itemId != null && itemId in shown


    fun forget(itemId: String?) {
        if (itemId == null) return
        notes.remove(itemId)
        shown.remove(itemId)
        if (refused == itemId) refused = null
        done.removeAll { it == itemId || it.startsWith("$itemId|") }

        searching?.takeIf { it.first == itemId }?.second?.cancel()
    }


    internal fun takeOver(itemId: String, note: String) {
        forget(itemId)
        shown += itemId
        done += itemId
        notes[itemId] = note
    }


    internal fun note(itemId: String, text: String?) {
        if (text == null) notes.remove(itemId) else notes[itemId] = text
    }


    fun standAside() {
        searching?.second?.cancel()
    }





    suspend fun before(d: PlayerDanmaku, itemId: String): Boolean {
        val s = session ?: return false
        refused = null

        searching?.takeIf { it.first != itemId }?.second?.cancel()

        if (itemId in shown) {
            if (d.items.isNotEmpty()) return true
            forget(itemId)
        }

        if (d.state.phase == DanmakuPhase.Idle) done.removeAll { it.startsWith("$itemId|${DanmakuPhase.Empty}|") || itemId in hollow && it.startsWith("$itemId|") }
        if (itemId in done || DanmakuSeasonGuard.userChose == itemId) return false
        return guarded(s, itemId) {
            val key = s.localKey(itemId)

            val asking = s.scope.async { caught { s.input(itemId) } }
            val input = try {
                val quick = withTimeoutOrNull(INPUT_QUICK_MS) { asking.await() }
                if (quick == null && key != null && s.matcher()?.cachedEpisode(key) != null) {

                    return@guarded false
                }
                (quick ?: asking.await()).getOrThrow()
            } catch (e: CancellationException) {
                asking.cancel()
                throw e
            }
            if (!danmakuVariety(input)) return@guarded false
            val m = s.matcher() ?: return@guarded false
            if (key != null && m.cachedEpisode(key) != null) return@guarded false
            searching?.second?.cancel()
            notes[itemId] = "正在匹配本期弹幕…"

            var late = d.state.phase != DanmakuPhase.Idle
            val empty = ArrayList<DanmakuFound>()
            val job = s.scope.launch {
                guarded(s, itemId) { load(s, m, d, itemId, input, run = { late }, empty = empty) }
                if (itemId !in done) {
                    notes.remove(itemId)

                    if (late && empty.isNotEmpty()) askAgain(s, d, itemId, input, empty)
                }
            }
            searching = itemId to job
            try {
                withTimeoutOrNull(BEFORE_MS) { job.join() }
            } catch (e: CancellationException) {
                job.cancel()
                throw e
            }
            late = true
            itemId in shown
        }
    }


    suspend fun after(d: PlayerDanmaku, itemId: String): Boolean = after(d, itemId, within = false)


    private suspend fun after(d: PlayerDanmaku, itemId: String, within: Boolean): Boolean {
        val s = session ?: return false
        if (DanmakuLinks.holds(itemId)) return false
        val phase = d.state.phase

        if (phase !in AFTER) return false
        if (!within && searching?.let { it.first == itemId && it.second.isActive } == true) return false
        val input = DanmakuSeasonGuard.inputOf(itemId) ?: return false

        val single = input.kind != "episode" || input.isSpecial
        if (single && phase != DanmakuPhase.Empty) return false
        val byHand = DanmakuSeasonGuard.userChose == itemId
        val key = triedKey(itemId, phase, d.state.title, byHand)
        if (key in done || (itemId in done && !byHand)) return false

        if (phase == DanmakuPhase.Ready && !danmakuVariety(input) && d.state.candidates.firstOrNull()?.kind != "综艺") return false
        done += key
        val empty = ArrayList<DanmakuFound>()
        val got = guarded(s, itemId) {
            val m = s.matcher() ?: return@guarded false
            if (!single) return@guarded load(s, m, d, itemId, input, run = { true }, empty = empty)
            foundOf(m.match(input.toMatchInput()))?.let { empty += it }
            false
        }

        if (got || empty.isEmpty() || s.playing() != itemId || (DanmakuSeasonGuard.userChose == itemId) != byHand) return got
        if (within) return askAgain(s, d, itemId, input, empty)

        searching = itemId to s.scope.launch { askAgain(s, d, itemId, input, empty) }
        return false
    }






    private suspend fun askAgain(s: DanmakuFinderSession, d: PlayerDanmaku, itemId: String, input: DanmakuMatchInput, empty: MutableList<DanmakuFound>): Boolean {
        hollow += itemId

        val wrong = d.state.phase == DanmakuPhase.Ready

        val open = { (wrong || d.state.phase != DanmakuPhase.Ready) && d.state.phase != DanmakuPhase.Ambiguous }
        if (!open()) return false

        val order = if (danmakuKeptByUser(d.state.explain)) empty.toList() else danmakuAskOrder(empty, input, DanmakuSeasonGuard.seasonFacts(itemId))
        s.log("弹幕：条目里这一集是空的，稍后再问（最多 ${AGAIN_MS.size} 次）")

        suspend fun forgetAnswers() = guarded(s, itemId) { s.matcher()?.clearLocalComments(); false }
        forgetAnswers()
        for ((n, pause) in AGAIN_MS.withIndex()) {
            delay(pause)

            while (!d.prefsNow().render.enabled) {
                d.settingsState.first { d.prefsNow().render.enabled }
                delay(REOPEN_MS)
            }
            if (s.playing() != itemId) return false
            if (!open()) break
            val got = guarded(s, itemId) {
                val m = s.matcher() ?: return@guarded false
                load(s, m, d, itemId, input, run = { true }, wanted = { open() && d.prefsNow().render.enabled }, empty = empty, one = order[n % order.size])
            }
            if (got) return true
            forgetAnswers()
        }

        return !wrong && danmakuVariety(input) && s.playing() == itemId && d.state.phase == DanmakuPhase.Ready && after(d, itemId, within = true)
    }

    private fun triedKey(itemId: String, phase: DanmakuPhase, title: String?, byHand: Boolean) = "$itemId|$phase|$title|$byHand"









    internal fun heard(d: PlayerDanmaku, itemId: String?, line: String) {
        val s = session ?: return
        if (itemId == null || !danmakuIdRefused(line) || refused == itemId) return
        val st = d.state
        if (!st.fromBinding || danmakuKeptByUser(st.explain) || DanmakuSeasonGuard.userChose == itemId) return
        searching?.let { (id, job) ->
            if (id == itemId && job.isActive) return
            job.cancel()
        }
        refused = itemId
        val job = s.scope.launch {
            val empty = ArrayList<DanmakuFound>()
            var got = false
            val asked = guarded(s, itemId) {
                got = rematch(s, d, itemId, alive = danmakuEntryAlive(st.explain), empty = empty)
                done += triedKey(itemId, DanmakuPhase.Unrecognized, st.title, false)
                true
            }

            if (!asked && d.state.phase in AFTER) after(d, itemId, within = true)

            if (asked && !got && empty.isNotEmpty()) DanmakuSeasonGuard.inputOf(itemId)?.let { askAgain(s, d, itemId, it, empty) }
        }
        searching = itemId to job
    }





    internal suspend fun adopt(d: PlayerDanmaku, itemId: String, cand: MatchCandidate): Boolean {
        val s = session ?: return false
        return guarded(s, itemId) {
            val m = s.matcher() ?: return@guarded false
            val r = m.match(s.input(itemId).toMatchInput())

            if (s.playing() != itemId || DanmakuSeasonGuard.userChose == itemId) return@guarded true
            m.bind(r, cand, "auto")
            d.run()
            true
        }
    }


    private suspend fun rematch(s: DanmakuFinderSession, d: PlayerDanmaku, itemId: String, alive: Boolean, empty: MutableList<DanmakuFound>): Boolean {
        val input = s.input(itemId)
        val m = s.matcher() ?: return false

        val wanted = { d.state.phase != DanmakuPhase.Ready }
        if (alive) return input.kind == "episode" && !input.isSpecial && load(s, m, d, itemId, input, run = { true }, wanted = wanted, empty = empty)
        s.log("弹幕：记着的条目服务器上没有了，重新匹配")
        val fresh = m.match(input.toMatchInput(), MatchRunOptions(ignoreBinding = true, refresh = Refresh.All))
        return load(s, m, d, itemId, input, run = { true }, fresh = fresh, wanted = wanted, empty = empty)
    }


    private suspend fun <T> caught(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun guarded(s: DanmakuFinderSession, itemId: String, block: suspend () -> Boolean): Boolean = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {

        s.log("弹幕：自己找这一集没成（${e::class.simpleName}）")
        false
    }






    private suspend fun load(
        s: DanmakuFinderSession, m: MatcherPort, d: PlayerDanmaku, itemId: String, input: DanmakuMatchInput, run: () -> Boolean, fresh: MatchResult? = null,
        wanted: () -> Boolean = { true }, empty: MutableList<DanmakuFound> = ArrayList(), one: DanmakuFound? = null,
    ): Boolean = coroutineScope {
        val mi = input.toMatchInput()
        val book = s.book() ?: return@coroutineScope false
        val facts = DanmakuSeasonGuard.seasonFacts(itemId)
        val byHand = DanmakuSeasonGuard.userChose == itemId
        fun otherSeason(c: MatchCandidate) = wrongSeason(c.title, input.title, input.seasonNumber ?: 1, facts?.year, facts?.lastSeason)
        val asked = async { fresh ?: m.match(mi) }

        var early: Deferred<Result<DanmakuFound?>>? = null
        val r = withTimeoutOrNull(MATCH_CACHED_MS) { asked.await() } ?: run {
            if (!byHand && one == null) early = async { runCatching { findDanmaku(input, facts, emptyList(), book, trace = s.trace) } }
            asked.await()
        }
        val cands = listOfNotNull(r.best) + r.candidates + r.rejected
        val known = cands.map(::animeOf) + (fresh?.best?.family.orEmpty().map { DanmakuAnime(it.animeId, it.bangumiId, it.title, "", "", "", it.episodeCount, it.source, emptyList()) })
        val bound = r.best?.takeIf { r.fromBinding && (byHand || !otherSeason(it)) }

        val seasons = input.kind == "episode" && ((input.seasonNumber ?: 1) >= 2 || (facts?.lastSeason ?: 1) >= 2)
        var matched = fresh?.takeIf { f ->
            f.status == MatchStatus.Matched && f.episode != null && !danmakuVariety(input) && f.best?.let { !seasons || !otherSeason(it) } == true
        }

        val theirs = danmakuKeptByUser(r.explain)
        val lost = theirs && (d.state.phase == DanmakuPhase.Empty || d.state.phase == DanmakuPhase.Unrecognized && !danmakuEntryAlive(r.explain))
        val skip = HashSet<Long>()
        repeat(if (one == null) 2 else 1) {
            val again = matched?.let(::foundOf)
            matched = null
            if (one == null && again == null && (input.kind != "episode" || input.isSpecial)) return@coroutineScope false
            val found = one ?: again ?: early?.await()?.getOrNull()?.takeIf { it.anime.animeId !in skip } ?: findDanmaku(input, facts, known, book, bound?.let(::animeOf), only = byHand, skip = skip, trace = s.trace) ?: return@coroutineScope false
            if (s.playing() != itemId || !wanted()) return@coroutineScope false

            if (d.state.phase == DanmakuPhase.Ready && r.episode?.episodeId == found.pick.episode.episodeId) return@coroutineScope false
            val key = s.localKey(itemId)
            val cand = cands.firstOrNull { it.animeId == found.anime.animeId } ?: candidateOf(found.anime)
            if (!byHand && DanmakuSeasonGuard.userChose == itemId) return@coroutineScope false
            val ep = found.pick.episode
            val picked = if (again != null) r else r.copy(
                status = MatchStatus.Matched,

                best = if (one == null) cand else candidateOf(found.anime),
                episode = MatchEpisode(ep.episodeId, found.anime.animeId, ep.title, input.episodeNumber ?: 1, Mapping.Direct, input.seasonNumber ?: 1, input.episodeNumber ?: 1),
            )

            if (found !in empty) empty += found
            val loaded = m.loadComments(mi, picked, localKey = null, reSearch = false)
            val got = loaded.comments
            if (got == null || got.notFound || got.items.isEmpty()) {
                s.trace("条目「${found.anime.title}」｜${ep.title}：${if (got?.notFound == true) "服务器不认这个编号" else "没有弹幕"}")
                if (got?.notFound == true) empty -= found else hollow += itemId
                skip += found.anime.animeId
                return@repeat
            }
            if (s.playing() != itemId || !wanted() || !byHand && DanmakuSeasonGuard.userChose == itemId) return@coroutineScope false

            val other = r.best?.takeIf { it.animeId != cand.animeId }
            val blank = other != null && r.fromBinding && (d.state.phase == DanmakuPhase.Empty || empty.any { it.anime.animeId == other.animeId })
            val once = other != null && (lost || blank && (theirs || !danmakuCloser(found.anime, animeOf(other), input, facts)))

            if (found.ownSeason && !once && (fresh != null || r.best?.animeId != cand.animeId || (key != null && m.cachedEpisode(key) != null))) {
                m.bind(r, cand, if (theirs && r.best?.animeId == cand.animeId) "user" else "auto")
            }

            if (key != null) m.loadComments(mi, loaded.result, key, reSearch = false)
            s.log("弹幕：${input.title} S${input.seasonNumber ?: 1}E${input.episodeNumber ?: 1} → ${found.anime.title}｜${ep.title}（${found.pick.why}），${got.items.size} 条")
            DanmakuSeasonGuard.trust(itemId)
            done += itemId
            notes[itemId] = danmakuFoundLine(found, got.items.size, film = input.kind == "movie")

            if (key == null || once || m.cachedEpisode(key) == null) {
                shown += itemId
                d.loadItems(got.items)
            } else if (run()) {
                d.run()
            }
            return@coroutineScope true
        }
        false
    }


    private const val BEFORE_MS = 25_000L
    private const val MATCH_CACHED_MS = 1_200L


    private const val INPUT_QUICK_MS = 250L


    private val AGAIN_MS = longArrayOf(5_000, 15_000, 25_000)


    private const val REOPEN_MS = 1_000L

    private val AFTER = setOf(DanmakuPhase.Ready, DanmakuPhase.Empty, DanmakuPhase.None, DanmakuPhase.Unrecognized, DanmakuPhase.Ambiguous)


    fun reset() {
        session = null
        searching = null
        refused = null
        notes.clear()
        done.clear()
        shown.clear()
        hollow.clear()
    }
}


internal fun danmakuFoundLine(f: DanmakuFound, count: Int, film: Boolean = false): String {
    val t = issueTagOf(f.pick.episode.title, f.pick.episode.airDate)
    val part = when (t.part) { 1 -> "上"; 2 -> "中"; 3 -> "下"; else -> "" }
    val which = when {
        film -> null
        t.number != null -> "第 ${t.number} ${if (t.byIssue) "期" else "集"}$part"
        t.date != null -> "${t.date / 100 % 100} 月 ${t.date % 100} 日$part"
        else -> null
    }
    return listOfNotNull(danmakuCore(f.anime.title, dropSeason = false), which, "$count 条").joinToString(" · ")
}

private fun animeOf(c: MatchCandidate) = DanmakuAnime(
    animeId = c.animeId,
    bangumiId = c.bangumiId,
    title = c.title,
    type = c.typeLabel,
    typeDescription = c.typeLabel,
    startDate = c.year?.let { "$it" }.orEmpty(),
    episodeCount = c.episodeCount,
    source = c.source,
    aliases = emptyList(),
)


private fun foundOf(r: MatchResult): DanmakuFound? {
    val best = r.best ?: return null
    val ep = r.episode ?: return null
    return DanmakuFound(animeOf(best), EpisodePick(DanmakuEpisode(ep.episodeId, ep.title, "${ep.requestedEpisode}"), "重新匹配"), ownSeason = true)
}

internal fun candidateOf(a: DanmakuAnime): MatchCandidate {
    val t = parseCandidateTitle(a.title)
    return MatchCandidate(
        animeId = a.animeId,
        bangumiId = a.bangumiId,
        title = a.title,
        base = t.base,
        year = t.year ?: danmakuYearOf(a),
        kind = "",
        typeLabel = a.typeDescription.ifEmpty { a.type },
        source = a.source,
        episodeCount = a.episodeCount,
        score = 100.0,
        features = Features(),
        relation = TitleRelation.Exact,
        notes = mutableListOf("画报按期数 / 日期找到"),
        family = listOf(com.gugugaga.danmaku.match.FamilyMember(a.animeId, a.bangumiId, a.title, a.source, null, a.episodeCount)),
        markers = emptyList(),
        season = t.season,
        part = t.part,
        eliminated = false,
    )
}


internal class ServerDanmakuBook(private val api: DanmakuApiClient) : DanmakuBook {
    private val eps = HashMap<Long, List<DanmakuEpisode>>()

    override suspend fun search(keyword: String): List<DanmakuAnime> = api.searchAnime(keyword)

    override suspend fun episodes(anime: DanmakuAnime): List<DanmakuEpisode>? {
        eps[anime.animeId]?.let { return it }

        val got = api.getBangumi(anime.animeId) ?: run {
            api.searchAnime(danmakuCore(anime.title, dropSeason = false))
            api.getBangumi(anime.animeId)
        }
        return got?.episodes?.also { eps[anime.animeId] = it }
    }
}

private val finderTransport: Transport by lazy { KtorTransport(platformHttpClient()) }


internal suspend fun serverDanmakuBook(g: AppGraph): DanmakuBook? {
    val url = g.secrets.load().danmakuApiUrl
    if (url.isEmpty()) return null
    return ServerDanmakuBook(DanmakuApiClient(url, finderTransport, userAgent = danmakuUserAgent(g.deps), diag = { g.log.warn(it) }))
}
