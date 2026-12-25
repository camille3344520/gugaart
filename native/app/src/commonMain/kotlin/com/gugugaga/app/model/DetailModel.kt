package com.gugugaga.app.model

import com.gugugaga.app.nav.BrowseKind
import com.gugugaga.app.nav.Paths
import com.gugugaga.app.nav.Route
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.BaseItemPerson
import com.gugugaga.core.DurationStyle
import com.gugugaga.core.ImageType
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.MediaStream
import com.gugugaga.core.audioCodecLabel
import com.gugugaga.core.audioStreams
import com.gugugaga.core.channelLabel
import com.gugugaga.core.decodeURIComponentLenient
import com.gugugaga.core.describeAudioTrack
import com.gugugaga.core.describeSubtitleStream
import com.gugugaga.core.encodeURIComponent
import com.gugugaga.core.formatBitrate
import com.gugugaga.core.formatFileSize
import com.gugugaga.core.formatRuntime
import com.gugugaga.core.hdrLabel
import com.gugugaga.core.isRemoteSource
import com.gugugaga.core.parseIsoDateMs
import com.gugugaga.core.resolutionLabel
import com.gugugaga.core.subtitleStreams
import com.gugugaga.core.ticksToMs
import com.gugugaga.core.videoCodecLabel
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min










enum class DetailKind { Movie, Series, Season, Episode, BoxSet, Person, Playlist, Video, Folder, Taxonomy, Other }


fun detailKindOf(type: String?, mediaType: String?): DetailKind = when (type) {
    "Movie" -> DetailKind.Movie
    "Series" -> DetailKind.Series
    "Season" -> DetailKind.Season
    "Episode" -> DetailKind.Episode
    "BoxSet" -> DetailKind.BoxSet
    "Person" -> DetailKind.Person
    "Playlist" -> DetailKind.Playlist
    "Folder", "CollectionFolder", "UserView" -> DetailKind.Folder
    "Genre", "Studio", "Tag" -> DetailKind.Taxonomy
    "Video", "MusicVideo", "Trailer" -> DetailKind.Video
    else -> if (mediaType == "Video") DetailKind.Video else DetailKind.Other
}

fun detailKindOf(item: BaseItemDto): DetailKind = detailKindOf(item.type, item.mediaType)


fun taxonomyTarget(item: BaseItemDto): String? = when (item.type) {
    "Genre" -> Paths.browse(BrowseKind.Genre, item.name)
    "Studio" -> Paths.browse(BrowseKind.Studio, item.id)
    "Tag" -> Paths.browse(BrowseKind.Tag, item.name)
    else -> null
}





fun pickContinueEpisode(episodes: List<BaseItemDto>): BaseItemDto? {
    val eps = episodes.filter { it.locationType != "Virtual" }
    if (eps.isEmpty()) return null
    val resumable = eps
        .filter { (it.userData?.playbackPositionTicks ?: 0L) > 0 && it.userData?.played != true }
        .sortedWith { a, b ->
            val ta = parseIsoDateMs(a.userData?.lastPlayedDate)
            val tb = parseIsoDateMs(b.userData?.lastPlayedDate)
            if (ta == null || tb == null) 0 else tb.compareTo(ta)
        }
    resumable.firstOrNull()?.let { return it }
    var lastPlayed = -1
    eps.forEachIndexed { i, e -> if (e.userData?.played == true) lastPlayed = i }
    return eps.drop(lastPlayed + 1).firstOrNull { it.userData?.played != true } ?: eps.firstOrNull { it.userData?.played != true } ?: eps.first()
}


fun resumeMs(item: BaseItemDto): Long {
    val ud = item.userData ?: return 0
    if (ud.played == true) return 0
    return ticksToMs(ud.playbackPositionTicks)
}


fun clockLabel(ms: Long): String {
    val total = max(0L, floorDivL(ms, 1000))
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    fun pad(n: Long) = n.toString().padStart(2, '0')
    return if (h > 0) "$h:${pad(m)}:${pad(s)}" else "$m:${pad(s)}"
}

