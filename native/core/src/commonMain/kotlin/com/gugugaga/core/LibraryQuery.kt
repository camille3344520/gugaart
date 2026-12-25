package com.gugugaga.core

import kotlinx.serialization.Serializable
import kotlin.math.floor



















val STATUS_FILTERS: List<String> = listOf("IsPlayed", "IsUnplayed", "IsResumable", "IsFavorite", "Likes", "Dislikes")


val FEATURE_KEYS: List<String> = listOf(
    "HasSubtitles", "HasTrailer", "HasSpecialFeature", "HasThemeSong", "HasThemeVideo", "HasOverview", "HasOfficialRating",
    "HasTmdbId", "HasImdbId", "HasTvdbId", "IsMissing", "IsUnaired",
)

val QUALITY_FILTERS: List<String> = listOf("HD", "4K", "3D", "SD")
val VIDEO_TYPES: List<String> = listOf("VideoFile", "BluRay", "Dvd", "Iso", "HdDvd")
val SERIES_STATUSES: List<String> = listOf("Continuing", "Ended")

val SORT_FIELDS: List<String> = listOf(
    "SortName", "DateCreated", "PremiereDate", "ProductionYear", "CommunityRating", "CriticRating", "DatePlayed", "PlayCount",
    "OfficialRating", "Runtime", "Random", "Budget", "Revenue", "DateLastContentAdded",
)

const val ASCENDING = "Ascending"
const val DESCENDING = "Descending"

@Serializable
data class LibraryQuery(


    val parentId: String? = null,
    val includeItemTypes: List<String>? = null,
    val excludeItemTypes: List<String>? = null,
    val mediaTypes: List<String>? = null,
    val recursive: Boolean? = null,

    val groupIntoCollections: Boolean? = null,


    val searchTerm: String? = null,


    val status: List<String>? = null,


    val features: Map<String, Boolean>? = null,


    val quality: List<String>? = null,
    val videoTypes: List<String>? = null,
    val containers: List<String>? = null,
    val videoCodecs: List<String>? = null,
    val audioCodecs: List<String>? = null,
    val subtitleCodecs: List<String>? = null,

    val extendedVideoTypes: List<String>? = null,


    val genres: List<String>? = null,
    val tags: List<String>? = null,
    val excludeTags: List<String>? = null,
    val years: List<Int>? = null,
    val officialRatings: List<String>? = null,
    val studioIds: List<String>? = null,
    val personIds: List<String>? = null,

    val personTypes: List<String>? = null,


    val minCommunityRating: Double? = null,
    val minCriticRating: Double? = null,
    val seriesStatus: List<String>? = null,


    val parentIndexNumber: Int? = null,
    val minIndexNumber: Int? = null,


    val sortBy: List<String>? = null,
    val sortOrder: String? = null,


    val nameStartsWith: String? = null,
    val nameStartsWithOrGreater: String? = null,
    val nameLessThan: String? = null,


    val startIndex: Int? = null,
    val limit: Int? = null,
)





private enum class Delim(val ch: Char) { Comma(','), Pipe('|') }

private class ListParam(val param: String, val delim: Delim, val get: (LibraryQuery) -> List<Any>?, val set: LibraryQuery.(List<String>) -> LibraryQuery)





