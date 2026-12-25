package com.gugugaga.app.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.theme.GuguTheme
import kotlin.math.roundToInt
















@Stable
class SeekPreviewState {

    var preview by mutableStateOf<SeekPreview?>(null)


    var barTopPx by mutableStateOf(0f)
    var barLeftPx by mutableStateOf(0f)
    var barWidthPx by mutableStateOf(0f)
}


class SeekPreview(val time: String, val lines: List<String>, val fraction: Float, val image: ImageBitmap?)

val LocalSeekPreview = staticCompositionLocalOf<SeekPreviewState?> { null }


private val BUBBLE_GAP: Dp = 8.dp





private val BUBBLE_CARD: Color = Color(0xFF101013)


private val BUBBLE_EDGE: Dp = 8.dp





@Composable
fun SeekPreviewOverlay(state: SeekPreviewState, modifier: Modifier = Modifier) {
    val p = state.preview ?: return
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val dn = LocalDensity.current
        val edge = with(dn) { BUBBLE_EDGE.roundToPx() }.toFloat()
        val gap = with(dn) { BUBBLE_GAP.roundToPx() }.toFloat()
        val safeTop = h * 0.5f




        val available = state.barTopPx - origin.y - gap - safeTop
        val variant = when {
            p.image == null -> 1
            available >= with(dn) { 88.dp.toPx() } -> 0
            available >= with(dn) { 52.dp.toPx() } -> 1
            else -> 2
        }
        Layout(
            content = { SeekPreviewCard(p, variant) },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, _ ->
            val pl = measurables.first().measure(Constraints())
            val left = (state.barLeftPx - origin.x + state.barWidthPx * p.fraction - pl.width / 2f)
                .coerceIn(edge, (w - pl.width - edge).coerceAtLeast(edge))

            val natural = state.barTopPx - origin.y - pl.height - gap
            val top = natural.coerceAtLeast(safeTop)
            layout(w, h) { pl.place(left.roundToInt(), top.roundToInt()) }
        }
    }
}


@Composable
private fun SeekPreviewCard(p: SeekPreview, variant: Int) {
    Column(
        Modifier
            .clip(RoundedCornerShape(10.dp))

            .background(BUBBLE_CARD)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .widthIn(max = 220.dp)
            .testTag("player-seek-preview"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {

        if (variant == 0 && p.image != null) {
            Image(
                p.image,
                contentDescription = null,
                modifier = Modifier.width(96.dp).height(54.dp).clip(RoundedCornerShape(6.dp)).testTag("player-seek-thumb"),
                contentScale = ContentScale.Crop,
            )
        }
        Text(p.time, color = androidx.compose.ui.graphics.Color.White, weight = FontWeight.SemiBold, style = GuguTheme.type.caption.copy(fontFeatureSettings = "tnum"), maxLines = 1)
        if (variant <= 1) for (l in p.lines) Text(l, color = PlayerColors.TextDim, style = GuguTheme.type.caption, maxLines = 1)
    }
}