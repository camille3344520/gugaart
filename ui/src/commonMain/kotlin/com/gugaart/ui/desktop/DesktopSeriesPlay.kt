package com.gugaart.ui.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.gugaart.ui.components.AppTip
import com.gugaart.ui.data.RemoteBrowse
import com.gugaart.ui.data.SKELETON_DELAY_MS
import com.gugaart.ui.data.Title
import com.gugaart.ui.desktop.detail.rulerSeasons
import com.gugaart.ui.screens.detail.initialSeason
import com.gugaart.ui.screens.detail.loadEpisodes
import com.gugaart.ui.screens.detail.loadSeriesHead
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.wide.LocalOnTop
import com.gugaart.ui.wide.LocalUnderPlayer
import com.gugugaga.app.AppGraph
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull







const val LOOKING_FOR_NEXT = "正在找下一集…"


private const val LOOKUP_TIMEOUT_MS = 8_000L





suspend fun nextEpisodeToPlay(client: EmbyClient, seriesId: String): Title? {
    val head = loadSeriesHead(client, seriesId)
    head.upNext?.let { return it }
    val season = initialSeason(head.copy(seasons = rulerSeasons(head.seasons)))
    return loadEpisodes(client, seriesId, season?.id, page = 0).episodes.firstOrNull { !it.unaired }
}


@Stable
class SeriesPlay internal constructor(private val graph: AppGraph, private val scope: CoroutineScope) {
    private var job: Job? = null


    var looking: Boolean by mutableStateOf(false)
        private set


    fun start(series: Title) {
        if (job?.isActive == true) return

        latest?.cancel()
        job = scope.launch {
            val slow = launch {
                delay(SKELETON_DELAY_MS)
                looking = true
            }
            val episode = try {
                withTimeoutOrNull(LOOKUP_TIMEOUT_MS) {
                    withContext(Dispatchers.Default) { RemoteBrowse.contentClient(graph)?.let { nextEpisodeToPlay(it, series.id) } }
                }
            } catch (e: CancellationException) {

                currentCoroutineContext().ensureActive()
                null
            } catch (_: Exception) {
                null
            } finally {
                slow.cancel()
                looking = false
            }

            DesktopContextMenu.close()
            if (episode != null) {
                graph.play(episode.id, episode.positionSec?.takeIf { episode.progress > 0f }?.times(1000))
            } else {
                val page = graph.nav.current.key
                graph.open(series.id)

                if (graph.nav.current.key == page) AppTip.show("没找到能播的下一集 · 稍后再试")
            }
        }.also { latest = it }
    }


    internal fun drop() {
        job?.cancel()
    }

    private companion object {

        var latest: Job? = null
    }
}

@Composable
fun rememberSeriesPlay(): SeriesPlay {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val play = remember(graph, scope) { SeriesPlay(graph, scope) }

    val here = LocalOnTop.current && !LocalUnderPlayer.current
    LaunchedEffect(here) { if (!here) play.drop() }
    return play
}