private val LIST_PARAMS: List<ListParam> = listOf(
    ListParam("IncludeItemTypes", Delim.Comma, { it.includeItemTypes }, { copy(includeItemTypes = it) }),
    ListParam("ExcludeItemTypes", Delim.Comma, { it.excludeItemTypes }, { copy(excludeItemTypes = it) }),
    ListParam("MediaTypes", Delim.Comma, { it.mediaTypes }, { copy(mediaTypes = it) }),
    ListParam("VideoTypes", Delim.Comma, { it.videoTypes }, { copy(videoTypes = it) }),
    ListParam("Containers", Delim.Comma, { it.containers }, { copy(containers = it) }),
    ListParam("VideoCodecs", Delim.Comma, { it.videoCodecs }, { copy(videoCodecs = it) }),
    ListParam("AudioCodecs", Delim.Comma, { it.audioCodecs }, { copy(audioCodecs = it) }),
    ListParam("SubtitleCodecs", Delim.Comma, { it.subtitleCodecs }, { copy(subtitleCodecs = it) }),
    ListParam("ExtendedVideoTypes", Delim.Comma, { it.extendedVideoTypes }, { copy(extendedVideoTypes = it) }),
    ListParam("Genres", Delim.Pipe, { it.genres }, { copy(genres = it) }),
    ListParam("Tags", Delim.Pipe, { it.tags }, { copy(tags = it) }),
    ListParam("ExcludeTags", Delim.Pipe, { it.excludeTags }, { copy(excludeTags = it) }),
    ListParam("OfficialRatings", Delim.Pipe, { it.officialRatings }, { copy(officialRatings = it) }),
    ListParam("StudioIds", Delim.Pipe, { it.studioIds }, { copy(studioIds = it) }),
    ListParam("Years", Delim.Comma, { it.years }, { list -> copy(years = list.mapNotNull { y -> y.toIntOrNull() }.filter { y -> y > 0 }.ifEmpty { null }) }),
    ListParam("PersonIds", Delim.Comma, { it.personIds }, { copy(personIds = it) }),
    ListParam("PersonTypes", Delim.Comma, { it.personTypes }, { copy(personTypes = it) }),
    ListParam("SeriesStatus", Delim.Comma, { it.seriesStatus }, { copy(seriesStatus = it) }),
)

private val ROUTE_SKIPPED_LISTS = setOf("IncludeItemTypes", "ExcludeItemTypes", "MediaTypes")

private fun <T : Any> cleanList(xs: List<T>?): List<T> {
    if (xs == null) return emptyList()
    return xs.filter { x -> !(x is String && x.isEmpty()) && !(x is Double && !x.isFinite()) }.distinct()
}

private fun anyToString(x: Any): String = when (x) {
    is Double -> jsNumberToString(x)
    else -> x.toString()
}







fun toQueryParams(q: LibraryQuery, route: Boolean = false): LinkedHashMap<String, String> {
    val out = LinkedHashMap<String, String>()

    if (!q.parentId.isNullOrEmpty()) out["ParentId"] = q.parentId
    if (!route && q.recursive != null) out["Recursive"] = q.recursive.toString()
    if (!route && q.groupIntoCollections != null) out["GroupItemsIntoCollections"] = q.groupIntoCollections.toString()
    q.searchTerm?.let(::jsTrim)?.takeIf { it.isNotEmpty() }?.let { out["SearchTerm"] = it }

    val status = cleanList(q.status)
    if (status.isNotEmpty()) out["Filters"] = status.joinToString(",")

    for (key in FEATURE_KEYS) {
        val v = q.features?.get(key)
        if (v != null) out[key] = v.toString()
    }

    val quality = (q.quality ?: emptyList()).toSet()
    if ("HD" in quality && "SD" !in quality) out["IsHD"] = "true"
    else if ("SD" in quality && "HD" !in quality) out["IsHD"] = "false"
    if ("4K" in quality) out["Is4K"] = "true"
    if ("3D" in quality) out["Is3D"] = "true"

    for (p in LIST_PARAMS) {
        if (route && p.param in ROUTE_SKIPPED_LISTS) continue
        val list = cleanList(p.get(q))
        if (list.isNotEmpty()) out[p.param] = list.joinToString(p.delim.ch.toString()) { anyToString(it) }
    }

    if (q.minCommunityRating != null && q.minCommunityRating > 0) out["MinCommunityRating"] = jsNumberToString(q.minCommunityRating)
    if (q.minCriticRating != null && q.minCriticRating > 0) out["MinCriticRating"] = jsNumberToString(q.minCriticRating)
    if (q.parentIndexNumber != null) out["ParentIndexNumber"] = q.parentIndexNumber.toString()
    if (q.minIndexNumber != null) out["MinIndexNumber"] = q.minIndexNumber.toString()

    val sortBy = cleanList(q.sortBy)
    if (sortBy.isNotEmpty()) out["SortBy"] = sortBy.joinToString(",")
    if (!q.sortOrder.isNullOrEmpty()) out["SortOrder"] = q.sortOrder

    if (!q.nameStartsWith.isNullOrEmpty()) out["NameStartsWith"] = q.nameStartsWith
    if (!q.nameStartsWithOrGreater.isNullOrEmpty()) out["NameStartsWithOrGreater"] = q.nameStartsWithOrGreater
    if (!q.nameLessThan.isNullOrEmpty()) out["NameLessThan"] = q.nameLessThan

    if (!route) {
        if (q.startIndex != null && q.startIndex > 0) out["StartIndex"] = q.startIndex.toString()
        if (q.limit != null) out["Limit"] = q.limit.toString()
    }
    return out
}


