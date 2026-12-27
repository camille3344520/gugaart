package com.gugaart.ui.components

import com.gugaart.ui.presswork.issueSlot
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.presswork.rememberIssueSeed
import com.gugaart.ui.presswork.rememberArrival
import com.gugaart.ui.presswork.LocalIssueLayer
import com.gugaart.ui.presswork.PlateLook
import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.FrostStand
import com.gugaart.ui.wide.PosterRim
import com.gugaart.ui.wide.drawStanding
import com.gugaart.ui.wide.rememberPosterRim
import com.gugugaga.app.data.rememberImageWithSource
import com.gugugaga.ds.theme.UiMode


enum class BleedSource { Backdrop, PosterBlur, Poster, None }


fun bleedSourceOf(art: Art, poster: Boolean = false): BleedSource = when {
    poster && art.poster != null -> BleedSource.Poster
    art.backdrop != null -> BleedSource.Backdrop
    art.poster != null -> BleedSource.PosterBlur
    else -> BleedSource.None
}





@Composable
fun phoneHeroHeight(art: Art, fallback: Dp): Dp {
    if (art.poster == null) return fallback
    val win = com.gugugaga.ds.theme.LocalWindowDp.current
    return minOf(win.width * 1.5f, win.height * BleedSpec.POSTER_MAX_SCREEN)
}


object BleedSpec {

    val VIGNETTE = 130.dp


    const val FADE = 0.58f


    const val TEXT_FROM = 0.70f


    const val VIGNETTE_ALPHA = 0.62f
    const val VIGNETTE_ALPHA_BRIGHT = 0.82f


    val CAPTION_FADE = 50.dp


    const val POSTER_FADE = 0.34f


    const val POSTER_MAX_SCREEN = 0.72f
}














@Composable
fun FullBleed(
    art: Art,
    height: Dp,
    modifier: Modifier = Modifier,
    framing: Framing = Framing.DEFAULT,
    caption: String? = null,

    scrollPx: () -> Float = { 0f },

    stand: Rect? = null,

    poster: Boolean = false,

    masthead: Boolean = false,
    onImage: ((ImageBitmap) -> Unit)? = null,

    cover: com.gugaart.ui.presswork.IssueCover? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    if (Guga.uiMode == UiMode.Phone) return PhoneBleed(art, height, modifier, framing, caption, scrollPx, poster, look = if (masthead) PlateLook.Headed else PlateLook.Still, onImage = onImage, cover = cover, content = content)
    val colors = Guga.colors
    val source = bleedSourceOf(art, poster)
    val url = if (source == BleedSource.Poster) art.poster else art.backdrop ?: art.poster

    val frame = if (source == BleedSource.Poster) Framing(0.5f, 0f) else framing
    val got = rememberImageWithSource(remember(url) { listOfNotNull(url) })
    val bmp = got?.second?.takeIf { url != null }

    val posters = remember { ArrayList<ImageBitmap>(2) }
    if (bmp != null && source == BleedSource.PosterBlur && got.first == url && posters.none { it === bmp }) {
        posters += bmp
        if (posters.size > 2) posters.removeAt(0)
    }
    fun stands(b: ImageBitmap?) = b != null && posters.any { it === b }
    val cf = rememberCrossfade(bmp, clearOnNull = true)
    val rimNow = rememberPosterRim(cf.current.takeIf { stand != null && stands(it) }, colors.paper)
    val rimPrev = rememberPosterRim(cf.previous.takeIf { stand != null && stands(it) }, colors.paper)
    val current = cf.current
    val bright = rememberBrightImage(current)
    if (onImage != null && current != null) androidx.compose.runtime.LaunchedEffect(current) { onImage(current) }

    val issue = LocalIssueLayer.current
    val seed = rememberIssueSeed()

    val over = rememberArrival(current, PressSpec.SHARPEN_MS, 0L)
    Box(modifier.fillMaxWidth().height(height).then(if (issue != null) Modifier.onPlaced { issue.hero = it } else Modifier).clipToBounds().testTag("full-bleed-${source.name.lowercase()}")) {
        Canvas(Modifier.matchParentSize().issueSlot(cover)) {
            drawRect(colors.paper)
            if (source == BleedSource.None || current == null) {
                hatch(colors.line.copy(alpha = 0.08f), 9.dp.toPx(), 1.dp.toPx())
            }
            val arrived = if (seed == null) 1f else over.value
            if (seed != null && (current == null || arrived < 1f)) seed.draw(this)
            val quality = if (source == BleedSource.Poster) FilterQuality.High else FilterQuality.Medium
            fun poster(b: ImageBitmap, rim: PosterRim?, alpha: Float) {
                if (rim != null && stand != null) drawStanding(b, rim, FrostStand.frame(rim.part.width, rim.part.height, stand), alpha)
            }
            val into = stands(current)
            cf.previous?.let { if (stands(it)) poster(it, rimPrev, 1f - cf.alpha) else drawCover(it, frame, if (into) 1f - cf.alpha else 1f) }
            current?.let { if (into) poster(it, rimNow, cf.alpha * arrived) else drawCover(it, frame, cf.alpha * arrived, quality = quality) }

            val shade = (if (into) 0f else cf.alpha) + (if (stands(cf.previous ?: current)) 0f else 1f - cf.alpha)
            if (shade <= 0f) return@Canvas

            val v = BleedSpec.VIGNETTE.toPx().coerceAtMost(size.height)
            val va = if (bright) BleedSpec.VIGNETTE_ALPHA_BRIGHT else BleedSpec.VIGNETTE_ALPHA
            drawRect(Brush.verticalGradient(listOf(colors.paper.copy(alpha = va * shade), Color.Transparent), 0f, v), size = androidx.compose.ui.geometry.Size(size.width, v))

            val top = size.height * (1f - if (source == BleedSource.Poster) BleedSpec.POSTER_FADE else BleedSpec.FADE)
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.45f to colors.paper.copy(alpha = 0.62f * shade),
                    BleedSpec.TEXT_FROM to colors.paper.copy(alpha = 0.94f * shade),
                    1f to colors.paper.copy(alpha = shade),
                    startY = top,
                    endY = size.height,
                ),
                topLeft = Offset(0f, top),
                size = androidx.compose.ui.geometry.Size(size.width, size.height - top),
            )
        }
        if (caption != null) {
            val fadePx = with(androidx.compose.ui.platform.LocalDensity.current) { BleedSpec.CAPTION_FADE.toPx() }
            val scrolled = androidx.compose.runtime.rememberUpdatedState(scrollPx)
            fun fadeNow(): Float = (1f - scrolled.value() / fadePx).coerceIn(0f, 1f)

            val visible = remember(fadePx) { androidx.compose.runtime.derivedStateOf { fadeNow() > 0f } }
            if (visible.value) {
                if (Guga.uiMode == UiMode.Tv) {
                    BasicText(caption, Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 96.dp).graphicsLayer { alpha = fadeNow() }, style = Guga.song(Guga.type.fine, color = colors.dim), maxLines = 1)
                } else {
                    VerticalCaption(
                        caption,
                        Modifier.align(Alignment.TopEnd).padding(top = BleedSpec.VIGNETTE + height * frame.captionDown * 0.5f).graphicsLayer { alpha = fadeNow() },
                    )
                }
            }
        }
        content()
    }
}





