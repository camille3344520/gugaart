package com.gugaart.ui.tv.player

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tvbox.tvLineTop
import com.gugugaga.ds.focus.FocusRegistry
import com.gugugaga.ds.focus.LocalFocusRegistry
import com.gugugaga.ds.focus.LocalFocusZone
import com.gugugaga.ds.focus.fullFocusKey












internal object TvPageSpec {
    val HEAD_H = 64.dp
    val HEAD_RULE = 4.dp
    val ROW_H = 76.dp
    const val ROWS = 12
    val PAD = 18.dp
    val BOX = 18.dp


    val TAIL_W = 220.dp


    val NAME_W = 220.dp
}

internal enum class TvEntryKind {

    Choice,


    Value,


    Action,


    Heading,
}


internal class TvPanelEntry(
    val key: String,
    val kind: TvEntryKind,
    val title: String,
    val value: String? = null,
    val note: String? = null,
    val selected: Boolean = false,

    val less: Boolean = false,
    val more: Boolean = false,
    val step: ((dir: Int) -> Unit)? = null,
    val ok: (() -> Unit)? = null,
) {
    val focusable: Boolean get() = kind != TvEntryKind.Heading
}


internal class TvPanelSheet(val title: String, val english: String, val count: String?, val entries: List<TvPanelEntry>, val home: String? = null, val info: Boolean = false)


@Stable
internal class TvPanelListState {

    var at: String? by mutableStateOf(null)
        private set


    internal var want: String? by mutableStateOf(null)

    internal var sheet: TvPanelSheet? = null
    internal var registry: FocusRegistry? = null
    internal var zone: String? = null
    private var top = 0
    private var last = -1

    private val rows: List<TvPanelEntry> get() = sheet?.entries.orEmpty()


    internal val shown: Int get() = if (rows.size > TvPageSpec.ROWS) TvPageSpec.ROWS - 1 else TvPageSpec.ROWS


    internal fun window(): Int {
        val rows = rows
        if (rows.none { it.key == at && it.focusable }) {
            val near = if (last < 0) null else (last.coerceAtMost(rows.lastIndex) downTo 0).firstOrNull { rows[it].focusable }?.let { rows[it].key }
            val next = near ?: sheet?.home?.takeIf { h -> rows.any { it.key == h && it.focusable } } ?: rows.firstOrNull { it.focusable }?.key
            at = next
            want = next
        }
        val index = rows.indexOfFirst { it.key == at }
        if (last >= 0 && index >= 0) top += index - last
        last = index
        top = tvLineTop(top, index, shown, rows.size)
        return top
    }


    fun move(dir: TvDir) {
        val by = if (dir == TvDir.Up) -1 else if (dir == TvDir.Down) 1 else return
        val rows = rows
        var i = rows.indexOfFirst { it.key == at } + by
        while (i in rows.indices && !rows[i].focusable) i += by
        val e = rows.getOrNull(i) ?: return
        last = i
        go(e.key)
    }


    val current: TvPanelEntry? get() = rows.firstOrNull { it.key == at }


    fun focus() {
        at?.let(::go)
    }

    private fun go(key: String) {
        at = key
        want = if (registry?.request(fullFocusKey(zone, key)) == true) null else key
    }

    internal fun settle(): Boolean {
        val k = want ?: return true
        if (registry?.request(fullFocusKey(zone, k)) != true) return false
        want = null
        return true
    }
}


@Composable
internal fun TvPanelList(sheet: TvPanelSheet, state: TvPanelListState, modifier: Modifier = Modifier, footer: (@Composable () -> Unit)? = null) {
    state.sheet = sheet
    state.registry = LocalFocusRegistry.current
    state.zone = LocalFocusZone.current
    val top = state.window()
    val rows = sheet.entries
    val shown = state.shown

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
    val above = rows.take(top).count { it.focusable }
    Column(modifier.fillMaxWidth().testTag("tv-panel-page")) {
        PageHead(sheet.title, sheet.english, if (above > 0) "上面还有 $above 项" else sheet.count)
        for (i in top until (top + shown).coerceAtMost(rows.size)) {
            val e = rows[i]
            key(e.key) { if (e.kind == TvEntryKind.Heading) EntryHeading(e) else EntryRow(e) }
        }
        val below = rows.drop(top + shown).count { it.focusable }
        if (below > 0) Box(Modifier.fillMaxWidth().height(TvPageSpec.ROW_H).padding(start = TvPageSpec.PAD), contentAlignment = Alignment.CenterStart) {
            BasicText("⌄ 下面还有 $below 项", Modifier.testTag("tv-panel-more"), style = Guga.song(22.sp, color = Guga.colors.dim), maxLines = 1)
        }
        footer?.invoke()
    }
}