fun toSearchString(q: LibraryQuery): String =
    toQueryParams(q, route = true).entries.joinToString("&") { (k, v) -> "${formEncode(k)}=${formEncode(v)}" }


private fun formEncode(s: String): String {
    val sb = StringBuilder()
    for (b in s.encodeToByteArray()) {
        val v = b.toInt() and 0xff
        val c = v.toChar()
        when {
            c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '*' || c == '-' || c == '.' || c == '_' -> sb.append(c)
            c == ' ' -> sb.append('+')
            else -> {
                sb.append('%')
                sb.append("0123456789ABCDEF"[v shr 4])
                sb.append("0123456789ABCDEF"[v and 0xf])
            }
        }
    }
    return sb.toString()
}


fun parseQueryString(input: String): List<Pair<String, String>> {
    val qs = if (input.startsWith("?")) input.substring(1) else input
    if (qs.isEmpty()) return emptyList()
    return qs.split('&').filter { it.isNotEmpty() }.map { pair ->
        val eq = pair.indexOf('=')
        val k = if (eq >= 0) pair.substring(0, eq) else pair
        val v = if (eq >= 0) pair.substring(eq + 1) else ""
        decodeURIComponentLenient(k.replace('+', ' ')) to decodeURIComponentLenient(v.replace('+', ' '))
    }
}

private fun parseBool(s: String?): Boolean? {
    if (s == null) return null
    return when (jsTrim(s).lowercase()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> null
    }
}

private fun parseNum(s: String?): Double? {
    if (s == null || jsTrim(s).isEmpty()) return null
    return jsTrim(s).toDoubleOrNull()?.takeIf { it.isFinite() }
}


private fun parseList(s: String?, delim: Delim): List<String> {
    if (s.isNullOrEmpty()) return emptyList()
    val other = if (delim == Delim.Comma) '|' else ','
    val parts = if (s.contains(delim.ch)) s.split(delim.ch) else s.split(other)
    return parts.map { jsTrim(it) }.filter { it.isNotEmpty() }.distinct()
}





