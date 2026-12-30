package com.gugaart.ui.screens.detail

import com.gugaart.ui.data.publicOnly
import androidx.compose.runtime.Immutable
import com.gugaart.ui.data.EpisodePage
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Season
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.data.getItemShared
import com.gugaart.ui.data.toSeason
import com.gugaart.ui.data.withEpisodeTotal
import com.gugaart.ui.mascot.LineFacts
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.player.episodeLines
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.MediaStream
import kotlinx.coroutines.sync.withLock


const val EPISODE_PAGE = 50


@Immutable
data class SeriesHead(
    val series: Title,
    val seasons: List<Season>,

    val upNext: Title?,
) : com.gugaart.ui.data.HoldsTitles {
    override fun without(hidden: (Title) -> Boolean): SeriesHead? = takeIf { !hidden(series) }
}





@Immutable
data class EpisodeSlice(val episodes: List<Title>, val total: Int, val firstNumber: Int?, val index: List<EpisodeRef>? = null) : com.gugaart.ui.data.HoldsTitles {
    override fun without(hidden: (Title) -> Boolean): EpisodeSlice? = takeIf { episodes.none(hidden) }


    val unaired: Int get() = index?.count { it.unaired } ?: episodes.count { it.unaired }
}


@Immutable
data class EpisodeRef(val id: String, val number: Int?, val unaired: Boolean = false)


private val seasonIndexCache = LinkedHashMap<String, List<EpisodeRef>>()
private val seasonIndexLock = kotlinx.coroutines.sync.Mutex()


private suspend fun seasonIndex(client: EmbyClient, seriesId: String, seasonId: String?, total: Int): List<EpisodeRef>? {
    val key = "$seriesId|$seasonId|$total"
    seasonIndexLock.withLock { seasonIndexCache[key] }?.let { return it }
    val list = try {
        client.getEpisodes(seriesId, seasonId = seasonId, isMissing = false, o = ItemsRequestOptions(fields = listOf("IndexNumber"), enableImages = false, enableUserData = false))
            .items.map { EpisodeRef(it.id, it.indexNumber, it.locationType == "Virtual") }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        return null
    }
    seasonIndexLock.withLock {
        seasonIndexCache[key] = list
        while (seasonIndexCache.size > 8) seasonIndexCache.remove(seasonIndexCache.keys.first())
    }
    return list
}


fun pageOf(slice: EpisodeSlice?, itemId: String): Int? =
    slice?.index?.indexOfFirst { it.id == itemId }?.takeIf { it >= 0 }?.div(EPISODE_PAGE)

private val EPISODE_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Overview"))


private val SEASON_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "ChildCount"))


