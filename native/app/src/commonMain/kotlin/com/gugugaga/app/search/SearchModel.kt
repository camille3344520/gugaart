package com.gugugaga.app.search

import com.gugugaga.app.media.MediaCardVariant
import com.gugugaga.app.platform.LocalStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive





data class SearchGroupSpec(
    val key: String,
    val title: String,
    val variant: MediaCardVariant,

    val types: List<String>?,
    val people: Boolean = false,
)


val SEARCH_GROUPS: List<SearchGroupSpec> = listOf(
    SearchGroupSpec("movie", "电影", MediaCardVariant.Poster, listOf("Movie")),
    SearchGroupSpec("series", "剧集", MediaCardVariant.Poster, listOf("Series")),
    SearchGroupSpec("episode", "单集", MediaCardVariant.Thumb, listOf("Episode")),
    SearchGroupSpec("boxset", "合集", MediaCardVariant.Poster, listOf("BoxSet")),
    SearchGroupSpec("person", "人物", MediaCardVariant.Poster, null, people = true),
)

const val SEARCH_GROUP_LIMIT = 24
const val SEARCH_DEBOUNCE_MS = 320L


fun <T> uniqueById(items: List<T>, id: (T) -> String): List<T> {
    val seen = HashSet<String>()
    val out = ArrayList<T>()
    for (it in items) if (seen.add(id(it))) out += it
    return out
}


fun groupSubtitle(shown: Int, total: Int): String = if (total > shown) "显示前 $shown 项，共 $total 项" else "$shown 项"





class SearchHistoryStore(private val local: LocalStore) {
    fun load(): List<String> {
        val raw = local.get(KEY) ?: return emptyList()
        return try {
            val arr = Json.parseToJsonElement(raw) as? JsonArray ?: return emptyList()
            arr.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.filter { it.trim().isNotEmpty() }.take(SEARCH_HISTORY_MAX)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun save(list: List<String>): List<String> {
        local.set(KEY, JsonArray(list.map { JsonPrimitive(it) }).toString())
        return list
    }


    fun add(term: String): List<String> {
        val t = term.trim()
        if (t.isEmpty()) return load()
        val rest = load().filter { it.lowercase() != t.lowercase() }
        return save((listOf(t) + rest).take(SEARCH_HISTORY_MAX))
    }

    fun remove(term: String): List<String> = save(load().filter { it != term })

    fun clear(): List<String> {
        local.remove(KEY)
        return emptyList()
    }

    companion object {
        const val KEY = "gugu.searchHistory"
        const val SEARCH_HISTORY_MAX = 12
    }
}


suspend fun searchGroup(client: com.gugugaga.core.EmbyClient, spec: SearchGroupSpec, term: String): com.gugugaga.core.QueryResult<com.gugugaga.core.BaseItemDto> =
    if (spec.people) client.getPersons(com.gugugaga.core.NamedListOptions(searchTerm = term, limit = SEARCH_GROUP_LIMIT))
    else client.searchItems(term, com.gugugaga.core.LibraryQuery(includeItemTypes = spec.types, limit = SEARCH_GROUP_LIMIT))


sealed interface GroupState {
    data object Loading : GroupState
    data class Done(val items: List<com.gugugaga.core.BaseItemDto>, val total: Int) : GroupState
    data class Failed(val error: Throwable) : GroupState
}
