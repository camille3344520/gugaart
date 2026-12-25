package com.gugugaga.app.model

import com.gugugaga.core.FEATURE_DEFS
import com.gugugaga.core.FilterOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.SERIES_STATUS_DEFS
import com.gugugaga.core.VIDEO_TYPE_DEFS
import com.gugugaga.core.activeFilterCount
import com.gugugaga.core.availableFilterDefs
import com.gugugaga.core.clearFilters
import com.gugugaga.core.jsNumberToString
import com.gugugaga.core.resetPaging







enum class FilterGroupId(val id: String, val title: String) {
    Status("status", "状态"),
    Feature("feature", "特性"),
    Quality("quality", "画质"),
    VideoType("videoType", "视频类型"),
    Genre("genre", "类型"),
    Tag("tag", "标签"),
    Year("year", "年份"),
    Rating("rating", "分级"),
    Studio("studio", "工作室"),
    Person("person", "演职员"),
    Score("score", "评分"),
    SeriesStatus("seriesStatus", "剧集状态"),
    Codec("codec", "容器与编码"),
    Number("number", "季 / 集号");

    companion object {
        fun of(id: String): FilterGroupId? = entries.firstOrNull { it.id == id }
    }
}


val FILTER_GROUPS: List<FilterGroupId> = FilterGroupId.entries

private val VIDEO_KINDS = listOf("Movie", "Episode", "Video", "MusicVideo", "Trailer")


fun visibleGroups(kinds: List<String>?, options: FilterOptions?, hide: List<FilterGroupId>? = null): List<FilterGroupId> {
    val defs = availableFilterDefs(kinds)
    val hidden = (hide ?: emptyList()).toSet()
    val kindsKnown = !kinds.isNullOrEmpty()
    val hasVideo = !kindsKnown || kinds!!.any { it in VIDEO_KINDS }
    val hasEpisodic = kindsKnown && kinds!!.any { it == "Episode" || it == "Season" }
    val caps = options?.capabilities
    val codecServer = caps != null && (caps.containers || caps.videoCodecs || caps.audioCodecs)
    return FILTER_GROUPS.filter { g ->
        if (g in hidden) return@filter false
        when (g) {
            FilterGroupId.Feature -> defs.features.isNotEmpty()
            FilterGroupId.VideoType -> defs.videoTypes.isNotEmpty() && (hasVideo || !kindsKnown)
            FilterGroupId.SeriesStatus -> defs.seriesStatus.isNotEmpty() && (!kindsKnown || "Series" in kinds!!)
            FilterGroupId.Codec -> hasVideo && codecServer
            FilterGroupId.Number -> hasEpisodic
            else -> true
        }
    }
}




enum class ListKey(val get: (LibraryQuery) -> List<Any>?, val set: (LibraryQuery, List<Any>?) -> LibraryQuery) {
    Status({ it.status }, { q, l -> q.copy(status = l.strs()) }),
    Quality({ it.quality }, { q, l -> q.copy(quality = l.strs()) }),
    VideoTypes({ it.videoTypes }, { q, l -> q.copy(videoTypes = l.strs()) }),
    Containers({ it.containers }, { q, l -> q.copy(containers = l.strs()) }),
    VideoCodecs({ it.videoCodecs }, { q, l -> q.copy(videoCodecs = l.strs()) }),
    AudioCodecs({ it.audioCodecs }, { q, l -> q.copy(audioCodecs = l.strs()) }),
    Genres({ it.genres }, { q, l -> q.copy(genres = l.strs()) }),
    Tags({ it.tags }, { q, l -> q.copy(tags = l.strs()) }),
    ExcludeTags({ it.excludeTags }, { q, l -> q.copy(excludeTags = l.strs()) }),
    Years({ it.years }, { q, l -> q.copy(years = l?.map { it as Int }) }),
    OfficialRatings({ it.officialRatings }, { q, l -> q.copy(officialRatings = l.strs()) }),
    StudioIds({ it.studioIds }, { q, l -> q.copy(studioIds = l.strs()) }),
    PersonIds({ it.personIds }, { q, l -> q.copy(personIds = l.strs()) }),
    PersonTypes({ it.personTypes }, { q, l -> q.copy(personTypes = l.strs()) }),
    SeriesStatus({ it.seriesStatus }, { q, l -> q.copy(seriesStatus = l.strs()) });

    companion object {
        fun of(name: String): ListKey = entries.first { it.name.replaceFirstChar { c -> c.lowercase() } == name }
    }
}

@Suppress("UNCHECKED_CAST")
private fun List<Any>?.strs(): List<String>? = this as List<String>?


