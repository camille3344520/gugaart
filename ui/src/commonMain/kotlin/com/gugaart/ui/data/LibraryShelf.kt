package com.gugaart.ui.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.gugugaga.app.AppGraph
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull





data class LibraryEntry(
    val id: String,
    val name: String,

    val kind: String?,

    val titles: Int?,
)


fun BaseItemDto.toLibraryEntry(): LibraryEntry =
    LibraryEntry(id = id, name = name.trim(), kind = collectionType?.lowercase(), titles = childCount ?: recursiveItemCount)





fun libraryItemTypes(kind: String?): List<String> = when (kind) {
    "movies" -> listOf("Movie")
    "tvshows" -> listOf("Series")
    "boxsets" -> listOf("BoxSet")
    "homevideos" -> listOf("Video")
    "musicvideos" -> listOf("MusicVideo", "Video")
    null, "mixed" -> listOf("Movie", "Series", "Video")
    else -> listOf("Movie", "Series")
}


private val UNLISTED_LIBRARY_KINDS = setOf("music", "livetv", "photos", "playlists")


fun isListedLibrary(kind: String?): Boolean = kind !in UNLISTED_LIBRARY_KINDS


private const val MAX_LEFT_OUT = 100





suspend fun libraryCount(client: EmbyClient, library: LibraryEntry): Int? = try {

    val out = if (Privacy.hidesLibrary(client, library.id) == false) client.privateSingles() else emptyList()
    if (out.isEmpty()) client.getItems(
        LibraryQuery(parentId = library.id, includeItemTypes = libraryItemTypes(library.kind), recursive = true, limit = 0),
        ItemsRequestOptions(fields = emptyList(), enableImages = false, enableUserData = false),
    ).totalRecordCount
    else ((client.getJson(
        "/Users/${client.requireUserId()}/Items",
        mapOf(
            "ParentId" to library.id, "IncludeItemTypes" to libraryItemTypes(library.kind).joinToString(","), "Recursive" to true, "Limit" to 0,
            "EnableImages" to false, "EnableUserData" to false, "ExcludeItemIds" to out.take(MAX_LEFT_OUT).joinToString(","),
        ),
    ) as? JsonObject)?.get("TotalRecordCount") as? JsonPrimitive)?.intOrNull
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}





suspend fun loadLibraries(client: EmbyClient, onViews: ((List<LibraryEntry>) -> Unit)? = null): List<LibraryEntry> = coroutineScope {
    val views = loadLibraryViews(client)

    onViews?.invoke(views)
    views.map { lib -> async { lib.copy(titles = libraryCount(client, lib)) } }.awaitAll()
}


suspend fun loadLibraryViews(client: EmbyClient): List<LibraryEntry> =
    client.getViewList().map { it.toLibraryEntry().copy(titles = null) }.filter { isListedLibrary(it.kind) }


sealed interface Shelf {
    data object Loading : Shelf
    data class Ready(val libraries: List<LibraryEntry>) : Shelf
    data class Failed(val message: String) : Shelf


    data object SignedOut : Shelf
}





@Composable
fun rememberLibraryShelf(graph: AppGraph): State<Shelf> {
    val session by graph.session.session.collectAsState()
    val client = session?.client
    return produceState<Shelf>(if (client == null) Shelf.SignedOut else Shelf.Loading, client) {
        if (client == null) {
            value = Shelf.SignedOut
            return@produceState
        }
        value = Shelf.Loading
        value = try {
            Shelf.Ready(loadLibraries(client))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {

            Shelf.Failed(e.message ?: "服务器无响应")
        }
    }
}


fun shelfLine(shelf: Shelf): String = when (shelf) {
    Shelf.SignedOut -> "未登录"
    Shelf.Loading -> "正在加载…"
    is Shelf.Failed -> "加载失败 · ${shelf.message}"
    is Shelf.Ready ->
        if (shelf.libraries.isEmpty()) "暂无媒体库"
        else "媒体库 ${shelf.libraries.size} · " + shelf.libraries.joinToString(" · ") { l -> if (l.titles != null) "${l.name} ${l.titles}" else l.name }
}
