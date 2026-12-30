package com.gugaart.ui.screens.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import com.gugaart.ui.data.Load
import com.gugaart.ui.data.rememberLoadSteps
import com.gugaart.ui.data.spoilerSafe







@Stable
class EpisodeLoad internal constructor(private val load: Load<EpisodeSlice>, private val season: List<Any?>) {

    val shown: EpisodeSlice? get() = load.value.takeIf { load.failed == null }


    val tally: EpisodeSlice? get() = load.value.takeIf { load.failed == null || load.valueKeys?.take(season.size) == season }

    val failed: String? get() = load.failed

    fun retry() = load.retry()
}


@Composable
fun rememberEpisodes(site: String, seriesId: String, seasonId: String?, page: Int, spoiler: Boolean): EpisodeLoad {
    val load = rememberLoadSteps(site, seriesId, seasonId, page, spoiler, other = ::otherEpisodes) { c, _ -> loadEpisodes(c, seriesId, seasonId, page).spoilerSafe(spoiler) }
    return remember(load, site, seriesId, seasonId) { EpisodeLoad(load, listOf(site, seriesId, seasonId)) }
}


fun otherEpisodes(was: List<Any?>, now: List<Any?>): Boolean = was.take(4) != now.take(4)