fun fromSearchParams(pairs: List<Pair<String, String>>, base: LibraryQuery = LibraryQuery()): LibraryQuery {
    val m = LinkedHashMap<String, String>()
    for ((k, v) in pairs) m.getOrPut(k.lowercase()) { v }
    fun get(k: String): String? = m[k.lowercase()]
    var q = base

    get("ParentId")?.takeIf { it.isNotEmpty() }?.let { q = q.copy(parentId = it) }
    parseBool(get("Recursive"))?.let { q = q.copy(recursive = it) }
    parseBool(get("GroupItemsIntoCollections"))?.let { q = q.copy(groupIntoCollections = it) }
    get("SearchTerm")?.let(::jsTrim)?.takeIf { it.isNotEmpty() }?.let { q = q.copy(searchTerm = it) }

    val status = parseList(get("Filters"), Delim.Comma).filter { it in STATUS_FILTERS }
    if (status.isNotEmpty()) q = q.copy(status = status)

    val features = LinkedHashMap<String, Boolean>()
    for (key in FEATURE_KEYS) parseBool(get(key))?.let { features[key] = it }
    if (features.isNotEmpty()) q = q.copy(features = features)

    val quality = ArrayList<String>()
    val isHd = parseBool(get("IsHD"))
    if (isHd == true) quality.add("HD")
    if (isHd == false) quality.add("SD")
    if (parseBool(get("Is4K")) == true) quality.add("4K")
    if (parseBool(get("Is3D")) == true) quality.add("3D")
    if (quality.isNotEmpty()) q = q.copy(quality = quality)

    for (p in LIST_PARAMS) {
        val list = parseList(get(p.param), p.delim)
        if (list.isEmpty()) continue
        q = p.set(q, list)
    }

    parseNum(get("MinCommunityRating"))?.let { q = q.copy(minCommunityRating = it) }
    parseNum(get("MinCriticRating"))?.let { q = q.copy(minCriticRating = it) }
    parseNum(get("ParentIndexNumber"))?.let { q = q.copy(parentIndexNumber = it.toInt()) }
    parseNum(get("MinIndexNumber"))?.let { q = q.copy(minIndexNumber = it.toInt()) }

    val sortBy = parseList(get("SortBy"), Delim.Comma).filter { it in SORT_FIELDS }
    if (sortBy.isNotEmpty()) q = q.copy(sortBy = sortBy)
    val order = get("SortOrder")
    if (order != null && order.startsWith("desc", ignoreCase = true)) q = q.copy(sortOrder = DESCENDING)
    else if (order != null && order.startsWith("asc", ignoreCase = true)) q = q.copy(sortOrder = ASCENDING)

    get("NameStartsWith")?.takeIf { it.isNotEmpty() }?.let { q = q.copy(nameStartsWith = it) }
    get("NameStartsWithOrGreater")?.takeIf { it.isNotEmpty() }?.let { q = q.copy(nameStartsWithOrGreater = it) }
    get("NameLessThan")?.takeIf { it.isNotEmpty() }?.let { q = q.copy(nameLessThan = it) }

    parseNum(get("StartIndex"))?.takeIf { it >= 0 }?.let { q = q.copy(startIndex = floor(it).toInt()) }
    parseNum(get("Limit"))?.takeIf { it > 0 }?.let { q = q.copy(limit = floor(it).toInt()) }
    return q
}

fun fromSearchParams(params: Map<String, String>, base: LibraryQuery = LibraryQuery()): LibraryQuery =
    fromSearchParams(params.entries.map { it.key to it.value }, base)

fun fromSearchParams(queryString: String, base: LibraryQuery = LibraryQuery()): LibraryQuery =
    fromSearchParams(parseQueryString(queryString), base)






fun activeFilterCount(q: LibraryQuery): Int {
    var n = 0
    if (!q.searchTerm.isNullOrBlank() && jsTrim(q.searchTerm).isNotEmpty()) n++
    n += cleanList(q.status).size
    n += q.features?.size ?: 0
    n += cleanList(q.quality).size
    for (l in listOf(
        q.videoTypes, q.containers, q.videoCodecs, q.audioCodecs, q.subtitleCodecs, q.extendedVideoTypes, q.genres, q.tags,
        q.excludeTags, q.officialRatings, q.studioIds, q.personIds, q.seriesStatus,
    )) n += cleanList(l).size
    n += cleanList(q.years).size
    if (q.minCommunityRating != null && q.minCommunityRating > 0) n++
    if (q.minCriticRating != null && q.minCriticRating > 0) n++
    if (q.parentIndexNumber != null) n++
    if (q.minIndexNumber != null) n++
    if (!q.nameStartsWith.isNullOrEmpty() || !q.nameLessThan.isNullOrEmpty() || !q.nameStartsWithOrGreater.isNullOrEmpty()) n++
    return n
}


