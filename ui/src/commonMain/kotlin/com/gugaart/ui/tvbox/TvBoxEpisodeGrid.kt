package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.detail.TvDetailSpec
import com.gugaart.ui.tv.detail.TvDir
import com.gugugaga.ds.focus.FocusRegistry
import com.gugugaga.ds.focus.LocalFocusRegistry
import com.gugugaga.ds.focus.LocalFocusZone
import com.gugugaga.ds.focus.fullFocusKey















internal object TvEpisodeGridSpec {
    const val COLUMNS = 10
    const val PER = 50


    const val NAMED_COLUMNS = 4
    const val NAMED_PER = 20


    const val NAMED_CHIPS = 8

    val CELL_H = 64.dp
    val GAP_X = 14.dp
    val GAP_Y = 18.dp


    val SEGMENT_GAP = 38.dp


    val MORE_X = 34.dp
}


internal fun tvCellVertical(index: Int, down: Boolean, count: Int, columns: Int, column: Int = index % columns): Int? {
    val row = index / columns + if (down) 1 else -1
    if (row < 0 || row > (count - 1) / columns) return null
    return (row * columns + column).coerceAtMost(count - 1)
}


private val ONLY_NUMBER = Regex("""(?:第|(?:s\d+)?ep?\.?)?\s*(\d+)\s*([集话話期回])?\s*[（(]?(?:完结?|终|大结局)?[）)]?""", RegexOption.IGNORE_CASE)


internal fun tvEpisodesNamed(episodes: List<TvBoxUnifiedEpisode>): Boolean = episodes.any { e ->

    if (tvboxPartOf(e.number) > 0) return@any true
    val m = ONLY_NUMBER.matchEntire(e.label.trim()) ?: return@any true
    val digits = m.groupValues[1]

    digits.toIntOrNull() != e.number || digits.length == 4 && digits[0] == '0' && m.groupValues[2] == "期"
}


internal fun tvEpisodesUnit(episodes: List<TvBoxUnifiedEpisode>): String = when {
    episodes.any { '期' in it.label } -> "期"
    episodes.all { it.label.endsWith('话') } && episodes.isNotEmpty() -> "话"
    else -> "集"
}


private val DATE = Regex("""(?<!\d)((?:19|20)?\d{2})[-./]?(0[1-9]|1[0-2])[-./]?(0[1-9]|[12]\d|3[01])(?!\d)""")

private class EpisodeDate(val year: Int, val month: String, val day: String)

private fun dateOf(label: String): EpisodeDate? = DATE.find(label)?.destructured?.let { (y, m, d) -> EpisodeDate(y.toInt().let { if (it < 100) 2000 + it else it }, m, d) }





internal fun tvSegmentText(first: TvBoxUnifiedEpisode, last: TvBoxUnifiedEpisode, named: Boolean): String {
    if (named) {
        val a = dateOf(first.label)
        val b = dateOf(last.label)
        if (a != null && b != null) return when {
            tvboxPlainNumber(first.number) == tvboxPlainNumber(last.number) -> "${a.year}.${a.month}.${a.day}"

            a.year > b.year -> "${a.month}.${a.day}–${b.month}.${b.day}"
            a.year < b.year -> "${a.year}.${a.month}–${(b.year % 100).toString().padStart(2, '0')}.${b.month}"
            a.month != b.month -> "${a.year}.${a.month}–${b.month}"
            else -> "${a.year}.${a.month}.${a.day}–${b.day}"
        }
    }
    fun written(e: TvBoxUnifiedEpisode): String {
        val n = tvboxPlainNumber(e.number)
        return if (named) DIGITS.findAll(e.label).firstOrNull { it.value.toIntOrNull() == n }?.value ?: "$n" else "$n"
    }
    val from = written(first)
    val to = written(last)
    return if (from == to) from else "$from–$to"
}

private val DIGITS = Regex("""\d+""")


@Stable
internal class TvBoxEpisodeGridState(start: Int? = null) {

    var segment: Int by mutableIntStateOf(0)
        private set


    var at: Int? by mutableStateOf(start)
        private set


    val focused: TvBoxUnifiedEpisode? get() = episodes.getOrNull(indexOf(at))


