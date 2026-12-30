package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvFilter
import com.gugaart.tvbox.TvFilterOption
import com.gugaart.ui.components.CHIP_SIDE
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.chipStyle
import com.gugaart.ui.presswork.railMelt
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvButton
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvModal
import com.gugaart.ui.tv.TvScrollColumn
import com.gugaart.ui.tv.TvServerSpec
import com.gugaart.ui.tv.TvSidePanel
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.tvTrap
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.FocusZoneScope
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.delay












internal class TvBoxFilterGroup(val key: String, val name: String, val options: List<TvFilterOption>, val default: String) {
    val isArea: Boolean get() = tvboxIsAreaFilter(key, name)


    fun current(choice: Map<String, String>): TvFilterOption = (choice[key] ?: default).let { v -> options.firstOrNull { it.value == v } } ?: options.first()

    fun chosen(choice: Map<String, String>): Boolean = choice[key].let { it != null && it != default }
}

private val SORT_KEYS = setOf("by", "sort", "order", "orderby", "sortby", "order_by", "sort_by")
private val SORT_NAME = Regex("排序|顺序")
private val ALL_NAMES = setOf("全部", "不限", "所有")
private const val ALL = "全部"






internal fun tvboxFilterGroups(filters: List<TvFilter>?): List<TvBoxFilterGroup> = filters.orEmpty().distinctBy { it.key }.mapNotNull { f ->
    val name = f.name.trim().ifEmpty { f.key }
    val given = f.options.map { o -> TvFilterOption(o.name.trim().ifEmpty { o.value.trim().ifEmpty { ALL } }, if (o.value.isBlank()) "" else o.value) }.distinctBy { it.value }
    val first = given.firstOrNull() ?: return@mapNotNull null
    val sort = f.key.lowercase() in SORT_KEYS || SORT_NAME.containsMatchIn(name)
    val own = given.firstOrNull { it.value.isEmpty() } ?: first.takeIf { sort || it.name in ALL_NAMES }
    val options = if (own != null) given else listOf(TvFilterOption(ALL, "")) + given
    if (options.size < 2) null else TvBoxFilterGroup(f.key, name, options, own?.value.orEmpty())
}


internal fun tvboxFilterChoice(groups: List<TvBoxFilterGroup>, saved: Map<String, String>): Map<String, String> = buildMap {
    for (g in groups) saved[g.key]?.takeIf { v -> v.isNotEmpty() && g.options.any { it.value == v } }?.let { put(g.key, it) }
}


internal fun tvboxFilterCount(groups: List<TvBoxFilterGroup>, choice: Map<String, String>): Int = groups.count { it.chosen(choice) }


internal fun tvboxOwnArea(groups: List<TvBoxFilterGroup>, choice: Map<String, String>): Boolean = groups.any { it.isArea && it.chosen(choice) }


internal fun tvboxFilterWords(groups: List<TvBoxFilterGroup>, choice: Map<String, String>): String = groups.filter { it.chosen(choice) }.joinToString(" · ") { it.name + " " + it.current(choice).name }




internal fun tvboxNoMatchLine(groups: List<TvBoxFilterGroup>, choice: Map<String, String>, other: TvBoxRegion?): String =
    if (other != null) "可在上方切换到${other.label}" else tvboxFilterWords(groups, choice)


internal fun Map<String, String>.picking(g: TvBoxFilterGroup, value: String): Map<String, String> = if (value.isEmpty()) this - g.key else this + (g.key to value)

private const val PAIRS = "\u0004"
private const val EQUALS = "\u0005"


internal fun tvboxFilterText(choice: Map<String, String>): String = choice.entries.sortedBy { it.key }.joinToString(PAIRS) { it.key + EQUALS + it.value }

internal fun tvboxFilterOf(text: String?): Map<String, String> =
    if (text.isNullOrEmpty()) emptyMap() else text.split(PAIRS).filter { EQUALS in it }.associate { it.substringBefore(EQUALS) to it.substringAfter(EQUALS) }