fun isEmptyQuery(q: LibraryQuery): Boolean = activeFilterCount(q) == 0


fun clearFilters(q: LibraryQuery): LibraryQuery = LibraryQuery(
    parentId = q.parentId,
    includeItemTypes = q.includeItemTypes,
    excludeItemTypes = q.excludeItemTypes,
    mediaTypes = q.mediaTypes,
    recursive = q.recursive,
    groupIntoCollections = q.groupIntoCollections,
    sortBy = q.sortBy,
    sortOrder = q.sortOrder,
    limit = q.limit,
)


fun queryKey(q: LibraryQuery): String =
    toQueryParams(q).entries.joinToString(",", "[", "]") { (k, v) -> "[${jsonString(k)},${jsonString(v)}]" }

private fun jsonString(s: String): String = kotlinx.serialization.json.JsonPrimitive(s).toString()


fun resetPaging(q: LibraryQuery): LibraryQuery = q.copy(startIndex = null)



val AZ_LETTERS: List<String> = listOf("#") + "ABCDEFGHIJKLMNOPQRSTUVWXYZ".map { it.toString() }

data class AzJump(val nameStartsWith: String? = null, val nameLessThan: String? = null, val nameStartsWithOrGreater: String? = null)


fun azJump(letter: String): AzJump = if (letter == "#") AzJump(nameLessThan = "A") else AzJump(nameStartsWith = letter.uppercase())


fun applyAzJump(q: LibraryQuery, letter: String?): LibraryQuery {
    val rest = q.copy(nameStartsWith = null, nameLessThan = null, nameStartsWithOrGreater = null, startIndex = null)
    if (letter == null) return rest
    val j = azJump(letter)
    return rest.copy(nameStartsWith = j.nameStartsWith, nameLessThan = j.nameLessThan, nameStartsWithOrGreater = j.nameStartsWithOrGreater)
}

fun currentAzLetter(q: LibraryQuery): String? {
    if (!q.nameStartsWith.isNullOrEmpty()) return q.nameStartsWith.uppercase()
    if (q.nameLessThan == "A") return "#"
    return null
}





data class FilterDef(
    val id: String,

    val label: String,
    val labelEn: String,

    val appliesTo: List<String>? = null,

    val documented: Boolean,
)

val STATUS_DEFS: List<FilterDef> = listOf(
    FilterDef("IsUnplayed", "未看", "Unplayed", documented = true),
    FilterDef("IsPlayed", "已看", "Played", documented = true),
    FilterDef("IsResumable", "可继续", "Resumable", listOf("Movie", "Episode", "Video"), true),
    FilterDef("IsFavorite", "收藏", "Favorites", documented = true),
    FilterDef("Likes", "喜欢", "Liked", documented = true),
    FilterDef("Dislikes", "不喜欢", "Disliked", documented = true),
)

data class FeatureDef(
    val id: String,
    val label: String,
    val labelNot: String,
    val labelEn: String,
    val labelNotEn: String,
    val appliesTo: List<String>? = null,
    val documented: Boolean = true,
)

val FEATURE_DEFS: List<FeatureDef> = listOf(
    FeatureDef("HasSubtitles", "有字幕", "无字幕", "Has subtitles", "No subtitles"),
    FeatureDef("HasTrailer", "有预告片", "无预告片", "Has trailer", "No trailer", listOf("Movie", "Series")),
    FeatureDef("HasSpecialFeature", "有特辑", "无特辑", "Has special features", "No special features", listOf("Movie", "Series")),
    FeatureDef("HasThemeSong", "有主题曲", "无主题曲", "Has theme song", "No theme song", listOf("Movie", "Series")),
    FeatureDef("HasThemeVideo", "有主题视频", "无主题视频", "Has theme video", "No theme video", listOf("Movie", "Series")),
    FeatureDef("HasOverview", "有简介", "无简介", "Has overview", "No overview"),
    FeatureDef("HasOfficialRating", "有分级", "无分级", "Has rating", "No rating"),
    FeatureDef("HasTmdbId", "有 TMDB ID", "无 TMDB ID", "Has TMDB id", "No TMDB id"),
    FeatureDef("HasImdbId", "有 IMDb ID", "无 IMDb ID", "Has IMDb id", "No IMDb id"),
    FeatureDef("HasTvdbId", "有 TVDB ID", "无 TVDB ID", "Has TVDB id", "No TVDB id", listOf("Series", "Season", "Episode")),
    FeatureDef("IsMissing", "仅缺失", "排除缺失", "Missing only", "Hide missing", listOf("Series", "Season", "Episode")),
    FeatureDef("IsUnaired", "仅未播出", "排除未播出", "Unaired only", "Hide unaired", listOf("Series", "Season", "Episode")),
)

