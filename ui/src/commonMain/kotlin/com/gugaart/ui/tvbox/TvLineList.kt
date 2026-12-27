package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.detail.TvDir
import com.gugugaga.ds.focus.FocusRegistry
import com.gugugaga.ds.focus.LocalFocusRegistry
import com.gugugaga.ds.focus.LocalFocusZone
import com.gugugaga.ds.focus.fullFocusKey















internal object TvLineSpec {

    val HEAD_H = 64.dp
    val HEAD_RULE = 4.dp
    val ROW_H = 76.dp


    const val ROWS = 12

    val PAD = 18.dp
    val BOX = 18.dp
}


internal enum class TvLinePage { Main, All, Shares }


private const val PEEK = 1




internal fun tvLineTop(top: Int, index: Int, visible: Int, size: Int): Int {
    val max = (size - visible).coerceAtLeast(0)
    if (index < 0) return top.coerceIn(0, max)
    val peek = if (visible > PEEK * 2) PEEK else 0
    val low = index + peek - visible + 1
    val high = index - peek
    return (if (top < low) low else if (top > high) high else top).coerceIn(0, max)
}


internal fun tvLineNext(rows: List<TvBoxLineRow>, index: Int, step: Int): Int? {
    var i = index + step
    while (i in rows.indices) {
        if (rows[i].focusable) return i
        i += step
    }
    return null
}





internal fun tvLinePin(rows: List<TvBoxLineRow>, top: Int): TvBoxLineRow? {
    if (rows.getOrNull(top)?.kind == TvBoxLineKind.Heading) return null
    for (i in top - 1 downTo 0) if (rows[i].kind == TvBoxLineKind.Heading) return rows[i]
    return null
}


@Stable
internal class TvLineListState {
    var page: TvLinePage by mutableStateOf(TvLinePage.Main)
        private set


    var at: String? by mutableStateOf(null)
        private set


    internal var want: String? by mutableStateOf(null)

    internal var table: TvBoxLineTable = TvBoxLineTable.EMPTY
    internal var registry: FocusRegistry? = null
    internal var zone: String? = null
    internal var visible: Int = TvLineSpec.ROWS
    internal var onExit: (TvDir) -> Boolean = { false }


    internal var hasFocus = false


    private var asked = false


    private var landed = false
    private var top = 0
    private var last = -1
    private var lastRow: TvBoxLineRow? = null

    internal val items: List<TvBoxLineRow>
        get() = when (page) {
            TvLinePage.Main -> table.rows
            TvLinePage.All -> table.all
            TvLinePage.Shares -> table.shares
        }


    internal val shown: Int get() = if (items.size > visible) visible - 1 else visible


    private fun home(rows: List<TvBoxLineRow>): String? =
        (rows.firstOrNull { it.playing && it.focusable } ?: rows.firstOrNull { it.selected && it.focusable } ?: rows.firstOrNull { it.focusable })?.id


    internal fun window(): Int {

        if (page != TvLinePage.Main && items.isEmpty()) {
            page = TvLinePage.Main
            last = -1
        }
        val rows = items
        if (!landed || rows.none { it.id == at }) {

            val like = lastRow?.takeIf { landed && page == TvLinePage.Main }?.let(table::rowLike)?.id
            val near = if (landed && last >= 0) rows.getOrNull(last.coerceAtMost(rows.size - 1))?.takeIf { it.focusable }?.id else null
            val next = like ?: near ?: home(rows)
            if (next != at) {
                if (hasFocus || asked) want = next
                at = next
            }
            if (table.lineCount > 0) landed = true
        }
        asked = rows.isEmpty() && (asked || hasFocus)
        val index = rows.indexOfFirst { it.id == at }
        if (last >= 0 && index >= 0) top += index - last

        last = index
        lastRow = rows.getOrNull(index)
        top = tvLineTop(top, index, shown, rows.size)

        if (index >= 0 && tvLinePin(rows, top) != null) top = top.coerceAtMost(index - 1 - PEEK).coerceAtLeast(0)
        return top
    }


    fun move(dir: TvDir): Boolean = when (dir) {
        TvDir.Up -> step(-1)
        TvDir.Down -> step(1)
        else -> onExit(dir)
    }

    private fun step(by: Int): Boolean {
        val rows = items
        val i = rows.indexOfFirst { it.id == at }
        val j = tvLineNext(rows, i, by) ?: return true
        landed = true
        last = j
        go(rows[j].id)
        return true
    }


