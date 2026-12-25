package com.gugaart.ui.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue






const val SPOILER_NOTE = "没看过 · 简介已隐藏"
private val MAX_WIDTH = Regex("""([?&])maxWidth=\d+""")
private const val BLUR_W = 24


fun blurredImage(url: String?): String? = url?.let { u ->
    if (MAX_WIDTH.containsMatchIn(u)) u.replace(MAX_WIDTH, "$1maxWidth=$BLUR_W") else u + (if ('?' in u) "&" else "?") + "maxWidth=$BLUR_W"
}


fun Title.isSpoiler(): Boolean = kind == Kind.Episode && !played && progress <= 0f


fun Title.spoilerSafe(): Title = if (!isSpoiler()) this else copy(
    overview = if (overview.isEmpty()) "" else SPOILER_NOTE,
    lead = null,
    art = art.copy(still = blurredImage(art.still), thumb = if (art.thumb != null && art.thumb == art.still) blurredImage(art.thumb) else art.thumb),
)


fun com.gugaart.ui.screens.detail.EpisodeSlice.spoilerSafe(on: Boolean): com.gugaart.ui.screens.detail.EpisodeSlice =
    if (!on) this else copy(episodes = episodes.map { it.spoilerSafe() })


@Composable
fun rememberSpoilerGuard(): Boolean {
    val prefs by com.gugaart.ui.screens.settings.rememberGugaStore().prefs.collectAsState()
    return prefs.spoilerGuard
}
