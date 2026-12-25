package com.gugugaga.app.model

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ImageKind
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.decodeURIComponentLenient
import com.gugugaga.core.encodeURIComponent
import com.gugugaga.core.fromSearchParams
import com.gugugaga.core.parseQueryString
import com.gugugaga.core.toQueryParams
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min













enum class ViewMode(val id: String) {
    Wall("wall"), Poster("poster"), List("list"), Still("still");

    companion object {
        fun of(v: String?): ViewMode? = entries.firstOrNull { it.id == v }
    }
}


fun normalizeView(v: String?): ViewMode? = if (v == "thumb") ViewMode.Wall else ViewMode.of(v)


data class BrowserUrlState(val query: LibraryQuery, val view: ViewMode? = null)


private val FOREIGN_KEYS = setOf("type", "season", "tab", "flat", "lv")


private fun stripScope(q: LibraryQuery): LibraryQuery =
    q.copy(parentId = null, includeItemTypes = null, excludeItemTypes = null, mediaTypes = null, recursive = null, groupIntoCollections = null, startIndex = null, limit = null)

fun parseBrowserUrl(search: String?): BrowserUrlState {
    val pairs = parseQueryString(search ?: "")
    val view = normalizeView(pairs.firstOrNull { it.first == "view" }?.second)
    return BrowserUrlState(stripScope(fromSearchParams(pairs)), view)
}


fun buildBrowserSearch(query: LibraryQuery, view: ViewMode? = null): List<Pair<String, String>> {
    val out = toQueryParams(stripScope(query), route = true).entries.filter { it.key != "ParentId" }.map { it.key to it.value }.toMutableList()
    if (view != null) setPair(out, "view", view.id)
    return out
}


private fun setPair(pairs: MutableList<Pair<String, String>>, key: String, value: String) {
    val i = pairs.indexOfFirst { it.first == key }
    if (i < 0) {
        pairs.add(key to value)
    } else {
        pairs[i] = key to value
        var j = pairs.size - 1
        while (j > i) {
            if (pairs[j].first == key) pairs.removeAt(j)
            j--
        }
    }
}


fun patchBrowserSearch(prev: String?, query: LibraryQuery, view: ViewMode? = null): List<Pair<String, String>> {
    val out = parseQueryString(prev ?: "").filter { it.first.lowercase() in FOREIGN_KEYS }.toMutableList()
    for ((k, v) in buildBrowserSearch(query, view)) setPair(out, k, v)
    return out
}


fun pairsToQueryString(pairs: List<Pair<String, String>>): String = pairs.joinToString("&") { (k, v) -> "${formEncode(k)}=${formEncode(v)}" }

private fun formEncode(s: String): String {
    val sb = StringBuilder()
    for (c in encodeURIComponent(s)) {
        when (c) {
            '!' -> sb.append("%21")
            '~' -> sb.append("%7E")
            '*' -> sb.append("%2A")
            '\'' -> sb.append("%27")
            '(' -> sb.append("%28")
            ')' -> sb.append("%29")
            else -> sb.append(c)
        }
    }
    return sb.toString().replace("%20", "+")
}


fun queryValue(search: String?, key: String): String? = parseQueryString(search ?: "").firstOrNull { it.first == key }?.second




data class LibraryProfile(

    val folderMode: Boolean,

    val kinds: List<String>,
    val sortBy: String,
    val sortOrder: String,
    val view: ViewMode,

    val recursive: Boolean,
)


val FLATTEN_KINDS: List<String> = listOf("Movie", "Series", "Video")

private fun flat(kinds: List<String>, sortBy: String = "SortName", sortOrder: String = "Ascending") = LibraryProfile(false, kinds, sortBy, sortOrder, ViewMode.Wall, true)


fun profileFor(collectionType: String?): LibraryProfile = when ((collectionType ?: "").lowercase()) {
    "movies" -> flat(listOf("Movie"))
    "tvshows" -> flat(listOf("Series"))
    "boxsets" -> flat(listOf("BoxSet"))
    "homevideos" -> flat(listOf("Video"), "DateCreated", "Descending")
    "musicvideos" -> flat(listOf("MusicVideo"))
    "playlists" -> flat(listOf("Playlist"))
    "mixed" -> flat(listOf("Movie", "Series", "Video"))
    else -> LibraryProfile(true, emptyList(), "SortName", "Ascending", ViewMode.Wall, false)
}

