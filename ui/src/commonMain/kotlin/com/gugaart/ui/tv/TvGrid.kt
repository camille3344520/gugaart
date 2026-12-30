package com.gugaart.ui.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugaart.ui.data.ImageSizing
import com.gugaart.ui.data.Title
import com.gugaart.ui.screens.wall.KeepWallPlace
import com.gugaart.ui.screens.wall.placeAfterSwap
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.data.ImagePriority
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.FocusRegistry
import com.gugugaga.ds.focus.RemoteKey
import com.gugugaga.ds.focus.remoteKeyOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp












internal const val TV_GRID_HANDED = ""


internal class TvGridTail(val key: String, val wide: Boolean, val content: @Composable () -> Unit) {

    var free = false
}






internal fun tvGridDown(at: Int, count: Int, columns: Int, column: Int, more: Boolean, extra: Boolean = false): Int? {
    val next = (at / columns + 1) * columns + column
    val last = if (extra) count else count - 1
    return when {
        next < count || more -> next
        next / columns > last / columns -> null
        else -> last
    }
}


internal fun tvGridUp(at: Int, columns: Int, column: Int): Int? = if (at < columns) null else (at / columns - 1) * columns + column







@Stable
internal class TvGridFocus(
    private val grid: LazyGridState,
    private val registry: FocusRegistry,
    private val scope: CoroutineScope,
    private val keyPrefix: String,
    private val recall: () -> String?,
    private val remember: (String) -> Unit,
) {





    private class Aim(var index: Int, val key: String?, var landed: Boolean = false) {
        var waits = false
        var parked = false
    }


    var hasFocus by mutableStateOf(false)
        private set


    private var titles: List<Title> = emptyList()
    private var columns = 1
    private var head = 0
    private var gap = 0f
    private var rowPx = 1f
    private var tail: TvGridTail? = null
    private var more = false
    private var exit: (() -> String?)? = null
    private var synced = false


    private val version = mutableIntStateOf(0)

    private var aim: Aim? = null
    private var job: Job? = null
    private var waiting = false


    private var asked: String? = null


    private var column = 0
    private var columnAt = -1
    private var columnKey: String? = null

    private var inHeader = false
    private var headerKey: String? = null
    private var headerPx = 0f
    private var onTail = false


    var target: String? = null




    fun card(): String? = recall()?.takeIf { it.startsWith(keyPrefix) }?.removePrefix(keyPrefix)?.takeIf { tail?.key != keyPrefix + it }


    fun sync(more: Boolean) {
        if (this.more == more) return
        this.more = more
        version.intValue++
    }







    fun sync(titles: List<Title>, all: List<Title>, columns: Int, head: Int, gap: Float, rowPx: Float, done: Boolean, tail: TvGridTail?, up: (() -> String?)?) {
        val was = this.titles.takeIf { synced }
        val changed = was !== titles

        val cell = this.tail?.takeIf { !it.wide }?.key
        val end = was?.size ?: 0
        this.titles = titles
        this.head = head
        this.gap = gap
        if (!synced || this.columns != columns) this.rowPx = rowPx
        this.columns = columns
        this.tail = tail
        this.exit = up
        synced = true
        if (onTail && target == null) {

            val new = titles.getOrNull(end)
            target = (new ?: titles.lastOrNull()?.takeIf { done })?.id

            if (new != null && cell != null && columnKey == cell && columnAt == end) keepColumn(end, keyPrefix + new.id, column)
        }
        if (!changed) return
        val old = was ?: all
        card()?.let { id ->
            if (titles.none { it.id == id }) placeAfterSwap(old, old.indexOfFirst { it.id == id }, titles)?.let { remember(keyPrefix + titles[it].id) }
        }
        val a = aim
        if (a?.key != null && a.index >= 0 && a.index != TAIL) {
            if (a.key == cell) {

                if (!a.landed && end < titles.size && columnAt == a.index) {
                    val i = (end / columns * columns + column).coerceAtMost(titles.lastIndex)
                    keepColumn(i, keyAt(i), column)
                    aim = Aim(i, keyAt(i))
                }
            } else {
                val now = indexOf(a.key)
                if (now == null) aim = null else a.index = now
            }
        }
        version.intValue++
    }

    fun focusChanged(has: Boolean) {
        hasFocus = has
        if (!has) asked = null
    }

    fun headerChanged(has: Boolean) {
        inHeader = has
        if (!has || aim?.index == HEADER) return
        aim = Aim(HEADER, null, landed = true)
        run()
    }

    fun tailChanged(has: Boolean) {
        onTail = has
    }


    fun landedOn(key: String?) {
        if (key == null) return
        if (inHeader) headerKey = key
        if (key == asked || inHeader) return
        val index = if (key == tail?.key) tailIndex() else indexOf(key) ?: return
        aim = Aim(index, key, landed = true)
        run()
    }




    fun move(key: RemoteKey, openRail: () -> Unit): Boolean {
        if (!hasFocus) return false
        val pending = aim?.takeIf { it.index != TOP }
        val at = pending?.index ?: focused() ?: return false
        if (at == HEADER) {

            if (pending == null || pending.landed) return false
            return key == RemoteKey.Up
        }
        if (at == TAIL && tail?.free == true && key != RemoteKey.Up) return false
        return when (key) {
            RemoteKey.Down -> down(at)
            RemoteKey.Up -> up(at)
            RemoteKey.Left -> {
                if (at == TAIL || at % columns == 0) {
                    stay()
                    openRail()
                } else go(at - 1)
                true
            }
            RemoteKey.Right -> {
                val last = if (tail?.wide == false) titles.size else titles.lastIndex
                if (at != TAIL && at % columns < columns - 1 && at < last) go(at + 1)
                true
            }
            else -> false
        }
    }


    fun stay() {
        val a = aim ?: return
        if (a.landed && !a.waits) return
        a.waits = false
        if (!a.landed) aim = focused()?.let { Aim(it, keyAt(it), landed = true) }
        run()
    }


    fun toTop() {
        aim = Aim(if (head > 0) HEADER else TOP, null, landed = true)
        run()
    }

    private fun down(at: Int): Boolean {

        if (at == TAIL || at >= titles.size) return true
        val col = columnOf(at)
        val onWide = tail?.takeIf { it.wide && registry.isAttached(it.key) }
        val later = onWide == null && more
        val to = tvGridDown(at, titles.size, columns, col, later, extra = tail?.wide == false)
        when {
            to != null && later && to >= titles.size -> await(at, col)
            to != null -> go(to, col)
            onWide != null -> go(TAIL, col)
        }
        return true
    }

    private fun up(at: Int): Boolean {
        val col = columnOf(at)
        val to = if (at == TAIL && titles.isEmpty()) null else if (at == TAIL) titles.lastIndex / columns * columns + col else tvGridUp(at, columns, col)
        if (to != null) {
            if (titles.isNotEmpty()) go(to.coerceAtMost(titles.lastIndex), col)
            return true
        }
        val out = exit?.invoke()

        val handed = out == TV_GRID_HANDED
        val key = if (handed) null else out ?: headerKey.takeIf { head > 0 }
        if (head == 0) {
            if (!handed && (key == null || !request(key))) {
                stay()
                return false
            }


            aim = Aim(TOP, null, landed = true)
            run()
            return true
        }

        val a = Aim(HEADER, key, landed = key == null)
        aim = a
        land(a)
        run()
        return handed || key != null
    }

    private fun columnOf(at: Int): Int = when {
        columnAt == at && columnKey == keyAt(at) && column < columns -> column
        at == TAIL -> 0
        else -> at % columns
    }

    private fun go(index: Int, col: Int = index % columns) {
        val a = Aim(index, keyAt(index))
        keepColumn(index, a.key, col)
        aim = a
        land(a)
        run()
    }


    private fun await(at: Int, col: Int) {
        keepColumn(at, keyAt(at), col)
        val a = aim?.takeIf { it.index == at } ?: Aim(at, keyAt(at), landed = at == focused()).also {
            aim = it
            land(it)
        }
        if (a.waits) return
        a.waits = true
        run()
    }

    private fun keepColumn(index: Int, key: String?, col: Int) {
        column = col
        columnAt = index
        columnKey = key
    }



    private fun indexOf(key: String?): Int? {
        val id = key?.takeIf { it.startsWith(keyPrefix) }?.removePrefix(keyPrefix) ?: return null
        columnAt.let { if (titles.getOrNull(it)?.id == id) return it }
        return titles.indexOfFirst { it.id == id }.takeIf { it >= 0 }
    }

    private fun tailIndex() = if (tail?.wide == true) TAIL else titles.size

    private fun keyAt(index: Int): String? = when {
        index == TAIL || index == titles.size && tail?.wide == false -> tail?.key
        else -> titles.getOrNull(index)?.let { keyPrefix + it.id }
    }


    private fun focused(): Int? = when {
        inHeader -> HEADER
        onTail -> tailIndex()
        else -> indexOf(registry.lastFocusedKey)
    }


    private fun item(index: Int) = when (index) {
        HEADER, TOP -> 0
        TAIL -> head + titles.size
        else -> head + index
    }

    private fun shown(index: Int) = item(index).let { i -> grid.layoutInfo.visibleItemsInfo.any { it.index == i } }



    private fun request(key: String): Boolean {
        val was = asked
        asked = key
        return registry.request(key).also { if (!it) asked = was }
    }


    private fun land(a: Aim) {
        val key = a.key
        if (a.landed || key == null) return
        if (shown(a.index) && request(key)) {
            a.landed = true
            return
        }
        if (a.index < 0 || a.index == TAIL) return
        val from = (focused() ?: return).takeIf { it in titles.indices } ?: return
        val step = if (a.index > from) -1 else 1
        var row = a.index / columns + step
        while (row != from / columns && (row - from / columns) * step < 0) {
            val i = (row * columns + column).coerceAtMost(titles.lastIndex)
            if (shown(i) && request(keyAt(i)!!)) return
            row += step
        }
    }



    private fun run() {
        if (waiting) {
            waiting = false
            job?.cancel()
            job = null
        }
        val a = aim ?: return
        if (job?.isActive == true) return
        if (settled(a) && !a.waits) {
            aim = null
            return
        }
        job = scope.launch { chase() }
    }


    private fun settled(a: Aim) = a.landed && abs(distance(a)) < 1f


    private fun ready(a: Aim) = (a.index / columns + 1) * columns + columnOf(a.index) < titles.size || !more

    private suspend fun chase() {
        var speed = 0f
        while (true) {
            val a = aim ?: return
            if (a.waits) {
                if (ready(a)) {
                    arrived(a)
                    continue
                }
                if (a.parked || speed == 0f && settled(a)) {
                    waiting = true
                    snapshotFlow { version.intValue }.first { aim !== a || ready(a) }
                    waiting = false
                    continue
                }
            } else if (speed == 0f && settled(a)) {
                aim = null
                return
            }
            speed = try {
                var v = speed
                grid.scroll { v = follow(v) }
                v
            } catch (_: CancellationException) {

                currentCoroutineContext().ensureActive()
                0f
            }
        }
    }


    private fun arrived(a: Aim) {
        a.waits = false
        val from = focused()
        if (from == null || from !in titles.indices) {

            a.landed = true
            return
        }
        val col = columnOf(a.index)
        val to = tvGridDown(a.index, titles.size, columns, col, more = false, extra = tail?.wide == false) ?: return
        if (to / columns > from / columns) go(to, col)
    }





    private suspend fun ScrollScope.follow(start: Float): Float {
        var v = start
        var last = 0L
        var tries = 0
        while (true) {
            val on = withFrameNanos { now ->
                val a = aim ?: return@withFrameNanos false
                if (a.waits && ready(a)) return@withFrameNanos false
                val dt = if (last == 0L) FIRST_FRAME else (now - last) / 1e9f
                last = now
                val left = distance(a)
                var still = false
                if (abs(left) <= 1f && abs(v) < SLOW) {
                    v = 0f
                    still = true
                    if (left != 0f) scrollBy(left)
                } else {
                    val pull = STIFF * left - v
                    val e = exp(-STIFF * dt)
                    val step = left - (left + pull * dt) * e
                    v = (v + STIFF * pull * dt) * e
                    if (abs(scrollBy(step)) < abs(step) / 2) {

                        v = 0f
                        still = true
                    }
                }
                land(a)
                if (still && (a.landed || ++tries > TRIES)) {
                    if (a.waits) a.parked = true else aim = null
                    false
                } else true
            }
            if (!on) return v
        }
    }


    private fun distance(a: Aim): Float {
        val info = grid.layoutInfo
        val items = info.visibleItemsInfo
        if (items.isEmpty()) return 0f
        val cards = items.filter { it.index - head in titles.indices }
        val first = cards.firstOrNull()
        cards.lastOrNull()?.let { l ->
            val rows = (l.index - head) / columns - (first!!.index - head) / columns
            if (rows > 0) rowPx = (l.offset.y - first.offset.y).toFloat() / rows
        }
        if (head > 0) items.first().takeIf { it.index == 0 }?.let { headerPx = it.size.height.toFloat() }
        val at = items.firstOrNull { it.index == item(a.index) }
        fun top(row: Int): Float = when {
            first != null -> first.offset.y + (row - (first.index - head) / columns) * rowPx
            head > 0 && items.first().index == 0 -> items.first().offset.y + headerPx + gap + row * rowPx
            else -> 0f
        }
        return when (a.index) {
            HEADER -> at?.offset?.y?.toFloat() ?: (top(0) - headerPx - gap)
            TOP -> at?.offset?.y?.toFloat() ?: top(0)

            TAIL -> when {
                at == null -> top(titles.lastIndex / columns)
                at.offset.y < 0 -> at.offset.y.toFloat()
                else -> (at.offset.y + at.size.height - info.viewportEndOffset).coerceAtLeast(0).toFloat()
            }
            else -> at?.offset?.y?.toFloat() ?: top(a.index / columns)
        }
    }

    private companion object {
        const val HEADER = -1
        const val TOP = -2
        const val TAIL = Int.MAX_VALUE


        const val STIFF = 38.73f


        const val SLOW = 60f
        const val FIRST_FRAME = 1f / 60f


        const val TRIES = 30
    }
}


