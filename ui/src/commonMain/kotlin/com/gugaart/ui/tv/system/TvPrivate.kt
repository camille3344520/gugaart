package com.gugaart.ui.tv.system

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.lock.PrivateDoor
import com.gugaart.ui.lock.PrivateGate
import com.gugaart.ui.lock.PrivateSettingsCopy
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.MascotPose
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.me.loadPrivate
import com.gugaart.ui.screens.me.privateLine
import com.gugaart.ui.screens.me.rememberPrivateSearch
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvBrowseSpec
import com.gugaart.ui.tv.TvErrorState
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvGrid
import com.gugaart.ui.tv.TvGridTail
import com.gugaart.ui.tv.TvLongPressMenu
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvPosterCard
import com.gugaart.ui.tv.TvScrollColumn
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.TvStateView
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.TvGroupsRoot
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.enterWhenReady
import com.gugaart.ui.tvbox.TvCellWords
import com.gugaart.ui.tvbox.TvDashedCell
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon


private class PrivateLine(val key: String, val label: String, val icon: GuguIcon, val titles: List<Title>? = null, val count: Int? = null, val library: LibraryEntry? = null)

private const val LOCK = "private-lock"
private const val SEARCH = "private-search"
private const val FOUND = "private-found"
private const val ERROR = "tv-private-error"


private const val ALL = "all"





@Composable
fun TvPrivateScreen(today: Today) = PrivateDoor { TvPrivate(today) }