    var onSegments: Boolean by mutableStateOf(false)
        private set

    internal var want: String? by mutableStateOf(null)

    internal var episodes: List<TvBoxUnifiedEpisode> = emptyList()
    internal var named = false
    internal var registry: FocusRegistry? = null
    internal var zone: String? = null
    internal var wrapLeft = false
    internal var hasFocus = false
    internal var onExit: (TvDir) -> Boolean = { false }

    private var current: Int? = null


    private var following = start == null


    private val lastIn = HashMap<Int, Int>()
    private var column = -1


    private var slot = -1
    private var head: Int? = null

    internal val columns: Int get() = if (named) TvEpisodeGridSpec.NAMED_COLUMNS else TvEpisodeGridSpec.COLUMNS
    internal val chips: Int get() = if (named) TvEpisodeGridSpec.NAMED_CHIPS else TvEpisodeGridSpec.COLUMNS
    internal val per: Int get() = if (named) TvEpisodeGridSpec.NAMED_PER else TvEpisodeGridSpec.PER

    val segments: Int get() = (episodes.size + per - 1) / per


    val range: IntRange get() = segment * per until ((segment + 1) * per).coerceAtMost(episodes.size)

    private fun indexOf(number: Int?): Int = if (number == null) -1 else episodes.indexOfFirst { it.number == number }


    private fun nearest(number: Int?): Int {
        if (number == null || episodes.isEmpty()) return -1
        val at = tvboxOrder(number)
        val i = episodes.indexOfFirst { tvboxOrder(it.number) >= at }
        return when {
            i < 0 -> episodes.lastIndex
            i > 0 && at - tvboxOrder(episodes[i - 1].number) <= tvboxOrder(episodes[i].number) - at -> i - 1
            else -> i
        }
    }





    internal fun sync(now: Int?) {
        current = now
        val was = at
        val i = indexOf(now).takeIf { following && it >= 0 } ?: nearest(was)
        if (i >= 0) at = episodes[i].number
        if (at == now) following = true
        if (i >= 0 && at != was) lastIn[i / per] = episodes[i].number
        var lost = false
        if (onSegments) {
            if (segments <= 1) {

                onSegments = false
                lost = true
            } else {

                val s = nearest(head).coerceAtLeast(0) / per
                if (s != segment) {
                    segment = s
                    if (hasFocus) want = segmentKey(s)
                }
            }
        }
        if (!onSegments) {
            segment = i.coerceAtLeast(0) / per
            val to = if (i < 0) -1 else i % per
            if (to != slot || at != was || lost) {
                column = -1
                if (hasFocus && i >= 0) want = cellKey(episodes[i].number)
            }
            slot = to
        }
        head = episodes.getOrNull(segment * per)?.number
    }


    fun focus(): Boolean {
        val i = listOf(indexOf(at), indexOf(current), episodes.indexOfFirst { !it.missing }, 0).firstOrNull { it in episodes.indices } ?: return false
        go(i)
        return true
    }


    fun move(dir: TvDir): Boolean = if (onSegments) moveSegment(dir) else moveCell(dir)

    private fun moveCell(dir: TvDir): Boolean {
        val i = indexOf(at)
        if (i < 0) return focus()
        val start = segment * per
        val inside = i - start
        val count = range.last - start + 1
        when (dir) {
            TvDir.Up, TvDir.Down -> {
                if (column !in 0 until columns) column = inside % columns
                val to = tvCellVertical(inside, dir == TvDir.Down, count, columns, column)
                if (to != null) {
                    walk(start + to, keepColumn = true)
                    return true
                }
                if (dir == TvDir.Down) return onExit(dir) || true
                if (segments <= 1) return onExit(dir)
                goSegment(segment)
            }
            TvDir.Right -> if (i < episodes.lastIndex) walk(i + 1) else return onExit(dir) || true
            TvDir.Left -> if (i > 0 && (wrapLeft || inside % columns > 0)) walk(i - 1) else return onExit(dir)
        }
        return true
    }