@Composable
internal fun rememberTvPosterPx(): IntSize {
    val density = LocalDensity.current
    return remember(density) { with(density) { IntSize(TvKitSpec.POSTER_W.roundToPx(), (TvKitSpec.POSTER_W * 1.5f).roundToPx()) } }
}














@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvGrid(
    titles: List<Title>,
    columns: Int,
    keyPrefix: String,
    tag: String,
    state: LazyGridState = rememberTvWallState(),
    wall: Any? = null,
    all: List<Title> = titles,
    done: Boolean = true,
    more: () -> Boolean = { false },
    header: (@Composable () -> Unit)? = null,
    up: (() -> String?)? = null,
    onNearEnd: (() -> Unit)? = null,
    tail: TvGridTail? = null,
    toTop: Int = 0,
    poster: (Title) -> String? = { it.art.poster },
    start: Dp = TvSpec.LEFT,
    onStart: (() -> Unit)? = null,
    card: @Composable (index: Int, title: Title) -> Unit,
) {
    val g = LocalGraph.current
    val wide = LocalWideNav.current
    val tv = wide.tv
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val head = if (header != null) 1 else 0
    val focus = remember(g, tv, state, keyPrefix) { TvGridFocus(state, g.focus, scope, keyPrefix, { g.focusMemory.recall(tv.entry) }, { g.focusMemory.remember(tv.entry, it) }) }

    KeepWallPlace(titles, listOf(wall, columns), columns, { (state.firstVisibleItemIndex - head).let { if (it < 0) -1 else it / columns } }, focus::card) { state.requestScrollToItem(head + it * columns) }
    val gapPx = with(density) { TvSpec.ROW_GAP.toPx() }
    val rowPx = with(density) { (TvKitSpec.POSTER_H + TvKitSpec.CAPTION_GAP + TvSpec.ROW_GAP).toPx() + (TvKitSpec.CAPTION * 2.6f).toPx() }
    SideEffect { focus.sync(titles, all, columns, head, gapPx, rowPx, done, tail, up) }
    TvGridMore(focus, more)
    LaunchedEffect(focus, toTop) { if (toTop > 0) focus.toTop() }
    LaunchedEffect(focus) { snapshotFlow { if (focus.hasFocus) g.focus.lastFocusedKey else null }.collect(focus::landedOn) }
    LaunchedEffect(titles, done) {
        val id = focus.target ?: return@LaunchedEffect
        repeat(30) {
            if (g.focus.request("$keyPrefix$id")) {
                focus.target = null
                return@LaunchedEffect
            }
            delay(16)
        }
        focus.target = null
    }
    if (onNearEnd != null) {
        val near by rememberUpdatedState(onNearEnd)
        LaunchedEffect(state, titles.size, head) {

            snapshotFlow { (state.layoutInfo.visibleItemsInfo.lastOrNull { it.contentType == POSTER }?.index ?: head) - head }
                .distinctUntilChanged()
                .collect { last -> if (last >= titles.size - columns * 2) near() }
        }
    }

    val box = rememberTvPosterPx()
    val posterOf by rememberUpdatedState(poster)
    LaunchedEffect(state, titles, columns, head, box) {
        snapshotFlow { state.cardRows(head, titles.size, columns) }
            .distinctUntilChanged()
            .collectLatest { rows ->
                if (rows == null) return@collectLatest
                val left = wallPrefetchOrder(rows.first, rows.last, columns, titles.size).toMutableList()
                while (left.isNotEmpty()) {

                    val i = snapshotFlow { left.firstOrNull { posterOf(titles[it]) != null } }.filterNotNull().first()
                    left.remove(i)
                    val u = posterOf(titles[i]) ?: continue
                    g.images.load(ImageSizing.sized(u, box.width, box.height), ImagePriority.Prefetch)?.prepareToDraw()
                }
            }
    }


    val scrolling by remember(state) { derivedStateOf { state.isScrollInProgress } }
    val outer = LocalBringIntoViewSpec.current

    val paper = Guga.colors.paper
    TvRegisterHost(Modifier.fillMaxSize().clipToBounds(), roofed = true) { CompositionLocalProvider(LocalBringIntoViewSpec provides Still) {
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.fillMaxSize().testTag(tag)
                .fadeUnder(state, paper)
                .onFocusChanged { focus.focusChanged(it.hasFocus) }
                .onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && remoteKeyOf(e.key) == RemoteKey.Ok) focus.stay()
                    false
                }
                .onKeyEvent { e ->
                    val key = remoteKeyOf(e.key)
                    if (e.type != KeyEventType.KeyDown || key?.isDirection != true || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) false
                    else focus.move(key) { if (onStart != null) onStart() else wide.openRail(g.focus.lastFocusedPress) }
                }
                .then(if (TvFlipProbe.wallSemantics && !scrolling) Modifier else Modifier.clearAndSetSemantics { }),
            state = state,
            contentPadding = PaddingValues(start = start, end = 1920.dp - start - TvBrowseSpec.wallWidth(columns), top = TvBrowseSpec.WALL_TOP, bottom = TvBrowseSpec.WALL_TAIL),
            horizontalArrangement = Arrangement.spacedBy(TvSpec.POSTER_GAP),
            verticalArrangement = Arrangement.spacedBy(TvSpec.ROW_GAP),
        ) {
            if (header != null) item(key = "tv-grid-head", span = { GridItemSpan(maxLineSpan) }, contentType = "head") {
                CompositionLocalProvider(LocalBringIntoViewSpec provides outer) {
                    Box(Modifier.fullBleed(columns).fadeAway(state).onFocusChanged { focus.headerChanged(it.hasFocus) }) { header() }
                }
            }
            itemsIndexed(titles, key = { _, t -> t.id }, contentType = { _, _ -> POSTER }) { i, t -> card(i, t) }
            if (tail != null) item(key = "end", span = { GridItemSpan(if (tail.wide) maxLineSpan else 1) }, contentType = "end") {
                Box(Modifier.onFocusChanged { focus.tailChanged(it.hasFocus) }) { tail.content() }
            }
        }
    } }
}