@Composable
private fun TvPrivate(today: Today) {
    val g = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val groups = remember { TvGroups() }
    LaunchedEffect(Unit) { chrome.spot = null }
    val load = rememberLoad("private") { loadPrivate(it) }
    val data = load.value
    var query by remember { mutableStateOf("") }
    val found = rememberPrivateSearch(query)
    val lines = remember(data, query, found.titles) {
        buildList {
            add(PrivateLine(LOCK, "立即锁定", GuguIcon.Lock))
            add(PrivateLine(SEARCH, "搜索", GuguIcon.Search))
            if (query.isNotEmpty()) add(PrivateLine(FOUND, "「$query」的结果", GuguIcon.Search, found.titles.orEmpty(), found.titles?.size))
            data?.resume?.takeIf { it.isNotEmpty() }?.let { add(PrivateLine("private-resume", "继续观看", GuguIcon.History, it, it.size)) }
            for (s in data?.shelves.orEmpty()) add(PrivateLine("private-lib-${s.library.id}", s.library.name, GuguIcon.Clapperboard, s.titles, s.total, s.library))
            data?.singles?.takeIf { it.isNotEmpty() }?.let { add(PrivateLine("private-singles", "单独设置的影片", GuguIcon.Film, it, it.size)) }
        }
    }
    val walls = lines.filter { it.titles != null }
    var picked by remember { mutableStateOf<String?>(null) }
    val shown = walls.firstOrNull { it.key == picked } ?: walls.firstOrNull()
    val items = shown?.titles.orEmpty()

    val failed = if (data == null) load.error else if (shown?.key == FOUND) found.error else null
    val opened = remember { g.focus.keyPresses }
    LaunchedEffect(groups.current) { groups.current?.let { k -> if (walls.any { it.key == k }) picked = k } }
    groups.edge = { from, dir ->
        when {
            from == TvSettingsEdit.FIELD || from == TvSettingsEdit.ACTIONS -> editEdge(from, dir)
            else -> meEdge(from, dir, items.isNotEmpty() || failed != null)
        }
    }


    var typing by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    var landing by remember { mutableStateOf<String?>(null) }
    val edit = remember { TvText("private-query", "搜索私密内容", null, "", "SEARCH", hint = "片名", words = true) {} }
    if (typing) {
        TvBack { landing = SEARCH; typing = false }
        TvGroupsRoot(groups, Modifier.testTag("tv-private-typing")) {
            Column(Modifier.fillMaxSize()) {
                TvPageHeader(PrivateSettingsCopy.TITLE, today = today)
                groups.remove("tabs")
                groups.remove("wall")
                TvSettingsEditPane(edit.label, edit, draft, { draft = it }, field, { field = it }, false, {}, onSave = {
                    query = draft.trim()
                    picked = FOUND.takeIf { query.isNotEmpty() }
                    landing = picked ?: SEARCH
                    typing = false
                }, groups = groups, focus = g.focus, save = "搜索", lead = "扫码后输入片名")
            }
        }
        return
    }

    LaunchedEffect(Unit) {
        if (landing != null) {
            groups.forget("tabs")
            groups.enterWhenReady("tabs", g.focus)
        }
    }

    TvGroupsRoot(groups, Modifier.testTag("tv-private")) {
        Column(Modifier.fillMaxSize()) {
            TvPageHeader(PrivateSettingsCopy.TITLE, today = today, trailing = shown?.count?.let { "$it 部" })
            Box(Modifier.fillMaxSize()) {
                TvGroup("tabs", lines.map { it.key }, horizontal = false, default = landing ?: shown?.key ?: LOCK)
                TvScrollColumn(Modifier.padding(start = TvSpec.LEFT, bottom = TvSpec.BOTTOM).width(TvMeSpec.CARD_W)) {
                    Spacer(Modifier.height(TvBrowseSpec.WALL_TOP))
                    for (l in lines) {
                        val on = l === shown
                        TvBlockFocus(
                            l.key,
                            {
                                when {
                                    l.key == LOCK -> { PrivateGate.close(); g.nav.reset(Route.Home) }
                                    l.key == SEARCH -> { draft = query; field = true; typing = true }
                                    l.library != null -> g.nav.navigate(Route.Library(l.library.id))
                                    else -> groups.enter("wall", g.focus)
                                }
                            },

                            Modifier.focusProperties { canFocus = on || g.focus.keyPresses != opened || shown == null && (l.key != LOCK || data != null || load.error != null) }.fillMaxWidth()
                                .drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) },
                            label = l.label,

                            default = data != null && failed == null && items.isEmpty() && l.key == (shown?.key ?: SEARCH),
                        ) { focused ->
                            val ink = if (focused) colors.onInk else if (on) colors.spot else colors.ink
                            Row(Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(l.icon, ink, 30.dp)
                                BasicText(l.label, Modifier.padding(start = 20.dp).weight(1f), style = Guga.song(28.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (l.count != null) BasicText("${l.count}", Modifier.padding(start = 12.dp), style = Guga.numeral(28.sp, ink), maxLines = 1)
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
                val waiting = if (shown?.key == FOUND) found.titles == null else data == null
                val slow = if (shown?.key == FOUND) found.slow else load.showSkeleton
                when {
                    failed != null -> Box(Modifier.padding(start = TvMeSpec.WALL_X - TvSpec.LEFT, top = TvBrowseSpec.WALL_TOP)) {
                        TvErrorState(ERROR, "摊手", failed, if (data == null) load::retry else found.retry, group = "wall", default = true)
                    }
                    waiting -> if (slow) Box(Modifier.padding(start = TvMeSpec.WALL_X - TvSpec.LEFT, top = TvBrowseSpec.WALL_TOP)) {
                        TvStateView("tv-private-loading", "摆稿纸", "正在加载", null)
                    }
                    items.isEmpty() -> Row(Modifier.padding(start = TvMeSpec.WALL_X, top = 180.dp, end = TvSpec.RIGHT).testTag("tv-private-empty"), verticalAlignment = Alignment.CenterVertically) {
                        if (LocalGugaPrefs.current.showMascot) MascotPose("G10", 150.dp, label = "捧白纸")
                        BasicText(
                            if (shown?.key == FOUND) "未找到「$query」" else if (shown?.library != null) "暂无影片" else "暂无私密内容",
                            Modifier.padding(start = 26.dp), style = Guga.song(38.sp, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    else -> androidx.compose.runtime.key(shown!!.key) {
                        val prefix = shown.key + "-"
                        val stops = remember { mutableStateOf(prefix + items.first().id) }
                        val stop = stops.value.takeIf { k -> items.any { prefix + it.id == k } } ?: (prefix + items.first().id)
                        TvGroup("wall", listOf(stop), default = stop)

                        val all = shown.library?.takeIf { (shown.count ?: 0) > items.size }
                        val more = remember(all?.id, shown.count) {
                            all?.let {
                                TvGridTail("$prefix$ALL", wide = false) {
                                    TvFocusable({ g.nav.navigate(Route.Library(it.id)) }, Modifier.testTag("tv-private-all"), TvFocusKind.Card, "$prefix$ALL", label = "全部 ${shown.count} 部") { _ ->
                                        TvDashedCell { TvCellWords(it.name, action = "全部 ${shown.count} 部") }
                                    }
                                }
                            }
                        }
                        TvGrid(
                            items, TvMeSpec.COLUMNS, prefix, tag = "tv-private-wall", state = remember { LazyGridState() }, wall = lines.indexOf(shown),
                            start = TvMeSpec.WALL_X, onStart = { groups.enter("tabs", g.focus) }, tail = more,
                        ) { i, t ->
                            TvPosterCard(
                                t,
                                { if (t.kind == Kind.Episode || (t.kind == Kind.Movie && t.progress > 0f)) g.play(t.id, t.positionSec?.times(1000)) else g.open(t.id) },
                                key = prefix + t.id,
                                name = AnnotatedString(t.displayName),
                                sub = privateLine(t),
                                progress = t.progress,
                                onLongClick = { TvLongPressMenu.open(t) },
                                onFocus = { stops.value = prefix + t.id },
                                default = i == 0,
                            )
                        }
                    }
                }
            }
        }
    }
}


private fun editEdge(from: String, dir: TvDir): String = when {
    from == TvSettingsEdit.FIELD && dir == TvDir.Down -> TvSettingsEdit.ACTIONS
    from == TvSettingsEdit.ACTIONS && dir == TvDir.Up -> TvSettingsEdit.FIELD
    else -> TvGroups.STAY
}
