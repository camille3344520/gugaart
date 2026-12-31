package com.gugaart.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.gugaart.ui.data.ErrorKind
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.Load
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.errorKindOf
import com.gugaart.ui.data.libraryCount
import com.gugaart.ui.data.loadLibraryViews
import com.gugaart.ui.data.LibraryPref
import com.gugaart.ui.data.librariesOf
import com.gugaart.ui.data.arranged
import com.gugaart.ui.data.orderedLibraries
import com.gugaart.ui.data.publicLibraries
import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.publicRest
import com.gugaart.ui.data.rememberLoadSteps
import com.gugaart.ui.data.roomFor
import com.gugaart.ui.data.titleOf
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.EmbyException
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
















enum class HomeStage {

    Stored,


    Partly,
    Full,
}


enum class HomeGap { Waiting, Failed, Quiet }


internal const val GAP_VIEWS = "views"





fun HomeData.gap(row: String, shown: List<String> = SHELF_ROWS): HomeGap? = when (row) {
    HomeRows.RESUME -> gaps[HomeRows.RESUME]?.takeIf { it == HomeGap.Failed || it == HomeGap.Waiting && resume.isEmpty() }
    HomeRows.LIBS -> null
    HomeRows.LATEST -> gaps.filterKeys { it != HomeRows.RESUME }.values.let { all -> if (arrivals.isEmpty()) all.worst() else null }
    else -> {
        val had = shelves.any { it.key == row }
        val own = libraries.mapNotNull { l -> gaps[l.id]?.takeIf { row in shelvesOf(l) } } +

            listOfNotNull(gaps[GAP_VIEWS].takeIf { HomeRows.LATEST !in shown && row == shown.firstOrNull { it in SHELF_ROWS } })
        own.worst()?.takeIf { it == HomeGap.Failed || !had }
    }
}

private fun Collection<HomeGap>.worst(): HomeGap? = if (HomeGap.Failed in this) HomeGap.Failed else firstOrNull()


private val SHELF_ROWS = ShelfKind.entries.map { it.name.lowercase() }


private fun HomeData.shelvesOf(library: LibraryEntry): Set<String> =
    arrivals.firstOrNull { it.library.id == library.id }?.titles?.mapNotNullTo(HashSet()) { shelfKindOf(it, library)?.name?.lowercase() }
        ?: setOf(likelyShelf(library).name.lowercase())


internal fun likelyShelf(library: LibraryEntry): ShelfKind = libraryShelfKind(library) ?: if (library.kind == "tvshows") ShelfKind.Tv else ShelfKind.Movie


private fun LibraryEntry.onHome(): Boolean = kind == "movies" || kind == "tvshows" || kind == null

internal val HOME_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Overview", "Genres", "Taglines", "CommunityRating"))


private val RESUME_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Overview", "Genres", "Taglines", "CommunityRating", "ProviderIds"))


internal const val GRACE_MS = 400L


internal const val PATIENCE_MS = 1_500L


private const val RESUME_MOST = 12


private const val FRONT_COVERS = 3


@Composable
fun rememberHome(): Load<HomeData> {
    val up = remember { arrayOfNulls<Load<HomeData>>(1) }
    val store = com.gugaart.ui.screens.settings.rememberGugaStore()
    return rememberLoadSteps(
        "home",
        behind = ::homeBehind,

        stale = { it.stage != HomeStage.Full },
    ) { client, emit -> loadHome(client, store.prefs.value.librariesOf(client)) { emit(it.stillFailed(up[0]?.onPage())) } }.also { up[0] = it }
}




internal fun HomeData.stillFailed(shown: HomeData?): HomeData =
    if (shown == null || gaps.none { (k, g) -> g != HomeGap.Failed && shown.gaps[k] == HomeGap.Failed }) this
    else copy(gaps = gaps.mapValues { (k, g) -> if (shown.gaps[k] == HomeGap.Failed) HomeGap.Failed else g })




internal fun homeBehind(part: HomeData, shown: HomeData): Boolean =
    part.stage == HomeStage.Stored ||
        part.resume.isEmpty() && shown.resume.isNotEmpty() && part.gaps[HomeRows.RESUME] == HomeGap.Waiting ||
        shown.arrivals.any { a -> part.gaps[a.library.id] == HomeGap.Waiting && part.arrivals.none { it.library.id == a.library.id } } ||
        shown.libraries.any { l -> l.titles != null && part.libraries.any { it.id == l.id && it.titles == null } }


fun Load<HomeData>.onPage(): HomeData? {
    val page = value ?: return null
    val e = error ?: return page
    return when {
        page.stage == HomeStage.Stored && errorKindOf(e) == ErrorKind.Auth -> null
        HomeGap.Waiting in page.gaps.values -> page.copy(gaps = page.gaps.mapValues { (_, g) -> if (g == HomeGap.Waiting) HomeGap.Failed else g })
        else -> page
    }
}


val HomeData.resumeIsFresh: Boolean get() = stage != HomeStage.Stored && HomeRows.RESUME !in gaps


private class Got<T>(val value: T?, val error: Exception?)

