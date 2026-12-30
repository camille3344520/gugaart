package com.gugaart.ui.tvbox

import androidx.compose.runtime.mutableStateMapOf
import com.gugugaga.app.AppGraph
import com.gugugaga.app.settings.SecretsStore
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.platformHttpClient
import com.gugugaga.danmaku.match.TmdbClient
import com.gugugaga.danmaku.match.TmdbSearchHit
import com.gugugaga.danmaku.match.TmdbTitleDetails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock









data class TvBoxIdentity(
    val tmdbId: Int,

    val kind: String,
    val name: String,
    val year: Int?,

    val season: Int,

    val episodes: Int?,

    val shown: String = if (season > 1 && tvboxTitleFacts(name).season == 1) "$name 第${season}季" else name,

    val counts: Map<Int, Int> = emptyMap(),
    val years: Map<Int, Int> = emptyMap(),

    val seasonName: String? = null,
) {

    val before: Int? get() = if (season <= 1) null else (1 until season).map { counts[it] ?: return null }.sum()


    fun numberOf(n: Int): Int {
        val b = before ?: return n
        val c = episodes ?: return n
        return if (n > c && n - b in 1..c) n - b else n
    }
}


internal data class TitleTry(val name: String, val season: Int, val last: Boolean = false, val guess: Boolean = false) {
    val plain: Boolean get() = season == 1 && !last
}

private val TAIL_NUMBER = Regex("^(.*\\p{L}{2,}.*?)[\\s·]*([2-9]|[12][0-9])$")


internal fun tvboxTitleTries(title: String, season: Int): List<TitleTry> = buildList {
    val t = title.trim()
    if (season > 1) {
        add(TitleTry(tvboxCleanTitle(t).ifEmpty { t }, season))
        return@buildList
    }
    add(TitleTry(t, 1))
    com.gugaart.ui.player.finalSeasonBase(t)?.let { add(TitleTry(it, 1, last = true)) }
    TAIL_NUMBER.find(t)?.let { m -> add(TitleTry(m.groupValues[1].trim(), m.groupValues[2].toInt(), guess = true)) }
}


internal fun tvboxSeasonOf(d: TmdbTitleDetails, t: TitleTry, year: Int?): Int? {
    val real = d.seasons.filter { it.seasonNumber > 0 }
    val first = TvBoxIdentities.yearOf(d.date)
    fun near(airDate: String?): Boolean {
        val y = TvBoxIdentities.yearOf(airDate)
        return year == null || y == null || kotlin.math.abs(y - year) <= 1
    }
    if (t.last) {
        val end = real.maxByOrNull { it.seasonNumber } ?: return null

        return end.seasonNumber.takeIf { if (real.size == 1) year == null || first == null || first <= year else near(end.airDate) }
    }
    val own = real.firstOrNull { it.seasonNumber == t.season }
    if (own != null) return t.season.takeIf { near(own.airDate) }

    return t.season.takeIf { !t.guess && first != null && (year == null || first < year) }
}


internal fun tvboxKnownAs(d: TmdbTitleDetails, title: String): Boolean {
    val key = tvboxTitleKey(title)
    return key.isNotEmpty() && (listOf(d.name, d.originalName) + d.altTitles.map { it.title } + d.translations.map { it.name }).any { tvboxTitleKey(it) == key }
}


private val LONG_GENRES = setOf(16, 10764, 10767)
private const val LONG_EPISODES = 60





internal fun tvboxStillAiring(d: TmdbTitleDetails, year: Int?): Boolean {
    val first = TvBoxIdentities.yearOf(d.date) ?: return false
    if (year == null || year < first) return false
    val last = d.seasons.filter { it.seasonNumber > 0 }.mapNotNull { TvBoxIdentities.yearOf(it.airDate) }.maxOrNull() ?: first
    if (year <= last + 1) return true
    return d.status == "Returning Series" && (d.genres.any { it.id in LONG_GENRES } || d.numberOfEpisodes >= LONG_EPISODES)
}


internal interface TvBoxTmdb {
    suspend fun search(kind: String, name: String, year: Int?): List<TmdbSearchHit>
    suspend fun details(kind: String, id: Int): TmdbTitleDetails
}





internal class TvBoxFound(val identity: TvBoxIdentity?, val look: TvBoxIdentity? = null, val words: TitleWords? = null)


private const val ALIAS_TRIES = 3


private const val LOOK_CHARS = 4