val QUALITY_DEFS: List<FilterDef> = listOf(
    FilterDef("HD", "HD", "HD", documented = true),
    FilterDef("4K", "4K", "4K", documented = false),
    FilterDef("3D", "3D", "3D", documented = true),
    FilterDef("SD", "SD", "SD", documented = true),
)

val VIDEO_TYPE_DEFS: List<FilterDef> = listOf(
    FilterDef("VideoFile", "视频文件", "Video file", listOf("Movie", "Episode", "Video"), true),
    FilterDef("BluRay", "蓝光", "Blu-ray", listOf("Movie", "Episode", "Video"), true),
    FilterDef("Dvd", "DVD", "DVD", listOf("Movie", "Episode", "Video"), true),
    FilterDef("Iso", "ISO 镜像", "ISO", listOf("Movie", "Episode", "Video"), true),
    FilterDef("HdDvd", "HD DVD", "HD DVD", listOf("Movie", "Episode", "Video"), false),
)

val SERIES_STATUS_DEFS: List<FilterDef> = listOf(
    FilterDef("Continuing", "连载中", "Continuing", listOf("Series"), true),
    FilterDef("Ended", "已完结", "Ended", listOf("Series"), true),
)

data class SortDef(
    val id: String,
    val label: String,
    val labelEn: String,

    val defaultOrder: String,
    val appliesTo: List<String>? = null,
    val documented: Boolean,
)

val SORT_DEFS: List<SortDef> = listOf(
    SortDef("SortName", "名称", "Name", ASCENDING, documented = true),
    SortDef("DateCreated", "添加日期", "Date added", DESCENDING, documented = true),
    SortDef("PremiereDate", "首映日期", "Release date", DESCENDING, documented = true),
    SortDef("ProductionYear", "年份", "Year", DESCENDING, documented = true),
    SortDef("CommunityRating", "社区评分", "Community rating", DESCENDING, documented = true),
    SortDef("CriticRating", "影评评分", "Critic rating", DESCENDING, documented = true),
    SortDef("DatePlayed", "最近播放", "Date played", DESCENDING, documented = true),
    SortDef("PlayCount", "播放次数", "Play count", DESCENDING, documented = true),
    SortDef("OfficialRating", "分级", "Parental rating", ASCENDING, documented = false),
    SortDef("Runtime", "时长", "Runtime", DESCENDING, documented = true),
    SortDef("Random", "随机", "Random", ASCENDING, documented = true),
    SortDef("Budget", "预算", "Budget", DESCENDING, listOf("Movie"), true),
    SortDef("Revenue", "营收", "Revenue", DESCENDING, listOf("Movie"), true),
    SortDef("DateLastContentAdded", "最近更新", "Last updated", DESCENDING, listOf("Series", "BoxSet"), false),
)


fun appliesToKinds(appliesTo: List<String>?, kinds: List<String>?): Boolean {
    if (appliesTo == null || kinds == null || kinds.isEmpty()) return true
    return kinds.any { it in appliesTo }
}

data class AvailableFilterDefs(
    val status: List<FilterDef>,
    val features: List<FeatureDef>,
    val quality: List<FilterDef>,
    val videoTypes: List<FilterDef>,
    val seriesStatus: List<FilterDef>,
    val sort: List<SortDef>,
)


