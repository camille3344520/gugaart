package com.gugaart.ui.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.gugaart.ui.components.rememberCrossfade
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.FrostEdge
import com.gugaart.ui.wide.FrostJob
import com.gugaart.ui.wide.FrostPlates
import com.gugaart.ui.wide.FrostSpec
import com.gugaart.ui.wide.rememberFrostPlate
import com.gugugaga.app.data.rememberImageWithSource
import kotlin.math.roundToInt


object DeskPlates {





    fun cover(words: Float) = FrostSpec(
        left = FrostEdge(words - 0.03f, words + 0.19f), right = FrostEdge(0f, 0.08f, 0.4f), top = FrostEdge(0.03f, 0.30f), bottom = FrostEdge(0.02f, 0.36f), from = words - 0.09f,
    )


    const val ISSUE_W = 1.42f


    const val START = 0.5f
    const val SHARE = 0.62f


    const val MAX_PX = 1440
}




@Composable
fun DeskPlate(url: String?, width: Dp, height: Dp, spec: FrostSpec, modifier: Modifier = Modifier, plates: FrostPlates = remember { FrostPlates() }) {
    val got = rememberImageWithSource(remember(url) { listOfNotNull(url) }, com.gugugaga.app.data.ImagePriority.FirstScreen)
    val image = got?.second?.takeIf { url != null }
    val paper = Guga.colors.paper
    val density = LocalDensity.current

    val size = with(density) {
        val scale = (DeskPlates.MAX_PX / width.toPx()).coerceAtMost(1f)
        IntSize(((width.toPx() * scale / 32f).roundToInt() * 32).coerceAtLeast(32), ((height.toPx() * scale / 16f).roundToInt() * 16).coerceAtLeast(16))
    }
    val job = remember(size, spec, paper) { FrostJob(size, spec, paper, poster = false) }
    val cf = rememberCrossfade(rememberFrostPlate(image, job, plates, ready = got?.first == url), clearOnNull = true)
    Box(
        modifier.size(width, height).testTag("desk-plate").drawBehind {

            cf.previous?.let { drawPlate(it, 1f) }
            cf.current?.let { drawPlate(it, cf.alpha) }
        },
    )
}

private fun DrawScope.drawPlate(plate: ImageBitmap, alpha: Float) {
    if (alpha > 0f) drawImage(plate, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = alpha, filterQuality = FilterQuality.Low)
}
