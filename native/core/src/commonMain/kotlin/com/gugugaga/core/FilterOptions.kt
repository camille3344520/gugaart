package com.gugugaga.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive








data class FilterScope(
    val parentId: String? = null,
    val includeItemTypes: List<String>? = null,
    val mediaTypes: List<String>? = null,
)

data class FilterOption<V : Any>(

    val value: V,

    val label: String,
)

data class FilterCapabilities(

    val filters: Boolean = false,
    val genres: Boolean = false,
    val studios: Boolean = false,
    val years: Boolean = false,
    val tags: Boolean = false,
    val officialRatings: Boolean = false,
    val containers: Boolean = false,
    val videoCodecs: Boolean = false,
    val audioCodecs: Boolean = false,

    val is4K: Boolean? = null,
)

data class FilterOptions(
    val scope: FilterScope,
    val genres: List<FilterOption<String>>,
    val tags: List<FilterOption<String>>,

    val years: List<FilterOption<Int>>,
    val officialRatings: List<FilterOption<String>>,

    val studios: List<FilterOption<String>>,
    val videoTypes: List<FilterOption<String>>,
    val seriesStatuses: List<FilterOption<String>>,
    val containers: List<FilterOption<String>>,
    val videoCodecs: List<FilterOption<String>>,
    val audioCodecs: List<FilterOption<String>>,
    val capabilities: FilterCapabilities,

    val warnings: List<String>,
)

@Serializable
private data class LegacyFilters(
    @SerialName("Genres") val genres: List<String> = emptyList(),
    @SerialName("Tags") val tags: List<String> = emptyList(),
    @SerialName("OfficialRatings") val officialRatings: List<String> = emptyList(),
    @SerialName("Years") val years: List<Int> = emptyList(),
)


expect fun collateLabels(a: String, b: String): Int

private fun scopeParams(scope: FilterScope, userId: String): LinkedHashMap<String, Any?> = linkedMapOf(
    "UserId" to userId,
    "ParentId" to scope.parentId,
    "IncludeItemTypes" to scope.includeItemTypes?.takeIf { it.isNotEmpty() },
    "MediaTypes" to scope.mediaTypes?.takeIf { it.isNotEmpty() },
)

private val LIST_EXTRA: Map<String, Any?> = linkedMapOf(
    "Recursive" to true,
    "SortBy" to "SortName",
    "SortOrder" to "Ascending",
    "EnableImages" to false,
    "EnableUserData" to false,
)

private fun uniqueNames(xs: List<String?>?): List<String> {
    val set = LinkedHashSet<String>()
    for (x in xs ?: emptyList()) {
        val s = jsTrim(x ?: "")
        if (s.isNotEmpty()) set.add(s)
    }
    return set.toList()
}

private fun namesFromList(list: QueryResult<BaseItemDto>?): List<String> = uniqueNames(list?.items?.map { it.name })

private class Attempt<T>(val value: T?, val warning: String?)


private suspend inline fun <reified T> attempt(http: EmbyHttp, label: String, path: String, query: QueryParams): Attempt<T> = try {
    Attempt(http.get<T>(path, RequestOptions(query = query)), null)
} catch (e: CancellationException) {
    throw e
} catch (e: EmbyException) {
    if (e.kind == EmbyException.Kind.Unauthorized || e.kind == EmbyException.Kind.Aborted) throw e
    Attempt(null, "$label: ${e.message}")
}