private suspend fun <T> attempt(block: suspend () -> T): Got<T> = try {
    Got(block(), null)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    if (e is EmbyException && e.kind == EmbyException.Kind.Unauthorized) throw e
    Got(null, e)
}




suspend fun loadHome(client: EmbyClient, libraryPref: LibraryPref = LibraryPref(), emit: (HomeData) -> Unit = {}): HomeData = coroutineScope {

    val mark = Privacy.markOf(client)


    val news = Channel<HomePage.() -> Unit>(Channel.UNLIMITED)
    var open = 0
    fun CoroutineScope.part(block: suspend () -> (HomePage.() -> Unit)) {
        open++
        launch { val done = block(); news.send { open--; done() } }
    }
    fun after(ms: Long, then: HomePage.() -> Unit) = launch { HomeStore.wait(ms); news.send(then) }


    val since = HomeStore.mark
    part {
        attempt {

            val r = client.getResume(limit = client.roomFor(RESUME_MOST * 2, 100), o = RESUME_FIELDS)
            val open = client.publicOnly(r.items)
            r.copy(items = open.take(RESUME_MOST * 2), totalRecordCount = publicRest(r, open))
        }.let { got -> { resume = got } }
    }
    part { attempt { client.publicLibraries(loadLibraryViews(client)) }.let { got -> { views = got } } }

    val page = HomePage(client, HomeStore.last(client, mark), mark, libraryPref)
    val stored = page.last
    var adopted = false
    if (stored != null) {
        if (CoverDeck.adopt(stored.covers.map { client.titleOf(it) }, client)) {
            CoverBackdrops.use(stored.picks)
            HomeStore.spent(client)
            adopted = true
        }
        if (CoverDeck.holds(client)) emit(page.build(HomeStage.Stored))
    }

    val dealing = !CoverDeck.holds(client)
    page.needsDrawn = dealing
    val drawing = CoverDeck.live && (dealing || HomeStore.wantsWave(client))

    if (!drawing) page.drawn = emptyList()
    else if (libraryPref.hidden.isEmpty()) part {
        attempt { client.publicOnly(client.getItems(LibraryQuery(includeItemTypes = listOf("Movie", "Series"), recursive = true, sortBy = listOf("Random"), limit = 24), HOME_FIELDS).items) }.let { got -> { drawn = got.value.orEmpty() } }
    }
    after(PATIENCE_MS) { patient = false }

    var asked = false
    var counting = false
    var up: HomeData? = null
    while (open > 0) {
        news.receive()(page)

        while (true) (news.tryReceive().getOrNull() ?: break)(page)


        val views = page.views
        if (views != null && !asked) {
            asked = true
            val listed = views.value.orEmpty().arranged(libraryPref).filter { it.onHome() }
            for (lib in listed) part { attempt { client.publicOnly(client.getLatest(parentId = lib.id, limit = 16, o = HOME_FIELDS), lib.id) }.let { got -> { latest[lib.id] = got } } }
            if (drawing && libraryPref.hidden.isNotEmpty()) part { drawFrom(client, listed).let { got -> { drawn = got } } }
            continue
        }
        if (page.resume != null && views != null && !page.grace) {
            page.grace = true
            after(GRACE_MS) { late = true }
        }
        if (!page.ready) continue


        if (!page.covered) {
            page.covered = true
            val covers = page.deal()
            if (CoverDeck.live && CoverDeck.lastWasNew) {
                CoverBackdrops.use(emptyMap())
                page.picking = true
                part {
                    CoverBackdrops.choose(client, covers.take(FRONT_COVERS)).let { got ->
                        {
                            if (picking) CoverBackdrops.add(got)
                            picking = false

                            part { CoverBackdrops.choose(client, covers.drop(FRONT_COVERS)).let { more -> { CoverBackdrops.add(more) } } }
                        }
                    }
                }
                after(GRACE_MS) { picking = false }
            }

            val unseen = if (adopted) CoverDeck.unseen(page.watching, page.pool) else emptyList()
            if (unseen.isNotEmpty()) part {
                attempt { client.publicOnly(client.getItemsByIds(unseen.map { it.id }, HOME_FIELDS)) }.let { got ->
                    {
                        got.value?.let { items ->
                            settled = items
                            CoverDeck.settle(unseen.mapTo(HashSet()) { it.id }, items.map { client.titleOf(it) })
                        }
                    }
                }
            }
        }
        if (page.picking) continue

        if (open > 0 || up == null) page.build(HomeStage.Partly).let { now ->
            if (now != up) emit(now)
            up = now
        }

        if (!counting && views != null) {
            counting = true
            for (lib in views.value.orEmpty()) part { libraryCount(client, lib).let { n -> { if (n != null) counts[lib.id] = n } } }
        }
    }

    coroutineContext[Job]?.children?.forEach { it.cancel() }
    page.failure()?.let { throw it }
    page.build(HomeStage.Full).also { HomeStore.keep(client, page.raw(), page.extra, since) }
}


