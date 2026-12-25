package com.gugugaga.ds.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import com.gugugaga.ds.theme.LocalGuguTheme
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.min


















enum class LensMode {

    Refract,


    Rim,


    Hidden,


    Solid,
}





val LocalLensUnderlay = compositionLocalOf<Color?> { null }






val LocalLensOnGlass = compositionLocalOf { false }


@Composable
fun currentLensMode(): LensMode {
    val host = LocalGlassHost.current
    return when {
        LocalFlatGlass.current != null || LocalGlassNested.current || LocalLensOnGlass.current || host == null -> LensMode.Solid
        !host.enabled -> LensMode.Hidden
        host.backend == GlassBackend.Live -> LensMode.Refract
        host.backend == GlassBackend.Solid -> LensMode.Solid
        else -> LensMode.Rim
    }
}


@Stable
class LensSource internal constructor() {
    internal lateinit var layer: LayerBackdrop


    internal var scenePos by mutableStateOf(Offset.Unspecified)
    internal var host: GlassHost? = null
    internal var underlay: Color? = null
}


@Composable
fun rememberLensSource(mode: LensMode): LensSource? {
    val src = remember { LensSource() }
    val onDraw: ContentDrawScope.() -> Unit = remember(src) {
        {
            val host = src.host
            val pos = src.scenePos
            if (host != null && pos.isSpecified) translate(-pos.x, -pos.y) { drawSceneBackdrop(host) }
            src.underlay?.let { drawRect(it) }
            drawContent()
        }
    }
    src.layer = rememberLayerBackdrop(onDraw = onDraw)
    src.host = LocalGlassHost.current
    src.underlay = LocalLensUnderlay.current
    return if (mode == LensMode.Refract) src else null
}





fun Modifier.lensTrack(source: LensSource?): Modifier {
    if (source == null) return this
    return this
        .onGloballyPositioned { c ->
            val scene = source.host?.sceneCoords
            if (scene != null && scene.isAttached && c.isAttached) source.scenePos = scene.localPositionOf(c, Offset.Zero)
        }
        .layerBackdrop(source.layer)
}






fun Modifier.lensGlass(source: LensSource?, mode: LensMode, cornerRadius: Dp): Modifier = composed {
    val theme = LocalGuguTheme.current?.glassTheme ?: LocalGlassHost.current?.theme ?: GlassTheme.Dark
    val m = remember(theme) { GlassModel.resolve(MaterialName.Thumb, theme) }.withStrength(LocalGlassStrength.current)
    when {
        mode == LensMode.Refract && source != null -> liveGlassBody(source.layer, m, cornerRadius, press = null)
        mode == LensMode.Rim -> drawBehind { drawLensRim(min(cornerRadius.toPx(), size.minDimension / 2f), m) }
        else -> this
    }
}