    private fun moveSegment(dir: TvDir): Boolean {
        when (dir) {
            TvDir.Up -> return onExit(dir)
            TvDir.Down -> enter()
            TvDir.Right -> if (segment < segments - 1) goSegment(segment + 1)
            TvDir.Left -> if (segment > 0) goSegment(segment - 1) else return onExit(dir)
        }
        return true
    }


    internal fun enter() {
        walk(listOf(indexOf(lastIn[segment]), indexOf(current)).firstOrNull { it in range } ?: range.first)
    }


    private fun walk(index: Int, keepColumn: Boolean = false) {
        go(index, keepColumn)
        following = at == current
    }

    private fun go(index: Int, keepColumn: Boolean = false) {
        val e = episodes[index]
        if (!keepColumn) column = -1
        onSegments = false
        at = e.number
        segment = index / per
        slot = index % per
        lastIn[segment] = e.number
        ask(cellKey(e.number))
    }

    private fun goSegment(i: Int) {
        onSegments = true
        segment = i
        head = episodes.getOrNull(i * per)?.number
        ask(segmentKey(i))
    }

    private fun ask(key: String) {
        want = if (registry?.request(fullFocusKey(zone, key)) == true) null else key
    }


    internal fun landedOn(index: Int) {
        val e = episodes.getOrNull(index) ?: return
        if (want != null || e.number == at && !onSegments) return
        column = -1
        onSegments = false
        at = e.number
        slot = index % per
        lastIn[segment] = e.number
        following = at == current
    }

    internal fun landedOnSegment(i: Int) {
        if (want != null) return
        onSegments = true
        segment = i
        head = episodes.getOrNull(i * per)?.number
    }

    internal fun settle(): Boolean {
        val k = want ?: return true
        if (registry?.request(fullFocusKey(zone, k)) != true) return false
        want = null
        return true
    }

    companion object {
        fun cellKey(number: Int): String = "ep-$number"
        fun segmentKey(i: Int): String = "seg-$i"
    }
}











@Composable
internal fun TvBoxEpisodeGrid(
    episodes: List<TvBoxUnifiedEpisode>,
    current: Int?,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier,
    needs: Map<Int, String> = emptyMap(),
    state: TvBoxEpisodeGridState = remember { TvBoxEpisodeGridState() },
    autoFocus: Boolean = true,
    wrapLeft: Boolean = false,
    onExit: (TvDir) -> Boolean = { false },
) {
    state.episodes = episodes
    state.named = remember(episodes) { tvEpisodesNamed(episodes) }
    state.registry = LocalFocusRegistry.current
    state.zone = LocalFocusZone.current
    state.wrapLeft = wrapLeft
    state.onExit = onExit
    state.sync(current)
    if (episodes.isEmpty()) return

    LaunchedEffect(state) { if (autoFocus) state.focus() }
    DisposableEffect(state) { onDispose { state.hasFocus = false } }

    val want = state.want
    if (want != null) {
        SideEffect { state.settle() }
        LaunchedEffect(want) {
            repeat(40) {
                if (state.settle()) return@LaunchedEffect
                withFrameNanos { }
            }
        }
    }

    val columns = state.columns
    val segments = state.segments
    val range = state.range
    Column(
        modifier.fillMaxWidth().onFocusChanged { state.hasFocus = it.hasFocus }
            .onPreviewKeyEvent { e -> tvDirOf(e)?.let(state::move) ?: false }.testTag("tv-ep-grid"),
    ) {
        if (segments > 1) {

            val chips = state.chips
            val first = if (segments <= chips) 0 else (state.segment - 1).coerceIn(0, segments - chips)
            Box(contentAlignment = Alignment.CenterStart) {
                SlotLayout(chips, TvDetailSpec.CHIP_H, 0.dp, oneRow = true) {
                    for (i in first until (first + chips + 1).coerceAtMost(segments)) key(i) {
                        val from = i * state.per
                        val to = (from + state.per).coerceAtMost(episodes.size) - 1
                        val text = tvSegmentText(episodes[from], episodes[to], state.named)
                        SegmentChip(i, text, selected = i == state.segment, onFocus = { state.landedOnSegment(i) }) { state.enter() }
                    }
                }
                if (first > 0) BasicText("‹", Modifier.offset(x = -TvEpisodeGridSpec.MORE_X).testTag("tv-ep-more"), style = Guga.numeral(38.sp, Guga.colors.dim), maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.height(TvEpisodeGridSpec.SEGMENT_GAP))
        }
        SlotLayout(columns, TvEpisodeGridSpec.CELL_H, TvEpisodeGridSpec.GAP_Y) {

            for (slot in 0..(range.last - range.first)) key(slot) {
                val index = range.first + slot
                val e = episodes[index]
                EpisodeCell(e, state.named, e.number == current, needs[e.number], onFocus = { state.landedOn(index) }) { if (!e.missing) onPlay(e.number) }
            }
        }
    }
}


@Composable
private fun SlotLayout(columns: Int, cellHeight: Dp, gapY: Dp, oneRow: Boolean = false, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = TvEpisodeGridSpec.GAP_X.roundToPx()
        val step = (constraints.maxWidth + gap).toFloat() / columns
        val h = cellHeight.roundToPx()
        val stepY = h + gapY.roundToPx()
        fun x(column: Int): Int = (column * step + 0.5f).toInt()
        val placed = measurables.mapIndexed { i, m ->
            val c = if (oneRow) i else i % columns
            m.measure(Constraints.fixed(x(c + 1) - x(c) - gap, h))
        }
        val rows = if (oneRow) 1 else (measurables.size + columns - 1) / columns
        layout(constraints.maxWidth, if (rows == 0) 0 else rows * stepY - (stepY - h)) {
            placed.forEachIndexed { i, p -> if (oneRow) p.place(x(i), 0) else p.place(x(i % columns), i / columns * stepY) }
        }
    }
}