fun setList(q: LibraryQuery, key: ListKey, list: List<Any>): LibraryQuery = resetPaging(key.set(q, if (list.isNotEmpty()) list.toList() else null))

fun <T> toggleInList(list: List<T>?, value: T): List<T> {
    val cur = list ?: emptyList()
    return if (value in cur) cur.filter { it != value } else cur + value
}


fun toggleValue(q: LibraryQuery, key: ListKey, value: Any): LibraryQuery = setList(q, key, toggleInList(key.get(q), value))


private val STATUS_OPPOSITE = mapOf("IsPlayed" to "IsUnplayed", "IsUnplayed" to "IsPlayed", "Likes" to "Dislikes", "Dislikes" to "Likes")

fun toggleStatus(q: LibraryQuery, status: String): LibraryQuery {
    val cur = q.status ?: emptyList()
    if (status in cur) return setList(q, ListKey.Status, cur.filter { it != status })
    val opposite = STATUS_OPPOSITE[status]
    return setList(q, ListKey.Status, cur.filter { it != opposite } + status)
}


fun toggleQuality(q: LibraryQuery, quality: String): LibraryQuery {
    val cur = q.quality ?: emptyList()
    if (quality in cur) return setList(q, ListKey.Quality, cur.filter { it != quality })
    val opposite = if (quality == "HD") "SD" else if (quality == "SD") "HD" else null
    return setList(q, ListKey.Quality, cur.filter { it != opposite } + quality)
}

private fun withFeatures(q: LibraryQuery, features: Map<String, Boolean>): LibraryQuery = resetPaging(q.copy(features = features.ifEmpty { null }))


fun cycleFeature(q: LibraryQuery, key: String): LibraryQuery {
    val features = LinkedHashMap(q.features ?: emptyMap())
    when (features[key]) {
        null -> features[key] = true
        true -> features[key] = false
        false -> features.remove(key)
    }
    return withFeatures(q, features)
}

fun setFeature(q: LibraryQuery, key: String, value: Boolean?): LibraryQuery {
    val features = LinkedHashMap(q.features ?: emptyMap())
    if (value == null) features.remove(key) else features[key] = value
    return withFeatures(q, features)
}


fun setMinScore(q: LibraryQuery, critic: Boolean, value: Double?): LibraryQuery {
    val v = if (value != null && value > 0) value else null
    return resetPaging(if (critic) q.copy(minCriticRating = v) else q.copy(minCommunityRating = v))
}


fun setIndexNumber(q: LibraryQuery, season: Boolean, value: Double?): LibraryQuery {
    val v = if (value == null || !value.isFinite()) null else kotlin.math.max(0.0, kotlin.math.floor(value)).toInt()
    return resetPaging(if (season) q.copy(parentIndexNumber = v) else q.copy(minIndexNumber = v))
}

fun addPerson(q: LibraryQuery, id: String): LibraryQuery =
    if (id in (q.personIds ?: emptyList())) q else setList(q, ListKey.PersonIds, (q.personIds ?: emptyList()) + id)

fun removePerson(q: LibraryQuery, id: String): LibraryQuery {
    val next = setList(q, ListKey.PersonIds, (q.personIds ?: emptyList()).filter { it != id })
    return if (next.personIds.isNullOrEmpty()) next.copy(personTypes = null) else next
}

fun setPersonRole(q: LibraryQuery, role: String?): LibraryQuery = setList(q, ListKey.PersonTypes, if (role != null) listOf(role) else emptyList())


fun clearGroup(q: LibraryQuery, group: FilterGroupId): LibraryQuery {
    val next = when (group) {
        FilterGroupId.Status -> q.copy(status = null)
        FilterGroupId.Feature -> q.copy(features = null)
        FilterGroupId.Quality -> q.copy(quality = null)
        FilterGroupId.VideoType -> q.copy(videoTypes = null)
        FilterGroupId.Genre -> q.copy(genres = null)
        FilterGroupId.Tag -> q.copy(tags = null, excludeTags = null)
        FilterGroupId.Year -> q.copy(years = null)
        FilterGroupId.Rating -> q.copy(officialRatings = null)
        FilterGroupId.Studio -> q.copy(studioIds = null)
        FilterGroupId.Person -> q.copy(personIds = null, personTypes = null)
        FilterGroupId.Score -> q.copy(minCommunityRating = null, minCriticRating = null)
        FilterGroupId.SeriesStatus -> q.copy(seriesStatus = null)
        FilterGroupId.Codec -> q.copy(containers = null, videoCodecs = null, audioCodecs = null, subtitleCodecs = null)
        FilterGroupId.Number -> q.copy(parentIndexNumber = null, minIndexNumber = null)
    }
    return resetPaging(next)
}

