package com.gugaart.ui.tv.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.LogoPicture
import com.gugaart.ui.components.LogoSwap
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvSpec







internal object TvLogoTitleSpec {
    val WIDTH = 620.dp
    val HEIGHT = 164.dp


    val BOTTOM = 700.dp


    val BASELINE = 680.dp


    val KICK_OVER_LOGO = 50.dp
    val KICK_OVER_WORDS = 46.dp
    val KICK_TOP = 548.dp


    const val CAP = 0.88f
}


internal fun tvKickOverLogo(logo: Dp): Dp = TvLogoTitleSpec.BOTTOM - logo - TvLogoTitleSpec.KICK_OVER_LOGO


internal fun tvKickOverWords(first: Dp, em: Dp): Dp = first - em * TvLogoTitleSpec.CAP - TvLogoTitleSpec.KICK_OVER_WORDS





@Composable
internal fun BoxScope.TvTitleStand(kick: String, title: String, foreign: Boolean, swap: LogoSwap, titleTag: String = "tv-title-text", kickTag: String = "tv-title-kick") {
    val colors = Guga.colors
    val size = TvDetailSpec.TITLE_TIERS[tvTitleTier(title)]
    val logo = swap.sizeIn(TvLogoTitleSpec.WIDTH, TvLogoTitleSpec.HEIGHT).height
    Layout(
        content = {
            Box { TvTitleKick(kick, title.takeIf { foreign && it.isNotEmpty() && swap.image != null }, swap, kickTag) }
            Box(Modifier.graphicsLayer { alpha = swap.textAlpha }) {
                if (title.isNotEmpty()) BasicText(
                    title, Modifier.testTag(titleTag), style = Guga.song(size, FontWeight.Black, colors.ink, lineHeight = size * 1.12f, letterSpacing = 0.04.em),
                    maxLines = if (size.value > 60f) 1 else 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Box { LogoPicture(swap, TvLogoTitleSpec.WIDTH, TvLogoTitleSpec.HEIGHT, Modifier.testTag("tv-logo-title")) }
        },
        modifier = Modifier.padding(start = TvSpec.LEFT).width(TvDetailSpec.HERO_WIDTH).height(TvLogoTitleSpec.BOTTOM),
    ) { (line, words, picture), c ->
        val free = c.copy(minWidth = 0, minHeight = 0)
        val k = line.measure(free)
        val w = words.measure(free)
        val p = picture.measure(free)
        val last = w[LastBaseline]
        val y = if (last == AlignmentLine.Unspecified) 0 else TvLogoTitleSpec.BASELINE.roundToPx() - last
        val overWords = if (last == AlignmentLine.Unspecified) TvLogoTitleSpec.KICK_TOP else tvKickOverWords((y + w[FirstBaseline]).toDp(), size.toDp())
        val overLogo = if (p.height == 0) overWords else tvKickOverLogo(logo)
        layout(c.maxWidth, c.maxHeight) {
            w.place(0, y)
            p.place(0, c.maxHeight - p.height)
            k.placeWithLayer(0, 0) { translationY = lerp(overWords, overLogo, swap.progress).toPx() }
        }
    }
}

@Composable
private fun TvTitleKick(text: String, plain: String?, swap: LogoSwap, tag: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    if (text.isNotEmpty()) BasicText(text, Modifier.testTag(tag), style = Guga.song(22.sp, FontWeight.Bold, Guga.colors.spot, letterSpacing = 0.16.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (plain != null) BasicText(
        if (text.isEmpty()) plain else "　$plain", Modifier.graphicsLayer { alpha = swap.logoAlpha }.testTag("tv-logo-name"),
        style = Guga.song(22.sp, FontWeight.Bold, Guga.colors.ink, letterSpacing = 0.04.em), maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}
