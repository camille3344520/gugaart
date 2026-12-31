package com.gugaart.ui.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.gugugaga.app.ui.LocalGraph
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.search.SearchIndexStore
import com.gugugaga.core.EmbyClient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put






data class LibraryPref(val order: List<String> = emptyList(), val hidden: Set<String> = emptySet()) {
    val empty: Boolean get() = order.isEmpty() && hidden.isEmpty()

    fun encode(): JsonObject = buildJsonObject {
        put("order", buildJsonArray { order.forEach { add(JsonPrimitive(it)) } })
        put("hidden", buildJsonArray { hidden.forEach { add(JsonPrimitive(it)) } })
    }

    companion object {
        fun parse(e: JsonElement?): LibraryPref {
            val o = e as? JsonObject ?: return LibraryPref()
            fun strs(k: String) = (o[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.orEmpty()
            return LibraryPref(strs("order").distinct(), strs("hidden").toSet())
        }
    }
}


const val LIBRARIES_NOTE = "隐藏的库仍可搜索和续看"


fun <T> orderedLibraries(list: List<T>, pref: LibraryPref, id: (T) -> String): List<T> {
    if (pref.order.isEmpty()) return list
    val at = pref.order.withIndex().associate { it.value to it.index }
    return list.sortedBy { at[id(it)] ?: Int.MAX_VALUE }
}





fun <T> arrangedLibraries(list: List<T>, pref: LibraryPref, keep: String? = null, id: (T) -> String): List<T> {
    if (pref.empty) return list
    val all = orderedLibraries(list, pref, id)
    val shown = all.filter { id(it) !in pref.hidden || id(it) == keep }
    return shown.ifEmpty { all }
}

fun List<LibraryEntry>.arranged(pref: LibraryPref, keep: String? = null): List<LibraryEntry> = arrangedLibraries(this, pref, keep) { it.id }


fun LibraryPref.canHide(id: String, all: List<String>): Boolean = all.any { it != id && it !in hidden }


fun LibraryPref.toggled(id: String, all: List<String>): LibraryPref = when {
    id in hidden -> copy(hidden = hidden - id)
    canHide(id, all) -> copy(hidden = hidden + id)
    else -> this
}


fun LibraryPref.moved(id: String, delta: Int, all: List<String>): LibraryPref {
    val i = all.indexOf(id)
    val j = i + delta
    if (i < 0 || j !in all.indices) return this
    return copy(order = all.toMutableList().also { it[i] = it[j]; it[j] = id })
}


fun parseLibraries(e: JsonElement?): Map<String, LibraryPref> =
    (e as? JsonObject)?.mapValues { (_, v) -> LibraryPref.parse(v) }?.filterValues { !it.empty }.orEmpty()

fun encodeLibraries(all: Map<String, LibraryPref>): JsonObject = buildJsonObject { all.forEach { (k, v) -> put(k, v.encode()) } }

fun GugaPrefs.librariesOf(client: EmbyClient?): LibraryPref = client?.let { libraries[SearchIndexStore.accountOf(it)] } ?: LibraryPref()


fun GugaPrefs.withLibraries(client: EmbyClient, pref: LibraryPref): GugaPrefs {
    val account = SearchIndexStore.accountOf(client)
    return copy(libraries = if (pref.empty) libraries - account else libraries + (account to pref))
}

@Composable
fun rememberLibraryPref(): LibraryPref {
    val session by LocalGraph.current.session.session.collectAsState()
    val prefs by rememberGugaStore().prefs.collectAsState()
    return prefs.librariesOf(session?.client)
}
