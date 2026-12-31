package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.RadioMark
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.TitleSwap
import com.gugaart.ui.components.rememberLogoSwap
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.desktop.DeskButton
import com.gugaart.ui.desktop.DeskChip
import com.gugaart.ui.desktop.DesktopKeys
import com.gugaart.ui.desktop.DesktopPage
import com.gugaart.ui.desktop.deskFocusRing
import com.gugaart.ui.desktop.hover
import com.gugaart.ui.desktop.rememberHover
import com.gugaart.ui.desktop.rsp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.wide.WhileOnTop
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.CancellationException








@Composable
fun TvBoxDesktopDetail(ref: TvBoxRef, today: Today) {

    if (PanPlace.parse(ref.site) != null) {
        TvBoxPanFolder(ref, today)
        return
    }
    val colors = Guga.colors
    val dimens = Guga.dimens
    val graph = LocalGraph.current
    var detail by remember(ref.item) { mutableStateOf(TvBoxDetails.get(ref)) }
    var error by remember(ref.item) { mutableStateOf<String?>(null) }
    var attempt by remember(ref.item) { mutableIntStateOf(0) }
    var moveTo by remember(ref.item) { mutableStateOf<TvBoxRef?>(null) }
    TvBoxMoveWhenOnTop(ref, moveTo)
    LaunchedEffect(ref.item, attempt, TvBoxHub.states[ref.sub]) {
        if (detail != null) return@LaunchedEffect
        if (TvBoxHub.config(ref.sub) == null) {

            if (TvBoxHub.removed(ref.sub)) error = TvBoxHub.REMOVED else TvBoxHub.load(ref.sub)
            return@LaunchedEffect
        }
        error = null
        detail = try {

            val (used, dd, why) = TvBoxDetails.loadFirstWorking(ref)
            if (dd == null) error = tvboxPlainError(why)
            if (dd != null && used.routeId != ref.item.routeId) {
                moveTo = used
                null
            } else dd
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = tvboxPlainError(e.message, "站点访问失败")
            null
        }
    }
    val d = detail
    if (d == null) {
        DesktopPage(Modifier.testTag("tvbox-detail-loading")) {
            if (error != null) {

                val name = if (error == TvBoxHub.REMOVED) TvBoxDetails.titleOf(ref) ?: TvBoxDetails.knownName(ref) ?: TvBoxHistory.of(ref.item)?.name else null
                StateView("tvbox-detail-error", "摊手", "影片加载失败", error, action = if (name != null) "搜索此影片" else "重试", onAction = {
                    if (name != null) graph.nav.navigate(Route.Search(name)) else attempt++
                })
            } else {
                LoadingView(seed = today.day)
                TvBoxElsewhere.progress(ref)?.let { p ->
                    BasicText("站点不可用，正在查找其他站点 · ${p.done} / ${p.total}", Modifier.padding(horizontal = dimens.margin).padding(top = Guga.rem(1.2f)), style = Guga.note(rsp(1.3f), colors.dim), maxLines = 1)
                }
            }
        }
        return
    }
    LaunchedEffect(ref.item, d) { tvboxRecognise(ref, d) }
    val look = rememberTvBoxArtwork(TvBoxIdentities.lookOf(ref))
    val own = rememberTvBoxPic(d.pic, TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == ref.site }?.api)
    val ownGone = rememberLivePic(remember(own) { listOfNotNull(own) }) >= (if (own == null) 0 else 1)
    val cover = if (!ownGone) own else look?.poster ?: rememberTvBoxFound(graph, d.name, tvboxYear(d.year), if (tvboxSeriesLike(d)) "tv" else "movie")?.url
    val swap = rememberLogoSwap(look?.logo)
    val title = tvboxHeroTitle(TvBoxDetails.displayTitle(ref, d))

    val work = rememberTvBoxWork(ref, d)
    val list = work.list
    val watch = TvBoxHistory.of(ref.item)
    val resume = tvboxResumeEpisode(list, watch, d)
    val button = tvboxPlayButton(ref, d, list, resume)
    val many = list.episodes.size > 1
    val target = (resume ?: list.playable.firstOrNull())?.number
    val at = resume?.let { TvBoxHistory.positionMs(ref.item.episodeNo(it.number)) }?.takeIf { it > 0 }
    val late = rememberTvBoxLateStart(work, resume)
    val searching = rememberLate((!button.canPlay || late) && work.loading, 150)

    DesktopPage(Modifier.testTag("tvbox-detail")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(Guga.rem(4f))) {
            Box(Modifier.width(Guga.rem(26f)).aspectRatio(2f / 3f).border(1.dp, colors.ink.copy(alpha = 0.25f))) {
                CoverImage(cover, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
                    HatchPlate(Rules.monogram(title, person = false), Modifier.fillMaxSize(), caption = title)
                }
            }
            Column(Modifier.weight(1f)) {
                BasicText(TvBoxWorks.siteName(ref), style = Guga.numeral(rsp(1.15f), colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                TitleSwap(swap, Guga.rem(34f), Guga.rem(10f), Modifier.padding(top = Guga.rem(1f))) {
                    BasicText(title, Modifier.testTag("tvbox-detail-title"), style = Guga.song(rsp(4.4f), FontWeight.Black, letterSpacing = 0.06.em, lineHeight = rsp(5.4f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val meta = listOfNotNull(title.takeIf { swap.image != null && look?.chinese == false }, d.year?.takeIf { it.isNotBlank() }, d.area?.takeIf { it.isNotBlank() }, d.typeName?.takeIf { it.isNotBlank() }, d.remarks?.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (meta.isNotEmpty()) BasicText(meta, Modifier.padding(top = Guga.rem(1.2f)), style = Guga.song(rsp(1.4f), FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                d.director?.takeIf { it.isNotBlank() }?.let { BasicText("导演　" + names(it), Modifier.padding(top = Guga.rem(1f)), style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                d.actor?.takeIf { it.isNotBlank() }?.let { BasicText("主演　" + names(it), Modifier.padding(top = Guga.rem(0.5f)), style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                val content = tvboxSynopsis(d.content).ifEmpty { null }
                if (!content.isNullOrBlank()) BasicText(content, Modifier.padding(top = Guga.rem(1.8f)), style = Guga.song(rsp(1.45f), color = colors.ink, lineHeight = rsp(2.4f)), maxLines = 6, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = Guga.rem(2.4f)).heightIn(min = Guga.rem(4.8f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f)), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        button.canPlay && !late -> DeskButton(
                            button.label + (at?.let { " · " + Rules.clock(it) } ?: ""), { button.onClick(graph) },
                            Modifier.testTag("tvbox-play"), icon = GuguIcon.Play,
                        )
                        work.loading || late -> if (searching) BasicText("正在查找其他来源", Modifier.testTag("tvbox-play-wait"), style = Guga.note(rsp(1.3f), colors.faint), maxLines = 1)
                        else -> BasicText("站点未提供可播放线路", style = Guga.note(rsp(1.3f), colors.faint), maxLines = 1)
                    }
                    if (TvBoxFavorites.canKeep(ref)) {
                        val on = TvBoxFavorites.has(ref)
                        DeskChip(if (on) "已收藏" else "收藏", { if (!TvBoxFavorites.set(ref, !on)) TvBoxActionState.showToast("收藏失败") }, icon = GuguIcon.Heart, strong = on, tag = "tvbox-detail-fav")
                    }
                }
            }
        }

        if (list === TvBoxEpisodeList.EMPTY && work.loading) return@DesktopPage
        if (list.lines.isNotEmpty()) DeskLines(ref, work, target)
        if (many) DeskEpisodes(ref, work, resume)

        if (list.extras.isNotEmpty()) {
            DeskHead("预告花絮", null)
            DeskCells(list.extras.withIndex().toList(), Guga.rem(15f)) { (i, c), m ->
                DeskCell(tvboxFileTitle(c.name).ifEmpty { "花絮 ${i + 1}" }, { playTvBoxCandidate(graph, c) }, m, lines = 2, tag = "tvbox-extra")
            }
        }
    }
}


@Composable
private fun DeskHead(title: String, note: String?) {
    val colors = Guga.colors
    Column(Modifier.padding(horizontal = Guga.dimens.margin).padding(top = Guga.rem(4f), bottom = Guga.rem(1.6f))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(title, style = Guga.song(rsp(1.8f), FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1)
            if (note != null) BasicText(note, Modifier.padding(start = Guga.rem(1.2f)), style = Guga.note(rsp(1.2f), colors.faint), maxLines = 1)
        }
        Box(Modifier.padding(top = Guga.rem(1f)).fillMaxWidth().height(1.dp).background(colors.ink))
    }
}




@Composable
private fun DeskLines(ref: TvBoxRef, work: TvBoxWorkState, target: Int?) {
    val graph = LocalGraph.current
    val colors = Guga.colors
    val list = work.list
    val lock = TvBoxHistory.lockOf(ref)
    val table = rememberTvBoxLineTable(work, episode = target)

    val rows = if (table.lineCount == 0) table.rows.filter { it.kind != TvBoxLineKind.Auto } else table.rows
    val choice = table.lineCount > 1 || rows.any { it.kind == TvBoxLineKind.Share || it.kind == TvBoxLineKind.Shares }
    var open by rememberSaveable(ref.item.routeId) { mutableStateOf(false) }
    var page by rememberSaveable(ref.item.routeId) { mutableStateOf("") }
    fun close() {
        open = false
        page = ""
    }
    WhileOnTop {
        DesktopKeys.onEscape = {
            when {
                page.isNotEmpty() -> {
                    page = ""
                    true
                }
                open -> {
                    close()
                    true
                }
                else -> false
            }
        }
        onDispose { DesktopKeys.onEscape = null }
    }
    val auto = table.rows.firstOrNull { it.kind == TvBoxLineKind.Auto }
    val now = when {
        table.lineCount == 0 -> "网盘分享"
        list.line(lock) != null -> tvboxLockLabel(list, lock)
        else -> listOf("自动", auto?.note.orEmpty().removePrefix("当前").trim()).filter { it.isNotEmpty() }.joinToString(" · ")
    }
    DeskHead("线路", null)

    val bring = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val reach = with(LocalDensity.current) { Guga.rem(26f).toPx() }
    LaunchedEffect(open) {
        if (!open) return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        bring.bringIntoView(Rect(0f, 0f, size.width.toFloat(), minOf(size.height.toFloat(), reach)))
    }
    Column(
        Modifier.padding(horizontal = Guga.dimens.margin).widthIn(max = Guga.rem(80f)).fillMaxWidth()
            .bringIntoViewRequester(bring).onSizeChanged { size = it },
    ) {
        val press = rememberPressState()
        val hover = rememberHover()
        Row(
            Modifier.fillMaxWidth().heightIn(min = Guga.rem(4.4f)).hover(hover)
                .deskFocusRing(press)
                .then(if (choice) Modifier.pressable(press, label = if (open) "收起线路" else "切换线路") { if (open) close() else open = true } else Modifier)
                .testTag("tvbox-line-pick").pressGraphics(press).lineBelow(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(now, Modifier.weight(1f), style = Guga.song(rsp(1.45f), FontWeight.Bold, if (choice) colors.spot else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (choice) Icon(if (open) GuguIcon.ChevronUp else GuguIcon.ChevronDown, if (hover.over) colors.ink else colors.spot, Guga.rem(1.3f), Modifier.padding(start = Guga.rem(1f)))
        }
        if (open && choice) Column(Modifier.fillMaxWidth().testTag("tvbox-line-table")) {
            if (page.isNotEmpty()) DeskLineBack(if (page == "all") "全部线路" else "网盘分享") { page = "" }
            val shown = when (page) {
                "all" -> table.all
                "shares" -> table.shares
                else -> rows
            }
            for (row in shown) DeskLineRow(row, target) {
                when (row.kind) {
                    TvBoxLineKind.All -> page = "all"
                    TvBoxLineKind.Shares -> page = "shares"
                    TvBoxLineKind.Auto -> {
                        pickTvBoxLine(graph, ref, null)
                        close()
                    }
                    TvBoxLineKind.Heading -> {}
                    else -> list.line(row.key)?.let {
                        pickTvBoxLine(graph, ref, it)
                        close()
                    }
                }
            }
        }
    }
}


@Composable
private fun DeskLineBack(title: String, onBack: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = Guga.rem(4.4f)).deskFocusRing(press).pressable(press, label = "返回线路列表", onClick = onBack).testTag("tvbox-line-back").pressGraphics(press).lineBelow(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(GuguIcon.ChevronLeft, colors.spot, Guga.rem(1.3f))
        BasicText(title, Modifier.padding(start = Guga.rem(1f)), style = Guga.song(rsp(1.45f), FontWeight.Black, colors.spot), maxLines = 1)
    }
}


@Composable
private fun DeskLineRow(row: TvBoxLineRow, episode: Int?, onPick: () -> Unit) {
    val colors = Guga.colors
    if (row.kind == TvBoxLineKind.Heading) {
        Row(Modifier.fillMaxWidth().padding(top = Guga.rem(1.8f), bottom = Guga.rem(0.6f)), verticalAlignment = Alignment.Bottom) {
            BasicText(row.name, Modifier.weight(1f), style = Guga.song(rsp(1.25f), FontWeight.Bold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(row.note, Modifier.padding(start = Guga.rem(1.2f)), style = Guga.note(rsp(1.2f), colors.dim), maxLines = 1)
        }
        return
    }
    val press = rememberPressState()
    val hover = rememberHover()
    val can = !row.missing
    Row(
        Modifier.fillMaxWidth().heightIn(min = Guga.rem(4.4f)).hover(hover)
            .drawBehind { if (hover.over && can) drawRect(colors.ink.copy(alpha = 0.08f)) }
            .deskFocusRing(press)
            .pressable(press, enabled = can, label = (listOf(row.name) + row.vias + row.note.removeSuffix(" ›")).filter { it.isNotEmpty() }.joinToString("，"), onClick = onPick)
            .testTag(if (row.selected) "tvbox-line-on" else "tvbox-line").pressGraphics(press).lineBelow()
            .then(if (row.dead) Modifier.alpha(GugaColors.UNAVAILABLE_ALPHA) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {

        Box(Modifier.width(Guga.rem(2.6f))) { if (row.kind.choice) RadioMark(row.selected) }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            BasicText(tvboxNameBesideVia(row.name, row.vias), Modifier.weight(1f, fill = false), style = Guga.song(rsp(1.4f), if (row.selected) FontWeight.Black else FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (row.kind != TvBoxLineKind.Auto) ViaTags(row.vias, colors.dim, colors.spot, rsp(1.05f), Guga.rem(1.8f), Modifier.padding(start = Guga.rem(0.8f)))
        }
        val note = when {
            row.missing && episode != null -> "暂无${tvboxNumberLabel(episode)}"

            row.note.endsWith("›") -> row.note.removeSuffix("›").trim()
            else -> row.note
        }
        if (note.isNotEmpty()) BasicText(note, Modifier.padding(start = Guga.rem(1.4f)).widthIn(max = Guga.rem(30f)), style = Guga.song(rsp(1.2f), color = if (row.playing) colors.spot else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (row.kind == TvBoxLineKind.All || row.kind == TvBoxLineKind.Shares || row.kind == TvBoxLineKind.Share) Icon(GuguIcon.ChevronRight, colors.dim, Guga.rem(1.2f), Modifier.padding(start = Guga.rem(0.6f)))
    }
}

@Composable
private fun Modifier.lineBelow(): Modifier {
    val line = Guga.colors.line
    return drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
}




@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeskEpisodes(ref: TvBoxRef, work: TvBoxWorkState, resume: TvBoxUnifiedEpisode?) {
    val graph = LocalGraph.current
    val colors = Guga.colors
    val eps = work.list.episodes
    val named = remember(eps) { tvEpisodesNamed(eps) }
    val per = if (named) TvEpisodeGridSpec.NAMED_PER else TvEpisodeGridSpec.PER
    val parts = remember(eps, per) { eps.chunked(per) }

    var picked by rememberSaveable(ref.item.routeId, resume?.number) { mutableIntStateOf(-1) }
    val home = resume?.let { r -> parts.indexOfFirst { p -> p.any { it.number == r.number } } }?.coerceAtLeast(0) ?: 0
    val segment = (if (picked >= 0) picked else home).coerceIn(0, parts.lastIndex)
    val needs = remember(eps, work.status) { eps.associate { e -> e.number to tvboxEpisodeNeeds(e, work.status) } }
    val unit = remember(eps) { listOf('期', '话').firstOrNull { u -> eps.count { u in it.label } * 2 > eps.size } ?: '集' }
    DeskHead("选集", "${eps.size} $unit")
    val side = Modifier.padding(horizontal = Guga.dimens.margin)
    if (parts.size > 1) FlowRow(side.fillMaxWidth().padding(bottom = Guga.rem(1.6f)).testTag("tvbox-segments"), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
        for ((i, p) in parts.withIndex()) DeskChip(tvSegmentText(p.first(), p.last(), named), { picked = i }, solid = i == segment, tag = "tvbox-segment")
    }
    tvboxNeedsNote(needs)?.let { BasicText(it, side.padding(bottom = Guga.rem(1.2f)), style = Guga.note(rsp(1.2f), colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    DeskCells(parts[segment], Guga.rem(if (named) 15f else 6.4f)) { e, m ->
        val on = resume?.number == e.number
        val pan = needs[e.number]?.let(::tvboxPanShort)
        DeskCell(
            if (named) e.label else "${e.number}", { playTvBoxEpisode(graph, ref, e.number) }, m,
            selected = on, dead = e.missing, note = pan, lines = if (named) 2 else 1, numeral = !named,
            label = listOfNotNull(e.label, if (e.missing) "暂无资源" else pan?.let { "需登录$it" }).joinToString("，"),
            tag = if (e.missing) "tvbox-ep-missing" else if (on) "tvbox-ep-on" else "tvbox-ep",
        )
    }
}


@Composable
private fun <T> DeskCells(items: List<T>, min: androidx.compose.ui.unit.Dp, cell: @Composable (T, Modifier) -> Unit) {
    val gap = Guga.rem(1f)
    val focus = LocalFocusManager.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin)) {
        val cols = ((maxWidth + gap) / (min + gap)).toInt().coerceAtLeast(1)
        Column(
            Modifier.fillMaxWidth().onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionLeft -> focus.moveFocus(FocusDirection.Left)
                    Key.DirectionRight -> focus.moveFocus(FocusDirection.Right)
                    Key.DirectionUp -> focus.moveFocus(FocusDirection.Up)
                    Key.DirectionDown -> focus.moveFocus(FocusDirection.Down)
                    else -> false
                }
            },
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            for (row in items.chunked(cols)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (item in row) cell(item, Modifier.weight(1f))
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}


@Composable
private fun DeskCell(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    selected: Boolean = false,
    dead: Boolean = false,
    note: String? = null,
    lines: Int = 1,
    numeral: Boolean = false,
    label: String = text,
    tag: String,
) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val ink = if (selected) colors.onInk else colors.ink
    Column(
        modifier
            .heightIn(min = Guga.rem(if (lines > 1) 5.6f else 4.4f))
            .hover(hover)
            .deskFocusRing(press)
            .pressGraphics(press)
            .then(if (selected) Modifier.background(colors.ink) else Modifier.border(1.dp, if (hover.over && !dead) colors.ink else colors.line))
            .pressable(press, enabled = !dead, label = label, onClick = onClick)
            .padding(horizontal = Guga.rem(0.8f), vertical = Guga.rem(0.6f))
            .testTag(tag)
            .then(if (dead) Modifier.alpha(GugaColors.UNAVAILABLE_ALPHA) else Modifier),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val style = if (numeral) Guga.numeral(rsp(1.6f), ink) else Guga.song(rsp(1.3f), FontWeight.SemiBold, ink, lineHeight = rsp(1.8f))
        BasicText(text, style = style.copy(textAlign = TextAlign.Center), maxLines = lines, overflow = TextOverflow.Ellipsis)
        if (note != null) BasicText(note, style = Guga.note(rsp(1f), ink.copy(alpha = 0.6f)), maxLines = 1)
    }
}