val KIND_LABEL: Map<String, String> = mapOf(
    "Movie" to "电影", "Series" to "剧集", "Season" to "季", "Episode" to "单集", "BoxSet" to "合集", "Video" to "视频",
    "MusicVideo" to "MV", "Playlist" to "播放列表", "Person" to "人物", "Folder" to "文件夹",
)




enum class LibraryMode(val id: String, val label: String) {
    All("all", "全部"), Genre("genre", "类型"), Folder("folder", "文件夹");

    companion object {
        fun of(v: String?): LibraryMode? = entries.firstOrNull { it.id == v }
    }
}

const val MODE_PARAM = "lv"


fun libraryModeOf(param: String?, profile: LibraryProfile, legacyFlat: Boolean = false): LibraryMode =
    LibraryMode.of(param) ?: if (profile.folderMode) (if (legacyFlat) LibraryMode.All else LibraryMode.Folder) else LibraryMode.All

data class ModeListing(

    val kinds: List<String>,
    val recursive: Boolean,
)


fun listingFor(mode: LibraryMode, profile: LibraryProfile): ModeListing =
    if (mode == LibraryMode.Folder) ModeListing(emptyList(), false) else ModeListing(if (profile.folderMode) FLATTEN_KINDS else profile.kinds, true)


fun baseQueryFor(libraryId: String, listing: ModeListing): LibraryQuery =
    LibraryQuery(parentId = libraryId, includeItemTypes = listing.kinds.takeIf { it.isNotEmpty() }, recursive = listing.recursive)


data class GenreEntry(val name: String, val movieCount: Int? = null, val seriesCount: Int? = null, val childCount: Int? = null, val recursiveItemCount: Int? = null)

data class GenreTile(val name: String, val count: Int,  val label: String)


fun genresHaveNoCounts(genres: List<GenreEntry>): Boolean =
    genres.isNotEmpty() && genres.all { it.movieCount == null && it.seriesCount == null && it.childCount == null && it.recursiveItemCount == null }






fun genreTiles(genres: List<GenreEntry>, kinds: List<String>, keepUncounted: Boolean = false): List<GenreTile> {
    if (keepUncounted) return genres.filter { it.name.isNotEmpty() }.map { GenreTile(it.name, 0, "") }
    fun countOf(g: GenreEntry): Int {
        val wantsMovie = kinds.isEmpty() || "Movie" in kinds
        val wantsSeries = kinds.isEmpty() || "Series" in kinds
        val split = (if (wantsMovie) g.movieCount ?: 0 else 0) + (if (wantsSeries) g.seriesCount ?: 0 else 0)
        return if (split > 0) split else (g.childCount ?: g.recursiveItemCount ?: 0)
    }
    val unit = if (kinds.size == 1) "部" else "项"
    return genres
        .map { it.name to countOf(it) }
        .filter { it.first.isNotEmpty() && it.second > 0 }

        .sortedByDescending { it.second }
        .map { GenreTile(it.first, it.second, "${it.second} $unit") }
}


fun genreHref(libraryId: String, genre: String): String {
    val q = pairsToQueryString(listOf("Genres" to genre, MODE_PARAM to "all"))
    return "/library/$libraryId?$q"
}


fun modeHref(libraryId: String, mode: LibraryMode): String = "/library/$libraryId?$MODE_PARAM=${mode.id}"




fun isFolderLike(type: String?): Boolean = type == "Folder" || type == "CollectionFolder" || type == "UserView"


fun openTarget(item: BaseItemDto): String = if (isFolderLike(item.type)) "/library/${item.id}" else "/item/${item.id}"




fun wallUiFor(ui: com.gugugaga.ds.theme.UiMode, viewportWidthDp: Double): com.gugugaga.ds.theme.UiMode =
    if (ui == com.gugugaga.ds.theme.UiMode.Phone && viewportWidthDp >= 900) com.gugugaga.ds.theme.UiMode.Desktop else ui