private fun floorDivL(a: Long, b: Long): Long {
    val q = a / b
    return if (a % b != 0L && ((a < 0) != (b < 0))) q - 1 else q
}


data class PlaySelection(
    val mediaSourceId: String? = null,

    val audio: Int? = null,

    val subtitle: Int? = null,
)


fun playRoute(itemId: String, sel: PlaySelection, startMs: Long? = null): Route.Play =
    Route.Play(itemId, sel.mediaSourceId?.takeIf { it.isNotEmpty() }, startMs?.let { it }, sel.audio, sel.subtitle)


fun isStrmSource(source: MediaSourceInfo): Boolean = Regex("\\.strm$", RegexOption.IGNORE_CASE).containsMatchIn(source.path ?: "") || isRemoteSource(source)

fun videoStreamOf(source: MediaSourceInfo?): MediaStream? = source?.mediaStreams?.firstOrNull { it.type == "Video" }



fun yearOf(item: BaseItemDto): Int? = item.productionYear?.takeIf { it != 0 } ?: premiereYear(item)

enum class MetaChipKind { Text, Badge, Rating, Quality, Status }

data class MetaChip(val key: String, val text: String, val kind: MetaChipKind, val title: String? = null)


fun yearsText(item: BaseItemDto): String? {
    val year = yearOf(item) ?: return null
    if (item.type != "Series") return year.toString()
    val end = if (item.status == "Continuing") "至今" else item.endDate?.takeIf { it.isNotEmpty() }?.let { parseIsoDateMs(it) }?.let { yearOfMs(it).toString() }
    return if (end != null && end != year.toString()) "$year – $end" else year.toString()
}


fun qualityChips(source: MediaSourceInfo?): List<MetaChip> {
    val video = videoStreamOf(source)
    if (source == null || video == null) return emptyList()
    val out = ArrayList<MetaChip>()
    resolutionLabel(video.width, video.height).takeIf { it.isNotEmpty() }?.let { out.add(MetaChip("res", it, MetaChipKind.Quality)) }
    hdrLabel(video)?.let { out.add(MetaChip("hdr", if (it == "Dolby Vision") "DV" else it, MetaChipKind.Quality, it)) }
    videoCodecLabel(video.codec).takeIf { it.isNotEmpty() }?.let { out.add(MetaChip("codec", it, MetaChipKind.Quality)) }
    val audios = audioStreams(source.mediaStreams)
    val audio = audios.firstOrNull { it.index == source.defaultAudioStreamIndex } ?: audios.firstOrNull { it.isDefault == true } ?: audios.firstOrNull()
    if (audio != null) {
        val text = listOf(audioCodecLabel(audio), channelLabel(audio)).filter { it.isNotEmpty() }.joinToString(" ")
        if (text.isNotEmpty()) out.add(MetaChip("audio", text, MetaChipKind.Quality))
    }
    if (isStrmSource(source)) out.add(MetaChip("strm", "STRM", MetaChipKind.Quality, "远程流（STRM）"))
    return out
}


fun metaChips(item: BaseItemDto, source: MediaSourceInfo? = null, omit: List<String> = emptyList()): List<MetaChip> {
    val out = ArrayList<MetaChip>()
    yearsText(item)?.let { out.add(MetaChip("year", it, MetaChipKind.Text)) }
    item.officialRating?.takeIf { it.isNotEmpty() }?.let { out.add(MetaChip("rating", it, MetaChipKind.Badge, "分级")) }
    val cr = item.communityRating
    if (cr != null && cr > 0) out.add(MetaChip("score", jsToFixed(cr, 1), MetaChipKind.Rating, "社区评分"))
    val crit = item.criticRating
    if (crit != null && crit != 0.0) out.add(MetaChip("critic", "影评 ${jsRound(crit)}%", MetaChipKind.Text, "影评评分"))
    val rt = item.runTimeTicks
    if (rt != null && rt != 0L && item.type != "Series" && item.type != "BoxSet") out.add(MetaChip("runtime", formatRuntime(rt, DurationStyle.Zh), MetaChipKind.Text))
    val st = item.status
    if (item.type == "Series" && !st.isNullOrEmpty()) out.add(MetaChip("status", if (st == "Continuing") "连载中" else if (st == "Ended") "已完结" else st, MetaChipKind.Status))
    out.addAll(qualityChips(source))
    return if (omit.isNotEmpty()) out.filter { it.key !in omit } else out
}