@Composable
private fun PageHead(title: String, english: String, count: String?) {
    val colors = Guga.colors
    Column(Modifier.fillMaxWidth().height(TvPageSpec.HEAD_H)) {
        Box(Modifier.fillMaxWidth().height(TvPageSpec.HEAD_RULE).background(colors.ink))
        Row(Modifier.fillMaxWidth().height(60.dp).offset(y = 4.dp).padding(horizontal = TvPageSpec.PAD), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BasicText(title, Modifier.alignByBaseline(), style = Guga.song(34.sp, FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
            BasicText(english, Modifier.alignByBaseline(), style = Guga.numeral(20.sp, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (count != null) BasicText(count, Modifier.alignByBaseline(), style = Guga.note(24.sp, colors.dim), maxLines = 1)
        }
    }
}


internal fun Modifier.panelRule(color: Color): Modifier = drawBehind { drawLine(color, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }

@Composable
private fun EntryHeading(e: TvPanelEntry) {
    val colors = Guga.colors
    Box(Modifier.fillMaxWidth().height(TvPageSpec.ROW_H).panelRule(colors.line).padding(start = TvPageSpec.PAD, end = TvPageSpec.PAD, bottom = 8.dp).testTag("tv-panel-heading"), contentAlignment = Alignment.BottomStart) {
        Row(Modifier.fillMaxWidth()) {
            BasicText(e.title, Modifier.alignByBaseline(), style = Guga.song(24.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.08.em), maxLines = 1)
            if (e.value != null) BasicText(e.value, Modifier.weight(1f).padding(start = 16.dp).alignByBaseline(), style = Guga.note(22.sp, colors.dim).copy(textAlign = androidx.compose.ui.text.style.TextAlign.End), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EntryRow(e: TvPanelEntry) {
    val colors = Guga.colors
    TvBlockFocus(
        e.key, { e.ok?.invoke() }, Modifier.fillMaxWidth().panelRule(colors.line).testTag("tv-panel-entry"),
        label = listOfNotNull(e.title, e.value, e.note).joinToString(" "), kind = TvFocusKind.Row,
    ) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        val quiet = if (focused) ink.copy(alpha = 0.72f) else colors.dim
        Row(
            Modifier.fillMaxWidth().height(TvPageSpec.ROW_H).padding(horizontal = TvPageSpec.PAD).testTag(if (focused) "tv-panel-entry-focused" else "tv-panel-entry-row"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (e.kind == TvEntryKind.Choice) {
                val red = if (focused) GugaColors.SEAL_ON_INK else colors.spot
                Box(Modifier.size(TvPageSpec.BOX).then(if (e.selected) Modifier.background(red) else Modifier.border(2.dp, ink.copy(alpha = 0.6f))))
                Spacer(Modifier.width(TvPageSpec.PAD))
            }

            Column(if (e.kind == TvEntryKind.Value) Modifier.widthIn(max = TvPageSpec.NAME_W) else Modifier.weight(1f)) {
                BasicText(e.title, style = Guga.song(26.sp, FontWeight.SemiBold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (e.note != null) BasicText(e.note, style = Guga.song(22.sp, color = quiet), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (e.kind == TvEntryKind.Value) {

                fun side(on: Boolean) = ink.copy(alpha = if (!focused) 0f else if (on) 1f else 0.22f)
                Row(Modifier.weight(1f).padding(start = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    BasicText("‹", style = Guga.numeral(34.sp, side(e.less)).copy(fontStyle = FontStyle.Normal), maxLines = 1)
                    BasicText(e.value ?: "—", Modifier.weight(1f, fill = false).padding(horizontal = 12.dp), style = Guga.song(25.sp, FontWeight.SemiBold, if (focused) ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText("›", style = Guga.numeral(34.sp, side(e.more)).copy(fontStyle = FontStyle.Normal), maxLines = 1)
                }
            } else if (e.value != null) {
                BasicText(e.value, Modifier.padding(start = 14.dp).widthIn(max = TvPageSpec.TAIL_W), style = Guga.song(22.sp, color = quiet), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