suspend fun loadSeriesHead(client: EmbyClient, id: String): SeriesHead {
    val series = client.titleOf(client.getItemShared(id))
    val seasons = client.getSeasons(id, o = SEASON_FIELDS).items.map { it.toSeason() }
    val resume = client.getResume(parentId = id, limit = 1, o = EPISODE_FIELDS).items.firstOrNull()
    val next = resume ?: try {
        client.getNextUp(seriesId = id, limit = 1, o = EPISODE_FIELDS).items.firstOrNull()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    return SeriesHead(series.withEpisodeTotal(seasons), seasons, next?.let { client.titleOf(it) })
}






suspend fun loadEpisodes(client: EmbyClient, seriesId: String, seasonId: String?, page: Int): EpisodeSlice {
    val r = client.getEpisodes(seriesId, seasonId = seasonId, isMissing = false, startIndex = page * EPISODE_PAGE, limit = EPISODE_PAGE, o = EPISODE_FIELDS)
    val list = r.items.map { client.titleOf(it) }
    val first = list.firstOrNull()?.episodeNo?.let { it - page * EPISODE_PAGE }
    val total = maxOf(r.totalRecordCount, page * EPISODE_PAGE + list.size)

    val index = if (total > EPISODE_PAGE) seasonIndex(client, seriesId, seasonId, total) else null
    return EpisodeSlice(list, total, first, index)
}


fun pagesOf(slice: EpisodeSlice?): List<EpisodePage> {
    if (slice == null || slice.total <= EPISODE_PAGE) return emptyList()

    slice.index?.takeIf { it.size == slice.total }?.let { idx -> return Rules.episodePagesOf(idx.map { it.number }, EPISODE_PAGE) }
    val first = slice.firstNumber ?: 1
    return Rules.episodePages(List(slice.total) { first + it }, EPISODE_PAGE)
}


fun initialSeason(head: SeriesHead, wanted: Int? = null): Season? {
    val seasons = head.seasons
    wanted?.let { w -> seasons.firstOrNull { it.number == w }?.let { return it } }
    head.upNext?.seasonNo?.let { n -> seasons.firstOrNull { it.number == n }?.let { return it } }
    return seasons.firstOrNull { it.number != null && it.number > 0 } ?: seasons.firstOrNull()
}


fun seasonLabel(s: Season): Pair<String, Boolean> = if (s.number != null) s.number.toString() to true else s.name to false


fun seasonTally(s: Season?, total: Int?, unaired: Int = 0): String? {
    val name = s?.let { if (it.number != null) "第 ${it.number} 季" else it.name }
    val n = (total?.minus(unaired) ?: s?.episodes)?.takeIf { it > 0 }
    return listOfNotNull(name, n?.let { "$it 集" }, unaired.takeIf { it > 0 }?.let { "$it 集未播出" }).joinToString(" · ").takeIf { it.isNotEmpty() }
}


fun episodeSubtitle(e: Title, played: Boolean, fallbackRuntimeSec: Long?): String? {
    val runtime = e.runtimeSec?.let { Rules.minutes(it) } ?: fallbackRuntimeSec?.let { "约 ${Rules.minutes(it)}" }
    val state = when {
        e.progress > 0f && e.positionSec != null -> "已看至 ${Rules.clock(e.positionSec * 1000)}"
        played -> "已看"
        else -> null
    }
    return listOfNotNull(runtime, state).joinToString(" · ").takeIf { it.isNotEmpty() }
}


fun resumeLabel(up: Title?): Pair<String, String?> {
    if (up == null) return "从第 1 集播放" to null
    val verb = if (up.progress > 0f) "续看" else "播放"
    val said = episodeLines(up.episodeNo, up.name.takeIf { up.kind == Kind.Episode }).line
    val text = if (said.isEmpty()) verb else if (up.episodeNo == null) "$verb · $said" else "$verb $said"
    val time = if (up.progress > 0f && up.positionSec != null && up.runtimeSec != null) "${Rules.clock(up.positionSec * 1000)} / ${Rules.clock(up.runtimeSec * 1000)}" else up.runtimeSec?.let { Rules.minutes(it) }
    return text to time
}





fun seriesNote(head: SeriesHead, hour: Int, day: Int): String? {
    val s = head.series
    val up = head.upNext
    val seed = s.id.hashCode() + day
    return when {
        up != null && up.progress > 0f -> MascotLines.pick(
            "detail.resume",
            LineFacts(ep = up.episodeNo, time = up.positionSec?.let { Rules.clock(it * 1000) }, remain = up.runtimeSec?.let { Rules.minutesOnly((it * (1f - up.progress)).toLong()) }, pct = up.pct),
            hour,
            seed,
        )
        up != null -> MascotLines.pick("detail.next", LineFacts(ep = up.episodeNo), hour, seed)
        s.count == null || s.count <= 0 || s.unplayed == null -> null
        s.unplayed == 0 -> MascotLines.pick("detail.done", LineFacts(n = s.count), hour, seed)
        s.unplayed == s.count -> MascotLines.pick("detail.fresh", LineFacts(n = s.count), hour, seed)
        s.unplayed in 1 until s.count -> MascotLines.pick("detail.partly", LineFacts(n = s.count, seen = s.count - s.unplayed), hour, seed)
        else -> null
    }
}

fun movieNote(m: Title, hour: Int, day: Int): String? {
    val seed = m.id.hashCode() + day
    val remain = m.runtimeSec?.let { Rules.minutesOnly((it * (1f - m.progress)).toLong()) }
    return if (m.progress > 0f) {
        MascotLines.pick("detail.movie.resume", LineFacts(time = m.positionSec?.let { Rules.clock(it * 1000) }, remain = remain, pct = m.pct), hour, seed)
    } else {
        MascotLines.pick("detail.movie", LineFacts(remain = remain), hour, seed)
    }
}




fun specLine(source: MediaSourceInfo?): String? {
    val v = source?.mediaStreams?.firstOrNull { it.type == "Video" } ?: return null
    val h = v.height ?: return null
    val w = v.width ?: 0
    val res = when {
        w >= 3800 || h >= 2000 -> "4K"
        w >= 1900 || h >= 1000 -> "1080p"
        w >= 1200 || h >= 700 -> "720p"
        else -> "${h}p"
    }
    val range = v.videoRange?.trim()?.takeIf { it.isNotEmpty() } ?: "SDR"
    return "$res · $range"
}


@Immutable
data class StreamRow(val track: com.gugaart.ui.data.TrackName) {
    val name: String get() = track.text
    val note: String get() = track.tags.joinToString(" · ")
}


fun streamRow(s: MediaStream): StreamRow = streamRows(listOf(s)).single()


fun streamRows(streams: List<MediaStream>): List<StreamRow> = com.gugaart.ui.data.trackNames(streams).map(::StreamRow)


fun leads(t: Title): List<String> = t.people.filter { it.type == "Actor" || it.type == null }.take(2).map { it.name }




@Immutable
data class Work(val title: Title, val role: String?, val behind: Boolean)

@Immutable
data class PersonData(val person: Title, val works: List<Work>) : com.gugaart.ui.data.HoldsTitles {
    override fun without(hidden: (Title) -> Boolean): PersonData = copy(works = works.filterNot { hidden(it.title) })

    val years: Pair<Int, Int>? get() = works.mapNotNull { it.title.year }.let { ys -> if (ys.isEmpty()) null else ys.min() to ys.max() }
    val best: String? get() = works.mapNotNull { w -> w.title.rating?.toDoubleOrNull()?.let { it to w.title.rating } }.maxByOrNull { it.first }?.second


    val roles: String
        get() = works.flatMap { it.kinds }.distinct().sortedBy { if (it == "演员") 0 else 1 }.joinToString(" / ").ifEmpty { "演员" }
}

private val Work.kinds: List<String> get() = listOf(if (behind) (role ?: "幕后") else "演员")

private val PERSON_TYPES = mapOf("Actor" to "演员", "Director" to "导演", "Writer" to "编剧", "Producer" to "监制", "GuestStar" to "客串")


suspend fun loadPerson(client: EmbyClient, id: String): PersonData {
    val person = client.titleOf(client.getItemShared(id))
    val r = client.getItems(
        LibraryQuery(personIds = listOf(id), includeItemTypes = listOf("Movie", "Series"), recursive = true, sortBy = listOf("ProductionYear", "SortName"), sortOrder = "Descending", limit = 200),
        ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "People", "Overview", "CommunityRating")),
    )
    val works = client.publicOnly(r.items).map { dto ->
        val t = client.titleOf(dto)
        val me = dto.people.firstOrNull { it.id == id }
        val behind = me?.type != null && me.type != "Actor" && me.type != "GuestStar"
        val role = when {
            behind -> PERSON_TYPES[me?.type] ?: me?.type
            !me?.role.isNullOrBlank() -> "饰 ${me?.role?.trim()}"
            else -> null
        }
        Work(t, role, behind)
    }
    return PersonData(person, works)
}


@Immutable
data class SeasonMarkCopy(val title: String, val note: String?, val confirm: String)


fun seasonMarkCopy(season: Season, toPlayed: Boolean): SeasonMarkCopy {
    val name = if (season.number != null && season.number > 0) "第 ${season.number} 季" else season.name
    val verb = if (toPlayed) "标记为已看" else "标记为未看"
    return SeasonMarkCopy("将${name}$verb？", if (toPlayed) null else "将清除播放进度", verb)
}


fun wholeMarkCopy(title: String, toPlayed: Boolean): SeasonMarkCopy {
    val verb = if (toPlayed) "标记为已看" else "标记为未看"
    return SeasonMarkCopy("将《$title》全部$verb？", if (toPlayed) null else "将清除播放进度", verb)
}