enum class SideFactKey { Score, Year, Seasons, Runtime }

data class SideFact(val key: SideFactKey, val text: String, val title: String)


fun sideFacts(item: BaseItemDto, seasonCount: Int? = null): List<SideFact> {
    val out = ArrayList<SideFact>()
    val cr = item.communityRating
    if (cr != null && cr > 0) out.add(SideFact(SideFactKey.Score, jsToFixed(cr, 1), "社区评分"))
    yearsText(item)?.let { out.add(SideFact(SideFactKey.Year, it, "年份")) }
    val rt = item.runTimeTicks
    if (item.type == "Series") {
        if (seasonCount != null && seasonCount > 0) out.add(SideFact(SideFactKey.Seasons, "共 $seasonCount 季", "季数"))
    } else if (rt != null && rt != 0L && item.type != "BoxSet") {
        out.add(SideFact(SideFactKey.Runtime, formatRuntime(rt, DurationStyle.Zh), "时长"))
    }
    return out
}

private val GENERIC_SEASON = Regex("^(season|series|第\\s*\\d+\\s*季|季)\\s*\\d*$", RegexOption.IGNORE_CASE)


fun seasonLabel(season: BaseItemDto): String {
    val n = season.indexNumber
    val name = season.name.trim()
    val generic = name.isEmpty() || GENERIC_SEASON.matches(name)
    if (n == 0) return if (generic || Regex("^specials?$", RegexOption.IGNORE_CASE).matches(name)) "特别篇" else name
    if (generic && n != null && n > 0) return "第 $n 季"
    return name.ifEmpty { if (n != null) "第 $n 季" else "剧集" }
}

data class PlayLabel(val main: String, val sub: String? = null)


fun playLabel(startMs: Long, code: String, target: BaseItemDto?): PlayLabel {
    val resuming = startMs > 0
    val tail = if (resuming) ((if (target != null) remainingText(target) else null) ?: "已看到 ${clockLabel(startMs)}") else null
    val sub = listOfNotNull(code.takeIf { it.isNotEmpty() }, tail).joinToString(" · ")
    return PlayLabel(if (resuming) "继续播放" else "播放", sub.takeIf { it.isNotEmpty() })
}





fun phoneResumeLabel(startMs: Long, code: String): PlayLabel? {
    if (startMs <= 0) return null
    val sub = listOf(code, "从 ${clockLabel(startMs)} 继续").filter { it.isNotEmpty() }.joinToString(" · ")
    return PlayLabel("继续播放", sub)
}


fun versionChipText(source: MediaSourceInfo?): String {
    if (source == null) return ""
    val video = videoStreamOf(source)
    val parts = listOf(if (video != null) resolutionLabel(video.width, video.height) else "", if (video != null) videoCodecLabel(video.codec) else "").filter { it.isNotEmpty() }
    return parts.joinToString(" ").ifEmpty { source.name?.takeIf { it.isNotEmpty() } ?: "默认版本" }
}

data class VersionRow(val id: String, val title: String, val detail: String)

fun versionRows(sources: List<MediaSourceInfo>): List<VersionRow> = sources.map { s ->
    val chip = versionChipText(s)
    VersionRow(
        s.id, chip,
        listOf(if (!s.name.isNullOrEmpty() && s.name != chip) s.name!! else "", formatFileSize(s.size), formatBitrate(s.bitrate), if (isStrmSource(s)) "STRM" else "")
            .filter { it.isNotEmpty() }.joinToString(" · "),
    )
}