fun availableFilterDefs(kinds: List<String>? = null): AvailableFilterDefs = AvailableFilterDefs(
    status = STATUS_DEFS.filter { appliesToKinds(it.appliesTo, kinds) },
    features = FEATURE_DEFS.filter { appliesToKinds(it.appliesTo, kinds) },
    quality = QUALITY_DEFS.filter { appliesToKinds(it.appliesTo, kinds) },
    videoTypes = VIDEO_TYPE_DEFS.filter { appliesToKinds(it.appliesTo, kinds) },
    seriesStatus = SERIES_STATUS_DEFS.filter { appliesToKinds(it.appliesTo, kinds) },
    sort = SORT_DEFS.filter { appliesToKinds(it.appliesTo, kinds) },
)

fun sortDef(field: String): SortDef = SORT_DEFS.first { it.id == field }


fun withSort(q: LibraryQuery, field: String, order: String? = null): LibraryQuery =
    resetPaging(q.copy(sortBy = listOf(field), sortOrder = order ?: sortDef(field).defaultOrder))





class FilterChip(

    val id: String,

    val group: String,
    val label: String,

    val value: String? = null,

    val remove: (LibraryQuery) -> LibraryQuery,
) {
    override fun toString(): String = "FilterChip($id, $label)"
}

data class DescribeOptions(

    val locale: String = "zh",

    val studios: Map<String, String> = emptyMap(),
    val persons: Map<String, String> = emptyMap(),
)

private fun <T> without(xs: List<T>?, x: T): List<T>? = (xs ?: emptyList()).filter { it != x }.ifEmpty { null }