suspend fun getFilterOptions(
    http: EmbyHttp,
    userId: String,
    scope: FilterScope = FilterScope(),
    codecs: Boolean = false,
    probe4K: Boolean = false,
): FilterOptions = coroutineScope {
    val warnings = ArrayList<String>()
    val base = scopeParams(scope, userId)


    val legacyJob = async { attempt<LegacyFilters>(http, "Items/Filters", "/Items/Filters", base) }
    val studioJob = async { attempt<QueryResult<BaseItemDto>>(http, "Studios", "/Studios", base + LIST_EXTRA + mapOf("Fields" to null)) }
    val legacyA = legacyJob.await()
    val studioA = studioJob.await()
    legacyA.warning?.let(warnings::add)
    studioA.warning?.let(warnings::add)
    val legacy = legacyA.value
    val studioList = studioA.value

    var genres = uniqueNames(legacy?.genres)
    var tags = uniqueNames(legacy?.tags)
    var ratings = uniqueNames(legacy?.officialRatings)
    var years: List<Int> = (legacy?.years ?: emptyList()).filter { it > 0 }.distinct()

    var capGenres = genres.isNotEmpty()
    var capYears = years.isNotEmpty()
    var capTags = tags.isNotEmpty()
    var capRatings = ratings.isNotEmpty()


    val needGenres = genres.isEmpty()
    val needYears = years.isEmpty()
    val needTags = tags.isEmpty()
    val needRatings = ratings.isEmpty()
    val genreJob = if (needGenres) async { attempt<QueryResult<BaseItemDto>>(http, "Genres", "/Genres", base + LIST_EXTRA) } else null
    val yearJob = if (needYears) async { attempt<QueryResult<BaseItemDto>>(http, "Years", "/Years", base + LIST_EXTRA + mapOf("SortOrder" to "Descending")) } else null
    val tagJob = if (needTags) async { attempt<QueryResult<BaseItemDto>>(http, "Tags", "/Tags", base + LIST_EXTRA) } else null
    val ratingJob = if (needRatings) async { attempt<QueryResult<BaseItemDto>>(http, "OfficialRatings", "/OfficialRatings", base + LIST_EXTRA) } else null
    val genreA = genreJob?.await()
    val yearA = yearJob?.await()
    val tagA = tagJob?.await()
    val ratingA = ratingJob?.await()
    for (a in listOf(genreA, yearA, tagA, ratingA)) a?.warning?.let(warnings::add)
    if (needGenres) {
        genres = namesFromList(genreA?.value)
        capGenres = genreA?.value != null
    }
    if (needYears) {
        years = namesFromList(yearA?.value).mapNotNull { it.toIntOrNull() }.filter { it > 0 }.distinct()
        capYears = yearA?.value != null
    }
    if (needTags) {
        tags = namesFromList(tagA?.value)
        capTags = tagA?.value != null
    }
    if (needRatings) {
        ratings = namesFromList(ratingA?.value)
        capRatings = ratingA?.value != null
    }


    var containers: List<String> = emptyList()
    var videoCodecs: List<String> = emptyList()
    var audioCodecs: List<String> = emptyList()
    var capC = false
    var capV = false
    var capA = false
    if (codecs) {
        val extra = base + mapOf("Recursive" to true)
        val cJob = async { attempt<QueryResult<BaseItemDto>>(http, "Containers", "/Containers", extra) }
        val vJob = async { attempt<QueryResult<BaseItemDto>>(http, "VideoCodecs", "/VideoCodecs", extra) }
        val aJob = async { attempt<QueryResult<BaseItemDto>>(http, "AudioCodecs", "/AudioCodecs", extra) }
        val c = cJob.await()
        val v = vJob.await()
        val a = aJob.await()
        for (x in listOf(c, v, a)) x.warning?.let(warnings::add)
        containers = namesFromList(c.value)
        videoCodecs = namesFromList(v.value)
        audioCodecs = namesFromList(a.value)
        capC = c.value != null
        capV = v.value != null
        capA = a.value != null
    }

    val is4K: Boolean? = if (probe4K) probeParamSupport(http, userId, scope, "Is4K") else null

    val studios = (studioList?.items ?: emptyList())
        .filter { it.name.isNotEmpty() && it.id.isNotEmpty() }
        .map { FilterOption(it.id, it.name) }
        .sortedWith { x, y -> collateLabels(x.label, y.label) }

    FilterOptions(
        scope = scope,
        genres = genres.map { FilterOption(it, it) }.sortedWith { x, y -> collateLabels(x.label, y.label) },
        tags = tags.map { FilterOption(it, it) }.sortedWith { x, y -> collateLabels(x.label, y.label) },
        years = years.sortedDescending().map { FilterOption(it, it.toString()) },
        officialRatings = ratings.map { FilterOption(it, it) }.sortedWith { x, y -> collateLabels(x.label, y.label) },
        studios = studios,
        videoTypes = VIDEO_TYPE_DEFS.map { FilterOption(it.id, it.label) },
        seriesStatuses = SERIES_STATUS_DEFS.map { FilterOption(it.id, it.label) },
        containers = containers.map { FilterOption(it, it.uppercase()) },
        videoCodecs = videoCodecs.map { FilterOption(it, it.uppercase()) },
        audioCodecs = audioCodecs.map { FilterOption(it, it.uppercase()) },
        capabilities = FilterCapabilities(
            filters = legacy != null,
            genres = capGenres,
            studios = studioList != null,
            years = capYears,
            tags = capTags,
            officialRatings = capRatings,
            containers = capC,
            videoCodecs = capV,
            audioCodecs = capA,
            is4K = is4K,
        ),
        warnings = warnings,
    )
}





