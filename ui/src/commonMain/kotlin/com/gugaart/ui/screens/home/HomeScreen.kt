package com.gugaart.ui.screens.home

import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.withoutHidden
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.Masthead
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.Load
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.data.loadLibraries
import com.gugaart.ui.data.BootPerf
import com.gugaart.ui.mascot.LineFacts
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.theme.Guga
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.ds.theme.UiMode
import kotlin.math.roundToInt


const val COVER_ISSUES = 8


const val TOC_ROWS = 6


@Immutable
data class NewArrivals(val library: LibraryEntry, val titles: List<Title>)


@Immutable
data class HomeData(

    val covers: List<Title>,

    val resume: List<Title>,
    val resumeTotal: Int,
    val arrivals: List<NewArrivals>,
    val libraries: List<LibraryEntry>,

    val shelves: List<HomeShelf> = homeShelves(arrivals),
)

private val HOME_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Overview", "Genres", "Taglines", "CommunityRating"))


suspend fun loadHome(client: EmbyClient): HomeData = kotlinx.coroutines.coroutineScope {

    val resumeD = async { client.getResume(limit = 12, o = HOME_FIELDS) }
    val librariesD = async { loadLibraries(client) }

    val drawnD = async {
        if (!CoverDeck.live) emptyList() else try {
            client.getItems(com.gugugaga.core.LibraryQuery(includeItemTypes = listOf("Movie", "Series"), recursive = true, sortBy = listOf("Random"), limit = 24), HOME_FIELDS)
                .items.map { client.titleOf(it) }.filter { it.art.poster != null }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
    val resume = resumeD.await()
    val libraries = librariesD.await()

    val arrivals = libraries.filter { it.kind == "movies" || it.kind == "tvshows" || it.kind == null }.map { lib ->
        async { NewArrivals(lib, client.getLatest(parentId = lib.id, limit = 16, o = HOME_FIELDS).map { client.titleOf(it) }) }
    }.awaitAll().filter { it.titles.isNotEmpty() }
    val watching = resume.items.map { client.titleOf(it) }
    val drawn = drawnD.await()
    val dealt = CoverDeck.next(watching, arrivals.flatMap { it.titles } + drawn, from = client)
    HomeData(

        covers = if (CoverDeck.live) CoverBackdrops.apply(client, dealt, fresh = CoverDeck.lastWasNew) else dealt,
        resume = watching,
        resumeTotal = maxOf(resume.totalRecordCount, watching.size),
        arrivals = arrivals,
        libraries = libraries,
    )
}


fun coverIssues(resume: List<Title>, latest: List<Title>, limit: Int = COVER_ISSUES): List<Title> {
    val out = ArrayList<Title>()
    val seen = HashSet<String>()
    for (t in resume + latest) {
        val key = t.seriesId ?: t.seriesName ?: t.id
        if (!seen.add(key)) continue
        out += t
        if (out.size >= limit) break
    }
    return out
}


fun coverAction(t: Title): String {
    val verb = if (t.progress > 0f) "续看" else "播放"
    return if (t.kind == Kind.Episode && t.episodeNo != null) "$verb 第 ${t.episodeNo} 集" else verb
}


fun tocSubtitle(t: Title, phone: Boolean): String {
    val head = when {
        t.kind == Kind.Episode && t.episodeNo != null -> "第 ${t.episodeNo} 集"
        t.kind == Kind.Movie -> "电影"
        else -> "剧集"
    }
    val tail = if (t.progress <= 0f) (if (t.played) "已看" else "未看") else Rules.remaining(t.progress, t.runtimeSec) ?: "${t.pct}%"
    return "$head · $tail"
}


fun coverKicker(t: Title): List<String> = when (t.kind) {
    Kind.Episode -> Rules.kicker(listOf("剧集") + t.genres.take(2) + listOf(t.seasonNo?.let { "第 $it 季" }, t.year?.toString()))
    Kind.Movie -> t.kicker("电影")
    else -> t.kicker(null, t.count?.let { "全 $it 集" })
}





fun coverNote(t: Title, arrivals: List<NewArrivals>, hour: Int, day: Int): String? {
    val seed = t.id.hashCode() + day
    val facts = LineFacts(
        title = t.displayName,
        ep = t.episodeNo,
        remain = t.runtimeSec?.let { Rules.minutesOnly((it * (1f - t.progress)).toLong()) },
        pct = t.pct,
        time = t.positionSec?.let { Rules.clock(it * 1000) },
    )
    val key = when {
        t.progress > 0f && t.kind == Kind.Episode -> "home.resume"
        t.progress > 0f -> "home.movie"
        t.played -> return null
        t.kind == Kind.Episode -> "home.unstarted"
        arrivals.any { a -> a.titles.any { it.id == t.id } } -> "home.fresh"
        else -> return null
    }
    return MascotLines.pick(key, facts, hour, seed)
}





@Composable
fun HomeScreen(volume: Int, date: String, day: Int) {
    val load: Load<HomeData> = rememberLoad("home") { loadHome(it) }
    remember { HomeProbe.entered++ }

    com.gugaart.ui.data.BootContentMark(load.value != null)


    RefreshOnReturn(load)
    val data = load.value?.withoutHidden(LocalChrome.current.resumeHidden)

    if (data != null) LaunchedEffect(Unit) { HomeFirstContent.reached() }

    val net by com.gugaart.ui.download.Downloads.network.collectAsState()
    val offline = load.error != null || !net.online
    when {
        data != null -> when (Guga.uiMode) {
            UiMode.Phone -> HomePhone(data, volume, date, day, offline = offline, onRefresh = { CoverDeck.requestNew(); load.retry() }, initialIssue = LocalPreset.current.homeIssue, initialScroll = LocalPreset.current.scroll)
            UiMode.Desktop, UiMode.Tv -> HomeWide(data, volume, date)
        }
        load.error != null && Guga.uiMode == UiMode.Phone && hasFinishedDownloads() -> OfflineHome(volume, date, onRetry = load::retry)
        load.error != null -> ErrorView(load.error!!, load::retry)
        load.showSkeleton -> HomeLoading(volume, date)
        else -> HomeLoading(volume, date, quiet = true)
    }
}

@Composable
internal fun HomeLoading(volume: Int, date: String, quiet: Boolean = false) {
    Column(Modifier.padding(horizontal = Guga.dimens.margin)) {
        Spacer(Modifier.height(Guga.dimens.statusBar + if (Guga.uiMode == UiMode.Phone) 8.dp else 0.dp))
        Masthead(volume = "VOL. $volume", date = date)
        if (!quiet) LoadingView(seed = volume)
    }
}



const val RETURN_RECHECK_MS = 3_000L







@Composable
fun RefreshOnReturn(load: Load<*>) {
    val shown = com.gugaart.ui.idle.LocalPageShown.current
    var wasHidden by remember { mutableStateOf(false) }
    com.gugaart.ui.data.OnAppReturn { if (shown) load.retry() }
    LaunchedEffect(shown) {
        if (!shown) {
            wasHidden = true
        } else if (wasHidden) {
            wasHidden = false
            kotlinx.coroutines.delay(350L)
            load.retry()
            kotlinx.coroutines.delay(RETURN_RECHECK_MS)
            load.retry()
        }
    }
}

object HomeProbe {
    var entered = 0
}





object HomeFirstContent {
    var sink: (() -> Unit)? = null
    private var reported = false

    fun reached() {
        if (reported) return
        reported = true
        sink?.invoke()
    }

    internal fun resetForTest() {
        reported = false
    }
}