fun describeQuery(q: LibraryQuery, opts: DescribeOptions = DescribeOptions()): List<FilterChip> {
    val en = opts.locale == "en"
    val chips = ArrayList<FilterChip>()
    fun chip(id: String, group: String, label: String, value: String?, remove: (LibraryQuery) -> LibraryQuery) {
        chips.add(FilterChip(id, group, label, value) { x -> resetPaging(remove(x)) })
    }

    val search = q.searchTerm?.let(::jsTrim)?.takeIf { it.isNotEmpty() }
    if (search != null) chip("search", "search", if (en) "Search: $search" else "搜索：$search", search) { it.copy(searchTerm = null) }

    for (s in cleanList(q.status)) {
        val def = STATUS_DEFS.firstOrNull { it.id == s }
        chip("status:$s", "status", def?.let { if (en) it.labelEn else it.label } ?: s, s) { it.copy(status = without(it.status, s)) }
    }

    for (def in FEATURE_DEFS) {
        val v = q.features?.get(def.id) ?: continue
        val label = if (v) (if (en) def.labelEn else def.label) else (if (en) def.labelNotEn else def.labelNot)
        chip("feature:${def.id}", "feature", label, v.toString()) { x ->
            val features = LinkedHashMap(x.features ?: emptyMap())
            features.remove(def.id)
            x.copy(features = features.ifEmpty { null })
        }
    }

    for (qf in cleanList(q.quality)) chip("quality:$qf", "quality", qf, qf) { it.copy(quality = without(it.quality, qf)) }
    for (vt in cleanList(q.videoTypes)) {
        val def = VIDEO_TYPE_DEFS.firstOrNull { it.id == vt }
        chip("videoType:$vt", "videoType", def?.let { if (en) it.labelEn else it.label } ?: vt, vt) { it.copy(videoTypes = without(it.videoTypes, vt)) }
    }
    for (c in cleanList(q.containers)) chip("container:$c", "container", c.uppercase(), c) { it.copy(containers = without(it.containers, c)) }

    for (c in cleanList(q.videoCodecs)) chip("codec:videoCodecs:$c", "codec", "V:${c.uppercase()}", c) { it.copy(videoCodecs = without(it.videoCodecs, c)) }
    for (c in cleanList(q.audioCodecs)) chip("codec:audioCodecs:$c", "codec", "A:${c.uppercase()}", c) { it.copy(audioCodecs = without(it.audioCodecs, c)) }
    for (c in cleanList(q.subtitleCodecs)) chip("codec:subtitleCodecs:$c", "codec", "S:${c.uppercase()}", c) { it.copy(subtitleCodecs = without(it.subtitleCodecs, c)) }
    for (c in cleanList(q.extendedVideoTypes)) chip("codec:extendedVideoTypes:$c", "codec", "X:${c.uppercase()}", c) { it.copy(extendedVideoTypes = without(it.extendedVideoTypes, c)) }

    for (g in cleanList(q.genres)) chip("genre:$g", "genre", g, g) { it.copy(genres = without(it.genres, g)) }
    for (t in cleanList(q.tags)) chip("tag:$t", "tag", "#$t", t) { it.copy(tags = without(it.tags, t)) }
    for (t in cleanList(q.excludeTags)) chip("excludeTag:$t", "tag", if (en) "Not #$t" else "排除 #$t", t) { it.copy(excludeTags = without(it.excludeTags, t)) }
    for (y in cleanList(q.years)) chip("year:$y", "year", y.toString(), y.toString()) { it.copy(years = without(it.years, y)) }
    for (r in cleanList(q.officialRatings)) chip("rating:$r", "rating", r, r) { it.copy(officialRatings = without(it.officialRatings, r)) }
    for (id in cleanList(q.studioIds)) {
        chip("studio:$id", "studio", opts.studios[id] ?: (if (en) "Studio $id" else "工作室 $id"), id) { it.copy(studioIds = without(it.studioIds, id)) }
    }
    for (id in cleanList(q.personIds)) {
        chip("person:$id", "person", opts.persons[id] ?: (if (en) "Person $id" else "人物 $id"), id) { it.copy(personIds = without(it.personIds, id), personTypes = null) }
    }

    if (q.minCommunityRating != null && q.minCommunityRating > 0) {
        val n = jsNumberToString(q.minCommunityRating)
        chip("score:community", "score", if (en) "Rating ≥ $n" else "评分 ≥ $n", n) { it.copy(minCommunityRating = null) }
    }
    if (q.minCriticRating != null && q.minCriticRating > 0) {
        val n = jsNumberToString(q.minCriticRating)
        chip("score:critic", "score", if (en) "Critics ≥ $n" else "影评 ≥ $n", n) { it.copy(minCriticRating = null) }
    }
    for (s in cleanList(q.seriesStatus)) {
        val def = SERIES_STATUS_DEFS.firstOrNull { it.id == s }
        chip("seriesStatus:$s", "seriesStatus", def?.let { if (en) it.labelEn else it.label } ?: s, s) { it.copy(seriesStatus = without(it.seriesStatus, s)) }
    }
    if (q.parentIndexNumber != null) {
        chip("number:season", "number", if (en) "Season ${q.parentIndexNumber}" else "第 ${q.parentIndexNumber} 季", q.parentIndexNumber.toString()) { it.copy(parentIndexNumber = null) }
    }
    if (q.minIndexNumber != null) {
        chip("number:min", "number", if (en) "Episode ≥ ${q.minIndexNumber}" else "集号 ≥ ${q.minIndexNumber}", q.minIndexNumber.toString()) { it.copy(minIndexNumber = null) }
    }
    val letter = currentAzLetter(q)
    if (letter != null || !q.nameStartsWithOrGreater.isNullOrEmpty()) {
        chip(
            "letter",
            "letter",
            if (letter != null) (if (en) "Letter $letter" else "首字母 $letter") else "≥ ${q.nameStartsWithOrGreater}",
            letter ?: q.nameStartsWithOrGreater ?: "",
        ) { x -> applyAzJump(x.copy(nameStartsWithOrGreater = null), null) }
    }
    return chips
}


fun removeChip(q: LibraryQuery, chip: FilterChip): LibraryQuery = chip.remove(q)