private fun n(xs: List<*>?): Int = xs?.size ?: 0


fun groupSelectedCount(q: LibraryQuery, group: FilterGroupId): Int = when (group) {
    FilterGroupId.Status -> n(q.status)
    FilterGroupId.Feature -> q.features?.size ?: 0
    FilterGroupId.Quality -> n(q.quality)
    FilterGroupId.VideoType -> n(q.videoTypes)
    FilterGroupId.Genre -> n(q.genres)
    FilterGroupId.Tag -> n(q.tags) + n(q.excludeTags)
    FilterGroupId.Year -> n(q.years)
    FilterGroupId.Rating -> n(q.officialRatings)
    FilterGroupId.Studio -> n(q.studioIds)
    FilterGroupId.Person -> n(q.personIds)
    FilterGroupId.Score -> (if ((q.minCommunityRating ?: 0.0) > 0) 1 else 0) + (if ((q.minCriticRating ?: 0.0) > 0) 1 else 0)
    FilterGroupId.SeriesStatus -> n(q.seriesStatus)
    FilterGroupId.Codec -> n(q.containers) + n(q.videoCodecs) + n(q.audioCodecs) + n(q.subtitleCodecs)
    FilterGroupId.Number -> (if (q.parentIndexNumber != null) 1 else 0) + (if (q.minIndexNumber != null) 1 else 0)
}


fun totalSelected(q: LibraryQuery): Int = activeFilterCount(q)


fun panelConditions(q: LibraryQuery): LibraryQuery =
    q.copy(nameStartsWith = null, nameLessThan = null, nameStartsWithOrGreater = null, searchTerm = null)


fun panelSelected(q: LibraryQuery): Int = activeFilterCount(panelConditions(q))


fun resetConditions(q: LibraryQuery): LibraryQuery {
    val cleared = clearFilters(panelConditions(q))
    return resetPaging(
        cleared.copy(
            nameStartsWith = q.nameStartsWith,
            nameLessThan = q.nameLessThan,
            nameStartsWithOrGreater = q.nameStartsWithOrGreater,
            searchTerm = q.searchTerm,
        ),
    )
}



private const val MORE_PREVIEW = 3

private fun labelsOf(defs: List<com.gugugaga.core.FilterDef>, picked: List<String>?): List<String> =
    (picked ?: emptyList()).map { v -> defs.firstOrNull { it.id == v }?.label ?: v }

private fun listSummary(labels: List<String>, fallback: String): String = when {
    labels.isEmpty() -> fallback
    labels.size <= MORE_PREVIEW -> labels.joinToString(" · ")
    else -> "${labels.take(MORE_PREVIEW).joinToString(" · ")} 等 ${labels.size} 项"
}


fun groupHint(id: FilterGroupId, q: LibraryQuery, options: FilterOptions?): String {
    val picked = groupSelectedCount(q, id)
    val total: Int? = when (id) {
        FilterGroupId.Genre -> options?.genres?.size
        FilterGroupId.Year -> options?.years?.size
        FilterGroupId.Rating -> options?.officialRatings?.size
        else -> null
    }
    val parts = ArrayList<String>()
    if (id == FilterGroupId.Year && options != null && options.years.isNotEmpty()) {
        val ys = options.years.map { it.value }
        parts.add("${ys.min()} – ${ys.max()}")
    } else if (total != null && total != 0) {
        parts.add("$total 项")
    }
    if (picked > 0 && ((total != null && total != 0) || id == FilterGroupId.Year)) parts.add("已选 $picked")
    return parts.joinToString(" · ")
}