internal suspend fun tvboxLookup(ask: TvBoxTmdb, title: String, year: Int?, series: Boolean, season: Int): TvBoxFound {
    val found = if (series) lookupSeries(ask, title, year, season) else lookupMovie(ask, title, year)
    if (found.identity != null || found.look != null) return found

    val other = if (series) "movie" else "tv"
    val name = tvboxCleanTitle(title).ifEmpty { title }
    pickTvBoxTmdbHit(name, year, ask.search(other, name, year))?.let { return TvBoxFound(null, lookOf(other, it, name), wordsOf(it)) }

    val short = tvboxWithoutTailWord(name) ?: return found
    for (k in listOf(if (series) "tv" else "movie", other)) pickTvBoxTmdbHit(short, null, ask.search(k, short, null))?.let { return TvBoxFound(null, lookOf(k, it, short), wordsOf(it)) }
    return found
}

private fun wordsOf(h: TmdbSearchHit) =
    TitleWords(h.originalLanguage.takeIf { it.isNotEmpty() }, listOf(h.originalName).filter { it.isNotEmpty() && it != h.name }, complete = false)

private fun lookOf(kind: String, h: TmdbSearchHit, title: String) = TvBoxIdentity(h.id, kind, h.name.ifBlank { title }, TvBoxIdentities.yearOf(h.date), 1, null)

private fun nearYear(date: String?, year: Int?): Boolean {
    val y = TvBoxIdentities.yearOf(date)
    return year == null || y != null && kotlin.math.abs(y - year) <= 1
}


private fun likely(kind: String, title: String, year: Int?, hits: List<TmdbSearchHit>): TvBoxFound {
    val h = hits.firstOrNull()?.takeIf { year != null && nearYear(it.date, year) && tvboxTitleKey(title).length >= LOOK_CHARS } ?: return TvBoxFound(null)
    return TvBoxFound(null, lookOf(kind, h, title), wordsOf(h))
}

private suspend fun lookupMovie(ask: TvBoxTmdb, title: String, year: Int?): TvBoxFound {
    val hits = ask.search("movie", title, year).ifEmpty { if (year != null) ask.search("movie", title, null) else emptyList() }
    fun identity(id: Int, name: String, date: String) = TvBoxIdentity(id, "movie", name.ifBlank { title }, TvBoxIdentities.yearOf(date) ?: year, 1, null)
    pickTvBoxTmdbHit(title, year, hits)?.let { return TvBoxFound(identity(it.id, it.name, it.date), words = wordsOf(it)) }
    for (h in hits.filter { nearYear(it.date, year) }.take(ALIAS_TRIES)) {
        val d = ask.details("movie", h.id)
        if (tvboxKnownAs(d, title)) return TvBoxFound(identity(d.id, d.name, d.date), words = titleWordsOf(d))
    }
    return likely("movie", title, year, hits)
}

private suspend fun lookupSeries(ask: TvBoxTmdb, title: String, year: Int?, season: Int): TvBoxFound {
    val asked = HashSet<Int>()
    var look: TvBoxFound? = null

    fun running(d: TmdbTitleDetails, t: TitleTry): TvBoxFound? {
        if (!t.plain || !tvboxStillAiring(d, year)) return null
        val id = tvboxSeriesIdentity(d, t, 1, title, year).copy(episodes = null)
        val single = d.seasons.count { it.seasonNumber > 0 } <= 1
        return TvBoxFound(id.takeIf { single }, id.takeIf { !single }, titleWordsOf(d))
    }
    val tries = tvboxTitleTries(title, season)
    val seen = LinkedHashMap<Int, TmdbSearchHit>()
    for (t in tries) {

        var hits = if (t.plain) ask.search("tv", t.name, year) else ask.search("tv", t.name, null)
        fun named(list: List<TmdbSearchHit>) = list.filter { h -> tvboxTitleKey(t.name).let { it == tvboxTitleKey(h.name) || it == tvboxTitleKey(h.originalName) } }

        if (t.plain && year != null && named(hits).isEmpty()) hits = hits + ask.search("tv", t.name, null)
        for (h in hits) seen.getOrPut(h.id) { h }
        val near = if (t.plain) pickTvBoxTmdbHit(t.name, year, hits) else null
        val same = if (t.plain) listOfNotNull(near) + named(hits).filter { it !== near }.take(2) else named(hits)
        for (hit in same.distinctBy { it.id }) {
            asked += hit.id
            val d = ask.details("tv", hit.id)
            if (t.plain && hit !== near) {
                val r = running(d, t) ?: continue
                if (r.identity != null) return r
                look = look ?: r
                continue
            }
            val n = if (t.plain) 1 else tvboxSeasonOf(d, t, year) ?: continue
            return TvBoxFound(tvboxSeriesIdentity(d, t, n, title, year), words = titleWordsOf(d))
        }
    }
    look?.let { return it }

    for (h in seen.values.filter { it.id !in asked }.take(ALIAS_TRIES)) {
        val d = ask.details("tv", h.id)
        for (t in tries) {
            if (!tvboxKnownAs(d, t.name)) continue
            val n = if (t.plain) 1.takeIf { nearYear(d.date, year) } else tvboxSeasonOf(d, t, year)
            if (n != null) return TvBoxFound(tvboxSeriesIdentity(d, t, n, title, year), words = titleWordsOf(d))
            running(d, t)?.let { return it }
        }
    }
    return if (season > 1) TvBoxFound(null) else likely("tv", title, year, seen.values.toList())
}

