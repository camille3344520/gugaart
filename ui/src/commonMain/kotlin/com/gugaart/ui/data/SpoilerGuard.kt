package com.gugaart.ui.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

/*
 * 防剧透（2.2）：开了之后，没看过的集（没标已看、也没开始看）不显示简介，分集图换成同一张图的 24 像素小图——放大后是糊的，
 * 各平台都一样（不靠模糊滤镜：安卓 12 以下没有）。集名照常显示。纯函数，有单测。
 */

const val SPOILER_NOTE = "没看过 · 简介已隐藏"
private val MAX_WIDTH = Regex("""([?&])maxWidth=\d+""")
private const val BLUR_W = 24

/** 同一张图的极小版本（Emby 的 maxWidth）。 */
fun blurredImage(url: String?): String? = url?.let { u ->
    if (MAX_WIDTH.containsMatchIn(u)) u.replace(MAX_WIDTH, "$1maxWidth=$BLUR_W") else u + (if ('?' in u) "&" else "?") + "maxWidth=$BLUR_W"
}

/** 这一集该不该藏。 */
fun Title.isSpoiler(): Boolean = kind == Kind.Episode && !played && progress <= 0f

/** 藏起来的这一集：简介换成一句、分集图换成糊的；别的不动。 */
fun Title.spoilerSafe(): Title = if (!isSpoiler()) this else copy(
    overview = if (overview.isEmpty()) "" else SPOILER_NOTE,
    lead = null,
    art = art.copy(still = blurredImage(art.still), thumb = if (art.thumb != null && art.thumb == art.still) blurredImage(art.thumb) else art.thumb),
)

/** 一页分集。 */
fun com.gugaart.ui.screens.detail.EpisodeSlice.spoilerSafe(on: Boolean): com.gugaart.ui.screens.detail.EpisodeSlice =
    if (!on) this else copy(episodes = episodes.map { it.spoilerSafe() })

/** 设置里开没开。 */
@Composable
fun rememberSpoilerGuard(): Boolean {
    val prefs by com.gugaart.ui.screens.settings.rememberGugaStore().prefs.collectAsState()
    return prefs.spoilerGuard
}