@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberTvWallState(): LazyGridState = rememberLazyGridState(remember { LazyLayoutCacheWindow(ahead = WALL_AHEAD, behind = WALL_AHEAD) })


private val WALL_AHEAD = 420.dp

private const val POSTER = "poster"





@Composable
private fun TvGridMore(focus: TvGridFocus, more: () -> Boolean) {
    val now = more()
    SideEffect { focus.sync(now) }
}


@OptIn(ExperimentalFoundationApi::class)
private object Still : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}


private fun Modifier.fullBleed(columns: Int): Modifier = layout { m, c ->
    val left = TvSpec.LEFT.roundToPx()
    val lead = TvBrowseSpec.WALL_TOP.roundToPx()
    val all = c.maxWidth + left + (1920.dp - TvSpec.LEFT - TvBrowseSpec.wallWidth(columns)).roundToPx()
    val p = m.measure(c.copy(minWidth = all, maxWidth = all))

    layout(c.maxWidth, (p.height - lead).coerceAtLeast(1)) { p.place(-left, -lead) }
}


private fun Modifier.fadeUnder(state: LazyGridState, paper: Color): Modifier = drawWithContent {
    drawContent()
    val h = TvBrowseSpec.WALL_FADE.toPx()
    if (state.isScrollInProgress && state.canScrollBackward) drawRect(Brush.verticalGradient(listOf(paper, paper.copy(alpha = 0f)), 0f, h), size = Size(size.width, h))
}


private val HEAD_FADE = 120.dp


private fun Modifier.fadeAway(state: LazyGridState): Modifier = graphicsLayer {
    val items = state.layoutInfo.visibleItemsInfo
    val head = items.firstOrNull()?.takeIf { it.index == 0 }
    alpha = when {
        items.isEmpty() -> 1f
        head == null -> 0f
        else -> {
            val all = head.size.height + TvSpec.ROW_GAP.toPx()
            ((all + head.offset.y) / minOf(HEAD_FADE.toPx(), all / 2)).coerceIn(0f, 1f)
        }
    }
}


internal fun LazyGridState.cardRows(head: Int, count: Int, columns: Int): IntRange? {
    val v = layoutInfo.visibleItemsInfo
    val first = v.firstOrNull { it.index - head in 0 until count } ?: return null
    val last = v.last { it.index - head in 0 until count }
    return (first.index - head) / columns..(last.index - head) / columns
}
