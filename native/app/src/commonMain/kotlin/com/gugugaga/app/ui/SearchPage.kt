package com.gugugaga.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import com.gugugaga.ds.focus.routeDefault
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import com.gugugaga.app.AppGraph
import com.gugugaga.app.media.MediaCardVariant
import com.gugugaga.app.model.DeskRow
import com.gugugaga.app.model.deskGap
import com.gugugaga.app.model.deskWallColumns
import com.gugugaga.app.nav.Paths
import com.gugugaga.app.nav.Route
import com.gugugaga.app.search.GroupState
import com.gugugaga.app.search.SEARCH_DEBOUNCE_MS
import com.gugugaga.app.search.SEARCH_GROUPS
import com.gugugaga.app.search.SearchGroupSpec
import com.gugugaga.app.search.SearchHistoryStore
import com.gugugaga.app.search.groupSubtitle
import com.gugugaga.app.search.searchGroup
import com.gugugaga.app.search.uniqueById
import com.gugugaga.core.BaseItemDto
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.Dimens
import androidx.compose.foundation.layout.width
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch







internal val WIDE_SEARCH_MIN_WIDTH: Dp = 600.dp


internal val SEARCH_FIELD_MAX: Dp = 640.dp








internal data class ChromeRowLine(val lift: Dp, val side: Dp)


internal fun chromeRowLine(d: Dimens): ChromeRowLine? = when {

    d.isPhone -> ChromeRowLine(lift = d.r(3.75f) - d.space3, side = d.space4 + max(40.dp, d.minTouch))

    d.isTv -> ChromeRowLine(lift = d.r(3f) + d.space2, side = d.safeX + d.r(3f) * 2 + d.space3)
    else -> null
}












private fun Modifier.cornerHandover(g: AppGraph): Modifier = composed {
    val scope = rememberCoroutineScope()
    onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown || g.isTyping) return@onPreviewKeyEvent false
        val target = when (e.key) {
            Key.DirectionLeft -> "$CORNER_ZONE/back"
            Key.DirectionRight -> "$CORNER_ZONE/menu"
            else -> return@onPreviewKeyEvent false
        }
        if (!g.focus.request(target)) return@onPreviewKeyEvent false
        scope.launch { withFrameNanos { }; g.focus.request(target) }
        true
    }
}







@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchPage(route: Route.Search) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val session by g.session.session.collectAsState()
    val urlTerm = route.q?.trim() ?: ""
    var text by remember { mutableStateOf(urlTerm) }

    var pushed by remember { mutableStateOf(urlTerm) }
    val store = remember(g) { SearchHistoryStore(g.deps.local) }
    var history by remember { mutableStateOf(store.load()) }
    var retry by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }


    LaunchedEffect(text) {
        val t = text.trim()
        if (t == pushed) return@LaunchedEffect
        delay(SEARCH_DEBOUNCE_MS)
        pushed = t
        g.nav.replace(Route.Search(t.ifEmpty { null }))
    }

    LaunchedEffect(urlTerm) {
        if (urlTerm != pushed) {
            pushed = urlTerm
            text = urlTerm
        }
    }

    val tick = g.searchFocusTick
    LaunchedEffect(tick) { if (tick > 0 || urlTerm.isEmpty()) runCatching { focus.requestFocus() } }

    val term = urlTerm
    val results = remember { mutableStateListOf<GroupState>().also { l -> repeat(SEARCH_GROUPS.size) { l.add(GroupState.Loading) } } }
    LaunchedEffect(term, session?.serverId, session?.userId, retry) {
        val client = session?.client ?: return@LaunchedEffect
        if (term.isEmpty()) return@LaunchedEffect
        for (i in SEARCH_GROUPS.indices) results[i] = GroupState.Loading
        coroutineScope {
            SEARCH_GROUPS.forEachIndexed { i, spec ->
                async {
                    results[i] = try {
                        val r = searchGroup(client, spec, term)
                        GroupState.Done(r.items, r.totalRecordCount)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        GroupState.Failed(e)
                    }
                }
            }
        }
    }

    val loading = term.isNotEmpty() && results.any { it is GroupState.Loading }
    val errored = results.filterIsInstance<GroupState.Failed>()
    val total = results.sumOf { (it as? GroupState.Done)?.items?.size ?: 0 }
    val allFailed = term.isNotEmpty() && errored.size == results.size
    val skeletonCount = if (d.isPhone) 6 else 10

    fun submit(v: String) {
        val t = v.trim()
        if (t.isEmpty()) return
        pushed = t
        g.nav.replace(Route.Search(t))
        history = store.add(t)
    }


    val win = windowDp()
    val insets = LocalPageInsets.current
    val row = chromeRowLine(d)
    val wide = win.width >= WIDE_SEARCH_MIN_WIDTH
    val pageMargin = d.pagePad + d.safeX
    val reserve = if (row == null) pageMargin else max(pageMargin, row.side + d.space3)
    val columnW = min(SEARCH_FIELD_MAX, win.width - reserve * 2f)

    val fieldTop = if (wide) (insets.top - (row?.lift ?: 0.dp)).coerceAtLeast(0.dp) else d.space3

    val isDesktop = d.mode == UiMode.Desktop
    val pageMaxW = if (isDesktop) null else if (wide) columnW + pageMargin * 2f else null
    Page(Modifier.testTag("search"), maxWidth = pageMaxW, padTop = !wide) {
        Spacer(Modifier.height(fieldTop))


        val fieldWellMod = if (isDesktop) Modifier.width(SEARCH_FIELD_MAX).align(Alignment.CenterHorizontally) else Modifier.fillMaxWidth()
        Box(fieldWellMod.testTag("search-field-well")) {
            SearchField(
                text, { text = it }, "搜索电影、剧集、单集、人物",
                Modifier.routeDefault()
                    .then(if (wide && !isDesktop) Modifier else Modifier.widthIn(max = if (isDesktop) SEARCH_FIELD_MAX else d.r(44f)))

                    .then(if (d.isTv && wide) Modifier.cornerHandover(g) else Modifier),
                onSubmit = ::submit, focusRequester = focus, large = !d.isPhone, glassBody = isDesktop,
            )
        }
        Spacer(Modifier.height(d.space4))

        when {
            term.isEmpty() ->
                if (history.isNotEmpty()) {
                    Section(
                        "搜索历史",
                        Modifier.testTag("search-history"),
                        action = { BarPill { GlassButton("清空", { history = store.clear() }, size = ButtonSize.Sm, icon = GuguIcon.Trash, modifier = Modifier.testTag("search-history-clear")) } },
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                            for (h in history) HistoryChip(h, onPick = { text = h; submit(h) }, onRemove = { history = store.remove(h) })
                        }
                    }
                } else EmptyState(GuguIcon.SearchX, "想看点什么？", description = "输入片名、剧名、单集标题或演职人员姓名开始搜索。")
            allFailed -> ErrorState(errored.first().error, title = "搜索失败", onRetry = { retry++ })
            loading && total == 0 -> Section("正在搜索「$term」…", Modifier.testTag("search-skeleton")) {
                CardGrid {
                    repeat(skeletonCount) { MediaCardSkeleton() }
                }
            }
            total == 0 -> EmptyState(GuguIcon.SearchX, "没有找到「$term」", description = "换个关键词试试，或检查拼写。")
            else -> {
                SEARCH_GROUPS.forEachIndexed { i, spec ->
                    GroupResults(spec, results[i]) { item ->
                        history = store.add(term)
                        g.nav.navigate(Paths.itemTarget(item.id, item.type))
                    }
                }
                if (errored.isNotEmpty()) ErrorState(errored.first().error, title = "部分结果加载失败", onRetry = { retry++ })
            }
        }
    }
}