@Composable
fun VerticalCaption(text: String, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val parts = text.split(" · ", limit = 2)
    Column(
        modifier.background(colors.badgePlate).padding(horizontal = 5.dp, vertical = 8.dp).testTag("bleed-caption"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for ((i, part) in parts.withIndex()) {
            for (cell in verticalCells(part)) {
                BasicText(cell, style = Guga.song(Guga.type.fine, if (i == 0 && parts.size > 1) FontWeight.Bold else FontWeight.Normal, if (i == 0 && parts.size > 1) colors.spot else colors.ink.copy(alpha = 0.86f), lineHeight = Guga.type.fine * 1.5f), maxLines = 1)
            }
            if (i == 0 && parts.size > 1) Box(Modifier.padding(vertical = 5.dp).width(8.dp).height(1.dp).background(colors.line))
        }
    }
}


fun verticalCells(text: String): List<String> {
    val out = ArrayList<String>()
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        when {
            ch.isWhitespace() -> i++
            ch.isDigit() -> {
                var j = i
                while (j < text.length && text[j].isDigit()) j++
                val run = text.substring(i, j)
                if (run.length <= 2) out += run else run.forEach { out += it.toString() }
                i = j
            }
            else -> {
                out += ch.toString()
                i++
            }
        }
    }
    return out
}


fun bandSolidity(scrollPx: Float, solidAt: Float): Float = if (solidAt <= 0f) 1f else if (scrollPx >= solidAt) 1f else 0f


@Composable
fun Plate(url: String?, modifier: Modifier = Modifier, fallback: String = "", framing: Framing = Framing.DEFAULT) {
    val colors = Guga.colors
    Box(modifier.aspectRatio(16f / 9f).border(1.dp, colors.line)) {
        CoverImage(url, Modifier.fillMaxSize(), framing) { HatchPlate(fallback, Modifier.fillMaxSize(), textSize = 20.sp) }
    }
}