fun overviewNeedsToggle(overview: String?, charsPerLine: Int = 38, lines: Int = 3): Boolean =
    (overview?.replace(Regex("\\s+"), " ")?.trim()?.length ?: 0) > charsPerLine * lines

enum class HeroArtKind { Landscape, Poster, Cover }






fun heroArtKind(phone: Boolean, detailImage: String?, hasLandscape: Boolean, hasPoster: Boolean): HeroArtKind? {
    if (phone) {
        if (detailImage == "poster" && hasPoster) return HeroArtKind.Poster
        if (hasLandscape) return HeroArtKind.Landscape
        return if (hasPoster) HeroArtKind.Poster else null
    }
    if (hasLandscape) return HeroArtKind.Landscape
    return if (hasPoster) HeroArtKind.Cover else null
}




fun sourceRank(source: MediaSourceInfo): Triple<Long, Long, Long> {
    val v = videoStreamOf(source)
    val pixels = (v?.width ?: 0).toLong() * (v?.height ?: 0).toLong()
    val bitrate = source.bitrate?.takeIf { it != 0L } ?: v?.bitRate ?: 0L
    return Triple(pixels, bitrate, source.size ?: 0L)
}


fun bestSourceId(sources: List<MediaSourceInfo>): String? {
    if (sources.size < 2) return null
    var best = sources[0]
    var rank = sourceRank(best)
    for (s in sources.drop(1)) {
        val r = sourceRank(s)
        if (r.first > rank.first || (r.first == rank.first && (r.second > rank.second || (r.second == rank.second && r.third > rank.third)))) {
            best = s
            rank = r
        }
    }
    return best.id
}

private val URL_RE = Regex("^([a-z][a-z0-9+.-]*)://([^/?#]*)([^?#]*)", RegexOption.IGNORE_CASE)


fun sourceHint(path: String?): String {
    val p = (path ?: "").trim()
    if (p.isEmpty()) return ""
    val m = URL_RE.find(p)
    if (m != null) {
        val scheme = m.groupValues[1].lowercase()
        var host = m.groupValues[2].substringAfterLast('@').lowercase()
        if (host.isEmpty() && scheme != "file") return p
        val port = host.substringAfterLast(':', "")
        if (port.isNotEmpty() && ((scheme == "http" && port == "80") || (scheme == "https" && port == "443"))) host = host.substringBeforeLast(':')
        val file = decodeURIComponentLenient(m.groupValues[3].split('/').lastOrNull { it.isNotEmpty() } ?: "")
        return if (file.isNotEmpty()) "$host / $file" else host
    }
    return p.split(Regex("[\\\\/]+")).filter { it.isNotEmpty() }.takeLast(2).joinToString(" / ")
}

data class ResourceCardModel(
    val id: String,
    val title: String,
    val hint: String,
    val size: String,
    val bitrate: String,
    val badges: List<MetaChip>,
    val best: Boolean,
)

fun resourceCards(sources: List<MediaSourceInfo>): List<ResourceCardModel> {
    val best = bestSourceId(sources)
    return sources.map { s ->
        ResourceCardModel(
            id = s.id,
            title = s.name?.trim()?.takeIf { it.isNotEmpty() } ?: versionChipText(s).ifEmpty { "默认版本" },
            hint = sourceHint(s.path),
            size = formatFileSize(s.size),
            bitrate = formatBitrate(s.bitrate),
            badges = qualityChips(s),
            best = s.id == best,
        )
    }
}



data class TrackChoice(val key: String, val label: String, val value: Int?, val checked: Boolean)

fun audioChoices(source: MediaSourceInfo?, selection: PlaySelection): List<TrackChoice> {
    if (source == null) return emptyList()
    return listOf(TrackChoice("auto", "自动", null, selection.audio == null)) +
        audioStreams(source.mediaStreams).map { TrackChoice("a${it.index}", describeAudioTrack(it), it.index, selection.audio == it.index) }
}