    fun back(): Boolean {
        val from = when (page) {
            TvLinePage.Main -> return false
            TvLinePage.All -> TvBoxLineKind.All
            TvLinePage.Shares -> TvBoxLineKind.Shares
        }
        turn(TvLinePage.Main) { rows -> rows.firstOrNull { it.kind == from }?.id }
        return true
    }

    internal fun open(p: TvLinePage) = turn(p) { null }

    private fun turn(p: TvLinePage, row: (List<TvBoxLineRow>) -> String?) {
        page = p
        landed = true
        top = 0
        last = -1
        val id = row(items) ?: home(items) ?: return

        val index = items.indexOfFirst { it.id == id }
        top = index - shown / 2
        last = index
        go(id)
    }


    fun focus(): Boolean {
        if (at == null) window()
        val id = at
        if (id == null) {
            asked = true
            return false
        }
        go(id)
        return true
    }

    private fun go(id: String) {
        at = id
        want = if (registry?.request(fullFocusKey(zone, keyOf(id))) == true) null else id
    }


    internal fun landedOn(id: String) {
        if (want != null || id == at) return
        at = id
        last = items.indexOfFirst { it.id == id }
        landed = true
    }


    internal fun settle(): Boolean {
        val id = want ?: return true
        if (registry?.request(fullFocusKey(zone, keyOf(id))) != true) return false
        want = null
        return true
    }

    companion object {

        fun keyOf(id: String): String = "ln-$id"
    }
}









@Composable
internal fun TvLineList(
    table: TvBoxLineTable,
    onPick: (TvBoxLineKey?) -> Unit,
    modifier: Modifier = Modifier,
    state: TvLineListState = remember { TvLineListState() },
    visibleRows: Int = TvLineSpec.ROWS,
    autoFocus: Boolean = true,
    onExit: (TvDir) -> Boolean = { false },
) {
    val registry = LocalFocusRegistry.current
    state.table = table
    state.registry = registry
    state.zone = LocalFocusZone.current
    state.visible = visibleRows
    state.onExit = onExit
    val top = state.window()
    val rows = state.items
    val shown = state.shown

    TvBack(enabled = state.page != TvLinePage.Main) { state.back() }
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

    val pin = tvLinePin(rows, top)

    val above = rows.take(if (pin != null) top + 1 else top).count { it.focusable }
    val aboveText = if (above > 0) "上方还有 $above 项" else null
    Column(
        modifier.fillMaxWidth().onFocusChanged { state.hasFocus = it.hasFocus }
            .onPreviewKeyEvent { e -> tvDirOf(e)?.let(state::move) ?: false }.testTag("tv-line-list"),
    ) {
        when (state.page) {
            TvLinePage.Main -> LineHead("线路", "LINES", if (table.direct) "${table.lineCount} 条" else aboveText ?: if (table.siteCount > 0) "${table.siteCount} 个站点" else null)
            TvLinePage.All -> LineHead("全部线路", "ALL", "${table.lineCount} 条")
            TvLinePage.Shares -> LineHead("网盘分享", "SHARES", "${table.shares.size} 条")
        }

        for (i in top until (top + shown).coerceAtMost(rows.size)) {
            val r = if (i == top && pin != null) pin else rows[i]
            key(r.id) {
                if (r.kind == TvBoxLineKind.Heading) LineHeading(r, if (i == top) aboveText ?: r.note else r.note) else LineRow(r, { state.landedOn(r.id) }) {
                    when (r.kind) {
                        TvBoxLineKind.All -> state.open(TvLinePage.All)
                        TvBoxLineKind.Shares -> state.open(TvLinePage.Shares)
                        else -> if (!r.missing) onPick(r.key)
                    }
                }
            }
        }
        val below = rows.drop(top + shown).count { it.focusable }
        if (below > 0) Box(Modifier.fillMaxWidth().height(TvLineSpec.ROW_H).padding(start = TvLineSpec.PAD), contentAlignment = Alignment.CenterStart) {
            BasicText("⌄ 下方还有 $below 项", Modifier.testTag("tv-line-more"), style = Guga.song(22.sp, color = Guga.colors.dim), maxLines = 1)
        }
    }
}


internal fun tvDirOf(e: KeyEvent): TvDir? = if (e.type != KeyEventType.KeyDown) null else when (e.key) {
    Key.DirectionLeft -> TvDir.Left
    Key.DirectionRight -> TvDir.Right
    Key.DirectionUp -> TvDir.Up
    Key.DirectionDown -> TvDir.Down
    else -> null
}


