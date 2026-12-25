package com.gugugaga.app.model

import com.gugugaga.core.ASCENDING
import com.gugugaga.core.DESCENDING
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.isEmptyQuery
import com.gugugaga.core.resetPaging
import com.gugugaga.core.sortDef
import com.gugugaga.core.withSort














data class LibrarySortOption(val field: String, val label: String)


val LIBRARY_SORTS: List<LibrarySortOption> = listOf(
    LibrarySortOption("SortName", "名称"),
    LibrarySortOption("DateCreated", "添加日期"),
    LibrarySortOption("ProductionYear", "发行年份"),
    LibrarySortOption("CommunityRating", "评分"),
    LibrarySortOption("PlayCount", "播放次数"),
)


enum class LibraryStatus(val label: String, val filter: String?) {
    All("全部", null),
    Unplayed("未看", "IsUnplayed"),
    Played("已看", "IsPlayed"),
    Favorite("收藏", "IsFavorite"),
}








enum class LibraryQuality(val label: String) {
    Uhd("4K"),
    Hdr("HDR"),
    DolbyVision("杜比视界"),
}


val HDR_VIDEO_TYPES: List<String> = listOf("Hdr10", "Hdr10Plus", "HyperLogGamma")
const val DOLBY_VISION_TYPE = "DolbyVision"


enum class LibraryMenuIcon { Play, Shuffle, Sort, Filter, View }


sealed interface LibraryCommand {
    data object PlayAll : LibraryCommand
    data object Shuffle : LibraryCommand


    data class Sort(val field: String) : LibraryCommand


    data class Order(val order: String) : LibraryCommand

    data class Status(val status: LibraryStatus) : LibraryCommand


    data class Quality(val quality: LibraryQuality) : LibraryCommand

    data class View(val view: ViewMode) : LibraryCommand
}


data class LibraryChoice(val query: LibraryQuery, val view: ViewMode)




fun libraryStatusOf(q: LibraryQuery): LibraryStatus {
    val s = q.status ?: return LibraryStatus.All
    return LibraryStatus.entries.firstOrNull { it.filter != null && it.filter in s } ?: LibraryStatus.All
}


fun libraryQualitiesOf(q: LibraryQuery): Set<LibraryQuality> = buildSet {
    if (q.quality?.contains("4K") == true) add(LibraryQuality.Uhd)
    val x = q.extendedVideoTypes ?: emptyList()
    if (HDR_VIDEO_TYPES.first() in x) add(LibraryQuality.Hdr)
    if (DOLBY_VISION_TYPE in x) add(LibraryQuality.DolbyVision)
}


fun librarySortField(q: LibraryQuery): String = q.sortBy?.firstOrNull() ?: "SortName"

fun librarySortLabel(field: String): String = LIBRARY_SORTS.firstOrNull { it.field == field }?.label ?: runCatching { sortDef(field).label }.getOrDefault(field)


fun librarySortText(q: LibraryQuery): String {
    val field = librarySortField(q)
    if (field == "Random") return librarySortLabel(field)
    return "${librarySortLabel(field)} ${if ((q.sortOrder ?: ASCENDING) == ASCENDING) "↑" else "↓"}"
}


fun libraryFilterText(q: LibraryQuery): String {
    val status = libraryStatusOf(q).label
    val quality = libraryQualitiesOf(q).sortedBy { it.ordinal }.joinToString(" ") { it.label }
    return if (quality.isEmpty()) status else "$status · $quality"
}


fun libraryViewLabel(view: ViewMode): String = when (view) {
    ViewMode.Wall, ViewMode.Poster -> "海报"
    ViewMode.Still -> "剧照"
    ViewMode.List -> "列表"
}






fun libraryStatusLine(total: Int?, q: LibraryQuery, unit: String = "部"): String =
    listOfNotNull(total?.let { "${if (isEmptyQuery(q)) "共" else "筛选出"} $it $unit" }, librarySortText(q), libraryFilterText(q)).joinToString(" · ")




sealed interface LibraryMenuEntry

data class LibraryMenuAction(
    val id: String,
    val label: String,
    val command: LibraryCommand,
    val icon: LibraryMenuIcon? = null,
    val checked: Boolean = false,
    val enabled: Boolean = true,

    val keepOpen: Boolean = false,
) : LibraryMenuEntry


data class LibraryMenuSub(
    val id: String,
    val label: String,
    val icon: LibraryMenuIcon?,
    val hint: String,
    val entries: List<LibraryMenuEntry>,
) : LibraryMenuEntry

data object LibraryMenuDivider : LibraryMenuEntry





enum class LibraryMenuScope { Listing, PlayOnly }


object LibraryMenuIds {
    const val PLAY_ALL = "play-all"
    const val SHUFFLE = "shuffle"
    const val SORT = "sort"
    const val FILTER = "filter"
    const val VIEW = "view"
}