fun subtitleChoices(source: MediaSourceInfo?, selection: PlaySelection): List<TrackChoice> {
    if (source == null) return emptyList()
    return listOf(TrackChoice("auto", "自动", null, selection.subtitle == null), TrackChoice("off", "关闭字幕", -1, selection.subtitle == -1)) +
        subtitleStreams(source.mediaStreams).map { TrackChoice("s${it.index}", describeSubtitleStream(it), it.index, selection.subtitle == it.index) }
}

enum class TrackKind { Audio, Subtitle }


fun applyChoice(selection: PlaySelection, kind: TrackKind, choice: TrackChoice): PlaySelection =
    if (kind == TrackKind.Audio) selection.copy(audio = choice.value) else selection.copy(subtitle = choice.value)


fun hasTrackChoice(source: MediaSourceInfo?, kind: TrackKind): Boolean {
    if (source == null) return false
    return if (kind == TrackKind.Audio) audioStreams(source.mediaStreams).size > 1 else subtitleStreams(source.mediaStreams).isNotEmpty()
}




const val EPISODE_PAGE_SIZE = 20

data class EpisodePage(val index: Int, val start: Int, val end: Int,  val label: String)

fun clampPageSize(n: Double?, fallback: Int = EPISODE_PAGE_SIZE): Int = if (n != null && n.isFinite() && n >= 5) min(200.0, floor(n)).toInt() else fallback


fun episodePages(episodes: List<BaseItemDto>, pageSize: Int = EPISODE_PAGE_SIZE): List<EpisodePage> {
    val size = clampPageSize(pageSize.toDouble())
    val out = ArrayList<EpisodePage>()
    var start = 0
    while (start < episodes.size) {
        val end = min(episodes.size, start + size)
        val first = episodes[start].indexNumber
        val last = episodes[end - 1].indexNumber
        out.add(EpisodePage(out.size, start, end, if (first != null && last != null) "$first-$last" else "${start + 1}-$end"))
        start += size
    }
    return out
}


fun pageOfEpisode(episodes: List<BaseItemDto>, id: String?, pageSize: Int = EPISODE_PAGE_SIZE): Int {
    if (id == null) return 0
    val i = episodes.indexOfFirst { it.id == id }
    return if (i < 0) 0 else i / clampPageSize(pageSize.toDouble())
}

fun <T> pageSlice(episodes: List<T>, pages: List<EpisodePage>, index: Int): List<T> {
    val p = pages.getOrNull(min(max(0, index), max(0, pages.size - 1))) ?: return episodes.toList()
    return episodes.subList(p.start, p.end)
}


fun episodeTitle(ep: BaseItemDto): String {
    val name = ep.name.trim()
    val n = ep.indexNumber ?: return name.ifEmpty { "未命名" }
    val num = if (ep.indexNumberEnd != null && ep.indexNumberEnd != n) "$n-${ep.indexNumberEnd}" else n.toString()
    if (Regex("^第\\s*\\d+(\\s*-\\s*\\d+)?\\s*集").containsMatchIn(name)) return name
    return if (name.isNotEmpty()) "第 $num 集 $name" else "第 $num 集"
}