internal fun tvboxSeriesIdentity(d: TmdbTitleDetails, t: TitleTry, season: Int, title: String, year: Int?): TvBoxIdentity {
    val real = d.seasons.filter { it.seasonNumber > 0 }
    val own = real.firstOrNull { it.seasonNumber == season }
    val name = d.name.ifBlank { t.name }
    return TvBoxIdentity(
        d.id, "tv", name,
        (if (season > 1) TvBoxIdentities.yearOf(own?.airDate) ?: year else null) ?: TvBoxIdentities.yearOf(d.date) ?: year,
        season,
        own?.episodeCount?.takeIf { it > 0 } ?: d.numberOfEpisodes.takeIf { it > 0 && season <= 1 && d.numberOfSeasons <= 1 },
        shown = when {
            t.plain -> name
            t.last || t.guess || tvboxTitleFacts(title).season > 1 -> title.trim()
            else -> "$name 第${season}季"
        },
        counts = real.filter { it.episodeCount > 0 }.associate { it.seasonNumber to it.episodeCount },
        years = real.mapNotNull { s -> TvBoxIdentities.yearOf(s.airDate)?.let { s.seasonNumber to it } }.toMap(),
        seasonName = own?.name?.trim()?.takeIf { it.isNotEmpty() },
    )
}


internal class TitleWords(val language: String?, val names: List<String>, val complete: Boolean) {
    val chinese: Boolean get() = language == "zh" || language == "cn"
}


internal fun titleWordsOf(d: TmdbTitleDetails): TitleWords {
    val tr = d.translations
    val names = tr.filter { it.tag.startsWith("en") }.map { it.name } + d.originalName +
        tr.filter { it.tag.startsWith("zh") }.map { it.name } +
        d.altTitles.filter { a -> a.title.any { it in 'a'..'z' || it in 'A'..'Z' } }.map { it.title }.take(4)
    return TitleWords(d.originalLanguage.takeIf { it.isNotEmpty() }, names.map { it.trim() }.filter { it.isNotEmpty() && it != d.name }.distinct().take(10), complete = true)
}

object TvBoxIdentities {
    private var graph: AppGraph? = null


    fun bind(g: AppGraph) {
        if (graph == null) graph = g
    }


    internal fun note(message: String) {
        graph?.log?.add("perf", message)
    }


    private val byWork = Recent()
    private val byTitle = LinkedHashMap<String, TvBoxFound>()


    private val looks = Recent()





    private class Recent {
        private class Kept(val id: TvBoxIdentity, val at: Int)

        private val map = mutableStateMapOf<String, Kept>()
        private var n = 0

        operator fun get(key: String): TvBoxIdentity? = map[key]?.id

        operator fun set(key: String, id: TvBoxIdentity) {
            map[key] = Kept(id, ++n)
            while (map.size > KEEP) map.remove(map.entries.minBy { it.value.at }.key)
        }

        fun forget(gone: (TvBoxRef) -> Boolean) = map.keys.forgetWorks(gone)

        fun clear() = map.clear()
    }

    private const val KEEP = 200
    private val lock = Mutex()
    private val words = LinkedHashMap<String, TitleWords>()

    private fun remember(kind: String, id: Int, w: TitleWords) {
        val key = "$kind/$id"
        if (words[key]?.complete == true && !w.complete) return
        words[key] = w
        while (words.size > 200) words.remove(words.keys.first())
    }


    internal fun wordsNow(kind: String, id: Int): TitleWords? = words["$kind/$id"]


