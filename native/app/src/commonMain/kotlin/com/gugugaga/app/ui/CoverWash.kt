package com.gugugaga.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.data.rememberQuery
import com.gugugaga.app.model.coverUrl
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ItemFields
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.ds.components.PageBackdrops
import com.gugugaga.ds.glass.blurredCopy
import com.gugugaga.ds.theme.GuguColors
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.ThemeName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

















enum class WashSource(val key: String) { Home("home"), Recent("recent"), None("none") }


class PageWashPick<T>(val image: T?, val source: WashSource)







fun <T> pickPageWash(home: T?, recent: T?): PageWashPick<T> = when {
    home != null -> PageWashPick(home, WashSource.Home)
    recent != null -> PageWashPick(recent, WashSource.Recent)
    else -> PageWashPick(null, WashSource.None)
}


enum class WashLook { Hero, Page }


internal const val PAGE_WASH_DIM_UNTIL = 0.30f
internal const val PAGE_WASH_PAGE_COLOUR_AT = 0.95f


internal const val PAGE_WASH_DIM_ALPHA = 0.58f


internal const val PAGE_WASH_BLUR_DP = 40f







fun renderPageWash(cover: ImageBitmap?, bg: Color, bg2: Color, scene: IntSize, density: Float): ImageBitmap {
    val w = max(16, scene.width / PageBackdrops.WASH_DOWNSCALE)
    val h = max(16, scene.height / PageBackdrops.WASH_DOWNSCALE)
    val k = w / max(1f, scene.width.toFloat())

    val art = if (cover == null || cover.width <= 0 || cover.height <= 0) null else PageBackdrops.draw(w, h) {
        drawRect(Brush.verticalGradient(listOf(bg2, bg)))
        val s = max(w / cover.width.toFloat(), h / cover.height.toFloat()) * 1.15f
        val dw = cover.width * s
        val dh = cover.height * s
        drawImage(
            cover, srcOffset = IntOffset.Zero, srcSize = IntSize(cover.width, cover.height),
            dstOffset = IntOffset(((w - dw) / 2f).roundToInt(), ((h - dh) / 2f).roundToInt()), dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
    }
    val blurred = art?.let { blurredCopy(it, PAGE_WASH_BLUR_DP * density * k) }
    return PageBackdrops.draw(w, h) {
        if (blurred == null) {
            drawRect(Brush.verticalGradient(listOf(bg2, bg)))
        } else {
            drawImage(blurred)
            val dim = Color(8, 8, 10).copy(alpha = PAGE_WASH_DIM_ALPHA)
            drawRect(Brush.verticalGradient(0f to dim, PAGE_WASH_DIM_UNTIL to dim, PAGE_WASH_PAGE_COLOUR_AT to bg, 1f to bg))
        }
    }
}






@Composable
fun rememberAppBackdrop(state: BackdropState, scene: IntSize): ImageBitmap {
    val colors = GuguTheme.colors
    val density = LocalDensity.current.density
    val rem = GuguTheme.dimens.rem.value
    val theme = colors.theme
    val cover = state.cover
    val look = state.look
    if (scene.width <= 0) return remember(colors.bg) { PageBackdrops.solid(colors.bg) }
    var rendered by remember { mutableStateOf<Pair<ThemeName, ImageBitmap>?>(null) }
    LaunchedEffect(cover, look, theme, scene, density) {
        val target = GuguColors.of(theme)
        val bmp = withContext(Dispatchers.Default) {
            if (look == WashLook.Page) renderPageWash(cover, target.bg, target.bg2, scene, density)
            else PageBackdrops.wash(cover, target.copy(), scene, density, rem)
        }
        rendered = theme to bmp


        if (look == WashLook.Page) state.wash = bmp
    }

    return rendered?.takeIf { it.first == theme }?.second ?: remember(colors.bg) { PageBackdrops.solid(colors.bg) }
}







@Composable
fun PageWashLayer(state: BackdropState, modifier: Modifier = Modifier) {
    val wash = state.wash
    if (state.look != WashLook.Page || wash == null) return
    Box(modifier.testTag("page-wash")) {

        Box(Modifier.size(1.dp).testTag("page-wash-for-${state.washSource.key}"))
        Canvas(Modifier.matchParentSize()) {
            if (size.width > 0f && size.height > 0f) drawImage(wash, dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)))
        }
    }
}


@Composable
fun rememberRecentCoverUrl(enabled: Boolean = true): String? {
    val session = rememberSession() ?: return null
    val ctx = session.client.urlContext

    val recent = rememberQuery<List<BaseItemDto>>(if (enabled) "recent-cover|${session.identity}" else null, staleMs = 10 * 60_000L) {
        session.client.getItems(
            LibraryQuery(
                recursive = true, includeItemTypes = listOf("Movie", "Episode"), sortBy = listOf("DatePlayed"), sortOrder = "Descending", limit = 4,
            ),
            ItemsRequestOptions(fields = ItemFields.card, enableUserData = false),
        ).items
    }
    return recent.data?.firstNotNullOfOrNull { coverUrl(ctx, it) }
}








@Composable
fun UsePageWash() {
    val state = LocalBackdrop.current

    val recent = rememberImage(rememberRecentCoverUrl(enabled = state.homeCover == null), keepPrevious = true)
    val pick = pickPageWash(state.homeCover, recent)
    LaunchedEffect(pick.image) {
        state.look = WashLook.Page
        if (pick.image != null) {
            state.cover = pick.image
            state.washSource = pick.source
        } else if (state.cover == null) {
            state.washSource = WashSource.None
        }
    }
}