enum class WallArtKind { Cover, Backdrop }

fun wallArtKind(landscape: Boolean, forceCover: Boolean): WallArtKind = if (!landscape || forceCover) WallArtKind.Cover else WallArtKind.Backdrop


fun tileRatio(kind: WallArtKind): Double = if (kind == WallArtKind.Cover) 1.5 else 9.0 / 16.0


fun wallColumns(width: Double, minTilePx: Double, gapPx: Double): Int {
    if (!(width > 0) || !(minTilePx > 0)) return 1
    return max(1, floor((width + gapPx) / (minTilePx + gapPx)).toInt())
}


fun wallTileWidth(width: Double, columns: Int, gapPx: Double): Double = if (columns > 0) (width - gapPx * (columns - 1)) / columns else width





fun skeletonCount(columns: Int, viewportHeight: Double, tileHeight: Double, rowGap: Double, maxTiles: Int = 60): Int {
    val cols = max(1, columns)
    val rowH = max(40.0, tileHeight + rowGap)
    val rows = max(2, ceil(viewportHeight / rowH).toInt() + 1)
    val cap = max(cols, (maxTiles / cols) * cols)
    return min(cap, rows * cols)
}


fun intrinsicCellHeight(trackWidthPx: Double, kind: WallArtKind): Long = jsRound(trackWidthPx * tileRatio(kind))




data class ArtWidths(val cover: Pair<Int, Int>, val backdrop: Pair<Int, Int>)

val WALL_SIZES = ArtWidths(cover = 300 to 560, backdrop = 520 to 960)


data class ArtSrc(val src: String, val src2x: String? = null)

data class WallArt(val cover: ArtSrc? = null, val backdrop: ArtSrc? = null)


typealias WallImageResolver = (BaseItemDto, ImageKind, Int) -> String?

private fun sized(item: BaseItemDto, imageFor: WallImageResolver, kinds: List<ImageKind>, widths: Pair<Int, Int>): ArtSrc? {
    for (kind in kinds) {
        val one = imageFor(item, kind, widths.first) ?: continue
        val two = imageFor(item, kind, widths.second)
        return if (two != null && two != one) ArtSrc(one, two) else ArtSrc(one)
    }
    return null
}





fun wallArt(item: BaseItemDto, imageFor: WallImageResolver, sizes: ArtWidths = WALL_SIZES): WallArt {
    val cover = sized(item, imageFor, listOf(ImageKind.Poster), sizes.cover)
    val landscape = if (item.type == "Episode" && !item.imageTags["Primary"].isNullOrEmpty()) listOf(ImageKind.Primary, ImageKind.Backdrop, ImageKind.Thumb) else listOf(ImageKind.Backdrop, ImageKind.Thumb)
    val backdrop = sized(item, imageFor, landscape, sizes.backdrop) ?: (if (cover != null) sized(item, imageFor, listOf(ImageKind.Poster), sizes.backdrop) else null)
    return WallArt(cover ?: backdrop, backdrop)
}


fun wallPlaceholderHue(title: String): Int {
    var h = 7L
    for (c in title) h = (h * 33 + c.code) and 0xFFFFFFFFL
    return (h % 360).toInt()
}




fun tileMeta(item: BaseItemDto): String {
    val subtitle = cardTexts(item).subtitle
    if (isFolderLike(item.type)) {
        val n = item.childCount?.takeIf { it != 0 } ?: item.recursiveItemCount?.takeIf { it != 0 }
        return if (n != null) "$n 项" else "文件夹"
    }
    if (item.type == "Episode" || item.type == "Season") return subtitle ?: ""
    val kind = item.type?.let { KIND_LABEL[it] }
    return listOfNotNull(subtitle?.takeIf { it.isNotEmpty() }, kind).joinToString(" · ")
}


fun tileTag(item: BaseItemDto): String? = if (isFolderLike(item.type)) "文件夹" else qualityBadges(item).firstOrNull()


fun tileRating(item: BaseItemDto): String? {
    if (isFolderLike(item.type) || item.type == "Episode" || item.type == "Season") return null
    val r = item.communityRating
    return if (r != null && r > 0) jsToFixed(r, 1) else null
}


