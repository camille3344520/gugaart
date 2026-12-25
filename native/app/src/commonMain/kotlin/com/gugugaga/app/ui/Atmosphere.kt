package com.gugugaga.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.gugugaga.app.nav.Route
import com.gugugaga.ds.components.PageBackdrops
import com.gugugaga.ds.glass.blurredCopy
import com.gugugaga.ds.theme.LocalWindowDp
import com.gugugaga.ds.theme.UiMode
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.math.max
import kotlin.math.roundToInt













object Atmosphere {

    const val DOWNSCALE = 4


    const val BLUR_DP = 60f


    const val BRIGHTNESS = 0.40f


    const val OVERSCAN = 1.12f





    @Volatile
    var hiddenForTest = false


    fun render(art: ImageBitmap?, sceneW: Int, sceneH: Int, density: Float): ImageBitmap? {
        if (art == null || sceneW <= 0 || sceneH <= 0) return null
        val w = max(16, sceneW / DOWNSCALE)
        val h = max(16, sceneH / DOWNSCALE)
        val k = w / max(1f, sceneW.toFloat())
        val small = draw(w, h) {
            val s = max(w / art.width.toFloat(), h / art.height.toFloat()) * OVERSCAN
            val dw = art.width * s
            val dh = art.height * s
            drawImage(
                art,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(art.width, art.height),
                dstOffset = IntOffset(((w - dw) / 2f).roundToInt(), ((h - dh) / 2f).roundToInt()),
                dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
                colorFilter = ColorFilter.colorMatrix(PageBackdrops.saturateBrightness(1f, BRIGHTNESS)),
                filterQuality = FilterQuality.Medium,
            )
        }
        return blurredCopy(small, BLUR_DP * density * k)
    }


    private fun draw(w: Int, h: Int, block: DrawScope.() -> Unit): ImageBitmap {
        val bmp = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(bmp), Size(w.toFloat(), h.toFloat()), block)
        return bmp
    }
}






@Composable
fun rememberAtmosphere(art: ImageBitmap?): ImageBitmap? {
    val density = LocalDensity.current.density
    val win = LocalWindowDp.current
    val w = (win.width.value * density).roundToInt()
    val h = (win.height.value * density).roundToInt()
    var img by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(art, w, h, density) {
        val a = art
        if (a == null) {
            img = null
            return@LaunchedEffect
        }
        img = withContext(Dispatchers.Default) { Atmosphere.render(a, w, h, density) }
    }
    return img
}






@Stable
class AtmosphereState {
    var art by mutableStateOf<ImageBitmap?>(null)
    var key by mutableStateOf<String?>(null)





    var homeArt by mutableStateOf<ImageBitmap?>(null)
    var homeKey by mutableStateOf<String?>(null)






    var pending by mutableStateOf(false)





    @Volatile
    var rendered: ImageBitmap? = null
}

val LocalAtmosphere = staticCompositionLocalOf { AtmosphereState() }









@Composable
fun UseAtmosphere(art: ImageBitmap?, key: String? = null, pending: Boolean = false, isHome: Boolean = false) {
    val s = LocalAtmosphere.current
    val route = LocalOptionalGraph.current?.nav?.route
    val home = isHome || route is Route.Home
    DisposableEffect(art, key, pending, home) {
        s.art = art
        s.key = key
        s.pending = pending
        if (home && art != null) {
            s.homeArt = art
            s.homeKey = key
        }
        onDispose {

            if (s.art === art) {
                s.art = null
                s.key = null
                s.pending = false
            }
        }
    }
    LaunchedEffect(home, art, key) {
        if (home && art != null) {
            s.homeArt = art
            s.homeKey = key
        }
    }
}


private const val ATMOSPHERE_GRACE_MS = 250L


private const val ATMOSPHERE_PENDING_MAX_MS = 4000L


private const val ATMOSPHERE_FADE_MS = 300


private const val ATMOSPHERE_BLEND_MS = 520



















@Composable
fun AtmosphereLayer(state: AtmosphereState, modifier: Modifier = Modifier, cut: Boolean = false) {
    val route = LocalOptionalGraph.current?.nav?.route
    if (GuguTheme.dimens.mode == UiMode.Tv || (GuguTheme.dimens.isPhone && route is Route.Discover)) return



    if ((GuguTheme.dimens.isPhone || GuguTheme.dimens.mode == UiMode.Desktop) && LocalBackdrop.current.look == WashLook.Page) return
    if (Atmosphere.hiddenForTest) return
    if (cut) {

        return
    }
    val isSubPage = route is Route.History || route is Route.Servers || route is Route.Settings || (GuguTheme.dimens.isPhone && route is Route.Library)
    val activeArt = state.art ?: if (isSubPage) state.homeArt else null
    val activeKey = state.key ?: if (isSubPage && state.art == null) (state.homeKey ?: "home") else null
    val target = rememberAtmosphere(activeArt)
    var current by remember { mutableStateOf(state.rendered) }
    var previous by remember { mutableStateOf<ImageBitmap?>(null) }
    var shownKey by remember { mutableStateOf<String?>(null) }
    val blend = remember { Animatable(1f) }
    val level = remember { Animatable(if (state.rendered != null) 1f else 0f) }
    LaunchedEffect(target, state.pending) {
        if (target != null) {
            if (current == null) {
                current = target


                shownKey = activeKey
                blend.snapTo(1f)
            } else if (target !== current) {
                previous = current
                current = target
                shownKey = activeKey
                blend.snapTo(0f)
                blend.animateTo(1f, tween(ATMOSPHERE_BLEND_MS))
                previous = null
            }
            level.animateTo(1f, tween(ATMOSPHERE_FADE_MS))
            state.rendered = current
        } else if (state.pending) {



            if (previous != null) {
                blend.snapTo(1f)
                previous = null
            }
            if (current != null && level.value < 1f) level.snapTo(1f)

            delay(ATMOSPHERE_PENDING_MAX_MS)
            if (state.pending && state.art == null) {
                delay(ATMOSPHERE_GRACE_MS)
                level.animateTo(0f, tween(ATMOSPHERE_FADE_MS))
                state.rendered = null
                shownKey = null
            }
        } else {
            delay(ATMOSPHERE_GRACE_MS)
            level.animateTo(0f, tween(ATMOSPHERE_FADE_MS))
            state.rendered = null
            shownKey = null
        }
    }
    Box(modifier.testTag("atmosphere")) {

        shownKey?.let { k -> Box(Modifier.size(1.dp).testTag("atmosphere-for-$k")) }

        val visible = level.value > 0.001f

        val p = previous
        if (visible && p != null) {
            Canvas(Modifier.matchParentSize()) {
                if (size.width > 0f && size.height > 0f) drawImage(p, dstSize = size.toIntSize(), alpha = level.value)
            }
        }
        val c = current
        if (visible && c != null) {
            Canvas(Modifier.matchParentSize().testTag("atmosphere-image")) {
                if (size.width > 0f && size.height > 0f) drawImage(c, dstSize = size.toIntSize(), alpha = level.value * blend.value)
            }
        }
    }
}


private fun Size.toIntSize() = IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1))


internal fun atmosphereArtUrls(
    ctx: com.gugugaga.core.UrlContext?,
    item: com.gugugaga.core.BaseItemDto?,
    opts: com.gugugaga.core.ImageUrlOptions = com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Cover),
): List<String> =
    if (ctx == null || item == null) emptyList() else com.gugugaga.app.media.landscapeUrls(ctx, item, opts).take(2)