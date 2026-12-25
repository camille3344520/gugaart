package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvVod
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.LocalTvLane
import com.gugaart.ui.tv.LocalTvRegister
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvKitSpec
import com.gugaart.ui.tv.TvRegisterMark
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.tv
import com.gugaart.ui.tv.tvCardFrame
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.ds.physics.rememberPressState


internal object TvBoxHomeSpec {

    val HEAD_H = 298.dp


    val HEAD_TOP = 18.dp

    val HEAD_GAP = 18.dp
    val WALL_GAP = 34.dp


    val CARD_W = 398.dp
    val CARD_H = 144.dp
    val CARD_GAP = 32.dp
    val POSTER_W = 96.dp


    val MENU_W = 828.dp
    val MENU_H = 108.dp
    val MENU_ICON = 76.dp
}


@Composable
internal fun TvBoxWatchCard(w: TvBoxWatch, title: Title, default: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val tv = LocalWideNav.current.tv
    val register = LocalTvRegister.current
    val lane = LocalTvLane.current
    val card = remember { arrayOfNulls<LayoutCoordinates>(1) }

    val picture = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun hold() { picture[0]?.takeIf { it.isAttached }?.let { tv.focusedPicture = it.boundsInRoot() } }
    val focused = remember(press) { { press.focused } }
    val name = remember(w.name) { tvboxCardText(w.name) }
    val poster = rememberStandInPoster(title.art.poster, w.name, null)
    val box = with(LocalDensity.current) { IntSize(TvBoxHomeSpec.POSTER_W.roundToPx(), TvBoxHomeSpec.CARD_H.roundToPx()) }
    TvFocusable(
        onClick, Modifier.testTag("tvbox-watch"), TvFocusKind.Card, "recent-${w.item}", default, "${title.name}，${tvboxSeenWords(w)}",
        onLongClick = onLongClick, press = press, origin = TransformOrigin(0f, 0.5f),
        onFocus = { hold() }, frame = false, leaf = true,
    ) { _ ->
        TvRegisterMark(press) { card[0] }
        Row(
            Modifier.size(TvBoxHomeSpec.CARD_W, TvBoxHomeSpec.CARD_H)
                .onGloballyPositioned { c ->
                    card[0] = c
                    if (focused()) register?.nudge(c, lane)
                }
                .then(if (register == null) Modifier.tvCardFrame(focused) else Modifier)
                .background(TvBoxCardSpec.CARD),
        ) {
            CoverImage(
                poster,
                Modifier.size(TvBoxHomeSpec.POSTER_W, TvBoxHomeSpec.CARD_H).onGloballyPositioned { c ->
                    picture[0] = c
                    if (focused()) hold()
                },
                Framing(0.5f, 0.5f), knownSize = box, whole = TvBoxCardSpec.WHOLE,
                placeholder = { TvBoxMonogram(name.name, poster, 40.sp) },
            )
            Column(Modifier.fillMaxHeight().weight(1f).padding(start = 18.dp, end = 16.dp, top = 9.dp, bottom = 12.dp)) {
                BasicText(name.name, style = Guga.song(27.sp, FontWeight.Bold, colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val ep = tvboxSeenEpisode(w) ?: name.season
                BasicText(ep.orEmpty(), Modifier.padding(top = 2.dp), style = Guga.song(24.sp, FontWeight.Medium, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                val spot = remember(w) { tvboxWatchSpot(w) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BasicText(spot.at, Modifier.alignByBaseline(), style = if (spot.of != null) Guga.numeral(24.sp, colors.ink) else Guga.song(23.sp, FontWeight.Medium, colors.dim), maxLines = 1)
                    if (spot.of != null) BasicText(spot.of, Modifier.alignByBaseline(), style = Guga.numeral(24.sp, colors.dim), maxLines = 1)
                }
                if (spot.done != null) {
                    val line = colors.line
                    val seal = colors.seal
                    Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(TvKitSpec.PROGRESS).drawBehind {
                        drawRect(line)
                        drawRect(seal, size = Size(size.width * spot.done, size.height))
                    })
                }
            }
        }
    }
}


internal data class TvBoxSpot(val at: String, val of: String?, val done: Float?)


internal fun tvboxWatchSpot(w: TvBoxWatch): TvBoxSpot {
    val all = w.durationMs?.takeIf { it > 0 }
    return when {
        w.done -> TvBoxSpot("看完了", null, null)
        w.positionMs <= START_MS -> TvBoxSpot("还没看", null, null)
        all == null || w.positionMs > all -> TvBoxSpot("看到 ${Rules.clock(w.positionMs)}", null, null)
        else -> TvBoxSpot(Rules.clock(w.positionMs), Rules.clock(all), w.positionMs.toFloat() / all)
    }
}


private const val START_MS = 5_000L


internal fun tvboxMenuList(shown: List<TvVod>): Boolean = shown.isNotEmpty() && shown.all { it.isAction }





@Composable
internal fun TvBoxMenuWall(
    titles: List<Title>,
    remarks: Map<String, String?>,
    default: Boolean,
    up: () -> Boolean,
    modifier: Modifier,
    header: (@Composable () -> Unit)? = null,
    onNearEnd: () -> Unit = {},
    onOpen: (Title) -> Unit,
) {
    val state = rememberLazyGridState()
    val near by rememberUpdatedState(onNearEnd)
    LaunchedEffect(state, titles.size) {
        snapshotFlow { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= titles.size - NEAR_END }.collect { if (it) near() }
    }
    Column(modifier.fillMaxSize()) {
        header?.invoke()
        LazyVerticalGrid(
            GridCells.Fixed(2),
            Modifier.weight(1f).fillMaxWidth().testTag("tvbox-tv-menu"),
            state = state,
            contentPadding = PaddingValues(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = if (header == null) 30.dp else 18.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(titles, key = { _, t -> t.id }) { i, t ->

                val back = if (i >= 2) Modifier else Modifier.onPreviewKeyEvent { e -> e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp && up() }
                TvBoxMenuRow(t, remarks[t.id], back, default && i == 0) { onOpen(t) }
            }
        }
    }
}


private const val NEAR_END = 6


private const val LONG_NAME = 20

@Composable
private fun TvBoxMenuRow(t: Title, state: String?, modifier: Modifier, default: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val icon = with(LocalDensity.current) { TvBoxHomeSpec.MENU_ICON.roundToPx().let { IntSize(it, it) } }
    TvFocusable(onClick, modifier.testTag("tvbox-menu-row"), TvFocusKind.Row, "tvb-${t.id}", default, t.name) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        Row(
            Modifier.size(TvBoxHomeSpec.MENU_W, TvBoxHomeSpec.MENU_H)
                .drawBehind { if (!focused) drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {

            CoverImage(t.art.poster, Modifier.size(TvBoxHomeSpec.MENU_ICON), knownSize = icon, whole = 0f, placeholder = {
                Box(Modifier.fillMaxSize().border(1.5.dp, if (focused) colors.onInk.copy(alpha = 0.4f) else colors.line), contentAlignment = Alignment.Center) {
                    BasicText(remember(t.name) { tvboxMonogram(t.name).take(1) }, style = Guga.song(34.sp, FontWeight.Black, ink.copy(alpha = 0.6f)), maxLines = 1)
                }
            })
            val name = remember(t.name) { tvboxShareName(t.name) }
            if (name.length <= LONG_NAME) BasicText(name, Modifier.weight(1f), style = Guga.song(28.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            else BasicText(name, Modifier.weight(1f), style = Guga.song(24.sp, FontWeight.Medium, ink, lineHeight = 34.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!state.isNullOrBlank()) BasicText(state, style = Guga.song(23.sp, FontWeight.Medium, if (focused) colors.onInk.copy(alpha = 0.75f) else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