    internal suspend fun words(kind: String, id: Int): TitleWords? {
        wordsNow(kind, id)?.takeIf { it.complete }?.let { return it }
        try {
            client()?.let { remember(kind, id, titleWordsOf(it.getDetails(kind, id))) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
        return wordsNow(kind, id)
    }

    private suspend fun client(): TmdbClient? {
        val g = graph ?: return null
        return SecretsStore(g.deps.secure, g.deps.debug.defaultSecrets).load().tmdbToken?.takeIf { it.isNotEmpty() }?.let(::tvboxTmdbClient)
    }

    fun of(work: TvBoxRef): TvBoxIdentity? = byWork[work.item.routeId]


    fun lookOf(work: TvBoxRef): TvBoxIdentity? = of(work) ?: looks[work.item.routeId]

    private fun note(work: TvBoxRef, f: TvBoxFound) {
        f.identity?.let { set(work, it) }
        if (f.identity == null) f.look?.let {
            looks[work.item.routeId] = it
        }
    }

    fun set(work: TvBoxRef, id: TvBoxIdentity) {
        byWork[work.item.routeId] = id
    }


    suspend fun resolve(work: TvBoxRef, title: String, year: Int?, series: Boolean, season: Int): TvBoxIdentity? {
        of(work)?.let { return it }
        val clean = title.trim()
        if (clean.isEmpty()) return null
        val key = "$clean|$year|$series|$season"
        lock.withLock { byTitle[key]?.let { f -> note(work, f); return f.identity } }
        val found = try {
            val client = client() ?: return null
            tvboxLookup(TvBoxTmdbOnline(client), clean, year, series, season)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        lock.withLock {
            byTitle[key] = found
            if (byTitle.size > 300) byTitle.remove(byTitle.keys.first())
        }
        (found.identity ?: found.look)?.let { id -> found.words?.let { remember(id.kind, id.tmdbId, it) } }
        note(work, found)
        return found.identity
    }

    internal fun yearOf(date: String?): Int? = date?.take(4)?.toIntOrNull()?.takeIf { it in 1900..2100 }

    internal fun forget(gone: (TvBoxRef) -> Boolean) {
        byWork.forget(gone)
        looks.forget(gone)
    }

    internal fun reset() {
        byWork.clear()
        byTitle.clear()
        words.clear()
    }
}


internal fun tvboxAlike(a: String, b: String): Boolean {
    if (minOf(a.length, b.length) < 5 || a.filter { it.isDigit() } != b.filter { it.isDigit() }) return false
    val left = b.toMutableList()
    return a.count { left.remove(it) } >= maxOf(a.length, b.length) * 0.7f
}





internal fun pickTvBoxTmdbHit(title: String, year: Int?, hits: List<TmdbSearchHit>): TmdbSearchHit? {
    val key = tvboxTitleKey(title)
    if (key.isEmpty()) return null
    val same = hits.filter { h -> tvboxTitleKey(h.name) == key || tvboxTitleKey(h.originalName) == key }
    if (same.isEmpty()) return year?.let { y -> hits.singleOrNull { h -> TvBoxIdentities.yearOf(h.date) == y && tvboxAlike(key, tvboxTitleKey(h.name)) } }
    if (year == null) return same.first()
    return same.firstOrNull { h -> TvBoxIdentities.yearOf(h.date)?.let { kotlin.math.abs(it - year) <= 1 } ?: false }
}





internal fun tvboxTmdbClient(credential: String, transport: com.gugugaga.core.Transport = tvboxTmdbTransport): TmdbClient {
    val c = credential.trim()
    val v3 = Regex("^[0-9a-fA-F]{32}$").matches(c)
    return TmdbClient(transport, readAccessToken = if (v3) null else c, apiKey = if (v3) c else null)
}


internal val tvboxTmdbTransport: com.gugugaga.core.Transport by lazy { KtorTransport(com.gugugaga.core.platformTmdbHttpClient()) }

private class TvBoxTmdbOnline(private val client: TmdbClient) : TvBoxTmdb {
    override suspend fun search(kind: String, name: String, year: Int?) = if (kind == "movie") client.searchMovie(name, year) else client.searchTv(name, year)
    override suspend fun details(kind: String, id: Int) = client.getDetails(kind, id)
}

internal fun tvboxTmdbOnline(credential: String): TvBoxTmdb = TvBoxTmdbOnline(tvboxTmdbClient(credential))
