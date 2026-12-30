package com.gugaart.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.data.ImagePriority
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.ceil
import kotlin.math.floor










enum class PictureTurn {

    First,


    Now,


    Soon,


    Later,
}






val LocalPictureTurn = staticCompositionLocalOf<() -> PictureTurn> { { PictureTurn.Now } }


val FirstPicture: () -> PictureTurn = { PictureTurn.First }


fun rowTurn(top: Float, height: Float, port: Float): PictureTurn = when {
    port <= 0f || top.isNaN() -> PictureTurn.Later
    top < port && top + height > 0f -> PictureTurn.Now
    top >= port && top < port * 2 -> PictureTurn.Soon
    else -> PictureTurn.Later
}


fun cardTurn(row: PictureTurn, index: Int, on: IntRange?, ahead: Int): PictureTurn = when {
    on == null || row == PictureTurn.Later -> PictureTurn.Later
    index in on -> row
    row <= PictureTurn.Now && index > on.last && index <= on.last + ahead -> PictureTurn.Soon
    else -> PictureTurn.Later
}


fun cardsOnScreen(at: Float, port: Float, lead: Float, card: Float, step: Float): IntRange? {
    if (port <= 0f || step <= 0f) return null
    val first = floor((at - lead - card) / step).toInt() + 1
    val last = ceil((at + port - lead) / step).toInt() - 1
    return if (last < 0) null else first.coerceAtLeast(0)..last
}


@Stable
class PictureRow internal constructor(private val page: ScrollState, private val ahead: Int, private val above: Float = 0f, private val on: () -> IntRange?) {
    private var top by mutableFloatStateOf(Float.NaN)
    private var height by mutableFloatStateOf(0f)

    fun turnOf(index: Int): PictureTurn = cardTurn(rowTurn(top - page.value, height, page.viewportSize.toFloat()), index, on(), ahead)

    internal fun placed(at: Float, tall: Int) {
        top = at + above
        height = tall - above
    }

    internal val scrolled: Int get() = page.value
}


@Composable
fun rememberPictureRow(page: ScrollState, rail: ScrollState, card: Dp, gap: Dp, lead: Dp): PictureRow {
    val density = LocalDensity.current
    return remember(page, rail, card, gap, lead, density) {
        val (c, g, l) = with(density) { Triple(card.toPx(), gap.toPx(), lead.toPx()) }
        PictureRow(page, AHEAD) { cardsOnScreen(rail.value.toFloat(), rail.viewportSize.toFloat(), l, c, c + g) }
    }
}


@Composable
fun rememberPictureRow(page: ScrollState, shown: Int, above: Dp = 0.dp, first: () -> Int): PictureRow {
    val density = LocalDensity.current
    return remember(page, shown, above, density) {
        PictureRow(page, TV_AHEAD, with(density) { above.toPx() }) { first().let { (it - 1).coerceAtLeast(0)..it + shown } }
    }
}


fun Modifier.pictureRow(row: PictureRow, direct: Boolean = true): Modifier = onPlaced {
    row.placed(if (direct) it.positionInParent().y else it.positionInRoot().y + row.scrolled, it.size.height)
}





@Composable
fun PictureLine(page: ScrollState, content: @Composable () -> Unit) {
    val row = remember(page) { PictureRow(page, 0) { 0..0 } }
    Box(Modifier.fillMaxWidth().pictureRow(row, direct = false), propagateMinConstraints = true) { PictureSlot(row, 0, content) }
}


@Composable
fun PictureSlot(row: PictureRow?, index: Int, content: @Composable () -> Unit) {
    if (row == null) return content()
    val turn = remember(row, index) { { row.turnOf(index) } }
    CompositionLocalProvider(LocalPictureTurn provides turn, content = content)
}


@Stable
internal class PictureAsk(open: Boolean, val first: Boolean) {
    var open by mutableStateOf(open)


    var seen by mutableStateOf(false)

    val now: Boolean get() = open || seen





    var got: ImageBitmap? = null
}




@Composable
internal fun rememberPictureAsk(url: String?): PictureAsk {
    val turn = LocalPictureTurn.current
    val loader = LocalGraph.current.images
    val ask = remember(url, turn) {
        val at = Snapshot.withoutReadObservation { turn() }
        PictureAsk(at <= PictureTurn.Now || url == null || loader.peek(url) != null, at == PictureTurn.First)
    }
    val tv = Guga.uiMode == UiMode.Tv

    if (!ask.open && url != null) LaunchedEffect(ask) {
        launch { snapshotFlow { turn() <= PictureTurn.Now }.collect { ask.seen = it } }

        snapshotFlow { turn() == PictureTurn.Later }.collectLatest { later ->
            if (later) return@collectLatest
            delay(SOON_AFTER_MS)
            (if (tv) tvSoon else soon).withPermit { if (loader.load(url, ImagePriority.Prefetch) != null) ask.open = true }
        }
    }
    return ask
}


private const val SOON_AFTER_MS = 300L


private const val AHEAD = 3
private const val TV_AHEAD = 2


private val soon = Semaphore(3)
private val tvSoon = Semaphore(2)