suspend fun probeParamSupport(http: EmbyHttp, userId: String, scope: FilterScope, param: String): Boolean? = coroutineScope {
    val base: Map<String, Any?> = scopeParams(scope, userId) + mapOf("Recursive" to true, "Limit" to 0)
    suspend fun total(extra: Map<String, Any?>): Int? = try {
        http.get<QueryResult<JsonObject>>("/Users/${encodeURIComponent(userId)}/Items", RequestOptions(query = base + extra)).totalRecordCount
    } catch (e: CancellationException) {
        throw e
    } catch (e: EmbyException) {
        if (e.kind == EmbyException.Kind.Unauthorized || e.kind == EmbyException.Kind.Aborted) throw e
        null
    }
    val allJob = async { total(emptyMap()) }
    val yesJob = async { total(mapOf(param to true)) }
    val noJob = async { total(mapOf(param to false)) }
    val all = allJob.await()
    val yes = yesJob.await()
    val no = noJob.await()
    if (all == null || yes == null || no == null) null
    else if (all == 0) null
    else !(yes == all && no == all)
}





data class PersonResult(val id: String, val name: String, val imageTag: String? = null)


suspend fun searchPeople(
    http: EmbyHttp,
    userId: String,
    term: String,
    scope: FilterScope = FilterScope(),
    personTypes: List<String>? = null,
    limit: Int = 20,
): List<PersonResult> {
    val q = jsTrim(term)
    if (q.isEmpty()) return emptyList()
    val res = http.get<QueryResult<BaseItemDto>>(
        "/Persons",
        RequestOptions(
            query = scopeParams(scope, userId) + linkedMapOf(
                "SearchTerm" to q,
                "PersonTypes" to personTypes?.takeIf { it.isNotEmpty() },
                "Limit" to limit,
                "Recursive" to true,
                "EnableImages" to true,
                "ImageTypeLimit" to 1,
                "EnableImageTypes" to "Primary",
                "EnableUserData" to false,
            ),
        ),
    )
    return res.items.map { PersonResult(it.id, it.name, it.imageTags["Primary"]?.takeIf { t -> t.isNotEmpty() }) }
}





suspend fun getNamePrefixes(http: EmbyHttp, userId: String, scope: FilterScope = FilterScope()): Set<String>? {
    try {
        val res = http.get<kotlinx.serialization.json.JsonElement>(
            "/Items/Prefixes",
            RequestOptions(query = scopeParams(scope, userId) + mapOf("Recursive" to true)),
        )
        val list: List<kotlinx.serialization.json.JsonElement> = when (res) {
            is JsonArray -> res
            is JsonObject -> (res["Items"] as? JsonArray) ?: emptyList()
            else -> emptyList()
        }
        val out = LinkedHashSet<String>()
        for (e in list) {
            val o = e as? JsonObject ?: continue
            val name = ((o["Name"] as? JsonPrimitive)?.takeIf { it.isString }?.content)
                ?: ((o["Value"] as? JsonPrimitive)?.takeIf { it.isString }?.content)
                ?: ""
            val ch = jsTrim(name).take(1).uppercase()
            if (ch.isEmpty()) continue
            out.add(if (Regex("[A-Z]").containsMatchIn(ch)) ch else "#")
        }
        return out
    } catch (e: CancellationException) {
        throw e
    } catch (e: EmbyException) {
        if (e.kind == EmbyException.Kind.Unauthorized || e.kind == EmbyException.Kind.Aborted) throw e
        return null
    }
}
