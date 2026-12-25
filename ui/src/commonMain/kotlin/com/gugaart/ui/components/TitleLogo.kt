package com.gugaart.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gugaart.ui.data.Rules
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaFonts
import com.gugugaga.ds.theme.UiMode










@Composable
fun TitleLogo(
    name: String,
    logoUrl: String?,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    alignX: Float = 0f,
    baseSize: TextUnit = Guga.type.title,

    textOnly: Boolean = false,
) {
    val colors = Guga.colors
    val logo = if (textOnly) null else rememberLogoImage(logoUrl)
    val dark = rememberDarkLogo(logo)
    val arrived by animateFloatAsState(if (logo != null) 1f else 0f, tween(260), label = "logo")

    val inTurn = Guga.uiMode == UiMode.Phone
    val textAlpha = if (inTurn) (1f - arrived * 2f).coerceAtLeast(0f) else 1f - arrived
    val logoAlpha = if (inTurn) (arrived * 2f - 1f).coerceAtLeast(0f) else arrived
    Box(
        modifier.width(width).height(height).semantics { heading(); contentDescription = name }.testTag(if (logo == null) "title-text" else if (dark) "title-logo-backed" else "title-logo"),
        contentAlignment = if (alignX < 0.25f) Alignment.CenterStart else Alignment.Center,
    ) {
        if (arrived < 1f) {
            val tier = Rules.titleTier(name)
            val latin = Rules.isLatinTitle(name)
            val full = baseSize * Rules.TITLE_SCALE[tier] * (if (latin) 0.86f else 1f)
            @Composable
            fun look(size: TextUnit) = Guga.song(size, FontWeight.Black, colors.ink, lineHeight = size * 1.18f).copy(
                textAlign = if (alignX < 0.25f) TextAlign.Start else TextAlign.Center,
                fontStyle = if (latin) FontStyle.Italic else FontStyle.Normal,
                fontFamily = if (latin) GugaFonts.numeral else GugaFonts.song,
            )

            val measurer = rememberTextMeasurer()
            val plain = look(full)
            val room = with(LocalDensity.current) { width.toPx() }
            val fit = if (tier >= 2) 1f else remember(measurer, name, plain, room) { (room / measurer.measure(name, plain, maxLines = 1, softWrap = false).size.width.coerceAtLeast(1)).coerceIn(LOGO_TEXT_FIT, 1f) }
            BasicText(
                name,
                Modifier.fillMaxWidth().graphicsLayer { alpha = textAlpha },
                style = if (fit < 1f) look(full * (fit * 0.985f)) else plain,

                maxLines = if (tier >= 2) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (logo != null) {
            val tv = Guga.uiMode == UiMode.Tv
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = logoAlpha
                        if (dark && tv) rotationZ = -1.6f
                    },
                contentAlignment = if (alignX < 0.25f) Alignment.CenterStart else Alignment.Center,
            ) {
                if (dark) {

                    val ratio = logo.width.toFloat() / logo.height
                    val pad = 8.dp
                    val boxH = height
                    val paperW = minOf(width, (boxH - pad * 2) * ratio + pad * 2)
                    Box(Modifier.width(paperW).height(boxH).background(colors.ink).padding(pad)) {
                        Canvas(Modifier.matchParentSize()) { drawFit(logo, 0.5f, 0.5f) }
                    }
                } else {
                    Canvas(Modifier.matchParentSize()) { drawFit(logo, alignX, 0.5f) }
                }
            }
        }
    }
}





@Stable
class LogoSwap internal constructor(val image: ImageBitmap?, val dark: Boolean, private val arrived: State<Float>) {

    val progress: Float get() = arrived.value
    val textAlpha: Float get() = (1f - progress * 2f).coerceAtLeast(0f)
    val logoAlpha: Float get() = (progress * 2f - 1f).coerceAtLeast(0f)


    fun sizeIn(width: Dp, height: Dp): DpSize {
        val i = image ?: return DpSize.Zero
        val pad = if (dark) LOGO_PAPER_PAD * 2 else 0.dp
        val ratio = i.width.toFloat() / i.height
        val h = minOf(height - pad, (width - pad) / ratio)
        return DpSize(h * ratio + pad, h + pad)
    }
}

private val LOGO_PAPER_PAD = 8.dp


private const val LOGO_TEXT_FIT = 0.6f
private const val LOGO_SWAP_MS = 420

@Composable
fun rememberLogoSwap(url: String?): LogoSwap {
    val image = if (LocalPreset.current.textTitles) null else rememberLogoImage(url)
    val dark = rememberDarkLogo(image)
    val arrived = animateFloatAsState(if (image != null) 1f else 0f, tween(LOGO_SWAP_MS), label = "logo-swap")
    return remember(image, dark, arrived) { LogoSwap(image, dark, arrived) }
}


@Composable
fun LogoPicture(swap: LogoSwap, width: Dp, height: Dp, modifier: Modifier = Modifier) {
    val image = swap.image ?: return
    val size = swap.sizeIn(width, height)
    val tilt = swap.dark && Guga.uiMode == UiMode.Tv
    val paper = Guga.colors.ink
    Box(
        modifier.width(size.width).height(size.height)
            .graphicsLayer {
                alpha = swap.logoAlpha
                if (tilt) rotationZ = -1.6f
            }
            .then(if (swap.dark) Modifier.background(paper).padding(LOGO_PAPER_PAD) else Modifier),
    ) { Canvas(Modifier.matchParentSize()) { drawFit(image, 0.5f, 0.5f) } }
}


@Composable
fun TitleSwap(swap: LogoSwap, width: Dp, height: Dp, modifier: Modifier = Modifier, text: @Composable () -> Unit) {
    Layout({
        Box(Modifier.graphicsLayer { alpha = swap.textAlpha }) { text() }
        LogoPicture(swap, width, height, Modifier.testTag("title-swap-logo"))
    }, modifier) { parts, c ->
        val loose = Constraints(maxWidth = c.maxWidth)
        val words = parts[0].measure(loose)
        val logo = parts.getOrNull(1)?.measure(loose)
        val h = if (logo == null) words.height else lerp(words.height, logo.height, swap.progress)
        layout(maxOf(words.width, logo?.width ?: 0), h) {
            words.place(0, h - words.height)
            logo?.place(0, h - logo.height)
        }
    }
}