internal class TvBoxFilterPicks(private val state: MutableState<Map<String, String>>) {
    operator fun get(site: String, tid: String): Map<String, String> = tvboxFilterOf(state.value[slot(site, tid)])

    fun set(site: String, tid: String, choice: Map<String, String>) {
        state.value = slot(site, tid).let { if (choice.isEmpty()) state.value - it else state.value + (it to tvboxFilterText(choice)) }
    }

    private fun slot(site: String, tid: String) = site + "\u0001" + tid
}

@Composable
internal fun rememberTvBoxFilterPicks(): TvBoxFilterPicks {
    val state = rememberSaveable(stateSaver = PICKS_SAVER) { mutableStateOf(emptyMap()) }
    return remember(state) { TvBoxFilterPicks(state) }
}

private val PICKS_SAVER = Saver<Map<String, String>, ArrayList<String>>(
    save = { m -> ArrayList(m.flatMap { listOf(it.key, it.value) }) },
    restore = { l -> l.chunked(2).associate { it[0] to it[1] } },
)


private fun filterWord(count: Int) = if (count > 0) "筛选 · $count" else "筛选"



internal object TvFilterSpec {

    val ROW_H = 72.dp
    val ROW_PAD = 16.dp


    val VALUE_MAX = 230.dp


    val HEAD_GAP = 24.dp


    val GRID_W = 1920.dp - com.gugaart.ui.tv.detail.TvDetailSpec.SIDE_LEFT - TvServerSpec.PAD - TvSpec.RIGHT
    val CELL_H = 52.dp
    val CELL_GAP = 12.dp
    val CELL_PAD = 10.dp


    const val FIRST = 24
}

internal const val TV_FILTER_KEY = "site-filter"





@Composable
internal fun TvFilterChip(count: Int, live: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    @Composable
    fun face(ink: Color, line: Color?) {
        Box(Modifier.then(if (line != null) Modifier.border(1.5.dp, line) else Modifier).height(TvFilterSpec.CELL_H).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            BasicText(filterWord(2), Modifier.alpha(0f).clearAndSetSemantics { }, style = Guga.song(23.sp, FontWeight.SemiBold), maxLines = 1)
            BasicText(filterWord(count), style = Guga.song(23.sp, FontWeight.SemiBold, ink), maxLines = 1)
        }
    }
    if (!live) Box(Modifier.testTag("tv-filter-off")) { face(colors.ink.copy(alpha = GugaColors.UNAVAILABLE_ALPHA), colors.line) }
    else TvFocusable(onClick, Modifier.testTag(if (count > 0) "tv-filter-on" else "tv-filter"), TvFocusKind.Chip, TV_FILTER_KEY, false, filterWord(count)) { focused ->
        face(if (focused) colors.onInk else if (count > 0) colors.spot else colors.ink, if (focused) null else if (count > 0) colors.spot else colors.faint)
    }
}


internal fun tvboxFilterColumns(options: List<TvFilterOption>): Int {
    val widest = options.maxOfOrNull { o -> o.name.sumOf { c -> if (c.code < 0x2E80) 0.58 else 1.0 } } ?: 0.0
    return if (widest <= 3.0) 4 else if (widest <= 5.0) 3 else if (widest <= 8.5) 2 else 1
}