@Composable
private fun GroupResults(spec: SearchGroupSpec, state: GroupState, onOpen: (BaseItemDto) -> Unit) {
    val d = GuguTheme.dimens
    val isDesktop = d.mode == UiMode.Desktop
    val winW = windowDp().width.value.toDouble()
    val deskRow = if (spec.variant == MediaCardVariant.Thumb) DeskRow.Wide else DeskRow.Poster
    val cols = if (isDesktop) deskWallColumns(deskRow, winW) else null
    val gap = if (isDesktop) deskGap(winW).dp else d.wallGap
    val minCell = if (spec.variant == MediaCardVariant.Thumb) d.thumbW else d.posterW
    when (state) {
        GroupState.Loading -> Section(spec.title) {
            CardGrid(minCell = minCell, fixedColumns = cols, gap = gap) { repeat(cols ?: 4) { MediaCardSkeleton(spec.variant) } }
        }
        is GroupState.Failed -> Unit
        is GroupState.Done -> {
            val items = remember(state) { uniqueById(state.items) { it.id } }
            if (items.isEmpty()) return
            Section(spec.title, Modifier.testTag("search-group-${spec.key}"), subtitle = groupSubtitle(items.size, maxOf(state.total, items.size))) {
                CardGrid(minCell = minCell, fixedColumns = cols, gap = gap) {
                    for (item in items) MediaCard(item, variant = spec.variant, onOpen = onOpen)
                }
            }
        }
    }
}


@Composable
private fun HistoryChip(term: String, onPick: () -> Unit, onRemove: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val shape = RoundedCornerShape(percent = 50)
    val pickPress = rememberPressState(PressKind.Button)
    val removePress = rememberPressState(PressKind.Button)
    val h = maxOf(d.ctlHSm, d.minTouch)
    Row(Modifier.clip(shape).background(c.fill1, shape).border(1.dp, c.border, shape), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.heightIn(min = h).focusRing(pickPress, shape).pressGraphics(pickPress).pressable(pickPress, label = "搜索：$term", onClick = onPick)
                .padding(start = d.r(0.85f), end = d.r(0.5f)).testTag("search-hist-$term"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.4f)),
        ) {
            Icon(GuguIcon.History, c.textDim, d.r(1f))
            Text(term, maxLines = 1, modifier = Modifier.widthIn(max = d.r(16f)))
        }
        Row(
            Modifier.heightIn(min = h).focusRing(removePress, shape).pressGraphics(removePress).pressable(removePress, label = "删除搜索记录：$term", onClick = onRemove)
                .padding(start = d.r(0.35f), end = d.r(0.75f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(GuguIcon.X, c.textDim, d.r(1f), strokeWidth = 2.4f)
        }
    }
}