@Composable
private fun LineHead(title: String, english: String, count: String?) {
    val colors = Guga.colors
    Column(Modifier.fillMaxWidth().height(TvLineSpec.HEAD_H)) {
        Box(Modifier.fillMaxWidth().height(TvLineSpec.HEAD_RULE).background(colors.ink))

        Row(Modifier.fillMaxWidth().height(60.dp).offset(y = 4.dp).padding(horizontal = TvLineSpec.PAD), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BasicText(title, Modifier.alignByBaseline(), style = Guga.song(34.sp, FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
            BasicText(english, Modifier.alignByBaseline(), style = Guga.numeral(20.sp, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (count != null) BasicText(count, Modifier.alignByBaseline(), style = Guga.note(24.sp, colors.dim), maxLines = 1)
        }
    }
}


@Composable
private fun LineHeading(r: TvBoxLineRow, note: String) {
    val colors = Guga.colors
    Box(Modifier.fillMaxWidth().height(TvLineSpec.ROW_H).bottomRule().padding(bottom = 8.dp).testTag("tv-line-head"), contentAlignment = Alignment.BottomStart) {
        Row(Modifier.fillMaxWidth().padding(horizontal = TvLineSpec.PAD)) {
            BasicText(r.name, Modifier.weight(1f).alignByBaseline(), style = Guga.song(24.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.08.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(note, Modifier.padding(start = 16.dp).alignByBaseline(), style = Guga.note(22.sp, colors.dim), maxLines = 1)
        }
    }
}


@Composable
private fun LineRow(r: TvBoxLineRow, onFocus: () -> Unit, onClick: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(
        onClick,
        Modifier.fillMaxWidth().bottomRule().testTag("tv-line-row"),
        TvFocusKind.Row, TvLineListState.keyOf(r.id),
        label = (listOf(r.name) + r.vias + r.note).filter { it.isNotEmpty() }.joinToString(" "),
        onFocus = onFocus,
    ) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        val red = if (focused) GugaColors.SEAL_ON_INK else colors.spot
        val quiet = when {

            r.dead -> ink
            focused -> ink.copy(alpha = 0.72f)
            else -> colors.dim
        }
        Row(
            Modifier.fillMaxWidth().height(TvLineSpec.ROW_H).padding(horizontal = TvLineSpec.PAD).alpha(if (!r.dead) 1f else if (focused) DEAD_ON_INK else GugaColors.UNAVAILABLE_ALPHA),
            verticalAlignment = Alignment.CenterVertically,
        ) {

            if (!r.kind.choice) Spacer(Modifier.size(TvLineSpec.BOX))
            else Box(Modifier.size(TvLineSpec.BOX).testTag("tv-line-box").then(if (r.selected) Modifier.background(red) else Modifier.border(2.dp, ink.copy(alpha = 0.6f))))
            Spacer(Modifier.width(TvLineSpec.PAD))

            val auto = r.kind == TvBoxLineKind.Auto
            if (auto) BasicText(r.name, style = Guga.song(27.sp, FontWeight.Black, ink), maxLines = 1)

            else Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                BasicText(tvboxNameBesideVia(r.name, r.vias), Modifier.weight(1f, fill = false), style = Guga.song(27.sp, FontWeight.Black, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                ViaTags(r.vias, quiet, red, 19.sp, 30.dp, Modifier.padding(start = 14.dp))
            }
            if (r.note.isNotEmpty()) {
                val style = Guga.song(22.sp, FontWeight.SemiBold, if (r.playing || auto && r.selected) red else quiet)
                if (!auto) BasicText(r.note, Modifier.padding(start = 16.dp), style = style, maxLines = 1, softWrap = false)

                else Row(Modifier.weight(1f).padding(start = 16.dp), horizontalArrangement = Arrangement.End) {
                    val site = r.note.removeSuffix(r.keep).trimEnd()
                    if (site.isNotEmpty()) BasicText(site, Modifier.weight(1f, fill = false).alignByBaseline(), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (r.keep.isNotEmpty()) BasicText(r.keep, Modifier.padding(start = 6.dp).alignByBaseline(), style = style, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}


private const val DEAD_ON_INK = 0.6f

@Composable
internal fun Modifier.bottomRule(): Modifier {
    val line = Guga.colors.line
    return drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
}