@Composable
internal fun BoxScope.TvBoxFilterPanel(
    open: Boolean, category: String, groups: List<TvBoxFilterGroup>, choice: Map<String, String>,
    onPick: (TvBoxFilterGroup, String) -> Unit, onClear: () -> Unit, onClose: () -> Unit,
) {
    if (open) {
        TvModal()
        TvBack { onClose() }
    }
    TvSidePanel(open, scrim = true) {
        val g = LocalGraph.current

        var opened by remember { mutableStateOf(groups.singleOrNull()?.key) }

        var whole by remember { mutableStateOf(groups.singleOrNull()?.takeIf { it.options.indexOf(it.current(choice)) >= TvFilterSpec.FIRST }?.key) }

        var goal by remember { mutableStateOf<String?>(null) }
        fun full(key: String) = "$TV_SITES_ZONE/$key"
        fun row(x: TvBoxFilterGroup) = "g-${x.key}"
        fun cell(x: TvBoxFilterGroup, o: TvFilterOption) = "o-${x.key}-${o.value}"
        fun more(x: TvBoxFilterGroup) = "m-${x.key}"
        fun shown(x: TvBoxFilterGroup) = if (x.options.size <= TvFilterSpec.FIRST || whole == x.key) x.options else x.options.take(TvFilterSpec.FIRST)
        fun cells(x: TvBoxFilterGroup): List<List<TvFilterOption?>> {
            val list = shown(x)
            return (if (list.size < x.options.size) list + null else list).chunked(tvboxFilterColumns(x.options))
        }
        fun toggle(x: TvBoxFilterGroup) {
            if (opened == x.key) {
                opened = null
                return
            }
            val now = x.current(choice)
            whole = x.key.takeIf { x.options.indexOf(now) >= TvFilterSpec.FIRST }
            opened = x.key
            goal = full(cell(x, now))
        }

        val any = tvboxFilterCount(groups, choice) > 0

        val stops: List<List<String>> = buildList {
            for (x in groups) {
                add(listOf(full(row(x))))
                if (opened == x.key) for (line in cells(x)) add(line.map { o -> full(if (o == null) more(x) else cell(x, o)) })
            }
            if (any) add(listOf(full(CLEAR)))
        }

        LaunchedEffect(Unit) {
            val first = groups.firstOrNull()?.let { if (opened == it.key) full(cell(it, it.current(choice))) else full(row(it)) } ?: full(CLEAR)
            var steady = 0
            repeat(80) {
                if (g.focus.lastFocusedKey?.startsWith("$TV_SITES_ZONE/") == true) {
                    if (++steady >= 4) return@LaunchedEffect
                } else {
                    steady = 0
                    g.focus.request(first)
                }
                delay(16)
            }
        }
        LaunchedEffect(goal) {
            val to = goal ?: return@LaunchedEffect
            repeat(12) {
                if (g.focus.request(to)) {
                    goal = null
                    return@LaunchedEffect
                }
                withFrameNanos { }
            }
            goal = null
        }
        FocusZoneScope(TV_SITES_ZONE) {
            Column(
                Modifier
                    .fillMaxSize()
                    .tvTrap(TV_SITES_ZONE) { open }
                    .onPreviewKeyEvent { e ->
                        val at = g.focus.lastFocusedKey
                        val line = stops.indexOfFirst { at in it }
                        if (line < 0) return@onPreviewKeyEvent false
                        val col = stops[line].indexOf(at)
                        fun down(): String? {
                            val x = groups.firstOrNull { full(row(it)) == at && opened == it.key }

                            val now = x?.let { full(cell(it, it.current(choice))) }?.takeIf { k -> stops.any { k in it } }
                            return now ?: stops.getOrNull(line + 1)?.let { it[col.coerceAtMost(it.lastIndex)] }
                        }
                        val to: String? = when (e.key) {
                            Key.DirectionLeft -> stops[line].getOrNull(col - 1)
                            Key.DirectionRight -> stops[line].getOrNull(col + 1)
                            Key.DirectionUp -> stops.getOrNull(line - 1)?.let { it[col.coerceAtMost(it.lastIndex)] }
                            Key.DirectionDown -> down()
                            else -> return@onPreviewKeyEvent false
                        }
                        if (e.type == KeyEventType.KeyDown) {
                            if (to != null) g.focus.request(to) else if (e.key == Key.DirectionLeft) onClose()
                        }
                        true
                    }
                    .padding(start = TvServerSpec.PAD, end = TvSpec.RIGHT, top = 76.dp, bottom = 40.dp)
                    .testTag("tvbox-filter-panel"),
            ) {
                TvSecHead("筛选", trailing = category)
                TvScrollColumn(Modifier.weight(1f).fillMaxWidth().padding(top = TvFilterSpec.HEAD_GAP)) {
                    for (x in groups) key(x.key) {
                        val on = opened == x.key
                        FilterRow(row(x), x.name, x.current(choice).name, x.chosen(choice), on) { toggle(x) }
                        if (on) Column(Modifier.padding(top = 16.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(TvFilterSpec.CELL_GAP)) {
                            val columns = tvboxFilterColumns(x.options)
                            val width = (TvFilterSpec.GRID_W - TvFilterSpec.CELL_GAP * (columns - 1)) / columns
                            for (line in cells(x)) Row(horizontalArrangement = Arrangement.spacedBy(TvFilterSpec.CELL_GAP)) {
                                for (o in line) key(o?.value ?: MORE) {
                                    if (o == null) FilterCell(MORE, false, more(x), Modifier.width(width)) {
                                        whole = x.key
                                        goal = full(cell(x, x.options[TvFilterSpec.FIRST]))
                                    } else FilterCell(o.name, x.current(choice) == o, cell(x, o), Modifier.width(width)) { if (x.current(choice) != o) onPick(x, o.value) }
                                }
                            }
                        }
                    }
                    Box(Modifier.padding(top = 30.dp, bottom = 10.dp).alpha(if (any) 1f else GugaColors.UNAVAILABLE_ALPHA)) {
                        TvButton("清除筛选", {
                            if (any) {
                                goal = groups.firstOrNull()?.let { full(row(it)) }
                                onClear()
                            }
                        }, icon = GuguIcon.X, key = CLEAR)
                    }
                }
            }
        }
    }
}

private const val CLEAR = "clear"
private const val MORE = "更多"


@Composable
private fun FilterRow(key: String, name: String, value: String, chosen: Boolean, open: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(onClick, Modifier.fillMaxWidth().bottomRule().testTag("tvbox-filter-group"), TvFocusKind.Row, key, label = "$name，当前$value") { focused ->
        Row(Modifier.fillMaxWidth().height(TvFilterSpec.ROW_H).padding(horizontal = TvFilterSpec.ROW_PAD), verticalAlignment = Alignment.CenterVertically) {
            BasicText(name, Modifier.weight(1f), style = Guga.song(27.sp, FontWeight.Bold, if (focused) colors.onInk else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(value, Modifier.padding(start = 20.dp).widthIn(max = TvFilterSpec.VALUE_MAX), style = Guga.song(24.sp, FontWeight.SemiBold, if (focused) colors.onInk.copy(alpha = 0.75f) else if (chosen) colors.spot else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(if (open) GuguIcon.ChevronUp else GuguIcon.ChevronDown, (if (focused) colors.onInk else colors.ink).copy(alpha = 0.5f), 22.dp, Modifier.padding(start = 14.dp))
        }
    }
}


@Composable
private fun FilterCell(text: String, on: Boolean, key: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(onClick, modifier.testTag(if (on) "tvbox-filter-on" else "tvbox-filter-option"), TvFocusKind.Chip, key, label = text) { focused ->
        Row(
            Modifier.fillMaxWidth().then(if (focused) Modifier else Modifier.border(1.5.dp, if (on) colors.spot else colors.faint)).height(TvFilterSpec.CELL_H).padding(horizontal = TvFilterSpec.CELL_PAD),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            if (on) Box(Modifier.size(10.dp).background(if (focused) GugaColors.SEAL_ON_INK else colors.spot))
            BasicText(text, Modifier.weight(1f, fill = false), style = Guga.song(23.sp, FontWeight.SemiBold, if (focused) colors.onInk else if (on) colors.spot else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}




internal class PhoneBarFilter(val count: Int, val live: Boolean, val open: Boolean, val onClick: () -> Unit)





@Composable
internal fun PhoneFilterTab(f: PhoneBarFilter, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val press = rememberPressState()
    val on = f.live && (f.open || f.count > 0)
    val ink = if (!f.live) colors.ink.copy(alpha = GugaColors.UNAVAILABLE_ALPHA) else if (on) colors.spot else colors.ink
    @Composable
    fun mark(count: Int, modifier: Modifier, tag: String) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(GuguIcon.SlidersHorizontal, ink, 17.dp)
            if (count > 0) BasicText("$count", Modifier.testTag(tag), style = Guga.numeral(13.sp, ink), maxLines = 1)
        }
    }
    Box(
        (if (f.live) Modifier.pressable(press, label = if (f.open) "收起筛选" else filterWord(f.count), onClick = f.onClick) else Modifier).testTag(if (f.live) "tvbox-filter" else "tvbox-filter-off").then(modifier).fillMaxHeight(),
        contentAlignment = Alignment.CenterEnd,
    ) {
        mark(8, Modifier.alpha(0f).clearAndSetSemantics { }, "tvbox-filter-room")
        mark(
            f.count,
            Modifier.fillMaxHeight().drawBehind {
                val h = 2.dp.toPx()
                if (on) drawRect(ink, Offset(0f, size.height - h), Size(size.width, h))
            }.pressGraphics(press),
            "tvbox-filter-count",
        )
    }
}


@Composable
internal fun PhoneFilterRows(groups: List<TvBoxFilterGroup>, choice: Map<String, String>, onPick: (TvBoxFilterGroup, String) -> Unit, onClear: () -> Unit) {
    val colors = Guga.colors
    val margin = Guga.dimens.margin
    val any = tvboxFilterCount(groups, choice) > 0
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).testTag("tvbox-filters")) {
        for (g in groups) key(g.key) {
            val now = g.current(choice)
            Row(Modifier.fillMaxWidth().padding(start = margin), verticalAlignment = Alignment.CenterVertically) {
                BasicText(g.name, Modifier.width(TvBoxPhoneSpec.FILTER_NAME), style = Guga.note(Guga.type.caption, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)

                val list = rememberLazyListState((g.options.indexOf(now) - 1).coerceAtLeast(0))
                val melt = with(LocalDensity.current) { PressSpec.RAIL_MELT.roundToPx() }
                LaunchedEffect(now.value) { list.showWhole(g.options.indexOf(now), melt) }
                LazyRow(Modifier.weight(1f).height(TvBoxPhoneSpec.CELL).railMelt(list), state = list, contentPadding = PaddingValues(end = margin), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    itemsIndexed(g.options, key = { _, o -> o.value }) { _, o -> PhoneFilterChip(o.name, o == now, g.chosen(choice)) { if (o != now) onPick(g, o.value) } }
                }
            }
        }
        TextLink("清除筛选", { if (any) onClear() }, Modifier.padding(horizontal = margin).heightIn(min = TvBoxPhoneSpec.CELL).testTag("tvbox-filter-clear"), color = if (any) colors.ink else colors.faint)
        Rule(Modifier.padding(horizontal = margin).padding(top = 6.dp))
    }
}





@Composable
private fun PhoneFilterChip(text: String, on: Boolean, chosen: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val solid = on && chosen
    Box(Modifier.height(TvBoxPhoneSpec.CELL).pressable(press, label = text, onClick = onClick).testTag(if (solid) "tvbox-filter-chosen" else if (on) "tvbox-filter-default" else "tvbox-filter-option"), contentAlignment = Alignment.Center) {
        Box(
            Modifier.pressGraphics(press).heightIn(min = 34.dp).then(if (solid) Modifier.background(colors.ink) else Modifier.border(1.dp, if (on) colors.ink else colors.line)).padding(horizontal = CHIP_SIDE),
            contentAlignment = Alignment.Center,
        ) { BasicText(text, style = if (on && !solid) chipStyle(false).copy(fontWeight = FontWeight.Bold) else chipStyle(solid), maxLines = 1) }
    }
}