fun isoDay(date: String?): String? {
    if (date.isNullOrEmpty()) return null
    Regex("^(\\d{4}-\\d{2}-\\d{2})").find(date)?.let { return it.groupValues[1] }
    val t = parseIsoDateMs(date) ?: return null
    val days = floorDivL(t, 86_400_000L)
    val z = days + 719468
    val era = floorDivL(z, 146097L)
    val doe = (z - era * 146097).toInt()
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    return "${(if (m <= 2) y + 1 else y).toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}


fun episodeMeta(ep: BaseItemDto): String =
    listOfNotNull(ep.runTimeTicks?.takeIf { it != 0L }?.let { formatRuntime(it, DurationStyle.Short) }, isoDay(ep.premiereDate)).joinToString(" · ")



data class DataLink(val key: String, val label: String, val url: String)


fun tmdbMediaType(type: String?): String? = when (type) {
    "Movie" -> "movie"
    "Series" -> "tv"
    else -> null
}

private fun hostOf(url: String): String {
    val m = URL_RE.find(url) ?: return url
    var host = m.groupValues[2].substringAfterLast('@').lowercase()
    val scheme = m.groupValues[1].lowercase()
    val port = host.substringAfterLast(':', "")
    if (port.isNotEmpty() && ((scheme == "http" && port == "80") || (scheme == "https" && port == "443"))) host = host.substringBeforeLast(':')
    return host
}


fun dataLinks(item: BaseItemDto): List<DataLink> {
    val out = ArrayList<DataLink>()
    val lower = item.providerIds.entries.associate { it.key.lowercase() to it.value }
    val kind = tmdbMediaType(item.type)
    fun id(k: String) = lower[k]?.takeIf { it.isNotEmpty() }
    if (kind != null) id("tmdb")?.let { out.add(DataLink("tmdb", "TMDB", "https://www.themoviedb.org/$kind/${encodeURIComponent(it)}")) }
    id("imdb")?.let { out.add(DataLink("imdb", "IMDb", "https://www.imdb.com/title/${encodeURIComponent(it)}/")) }
    if (kind != null) id("tvdb")?.let { out.add(DataLink("tvdb", "TheTVDB", "https://thetvdb.com/dereferrer/${if (kind == "tv") "series" else "movie"}/${encodeURIComponent(it)}")) }
    fun norm(u: String) = u.replace(Regex("/+$"), "").lowercase()
    val seen = out.map { norm(it.url) }.toMutableSet()
    for (e in item.externalUrls) {
        if (e.url.isEmpty() || norm(e.url) in seen) continue

        if (Regex("themoviedb\\.org|imdb\\.com", RegexOption.IGNORE_CASE).containsMatchIn(e.url)) {
            val dup = if (Regex("imdb", RegexOption.IGNORE_CASE).containsMatchIn(e.url)) "imdb" else "tmdb"
            if (out.any { it.key == dup }) continue
        }
        seen.add(norm(e.url))
        out.add(DataLink("ext:${e.name}", e.name.ifEmpty { hostOf(e.url) }, e.url))
    }
    return out
}



enum class StillKind { Backdrop, Screenshot, Thumb, Episode }

data class Still(

    val key: String,
    val kind: StillKind,

    val src: String,

    val thumb: String,
    val caption: String? = null,

    val episodeId: String? = null,
)


typealias StillImageFn = (String, ImageType, String?, Int?, Int) -> String


const val STILL_THUMB_WIDTH = 680
const val STILL_FULL_WIDTH = 1920


const val MAX_STILLS = 24


const val ART_ENOUGH = 8


fun episodeCaption(ep: BaseItemDto): String = listOf(episodeCode(ep), ep.name).filter { it.isNotEmpty() }.joinToString(" · ")







fun buildStills(item: BaseItemDto, episodes: List<BaseItemDto>?, image: StillImageFn, max: Int = MAX_STILLS): List<Still> {
    val out = ArrayList<Still>()
    val seen = HashSet<String>()
    fun add(itemId: String, type: ImageType, kind: StillKind, tag: String?, index: Int?, caption: String? = null, episodeId: String? = null) {
        if (tag.isNullOrEmpty() || out.size >= max) return
        val key = "$itemId:${type.name}:${index ?: ""}"
        if (!seen.add(key)) return
        out.add(Still(key, kind, image(itemId, type, tag, index, STILL_FULL_WIDTH), image(itemId, type, tag, index, STILL_THUMB_WIDTH), caption, episodeId))
    }

    if (item.type == "Episode") add(item.id, ImageType.Primary, StillKind.Episode, item.imageTags["Primary"], null, episodeCaption(item), item.id)

    val own = item.backdropImageTags
    if (own.isNotEmpty()) own.forEachIndexed { i, tag -> add(item.id, ImageType.Backdrop, StillKind.Backdrop, tag, i) }
    else if (!item.parentBackdropItemId.isNullOrEmpty()) item.parentBackdropImageTags.forEachIndexed { i, tag -> add(item.parentBackdropItemId!!, ImageType.Backdrop, StillKind.Backdrop, tag, i) }
    val art = out.size

    if (art < ART_ENOUGH - 2) add(item.id, ImageType.Thumb, StillKind.Thumb, item.imageTags["Thumb"], null)
    if (item.type != "Episode" && out.size < ART_ENOUGH) {
        for (ep in episodes ?: emptyList()) {
            if (ep.locationType == "Virtual") continue
            add(ep.id, ImageType.Primary, StillKind.Episode, ep.imageTags["Primary"], null, episodeCaption(ep), ep.id)
        }
    }
    return out
}


fun mergeStills(own: List<Still>, extra: List<Still>, max: Int): List<Still> {
    val out = ArrayList<Still>()
    val seen = HashSet<String>()
    val art = own.filter { it.kind != StillKind.Episode }
    val episodes = own.filter { it.kind == StillKind.Episode }
    for (s in art + extra + episodes) {
        if (s.key in seen || out.size >= max) continue
        seen.add(s.key)
        out.add(s)
    }
    return out
}




fun stepIndex(index: Int, delta: Int, length: Int, wrap: Boolean = true): Int {
    if (length <= 0) return 0
    val next = index + delta
    return if (wrap) ((next % length) + length) % length else min(length - 1, max(0, next))
}


fun preloadOrder(index: Int, length: Int, radius: Int = 2): List<Int> {
    val out = ArrayList<Int>()
    for (d in 1..radius) for (delta in listOf(d, -d)) {
        val i = stepIndex(index, delta, length)
        if (i != index && i !in out) out.add(i)
    }
    return out
}





fun swipeStep(dx: Double, dy: Double, dt: Double, width: Double): Int {
    val ax = abs(dx)
    if (ax < 24 || ax < abs(dy) * 1.2) return 0
    val far = ax > width * 0.22
    val flick = ax / max(1.0, dt) > 0.35
    if (!far && !flick) return 0
    return if (dx < 0) 1 else -1
}


fun swipeCloses(dx: Double, dy: Double, dt: Double): Boolean = dy > 90 && dy > abs(dx) * 1.5 && (dy > 160 || dy / max(1.0, dt) > 0.5)


fun counterText(index: Int, length: Int): String = "${index + 1} / $length"



val PERSON_ROLE_LABEL: Map<String, String> = mapOf("Director" to "导演", "Writer" to "编剧", "Producer" to "制片", "GuestStar" to "客串", "Composer" to "作曲", "Actor" to "演员")

private val VOICE_ROLE = Regex("""^\s*\(?\s*voice\s*\)?\s*$""", RegexOption.IGNORE_CASE)
private val TRAILING_VOICE = Regex("""^(.*\S)\s*\(\s*voice\s*\)\s*$""", RegexOption.IGNORE_CASE)






fun castRoleLabel(role: String?, type: String?): String? {
    val r = role?.trim().orEmpty()
    if (r.isEmpty()) return type?.let { PERSON_ROLE_LABEL[it] }
    if (VOICE_ROLE.matches(r)) return "配音"
    TRAILING_VOICE.matchEntire(r)?.let { return "${it.groupValues[1]}（配音）" }
    return r
}

private val DEFAULT_CHAPTER = Regex("""^\s*chapter\s*(\d+)\s*$""", RegexOption.IGNORE_CASE)





fun chapterTitle(name: String): String = DEFAULT_CHAPTER.matchEntire(name)?.let { "第 ${it.groupValues[1].trimStart('0').ifEmpty { "0" }} 章" } ?: name


fun orderPeople(people: List<BaseItemPerson>): List<BaseItemPerson> {
    fun rank(p: BaseItemPerson) = if (p.type == "Actor" || p.type == "GuestStar") 0 else if (p.type == "Director") 1 else 2
    val seen = HashSet<String>()
    return people.filter { seen.add("${it.id}|${it.type ?: ""}|${it.role ?: ""}") }.sortedBy { rank(it) }
}