fun groupSummary(id: FilterGroupId, q: LibraryQuery, options: FilterOptions?, kinds: List<String>? = null): String {
    val picked = groupSelectedCount(q, id)
    val defs = availableFilterDefs(kinds)
    return when (id) {
        FilterGroupId.Score -> {
            val parts = ArrayList<String>()
            q.minCommunityRating?.takeIf { it > 0 }?.let { parts.add("≥ ${jsToFixed(it, 1)}") }
            q.minCriticRating?.takeIf { it > 0 }?.let { parts.add("影评 ≥ ${jsNumberToString(it)}") }
            if (parts.isNotEmpty()) parts.joinToString(" · ") else "不限"
        }
        FilterGroupId.Feature -> {
            val chosen = FEATURE_DEFS.filter { q.features?.get(it.id) != null }.map { if (q.features?.get(it.id) == true) it.label else it.labelNot }
            if (chosen.isNotEmpty()) listSummary(chosen, "") else listSummary(defs.features.take(MORE_PREVIEW).map { it.label.replace(Regex("^有"), "") }, "")
        }
        FilterGroupId.VideoType -> if (picked > 0) listSummary(labelsOf(VIDEO_TYPE_DEFS, q.videoTypes), "") else "${defs.videoTypes.size} 项"
        FilterGroupId.Studio -> if (picked > 0) "已选 $picked" else if (options != null) "${options.studios.size} 项" else "…"
        FilterGroupId.Person -> if (picked > 0) "已选 $picked" else "搜索姓名"
        FilterGroupId.Tag -> if (picked > 0) "已选 $picked" else if (options != null) "${options.tags.size} 项" else "…"
        FilterGroupId.SeriesStatus -> if (picked > 0) listSummary(labelsOf(SERIES_STATUS_DEFS, q.seriesStatus), "") else "连载 / 完结"
        FilterGroupId.Codec -> if (picked > 0) "已选 $picked" else "容器 · 视频 · 音频"
        FilterGroupId.Number -> {
            val parts = ArrayList<String>()
            q.parentIndexNumber?.let { parts.add("第 $it 季") }
            q.minIndexNumber?.let { parts.add("集号 ≥ $it") }
            if (parts.isNotEmpty()) parts.joinToString(" · ") else "不限"
        }
        else -> if (picked > 0) "已选 $picked" else ""
    }
}



private fun <T> union(a: List<T>?, b: List<T>?): List<T>? =
    if (!a.isNullOrEmpty() || !b.isNullOrEmpty()) ((a ?: emptyList()) + (b ?: emptyList())).distinct() else null






fun mergeQueries(base: LibraryQuery, user: LibraryQuery): LibraryQuery = LibraryQuery(
    parentId = base.parentId ?: user.parentId,
    includeItemTypes = union(base.includeItemTypes, user.includeItemTypes),
    excludeItemTypes = union(base.excludeItemTypes, user.excludeItemTypes),
    mediaTypes = union(base.mediaTypes, user.mediaTypes),
    recursive = base.recursive ?: user.recursive,
    groupIntoCollections = base.groupIntoCollections ?: user.groupIntoCollections,
    searchTerm = base.searchTerm ?: user.searchTerm,
    status = union(base.status, user.status),
    features = if (base.features != null || user.features != null) (user.features ?: emptyMap()) + (base.features ?: emptyMap()) else null,
    quality = union(base.quality, user.quality),
    videoTypes = union(base.videoTypes, user.videoTypes),
    containers = union(base.containers, user.containers),
    videoCodecs = union(base.videoCodecs, user.videoCodecs),
    audioCodecs = union(base.audioCodecs, user.audioCodecs),
    subtitleCodecs = union(base.subtitleCodecs, user.subtitleCodecs),
    extendedVideoTypes = union(base.extendedVideoTypes, user.extendedVideoTypes),
    genres = union(base.genres, user.genres),
    tags = union(base.tags, user.tags),
    excludeTags = union(base.excludeTags, user.excludeTags),
    years = union(base.years, user.years),
    officialRatings = union(base.officialRatings, user.officialRatings),
    studioIds = union(base.studioIds, user.studioIds),
    personIds = union(base.personIds, user.personIds),
    personTypes = union(base.personTypes, user.personTypes),
    minCommunityRating = base.minCommunityRating ?: user.minCommunityRating,
    minCriticRating = base.minCriticRating ?: user.minCriticRating,
    seriesStatus = union(base.seriesStatus, user.seriesStatus),
    parentIndexNumber = base.parentIndexNumber ?: user.parentIndexNumber,
    minIndexNumber = base.minIndexNumber ?: user.minIndexNumber,

    sortBy = base.sortBy ?: user.sortBy,
    sortOrder = base.sortOrder ?: user.sortOrder,
    nameStartsWith = base.nameStartsWith ?: user.nameStartsWith,
    nameStartsWithOrGreater = base.nameStartsWithOrGreater ?: user.nameStartsWithOrGreater,
    nameLessThan = base.nameLessThan ?: user.nameLessThan,
    startIndex = base.startIndex ?: user.startIndex,
    limit = base.limit ?: user.limit,
)


fun <V : Any> withSelected(options: List<Pair<V, String>>, selected: List<V>?): List<Pair<V, String>> {
    if (selected.isNullOrEmpty()) return options.toList()
    val known = options.map { it.first }.toSet()
    val extra = selected.filter { it !in known }.map { it to it.toString() }
    return extra + options
}

val PERSON_ROLES: List<Pair<String?, String>> = listOf(null to "任意", "Actor" to "演员", "Director" to "导演", "Writer" to "编剧", "Producer" to "制片")