@Composable
private fun SegmentChip(i: Int, text: String, selected: Boolean, onFocus: () -> Unit, onClick: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(onClick, Modifier.testTag("tv-ep-seg"), TvFocusKind.Chip, TvBoxEpisodeGridState.segmentKey(i), label = text, onFocus = onFocus) { focused ->
        Box(
            Modifier.fillMaxSize().then(if (focused) Modifier else Modifier.border(if (selected) 2.dp else 1.dp, if (selected) colors.spot else colors.line)),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(text, style = Guga.numeral(25.sp, if (focused) colors.onInk else if (selected) colors.spot else colors.dim), maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun EpisodeCell(e: TvBoxUnifiedEpisode, named: Boolean, now: Boolean, needs: String?, onFocus: () -> Unit, onClick: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(
        onClick, Modifier.testTag("tv-ep-cell"), TvFocusKind.Chip, TvBoxEpisodeGridState.cellKey(e.number),
        label = listOfNotNull(e.label, "暂无资源".takeIf { e.missing }, needs?.let { "需登录$it" }).joinToString(" "), onFocus = onFocus,
    ) { focused ->
        val ink = when {
            focused -> if (e.missing) colors.onInk.copy(alpha = 0.55f) else colors.onInk
            e.missing -> colors.ink.copy(alpha = GugaColors.UNAVAILABLE_ALPHA)
            now -> colors.spot
            else -> colors.ink
        }
        val frame = when {
            focused -> Modifier
            e.missing -> Modifier.border(1.dp, colors.line.copy(alpha = 0.10f))
            now -> Modifier.border(2.dp, colors.spot)
            else -> Modifier.border(1.5.dp, colors.ink.copy(alpha = 0.3f))
        }
        Row(
            Modifier.fillMaxSize().then(frame).padding(horizontal = if (named) 18.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(if (named) 12.dp else 8.dp, if (named) Alignment.Start else Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (now) Box(Modifier.size(10.dp).background(if (focused) GugaColors.SEAL_ON_INK else colors.spot))
            if (named) {
                BasicText(e.label, Modifier.weight(1f), style = Guga.song(24.sp, FontWeight.SemiBold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                BasicText("${e.number}", style = Guga.numeral(30.sp, ink), maxLines = 1, softWrap = false)
            }
            if (needs != null) BasicText(needs, style = Guga.song(20.sp, FontWeight.SemiBold, if (focused) colors.onInk.copy(alpha = 0.72f) else colors.dim), maxLines = 1, softWrap = false)
        }
    }
}