private suspend fun drawFrom(client: EmbyClient, libraries: List<LibraryEntry>): List<BaseItemDto> = coroutineScope {
    val each = if (libraries.isEmpty()) 0 else maxOf(4, 24 / libraries.size)
    libraries.map { lib ->
        async {
            attempt {
                client.publicOnly(client.getItems(LibraryQuery(parentId = lib.id, includeItemTypes = listOf("Movie", "Series"), recursive = true, sortBy = listOf("Random"), limit = each), HOME_FIELDS).items, lib.id)
            }.value.orEmpty()
        }
    }.awaitAll().flatten()
}


fun HomeData.arranged(pref: LibraryPref): HomeData {
    if (pref.empty) return this
    val listed = libraries.arranged(pref)
    val ids = listed.mapTo(HashSet()) { it.id }
    val bands = orderedLibraries(arrivals, pref) { it.library.id }.filter { it.library.id in ids }
    return copy(libraries = listed, arrivals = bands, shelves = homeShelves(bands))
}


private class HomePage(val client: EmbyClient, val last: HomeRaw?, val mark: String, val libraryPref: LibraryPref) {
    var resume: Got<com.gugugaga.core.QueryResult<BaseItemDto>>? = null
    var views: Got<List<LibraryEntry>>? = null
    val latest = HashMap<String, Got<List<BaseItemDto>>>()
    var drawn: List<BaseItemDto>? = null
    var settled: List<BaseItemDto> = emptyList()


    val counts = HashMap<String, Int>().apply { for (l in last?.libraries.orEmpty()) l.titles?.let { put(l.id, it) } }

    var needsDrawn = false
    var grace = false
    var late = false
    var patient = true
    var covered = false
    var picking = false


    private val libraries: List<LibraryEntry> get() = (views?.value ?: last?.libraries.orEmpty()).map { it.copy(titles = counts[it.id]) }
    private val home get() = libraries.arranged(libraryPref).filter { it.onHome() }


    val ready: Boolean
        get() {
            val basics = resume != null && views != null
            if (basics && (drawn != null || !needsDrawn) && home.all { it.id in latest }) return failure() == null
            val has = !resume?.value?.items.isNullOrEmpty() || latest.values.any { !it.value.isNullOrEmpty() }
            return has && if (basics) late else !patient
        }

    private val resumeRaw get() = resume?.value?.items ?: last?.resume.orEmpty()
    private val oneEach get() = oneCopyPerFilm(resumeRaw)
    private val resumeItems get() = oneEach.items.take(RESUME_MOST)
    private fun latestItems(id: String) = latest[id]?.value ?: last?.latest?.get(id).orEmpty()


    private val made = HashMap<BaseItemDto, Title>()
    private fun List<BaseItemDto>.titles(): List<Title> = map { made.getOrPut(it) { client.titleOf(it) } }

    val watching: List<Title> get() = resumeItems.titles()
    val pool: List<Title> get() = home.flatMap { latestItems(it.id) }.titles()
    val extra: List<BaseItemDto> get() = drawn.orEmpty() + settled


    fun deal(): List<Title> = CoverDeck.next(watching, pool + drawn.orEmpty().titles().filter { it.art.poster != null }, from = client)
        .filter { Privacy.hides(client, it.id, it.seriesId) != true }

    fun build(stage: HomeStage): HomeData {
        val covers = deal()
        val arrivals = home.map { NewArrivals(it, latestItems(it.id).titles()) }.filter { it.titles.isNotEmpty() }
        return HomeData(
            covers = if (CoverDeck.live) CoverBackdrops.dress(client, covers) else covers,
            resume = watching,

            resumeTotal = maxOf((resume?.value?.totalRecordCount ?: last?.resumeTotal ?: 0) - oneEach.also { ResumeTwins.note(it.twins) }.dropped, watching.size),
            arrivals = arrivals,
            libraries = libraries,
            stage = stage,
            gaps = if (stage == HomeStage.Stored) emptyMap() else gaps(),
        )
    }

    private fun gaps(): Map<String, HomeGap> = buildMap {
        fun note(key: String, got: Got<*>?) {
            if (got == null) put(key, HomeGap.Waiting) else if (got.error != null) put(key, HomeGap.Failed)
        }
        if (resume == null && last != null && last.resume.isEmpty()) put(HomeRows.RESUME, HomeGap.Quiet) else note(HomeRows.RESUME, resume)

        if (views?.value != null) for (l in home) { if (l.titles != 0 || latestItems(l.id).isNotEmpty()) note(l.id, latest[l.id]) }
        else if (home.isEmpty()) note(GAP_VIEWS, views)
        else for (l in home) note(l.id, views)
    }


    fun failure(): Exception? {
        val some = !resume?.value?.items.isNullOrEmpty() || latest.values.any { !it.value.isNullOrEmpty() }
        return if (some) null else (listOfNotNull(resume, views) + latest.values).firstNotNullOfOrNull { it.error }
    }


    fun raw() = HomeRaw(resumeRaw, maxOf(resume?.value?.totalRecordCount ?: last?.resumeTotal ?: 0, resumeRaw.size), libraries, home.associate { it.id to latestItems(it.id) }.filterValues { it.isNotEmpty() }, mark = mark)
}