sealed interface TileCorner {
    data object Seen : TileCorner
    data class Count(val text: String, val label: String) : TileCorner
}

fun tileCorner(item: BaseItemDto): TileCorner? {
    val unplayed = item.userData?.unplayedItemCount ?: 0
    val folderish = item.type == "Series" || item.type == "Season" || item.type == "BoxSet"
    if (item.userData?.played == true && !(folderish && unplayed > 0)) return TileCorner.Seen
    if (folderish && unplayed > 0) return TileCorner.Count(if (unplayed > 99) "99+" else unplayed.toString(), "$unplayed 项未看")
    return null
}




const val PAGE_SIZE = 60


fun isRandomSort(q: LibraryQuery): Boolean = q.sortBy?.firstOrNull() == "Random"


fun flattenPages(pages: List<List<BaseItemDto>>): List<BaseItemDto> {
    val seen = HashSet<String>()
    val out = ArrayList<BaseItemDto>()
    for (page in pages) for (item in page) if (seen.add(item.id)) out.add(item)
    return out
}


fun decodeSegment(s: String): String = decodeURIComponentLenient(s)



data class TypeTab(val value: String, val label: String, val kinds: List<String>)

private fun typeTab(value: String, kinds: List<String>) = TypeTab(value, KIND_LABEL[kinds.firstOrNull() ?: ""] ?: value, kinds)

private val MOVIE_SERIES_TABS = listOf(TypeTab("all", "全部", listOf("Movie", "Series")), typeTab("Movie", listOf("Movie")), typeTab("Series", listOf("Series")))
private val FAVORITE_TABS = listOf(
    TypeTab("all", "全部", listOf("Movie", "Series", "BoxSet", "Episode")), typeTab("Movie", listOf("Movie")), typeTab("Series", listOf("Series")),
    typeTab("BoxSet", listOf("BoxSet")), typeTab("Episode", listOf("Episode")),
)


data class BrowseSpec(
    val title: String,
    val base: LibraryQuery,
    val tabs: List<TypeTab>,
    val hide: List<FilterGroupId>,
    val locked: List<String>,

    val entityId: String? = null,
)

fun describeBrowse(kind: com.gugugaga.app.nav.BrowseKind, value: String?, entityName: String? = null): BrowseSpec? = when (kind) {
    com.gugugaga.app.nav.BrowseKind.Favorites -> BrowseSpec("我的收藏", LibraryQuery(status = listOf("IsFavorite"), recursive = true), FAVORITE_TABS, emptyList(), listOf("收藏"))
    com.gugugaga.app.nav.BrowseKind.Genre -> value?.takeIf { it.isNotEmpty() }?.let { BrowseSpec("类型：$it", LibraryQuery(genres = listOf(it), recursive = true), MOVIE_SERIES_TABS, listOf(FilterGroupId.Genre), emptyList()) }
    com.gugugaga.app.nav.BrowseKind.Tag -> value?.takeIf { it.isNotEmpty() }?.let { BrowseSpec("标签：#$it", LibraryQuery(tags = listOf(it), recursive = true), MOVIE_SERIES_TABS, listOf(FilterGroupId.Tag), emptyList()) }
    com.gugugaga.app.nav.BrowseKind.Year -> value?.toIntOrNull()?.takeIf { it > 0 && it.toString() == value }?.let { BrowseSpec("$it 年", LibraryQuery(years = listOf(it), recursive = true), MOVIE_SERIES_TABS, listOf(FilterGroupId.Year), emptyList()) }
    com.gugugaga.app.nav.BrowseKind.Studio -> value?.takeIf { it.isNotEmpty() }?.let { BrowseSpec(entityName ?: "工作室", LibraryQuery(studioIds = listOf(it), recursive = true), MOVIE_SERIES_TABS, listOf(FilterGroupId.Studio), emptyList(), it) }
    com.gugugaga.app.nav.BrowseKind.Person -> value?.takeIf { it.isNotEmpty() }?.let { BrowseSpec(entityName ?: "人物作品", LibraryQuery(personIds = listOf(it), recursive = true), MOVIE_SERIES_TABS, listOf(FilterGroupId.Person), emptyList(), it) }
}
