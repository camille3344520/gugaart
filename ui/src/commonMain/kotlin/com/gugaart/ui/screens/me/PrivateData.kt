package com.gugaart.ui.screens.me

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.ui.data.HoldsTitles
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.SKELETON_DELAY_MS
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.libraryItemTypes
import com.gugaart.ui.data.loadLibraryViews
import com.gugaart.ui.data.privateLibraries
import com.gugaart.ui.data.privateOnly
import com.gugaart.ui.data.privateSingles
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay


@Immutable
data class PrivateShelf(val library: LibraryEntry, val titles: List<Title>, val total: Int)


@Immutable
data class PrivateData(val resume: List<Title>, val shelves: List<PrivateShelf>, val singles: List<Title>) : HoldsTitles {
    val empty: Boolean get() = resume.isEmpty() && shelves.isEmpty() && singles.isEmpty()


    override fun without(hidden: (Title) -> Boolean): PrivateData = this
}

private val CARD = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "CommunityRating"))
private const val SHELF = 18


suspend fun loadPrivate(client: EmbyClient): PrivateData = coroutineScope {
    val resume = async { client.privateOnly(client.getResume(limit = 100, o = CARD).items).take(12).map { client.titleOf(it) } }
    val singles = async { client.getItemsByIds(client.privateSingles(), CARD).map { client.titleOf(it) } }
    val shelves = client.privateLibraries(loadLibraryViews(client)).map { lib ->
        async {
            val r = client.getItems(
                LibraryQuery(parentId = lib.id, includeItemTypes = libraryItemTypes(lib.kind), recursive = true, sortBy = listOf("DateCreated", "SortName"), sortOrder = "Descending", limit = SHELF),
                CARD,
            )
            PrivateShelf(lib, r.items.map { client.titleOf(it) }, r.totalRecordCount)
        }
    }.awaitAll()
    PrivateData(resume.await(), shelves, singles.await())
}


@Immutable
data class PrivateFound(val word: String, val titles: List<Title>) : HoldsTitles {

    override fun without(hidden: (Title) -> Boolean): PrivateFound = this
}


@Immutable
internal class PrivateSearch(

    val titles: List<Title>?,

    val before: List<Title>,

    val error: String?,

    val slow: Boolean,
    val retry: () -> Unit,
)


@Composable
internal fun rememberPrivateSearch(word: String): PrivateSearch {
    var failed by remember { mutableStateOf<String?>(null) }
    val load = rememberLoad("private-search", word) { c ->
        try {
            searchPrivate(c, word)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = word
            throw e
        }
    }
    val titles = load.value?.takeIf { it.word == word }?.titles
    val error = load.error?.takeIf { titles == null && failed == word }
    val waiting = word.isNotEmpty() && titles == null && error == null
    var slow by remember(word) { mutableStateOf(false) }
    LaunchedEffect(word, waiting) {
        slow = false
        if (waiting) {
            delay(SKELETON_DELAY_MS)
            slow = true
        }
    }
    return PrivateSearch(titles, load.value?.titles.orEmpty(), error, waiting && slow, load::retry)
}


suspend fun searchPrivate(client: EmbyClient, query: String): PrivateFound = coroutineScope {
    val q = query.trim()
    if (q.isEmpty()) return@coroutineScope PrivateFound(q, emptyList())
    val found = client.privateLibraries(loadLibraryViews(client)).map { lib ->
        async { client.searchItems(q, LibraryQuery(parentId = lib.id, includeItemTypes = libraryItemTypes(lib.kind), limit = 60), CARD).items }
    }
    val singles = client.getItemsByIds(client.privateSingles(), CARD).filter { it.name.contains(q, ignoreCase = true) }
    PrivateFound(q, (singles + found.awaitAll().flatten()).distinctBy { it.id }.map { client.titleOf(it) })
}