fun buildLibraryMenu(choice: LibraryChoice, canPlay: Boolean, scope: LibraryMenuScope = LibraryMenuScope.Listing): List<LibraryMenuEntry> {
    val q = choice.query
    val play = listOf(
        LibraryMenuAction(LibraryMenuIds.PLAY_ALL, "全部播放", LibraryCommand.PlayAll, LibraryMenuIcon.Play, enabled = canPlay),
        LibraryMenuAction(LibraryMenuIds.SHUFFLE, "随机播放", LibraryCommand.Shuffle, LibraryMenuIcon.Shuffle, enabled = canPlay),
    )
    if (scope == LibraryMenuScope.PlayOnly) return play

    val field = librarySortField(q)
    val order = q.sortOrder ?: ASCENDING
    val sort = buildList<LibraryMenuEntry> {
        for (o in LIBRARY_SORTS) add(LibraryMenuAction("sort-${o.field}", o.label, LibraryCommand.Sort(o.field), checked = o.field == field, keepOpen = true))
        if (field != "Random") {
            add(LibraryMenuDivider)
            add(LibraryMenuAction("order-asc", "升序", LibraryCommand.Order(ASCENDING), checked = order == ASCENDING, keepOpen = true))
            add(LibraryMenuAction("order-desc", "降序", LibraryCommand.Order(DESCENDING), checked = order == DESCENDING, keepOpen = true))
        }
    }
    val status = libraryStatusOf(q)
    val qualities = libraryQualitiesOf(q)
    val filter = buildList<LibraryMenuEntry> {
        for (s in LibraryStatus.entries) add(LibraryMenuAction("status-${s.name.lowercase()}", s.label, LibraryCommand.Status(s), checked = s == status, keepOpen = true))
        add(LibraryMenuDivider)
        for (k in LibraryQuality.entries) add(LibraryMenuAction("quality-${k.name.lowercase()}", k.label, LibraryCommand.Quality(k), checked = k in qualities, keepOpen = true))
    }
    val view = listOf(ViewMode.Poster, ViewMode.Still, ViewMode.List).map { v ->
        val on = if (v == ViewMode.Poster) choice.view == ViewMode.Poster || choice.view == ViewMode.Wall else choice.view == v
        LibraryMenuAction("view-${v.id}", libraryViewLabel(v), LibraryCommand.View(v), checked = on, keepOpen = true)
    }
    return play + listOf(
        LibraryMenuSub(LibraryMenuIds.SORT, "排序方式", LibraryMenuIcon.Sort, librarySortText(q), sort),
        LibraryMenuSub(LibraryMenuIds.FILTER, "筛选", LibraryMenuIcon.Filter, libraryFilterText(q), filter),
        LibraryMenuSub(LibraryMenuIds.VIEW, "显示方式", LibraryMenuIcon.View, libraryViewLabel(choice.view), view),
    )
}




fun applyLibraryCommand(choice: LibraryChoice, command: LibraryCommand): LibraryChoice? {
    val q = choice.query
    return when (command) {
        LibraryCommand.PlayAll, LibraryCommand.Shuffle -> null
        is LibraryCommand.Sort -> choice.copy(query = withSort(q, command.field))
        is LibraryCommand.Order -> choice.copy(query = withSort(q, librarySortField(q), command.order))
        is LibraryCommand.Status -> {
            val others = (q.status ?: emptyList()).filter { it !in STATUS_FILTER_IDS }
            val next = if (command.status.filter == null) others else others + command.status.filter
            choice.copy(query = resetPaging(q.copy(status = next.ifEmpty { null })))
        }
        is LibraryCommand.Quality -> choice.copy(query = resetPaging(toggleQuality(q, command.quality)))
        is LibraryCommand.View -> choice.copy(view = command.view)
    }
}

private val STATUS_FILTER_IDS: Set<String> = LibraryStatus.entries.mapNotNull { it.filter }.toSet()

private fun toggleQuality(q: LibraryQuery, k: LibraryQuality): LibraryQuery {
    val on = k in libraryQualitiesOf(q)
    return when (k) {
        LibraryQuality.Uhd -> {
            val cur = q.quality ?: emptyList()
            q.copy(quality = (if (on) cur.filter { it != "4K" } else cur + "4K").ifEmpty { null })
        }
        LibraryQuality.Hdr -> q.copy(extendedVideoTypes = editExtended(q, on, HDR_VIDEO_TYPES))
        LibraryQuality.DolbyVision -> q.copy(extendedVideoTypes = editExtended(q, on, listOf(DOLBY_VISION_TYPE)))
    }
}

private fun editExtended(q: LibraryQuery, on: Boolean, types: List<String>): List<String>? {
    val cur = q.extendedVideoTypes ?: emptyList()
    return (if (on) cur.filter { it !in types } else cur + types.filter { it !in cur }).ifEmpty { null }
}






fun isMenuOwnedChip(id: String): Boolean =
    (id.startsWith("status:") && id.removePrefix("status:") in STATUS_FILTER_IDS) || id == "quality:4K" || id.startsWith("codec:extendedVideoTypes:")
