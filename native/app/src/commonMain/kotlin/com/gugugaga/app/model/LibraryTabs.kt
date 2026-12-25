package com.gugugaga.app.model

import com.gugugaga.core.LibraryQuery
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min







enum class LibraryTab(val id: String) {

    All("all"),

    Recent("recent"),

    BoxSets("boxsets"),

    Genre("genre"),

    Tags("tags"),

    Favorites("favorites"),

    Folder("folder");

    companion object {
        fun of(v: String?): LibraryTab? = entries.firstOrNull { it.id == v }
    }
}

data class LibraryTabSpec(val tab: LibraryTab, val label: String)


fun allTabLabel(collectionType: String?): String = when ((collectionType ?: "").lowercase()) {
    "movies" -> "电影"
    "tvshows" -> "节目"
    "boxsets" -> "合集"
    "homevideos" -> "视频"
    "musicvideos" -> "MV"
    "playlists" -> "播放列表"
    else -> "全部"
}







@Suppress("UNUSED_PARAMETER")
fun libraryTabs(collectionType: String?): List<LibraryTabSpec> = listOf(
    LibraryTabSpec(LibraryTab.All, "节目"),
    LibraryTabSpec(LibraryTab.Genre, "类型"),
    LibraryTabSpec(LibraryTab.Folder, "文件夹"),
)


fun libraryTabOf(param: String?, collectionType: String?, legacyFlat: Boolean = false): LibraryTab {
    val offered = libraryTabs(collectionType).map { it.tab }
    LibraryTab.of(param)?.takeIf { it in offered }?.let { return it }
    return LibraryTab.All
}


data class TabListing(
    val base: LibraryQuery,
    val kinds: List<String>,
    val sortBy: String,
    val sortOrder: String,

    val prefsSuffix: String,
    val locked: List<String> = emptyList(),
    val emptyTitle: String,
)


fun tabListing(tab: LibraryTab, libraryId: String, collectionType: String?): TabListing? {
    val profile = profileFor(collectionType)
    val listing = listingFor(LibraryMode.All, profile)
    val base = baseQueryFor(libraryId, listing)
    return when (tab) {
        LibraryTab.All -> TabListing(base, listing.kinds, profile.sortBy, profile.sortOrder, "all", emptyTitle = "这个媒体库还没有内容")
        LibraryTab.Recent -> TabListing(base, listing.kinds, "DateCreated", "Descending", "recent", emptyTitle = "这个媒体库还没有内容")
        LibraryTab.BoxSets -> TabListing(
            LibraryQuery(parentId = libraryId, includeItemTypes = listOf("BoxSet"), recursive = true), listOf("BoxSet"), "SortName", "Ascending", "boxsets",
            emptyTitle = "这个媒体库还没有合集",
        )
        LibraryTab.Favorites -> TabListing(base.copy(status = listOf("IsFavorite")), listing.kinds, profile.sortBy, profile.sortOrder, "favorites", listOf("收藏"), "还没有收藏这个媒体库里的内容")
        LibraryTab.Genre, LibraryTab.Tags, LibraryTab.Folder -> null
    }
}


fun tagHref(libraryId: String, tag: String): String = "/library/$libraryId?${pairsToQueryString(listOf("Tags" to tag, MODE_PARAM to "all"))}"


fun tabQuery(tab: LibraryTab): String = pairsToQueryString(listOf(MODE_PARAM to tab.id))








data class PosterGridSpec(
    val minTile: Double,
    val gap: Double,
    val rowGap: Double,
    val pad: Double,
    val maxColumns: Int,
    val fixedColumns: Int? = null,

    val padEnd: Double = pad,
)


fun posterGridColumns(contentWidth: Double, spec: PosterGridSpec): Int {
    spec.fixedColumns?.let { return it }
    if (!(contentWidth > 0)) return 1
    return min(spec.maxColumns, max(1, floor((contentWidth + spec.gap) / (spec.minTile + spec.gap)).toInt()))
}


fun posterTileWidth(contentWidth: Double, columns: Int, gap: Double): Double = if (columns > 0) (contentWidth - gap * (columns - 1)) / columns else contentWidth


val DIRECTLY_PLAYABLE: Set<String> = setOf("Movie", "Episode", "Video", "MusicVideo", "Trailer", "Audio")

fun isDirectlyPlayable(type: String?): Boolean = type in DIRECTLY_PLAYABLE





fun firstPlayableQuery(containerId: String, containerType: String?, random: Boolean = false): LibraryQuery {
    val episodic = containerType == "Series" || containerType == "Season"
    return LibraryQuery(
        parentId = containerId,
        includeItemTypes = if (episodic) listOf("Episode") else listOf("Movie", "Episode", "Video", "MusicVideo"),
        recursive = true,
        sortBy = if (random) listOf("Random") else if (episodic) listOf("ParentIndexNumber", "IndexNumber", "SortName") else listOf("SortName"),
        sortOrder = if (random) null else "Ascending",
        limit = 1,
    )
}
