package com.gugaart.ui.desktop.detail

import com.gugaart.ui.wide.arrives
import com.gugaart.ui.desktop.DeskSpec
import com.gugaart.ui.desktop.deskFocusFrame
import com.gugaart.ui.desktop.deskFocusRing
import com.gugaart.ui.components.KeepCardsInMargin
import com.gugaart.ui.components.OutlineTag
import com.gugaart.ui.components.ScrollArrows
import com.gugaart.ui.desktop.DeskButton
import com.gugaart.ui.desktop.PaperDialog
import com.gugaart.ui.screens.detail.seasonMarkCopy
import com.gugaart.ui.screens.detail.wholeMarkCopy
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.desktop.PlayMark
import com.gugaart.ui.desktop.playLabel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.zIndex
import com.gugaart.ui.Today
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.ProofTick
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SealSlot
import com.gugaart.ui.components.Skeleton
import com.gugaart.ui.components.spot
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.LocalPageVisit
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Season
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.data.getItemShared
import com.gugaart.ui.desktop.DesktopContextMenu
import com.gugaart.ui.desktop.DesktopPage
import com.gugaart.ui.mascot.EditorNote
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.mascot.editorNoteShown
import com.gugaart.ui.mascot.rememberNoteVoice
import com.gugaart.ui.player.episodeLines
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.detail.Overview
import com.gugaart.ui.screens.detail.SeriesHead
import com.gugaart.ui.screens.detail.dropCapLength
import com.gugaart.ui.screens.detail.initialSeason
import com.gugaart.ui.screens.detail.loadSeriesHead
import com.gugaart.ui.screens.detail.mediaRows
import com.gugaart.ui.screens.detail.pagesOf
import com.gugaart.ui.screens.detail.resumeLabel
import com.gugaart.ui.screens.detail.seasonTally
import com.gugaart.ui.screens.detail.seriesNote
import com.gugaart.ui.screens.detail.EPISODE_PAGE
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.screens.togglePlayed
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalWindowDp
import com.gugaart.ui.presswork.LocalIssueLayer
import com.gugaart.ui.presswork.typeset
import com.gugaart.ui.wide.CoverStays
import com.gugaart.ui.wide.LocalOnTop
import com.gugaart.ui.wide.LocalUnderPlayer
import com.gugaart.ui.wide.landsHere
import com.gugaart.ui.wide.rightPageSize
import com.gugaart.ui.data.Kind





@Composable
internal fun DetailScaffold(
    tag: String,
    anchor: String?,
    scroll: ScrollState = rememberScrollState(LocalPreset.current.scroll),
    focus: FocusRequester = remember { FocusRequester() },
    content: @Composable ColumnScope.(mark: (String) -> Modifier) -> Unit,
) {
    val anchors = remember { mutableStateMapOf<String, Float>() }
    val offset = with(LocalDensity.current) { Guga.rem(DetailSpec.ANCHOR).toPx() }

    val on = LocalOnTop.current && !LocalUnderPlayer.current
    LaunchedEffect(on) { if (on) runCatching { focus.requestFocus() } }
    val y = anchor?.let { anchors[it] }
    LaunchedEffect(anchor, y) { if (y != null) scroll.scrollTo((y - offset).toInt().coerceAtLeast(0)) }
    DesktopPage(
        Modifier.focusRequester(focus).focusable().onKeyEvent { e -> e.type == KeyEventType.KeyDown && DesktopItemActions.handle(e.key) }.testTag(tag),
        bleed = true,
        scroll = scroll,
        bottom = Guga.rem(12f),
    ) {
        content { name -> Modifier.onGloballyPositioned { anchors[name] = it.positionInParent().y } }
    }
}


@Composable
internal fun DetailMessage(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        DesktopPage(bleed = LocalIssueLayer.current?.preview != null) { content() }
        Box(Modifier.align(Alignment.TopEnd).rightPageSize().landsHere()) { CoverStays(stay = true, Modifier.fillMaxSize()) }
    }
}


@Composable
fun DesktopSeries(id: String, today: Today, selected: Title? = null) {
    val head = rememberLoad("series", id) { loadSeriesHead(it, id) }
    com.gugaart.ui.screens.CatchUpWhenMarked(head)
    val h = head.value

    val seed = LocalIssueLayer.current?.preview?.takeIf { it.id == id && it.kind == Kind.Series }
    when {
        h != null -> SeriesBody(h, today, selected)
        head.error != null -> com.gugaart.ui.desktop.DesktopErrorPage(head.error!!, head::retry)
        seed != null -> DetailScaffold("desktop-series", null) {
            DHero(seed, DetailSpec.SERIES_HERO, caption = null, kicker = seed.kicker("剧集").joinToString(" · "), ratingNote = ratingNote(seed).takeIf { seed.rating != null }, lands = true)
        }
        else -> DetailMessage { if (head.showSkeleton) LoadingView() }
    }
}


fun rulerSeasons(seasons: List<Season>): List<Season> = seasons.filter { it.number != null }.ifEmpty { seasons }


fun rulerLabelled(s: Season, count: Int, current: Season?): Boolean = count <= 12 || s.number == 1 || (s.number ?: 1) % 5 == 0 || s.id == current?.id


fun expectedOnPage(total: Int, page: Int): Int = (total - page * EPISODE_PAGE).coerceIn(0, EPISODE_PAGE)

@Composable
private fun SeriesBody(head: SeriesHead, today: Today, selected: Title?) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val preset = LocalPreset.current
    val colors = Guga.colors
    val hour = LocalHour.current
    val voice = rememberNoteVoice()
    val series = head.series

    val seriesStills = com.gugaart.ui.screens.detail.rememberItemStills(series.id)
    val m = Guga.dimens.margin
    val gut = Guga.dimens.gutter
    val width = dWidth()
    val state = preset.state

    val poster = rememberImage(series.art.poster, keepPrevious = true)
    LaunchedEffect(poster) { chrome.spot = poster?.spot() }

    val seasons = remember(head) { rulerSeasons(head.seasons) }
    val multi = seasons.size > 1
    var season by remember(head) { mutableStateOf(initialSeason(head.copy(seasons = seasons), preset.season ?: selected?.seasonNo)) }
    var page by remember(head) { mutableIntStateOf(preset.episodePage) }
    var open by remember { mutableStateOf(state == "seasons") }

    var markSeason by remember { mutableStateOf(state == "markseason") }

    var markAll by remember { mutableStateOf(state == "markall") }
    var sel by remember(head) { mutableStateOf(selected?.id) }
    val spoiler = com.gugaart.ui.data.rememberSpoilerGuard()
    val slice = com.gugaart.ui.screens.detail.rememberEpisodes("episodes", series.id, season?.id, page, spoiler)
    val episodes = slice.shown?.episodes
    val pages = pagesOf(slice.tally)
    val fav = chrome.isFavorite(series)
    val allSeen = chrome.isPlayed(series.id, series.count != null && series.unplayed == 0)
    val seasonSeen = season?.let { chrome.isPlayed(it.id, it.unplayed == 0) } == true


    LaunchedEffect(episodes, state) {
        if (sel == null && episodes != null && episodes.isNotEmpty()) {
            if (state == "ep") sel = (episodes.firstOrNull { it.id == head.upNext?.id } ?: episodes.first()).id
            if (state == "mark") sel = episodes.getOrNull(6)?.id
        }
    }
    val chosen = sel?.let { id -> episodes?.firstOrNull { it.id == id } ?: selected?.takeIf { it.id == id } ?: head.upNext?.takeIf { it.id == id } }
    val target = chosen ?: head.upNext


    val scroll = rememberScrollState(preset.scroll)
    val pageFocus = remember { FocusRequester() }
    val place = remember(head) { PanelPlace() }
    val scope = rememberCoroutineScope()
    val under = with(LocalDensity.current) { Guga.rem(DetailSpec.ANCHOR).toPx() }
    fun look(id: String) {
        place.back = (scroll.value - if (chosen != null) place.height else 0).coerceAtLeast(0)
        sel = id
        place.asked++
    }
    fun closePanel() {
        val to = place.back
        place.back = null
        sel = null
        if (to != null) scope.launch { scroll.animateScrollTo(to) }
    }
    LaunchedEffect(place.asked) {
        if (place.asked == 0) return@LaunchedEffect

        withTimeoutOrNull(8_000) { snapshotFlow { place.shown == sel }.first { it } } ?: return@LaunchedEffect
        withFrameNanos { }
        val top = place.section + place.top
        val view = scroll.viewportSize
        if (top - under < scroll.value || top + place.height > scroll.value + view) scroll.animateScrollTo((top - under).toInt().coerceAtLeast(0))
    }

    fun pick(s: Season) {
        season = s
        page = 0
        sel = null
        open = false
    }
    fun step(d: Int) {
        val i = seasons.indexOfFirst { it.id == season?.id }
        seasons.getOrNull(i + d)?.takeIf { i >= 0 }?.let(::pick)
    }
    val playNow = { target?.let { graph.play(it.id, it.positionSec?.takeIf { _ -> it.progress > 0f }?.times(1000)) } ?: episodes?.firstOrNull { !it.unaired }?.let { graph.play(it.id) } ?: Unit }
    val toggleFav = {
        graph.toggleFavorite(chrome, series.id, fav)
        voice.say(MascotLines.pick(if (fav) "fav.off" else "fav.on", hour = hour, seed = series.id.hashCode() + today.day))
    }


    var marked by remember(series.id, sel, LocalPageVisit.current) { mutableStateOf<Title?>(null) }
    DesktopItemActions.Offer(
        toggleFav,
        { (chosen ?: marked ?: head.upNext)?.also { marked = it }?.let { e -> graph.togglePlayed(chrome, e.id, chrome.isPlayed(e.id, e.played && e.progress <= 0f)) } ?: graph.togglePlayed(chrome, series.id, allSeen) },
        { playNow() },
        previousSeason = if (multi) ({ step(-1) }) else null,
        nextSeason = if (multi) ({ step(1) }) else null,
    )

    val anchor = when (state) {
        "eps", "mark", "ep", "seasons", "op21" -> "eps"
        "cast" -> "cast"
        else -> if (selected != null) "eps" else null
    }
    val body = LocalIssueLayer.current?.landed != false
    Box(Modifier.fillMaxSize()) {
    DetailScaffold("desktop-series", anchor, scroll, pageFocus) { mark ->
        DHero(
            series,
            DetailSpec.SERIES_HERO,
            caption = "剧照 ·《${series.name}》" + if (seasons.size > 1) "共 ${seasons.size} 季" else "第 1 季",
            kicker = (series.kicker("剧集") + listOfNotNull("连载中".takeIf { series.status == "连载中" })).joinToString(" · "),
            ratingNote = ratingNote(series),
            lands = true,
        )
        if (!body) return@DetailScaffold

        Row(Modifier.padding(horizontal = m).padding(top = Guga.rem(2.4f)).fillMaxWidth()) {
            Column(Modifier.weight(if (width == DWidth.Xl) 7f else 8f)) {
                val (label, time) = if (chosen != null) {
                    "播放 " + episodeLines(chosen.episodeNo ?: 0, chosen.name).line to (chosen.runtimeSec ?: series.runtimeSec)?.let { Rules.minutes(it) }
                } else resumeLabel(head.upNext)
                Row(Modifier.arrives(1), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(2f))) {
                    DButton(label, { playNow() }, Modifier.weight(1f, fill = false), trailing = time, progress = if (chosen != null) chosen.progress else head.upNext?.progress ?: 0f, tag = "d-cta")
                    DAction("收藏", toggleFav, tag = "d-fav")
                    SealSlot(fav, size = Guga.rem(3.6f))
                    DAction("整部已看", { markAll = true }, tag = "d-all-seen") { ProofTick(allSeen, size = Guga.rem(1.4f)) }

                    com.gugaart.ui.components.rememberTraktFollow(series.id)?.let { f ->
                        DAction(if (f.following) "已追更" else "追更", f.toggle, tag = "d-follow") { Icon(if (f.following) GuguIcon.Check else GuguIcon.Plus, colors.ink, Guga.rem(1.6f)) }
                    }
                    var at by remember { mutableStateOf(Offset.Zero) }
                    DAction("更多", { DesktopContextMenu.open(series, at) }, Modifier.onGloballyPositioned { at = it.positionInWindow() }, tag = "d-more") { Icon(GuguIcon.Ellipsis, colors.ink, Guga.rem(1.8f)) }
                }
                DOverview(series.overview, Modifier.typeset(1).padding(top = Guga.rem(3.6f)))
                val note = seriesNote(head, hour, today.day)
                if (editorNoteShown(note)) Column(Modifier.padding(top = Guga.rem(3.2f))) {
                    Rule()
                    EditorNote(note, Modifier.padding(vertical = Guga.rem(1.4f)), label = "观看进度", english = "PROGRESS", voice = voice, photo = Guga.rem(5.2f))
                    Rule()
                }
            }
            Spacer(Modifier.width(gut * 2))
            DFacts(Modifier.weight(if (width == DWidth.Xl) 3f else 4f).typeset(1)) {
                DPeople("导演", series.people.filter { it.type == "Director" }.take(3)) { graph.open(it.id) }
                DPeople("主演", series.people.filter { it.type == "Actor" || it.type == null }.take(4)) { graph.open(it.id) }
                val total = series.count
                val seen = if (total != null && series.unplayed != null) (total - series.unplayed).coerceAtLeast(0) else null
                if (total != null) DFact("集数") {
                    Column {
                        BasicText(
                            listOfNotNull("${seasons.size} 季".takeIf { multi }, "${thousands(total)} 集", series.runtimeSec?.let { "每集约 ${Rules.minutes(it)}" }).joinToString(" · "),
                            style = Guga.song(rsp(1.4f), FontWeight.Bold, lineHeight = rsp(2.1f)),
                            maxLines = 2,
                        )

                        val f = if (seen != null && total > 0) (seen.toFloat() / total).let { if (seen > 0) maxOf(it, 0.01f) else 0f } else 0f
                        Box(Modifier.padding(top = Guga.rem(0.8f)).fillMaxWidth().height(Guga.rem(0.3f)).background(colors.line)) {
                            if (f > 0f) Box(Modifier.fillMaxWidth(f).height(Guga.rem(0.3f)).background(colors.spot))
                        }
                    }
                }
                if (seen != null) DFact("进度", "已看 $seen 集" + (head.upNext?.takeIf { it.progress > 0f }?.episodeNo?.let { " · 当前第 $it 集" } ?: ""))
                DFact("首播", cnDate(series.premiere) ?: series.year?.toString())
                DFact("状态", series.status)
                DFact("出品", series.studios.take(2).joinToString(" / "))
                DFact("类型", series.genres.take(6).joinToString(" / "))
            }
            if (width == DWidth.Xl) {
                Spacer(Modifier.width(gut * 2))
                Column(Modifier.weight(3.4f)) {
                    DSec("后续分集")
                    val cur = head.upNext?.episodeNo
                    val next = episodes.orEmpty().filter { cur == null || (it.episodeNo ?: 0) > cur }.take(4)
                    for (e in next) {
                        DRow(Rules.episodeNo(e.episodeNo ?: 0), e.name, listOfNotNull((e.runtimeSec ?: series.runtimeSec)?.let { Rules.minutes(it) }, "已看".takeIf { e.played && e.progress <= 0f }).joinToString(" · "), { look(e.id) }, context = e)
                    }
                }
            }
        }


        Column(mark("eps").onGloballyPositioned { place.section = it.positionInParent().y }.padding(horizontal = m).padding(top = Guga.rem(DetailSpec.SECTION)).testTag("d-eps")) {
            val total = series.count
            val seen = if (total != null && series.unplayed != null) (total - series.unplayed).coerceAtLeast(0) else null
            DSec("分集", trailing = if (multi) listOfNotNull("${seasons.size} 季", total?.let { "共 ${thousands(it)} 集" }).joinToString(" · ") else listOfNotNull(total?.let { "共 $it 集" }, seen?.let { "已看 $it" }).joinToString(" · ").takeIf { it.isNotEmpty() })

            Row(Modifier.fillMaxWidth().padding(bottom = Guga.rem(1.6f)), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.6f))) {
                val name = season?.let { s -> if (s.number != null) "第 ${s.number} 季" else s.name } ?: "第 1 季"
                val count = slice.tally?.total ?: season?.episodes
                DBox(if (multi) ({ open = !open }) else null, open = open, label = "选季", tag = "d-season-dd") {
                    BasicText(name, style = Guga.song(rsp(1.35f), FontWeight.SemiBold), maxLines = 1)
                    seasonTally(null, count, slice.tally?.unaired ?: 0)?.let { BasicText(it, style = Guga.song(rsp(1.2f), color = colors.dim), maxLines = 1) }
                    if (multi) Icon(GuguIcon.ChevronDown, colors.ink, Guga.rem(1.4f))
                }
                if (multi) {
                    SeasonRuler(seasons, season, head.upNext?.seasonNo, ::pick, Modifier.weight(1f))
                    DKbd("[ ] 切换季", Modifier.padding(bottom = Guga.rem(0.8f)))
                } else Spacer(Modifier.weight(1f))
                com.gugaart.ui.download.rememberSeasonDownload(series.id, season)?.let { d ->
                    DBox(d.onClick, label = d.label, tag = "d-season-download") {
                        Icon(GuguIcon.Download, colors.ink, Guga.rem(1.4f))
                        BasicText(d.label, style = Guga.song(rsp(1.35f), FontWeight.SemiBold), maxLines = 1)
                    }
                }
                DBox({ if (season != null) markSeason = true }, label = "标记本季已看", tag = "d-season-seen") {
                    ProofTick(seasonSeen, size = Guga.rem(1.4f))
                    BasicText("标记本季已看", style = Guga.song(rsp(1.35f), FontWeight.SemiBold), maxLines = 1)
                }
            }

            if (open && multi) {
                Box(Modifier.zIndex(4f).fillMaxWidth().height(0.dp).wrapContentHeight(Alignment.Top, unbounded = true)) {
                    val two = seasons.size > 8
                    DSlip(Modifier.width(Guga.rem(if (two) 44f else 23f)).testTag("d-season-list")) {
                        val row: @Composable (Season) -> Unit = { s -> DSlipRow(if (s.number != null) "第 ${s.number} 季" else s.name, s.episodes?.let { "$it 集" }, s.id == season?.id, { pick(s) }) }
                        if (two) {
                            val half = (seasons.size + 1) / 2
                            Row {
                                Column(Modifier.weight(1f)) { for (s in seasons.take(half)) row(s) }
                                Column(Modifier.weight(1f)) { for (s in seasons.drop(half)) row(s) }
                            }
                        } else for (s in seasons) row(s)
                    }
                }
            }

            if (chosen != null) {
                EpisodePanel(
                    chosen, series, season, head.upNext?.id == chosen.id, ::closePanel,
                    Modifier.onGloballyPositioned { place.top = it.positionInParent().y; place.height = it.size.height }.padding(bottom = Guga.rem(2.8f)),
                )
            }
            SideEffect { place.shown = chosen?.id }

            if (pages.isNotEmpty()) {
                Row(Modifier.padding(bottom = Guga.rem(2f)).testTag("d-ranges"), horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.8f)), verticalAlignment = Alignment.CenterVertically) {
                    for (p in pages.take(30)) Chip(p.label, p.index == page, { page = p.index; sel = null })
                    val index = slice.tally?.index?.takeIf { it.size == slice.tally?.total }
                    if (index != null) EpisodeJump(Modifier.padding(start = Guga.rem(0.8f))) { n ->
                        val at = index.indexOfFirst { it.number == n }
                        if (at >= 0) {
                            page = at / EPISODE_PAGE
                            look(index[at].id)
                            pageFocus.requestFocus()
                        }
                        at >= 0
                    }
                }
            }
            val expected = expectedOnPage(slice.shown?.total ?: 0, page)
            when {
                slice.failed != null -> ErrorView(slice.failed!!, slice::retry)
                episodes == null -> DGrid(List(4) { it }, 4, gapY = Guga.rem(2.8f)) { Skeleton(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) }
                episodes.isEmpty() && expected <= 0 -> BasicText("暂无分集", Modifier.padding(vertical = Guga.rem(4f)), style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 1)
                else -> {

                    val rows = episodes.none { it.art.still != null }
                    val avail = (LocalWindowDp.current.width - m * 2).value
                    val missing = (expected - episodes.size).coerceAtLeast(0)
                    if (rows) {
                        val cols = autoColumns(avail, Guga.rem(DetailSpec.EP_ROW_MIN).value, (gut * 2).value)
                        val cells: List<Title?> = episodes + List(minOf(missing, 9)) { null }
                        DGrid(cells, cols, Modifier.testTag("d-ep-rows"), gapX = gut * 2) { e ->
                            if (e == null) Skeleton(Modifier.padding(vertical = Guga.rem(1.2f)).fillMaxWidth().height(Guga.rem(3.8f)))
                            else EpisodeLine(e, series, e.id == (sel ?: head.upNext?.id), { look(e.id) })
                        }
                    } else {
                        val cols = when (width) {
                            DWidth.Sm -> 3
                            DWidth.Md -> autoColumns(avail, Guga.rem(DetailSpec.EP_MIN).value, gut.value)
                            DWidth.Xl -> 8
                        }
                        val cells: List<Title?> = episodes + List(minOf(missing, 4)) { null }
                        DGrid(cells, cols, Modifier.testTag("d-ep-grid"), gapY = Guga.rem(2.8f)) { e ->
                            if (e == null) Column {
                                Skeleton(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                                Skeleton(Modifier.padding(top = Guga.rem(1.2f)).fillMaxWidth(0.7f).height(Guga.rem(1.4f)))
                            } else EpisodeCard(e, series, e.id == (sel ?: head.upNext?.id), { look(e.id) }, fallback = com.gugaart.ui.screens.detail.episodeStillFallback(e.episodeNo, seriesStills, series.art.backdrop))
                        }
                    }
                    if (missing > 0) BasicText("$missing 集未加载", Modifier.padding(top = Guga.rem(2f)).testTag("d-ep-missing"), style = Guga.song(rsp(1.2f), color = colors.dim), maxLines = 1)
                }
            }
        }


        if (series.people.isNotEmpty()) {
            Column(mark("cast").padding(top = Guga.rem(DetailSpec.SECTION))) {
                DSec("演职人员", Modifier.padding(horizontal = m), trailing = "${series.people.size} 位")
                DCastRow(series.people, { graph.open(it.id) })
            }
        }

        val stills = seriesStills
        val stillsShown = com.gugaart.ui.screens.detail.showStills(stills)

        val extras = com.gugaart.ui.screens.detail.rememberExtras(series)
        if (extras.isNotEmpty()) {
            Column(mark("extras").padding(top = Guga.rem(DetailSpec.SECTION))) {
                DSec("预告与花絮", Modifier.padding(horizontal = m), trailing = "${extras.size} 个")
                DExtras(extras)
            }
        }
        if (stillsShown) {
            Column(mark("stills").padding(top = Guga.rem(DetailSpec.SECTION))) {
                DSec("剧照", Modifier.padding(horizontal = m), trailing = "${stills.size} 张")
                DStills(stills)
            }
        }
        DSimilar(series)
        DEnd(listOfNotNull(series.name, series.year?.toString()).joinToString(" · "), Modifier.padding(horizontal = m))
    }
    season?.takeIf { markSeason }?.let { s ->
        MarkDialog("desktop-mark-season", seasonMarkCopy(s, toPlayed = !seasonSeen), { markSeason = false }) { graph.togglePlayed(chrome, s.id, seasonSeen) }
    }
    if (markAll) {
        MarkDialog("desktop-mark-all", wholeMarkCopy(series.name, toPlayed = !allSeen), { markAll = false }) { graph.togglePlayed(chrome, series.id, allSeen) }
    }
    }
}


@Composable
private fun MarkDialog(tag: String, copy: com.gugaart.ui.screens.detail.SeasonMarkCopy, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val colors = Guga.colors
    PaperDialog(tag, onDismiss = onDismiss, width = 44f) {
        BasicText(copy.title, style = Guga.song(rsp(2.6f), FontWeight.Black, letterSpacing = 0.06.em), maxLines = 2, overflow = TextOverflow.Ellipsis)
        copy.note?.let { BasicText(it, Modifier.padding(top = Guga.rem(1f)), style = Guga.song(rsp(1.35f), color = colors.dim), maxLines = 1) }
        Row(Modifier.fillMaxWidth().padding(top = Guga.rem(2.8f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f), Alignment.End)) {
            DeskButton("取消", onDismiss, icon = null, small = true, outline = true)
            DeskButton(
                copy.confirm,
                {
                    onDismiss()
                    onConfirm()
                },
                Modifier.testTag("$tag-ok"),
                icon = null,
                small = true,
            )
        }
    }
}


fun thousands(n: Int): String = n.toString().reversed().chunked(3).joinToString(",").reversed()


@Composable
private fun SeasonRuler(seasons: List<Season>, current: Season?, watching: Int?, onPick: (Season) -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Row(modifier.height(Guga.rem(3.6f)).testTag("d-ruler"), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (s in seasons) {
            val on = s.id == current?.id
            val hover = rememberHover()
            val press = rememberPressState()
            Column(
                Modifier.weight((s.episodes ?: 1).coerceAtLeast(1).toFloat()).hover(hover).deskFocusRing(press).pressable(press, label = "第 ${s.number} 季 · ${s.episodes ?: 0} 集", onClick = { onPick(s) }).testTag(if (on) "d-ruler-on" else "d-ruler-cell"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (rulerLabelled(s, seasons.size, current)) {
                    BasicText(s.number?.toString() ?: "·", style = Guga.numeral(rsp(1.05f), if (on) colors.ink else colors.dim), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                }
                Box(
                    Modifier.padding(top = Guga.rem(0.3f)).fillMaxWidth().height(Guga.rem(if (on) 2f else if (hover.value) 1.8f else 1.2f))
                        .background(if (on) colors.spot else if (hover.value) colors.faint else colors.ink.copy(alpha = 0.2f)),
                ) {
                    if (s.number != null && s.number == watching && !on) Box(Modifier.align(Alignment.TopCenter).width(Guga.rem(0.4f)).height(Guga.rem(0.4f)).background(colors.seal))
                }
            }
        }
    }
}


private class PanelPlace {
    var section = 0f
    var top = 0f
    var height = 0
    var back: Int? = null
    var asked by mutableIntStateOf(0)
    var shown by mutableStateOf<String?>(null)
}


@Composable
private fun EpisodeJump(modifier: Modifier = Modifier, onJump: (Int) -> Boolean) {
    val colors = Guga.colors
    var text by remember { mutableStateOf("") }
    var miss by remember { mutableStateOf(false) }
    Row(modifier.height(Guga.rem(3f)).border(1.dp, if (miss) colors.seal else colors.faint).padding(horizontal = Guga.rem(1.2f)), verticalAlignment = Alignment.CenterVertically) {
        BasicText("跳转到第", style = Guga.song(rsp(1.2f), color = colors.dim), maxLines = 1)
        BasicTextField(
            text,
            { s -> text = s.filter { it in '0'..'9' }.take(4); miss = false },
            Modifier.padding(horizontal = Guga.rem(0.4f)).width(Guga.rem(4f)).testTag("d-ep-jump").typingTarget().semantics { contentDescription = "跳转到指定集" },
            textStyle = Guga.numeral(rsp(1.5f), colors.ink).copy(textAlign = TextAlign.Center),
            singleLine = true,
            cursorBrush = SolidColor(colors.spot),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onAny = { text.toIntOrNull()?.let { n -> if (onJump(n)) text = "" else miss = true } }),
        )
        BasicText(if (miss) "集 · 不存在" else "集", style = Guga.song(rsp(1.2f), color = if (miss) colors.seal else colors.dim), maxLines = 1)
    }
}

private fun subOf(e: Title, series: Title, current: Boolean): String = listOfNotNull(
    (e.runtimeSec ?: series.runtimeSec)?.let { Rules.minutes(it) },
    cnDate(e.premiere)?.substringAfter("年 "),
    if (e.progress > 0f && e.positionSec != null) "已看至 ${Rules.clock(e.positionSec * 1000)}" else null,
).joinToString(" · ")


@Composable
private fun EpisodeNo(text: String, em: Float, seen: Boolean, current: Boolean, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    BasicText(
        text,
        modifier.drawWithContent {
            drawContent()
            if (seen) drawLine(colors.seal, Offset(0f, size.height * 0.52f), Offset(size.width, size.height * 0.52f), 1.5.dp.toPx())
        },
        style = Guga.numeral(rsp(em), if (current) colors.spot else colors.faint),
        maxLines = 1,
        softWrap = false,
    )
}


@Composable
private fun EpisodeCard(e: Title, series: Title, current: Boolean, onClick: () -> Unit, fallback: String? = null) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val seen = chrome.isPlayed(e.id, e.played && e.progress <= 0f)
    val hover = rememberHover()
    val press = rememberPressState()
    val no = e.episodeNo ?: 0

    Column(Modifier.fillMaxWidth().alpha(if (e.unaired) com.gugaart.ui.theme.GugaColors.UNAVAILABLE_ALPHA else 1f).hover(hover).then(if (e.unaired) Modifier else Modifier.contextClick(e)).deskFocusRing(press).pressable(press, enabled = !e.unaired, label = "第 $no 集 ${e.name}", onClick = onClick).testTag(if (e.unaired) "d-ep-card-unaired" else if (current) "d-ep-card-cur" else "d-ep-card")) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).border(1.dp, colors.line)) {
            val zoom = if (hover.value) 1.04f else 1f
            CoverImage(e.art.still ?: fallback, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; clip = false }, Framing(0.5f, 0.35f), alpha = if (seen) 0.6f else 1f) {
                HatchPlate("第 $no 集", Modifier.fillMaxSize(), caption = "NO STILL", textSize = rsp(2f))
            }
            if (e.progress > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(e.progress.coerceIn(0f, 1f)).height(Guga.rem(0.3f)).background(colors.spot))
            if (!e.unaired && hover.value) EpisodePlay(e, Modifier.align(Alignment.Center))
        }
        Row(Modifier.padding(top = Guga.rem(1.1f)), verticalAlignment = Alignment.CenterVertically) {
            EpisodeNo(Rules.episodeNo(no), 2.6f, seen, current, Modifier.padding(end = Guga.rem(1.2f)))
            Column(Modifier.weight(1f)) {
                BasicText(e.name, style = Guga.song(rsp(1.55f), FontWeight.Bold, if (current || hover.value) colors.spot else colors.ink, lineHeight = rsp(2.2f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(subOf(e, series, current), style = Guga.note(rsp(1.2f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (e.unaired) OutlineTag("未播出", rsp(1.1f), 1.dp, colors.dim) else TickButton(seen, "第 $no 集") { graph.togglePlayed(chrome, e.id, seen) }
        }
        if (e.overview.isNotEmpty()) BasicText(e.overview, Modifier.padding(top = Guga.rem(0.8f)), style = Guga.song(rsp(1.3f), color = colors.dim, lineHeight = rsp(2.15f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
private fun EpisodePlay(e: Title, modifier: Modifier = Modifier, small: Boolean = false) {
    val graph = LocalGraph.current
    val press = rememberPressState()
    val over = rememberHover()
    val size = if (small) DeskSpec.PLAY_MARK * 0.8f else DeskSpec.PLAY_MARK
    Box(modifier.hover(over).pressable(press, label = playLabel("第 ${e.episodeNo ?: 0} 集", e.progress)) { graph.play(e.id, e.positionSec?.takeIf { e.progress > 0f }?.times(1000)) }.testTag("d-ep-quick")) {
        PlayMark(solid = over.value, size = size)
    }
}


@Composable
private fun EpisodeLine(e: Title, series: Title, current: Boolean, onClick: () -> Unit) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val seen = chrome.isPlayed(e.id, e.played && e.progress <= 0f)
    val hover = rememberHover()
    val press = rememberPressState()
    val no = e.episodeNo ?: 0
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().alpha(if (e.unaired) com.gugaart.ui.theme.GugaColors.UNAVAILABLE_ALPHA else 1f).hover(hover).then(if (e.unaired) Modifier else Modifier.contextClick(e)).deskFocusRing(press).pressable(press, enabled = !e.unaired, label = "第 $no 集 ${e.name}", onClick = onClick).padding(vertical = Guga.rem(1.2f)).testTag(if (e.unaired) "d-ep-line-unaired" else "d-ep-line"), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(Guga.rem(5.6f)), contentAlignment = Alignment.CenterStart) {
                if (!e.unaired && hover.value) EpisodePlay(e, small = true) else EpisodeNo(no.toString(), 2.2f, seen, current)
            }
            Spacer(Modifier.width(Guga.rem(1.2f)))
            Column(Modifier.weight(1f)) {
                BasicText(e.name, style = Guga.song(rsp(1.5f), FontWeight.Bold, if (current || hover.value) colors.spot else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(subOf(e, series, current), style = Guga.note(rsp(1.2f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (e.unaired) OutlineTag("未播出", rsp(1.1f), 1.dp, colors.dim) else TickButton(seen, "第 $no 集") { graph.togglePlayed(chrome, e.id, seen) }
        }
        Rule()
    }
}


@Composable
internal fun TickButton(checked: Boolean, what: String, onClick: () -> Unit) {
    val press = rememberPressState()
    Box(Modifier.deskFocusRing(press).pressable(press, label = if (checked) "$what 标记未看" else "$what 标记已看", onClick = onClick).testTag("d-tick")) { ProofTick(checked, size = Guga.rem(1.4f)) }
}





@Composable
private fun EpisodePanel(e: Title, series: Title, season: Season?, resuming: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val seen = chrome.isPlayed(e.id, e.played && e.progress <= 0f)
    val no = e.episodeNo ?: 0

    val said = episodeLines(no, e.name)

    val full = rememberLoad("episode-full", e.id) { c -> c.titleOf(c.getItemShared(e.id)) }
    val tech = mediaRows(full.value?.sources?.firstOrNull())
    Column(modifier.testTag("d-ep-panel")) {
        Rule(strong = true)
        Row(Modifier.fillMaxWidth().padding(vertical = Guga.rem(2.4f))) {
            Box(Modifier.weight(5f).aspectRatio(16f / 9f).border(1.dp, colors.line)) {
                CoverImage(e.art.still ?: series.art.backdrop, Modifier.fillMaxSize(), Framing(0.5f, 0.3f)) { HatchPlate("第 $no 集", Modifier.fillMaxSize(), caption = "NO STILL", textSize = rsp(2.4f)) }
                if (e.progress > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(e.progress.coerceIn(0f, 1f)).height(Guga.rem(0.3f)).background(colors.spot))
            }
            Spacer(Modifier.width(Guga.dimens.gutter * 1.5f))
            Column(Modifier.weight(7f)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            listOfNotNull(season?.let { s -> if (s.number != null) "第 ${s.number} 季" else s.name }, said.number, "已看".takeIf { seen }).joinToString(" · "),
                            style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.spot, letterSpacing = 0.24.em),
                            maxLines = 1,
                        )
                        BasicText(said.title, Modifier.padding(top = Guga.rem(0.8f), bottom = Guga.rem(0.6f)), style = Guga.song(rsp(3f), FontWeight.Black, lineHeight = rsp(3.9f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    val press = rememberPressState()
                    Box(Modifier.deskFocusRing(press).pressable(press, label = "收起单集详情", onClick = onClose).padding(Guga.rem(0.4f)).testTag("d-ep-close")) { Icon(GuguIcon.X, colors.dim, Guga.rem(2f)) }
                }
                BasicText(
                    listOfNotNull(
                        (e.runtimeSec ?: series.runtimeSec)?.let { Rules.minutes(it) },
                        cnDate(e.premiere)?.let { "$it 首播" },
                        if (e.progress > 0f && e.positionSec != null) "已看至 ${Rules.clock(e.positionSec * 1000)}（${e.pct ?: 0}%）" else null,
                    ).joinToString(" · "),
                    style = Guga.note(rsp(1.3f), colors.dim),
                    maxLines = 1,
                )
                BasicText(e.overview.ifEmpty { "暂无简介" }, Modifier.padding(top = Guga.rem(1.4f), bottom = Guga.rem(2f)), style = Guga.song(rsp(1.5f), color = if (e.overview.isEmpty()) colors.dim else colors.dim, lineHeight = rsp(2.8f)), maxLines = 5, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(2f))) {
                    DButton(if (e.progress > 0f) "续看" else "播放本集", { graph.play(e.id, e.positionSec?.takeIf { e.progress > 0f }?.times(1000)) }, small = true, tag = "d-ep-play")
                    if (e.progress > 0f || resuming) DButton("从头播放", { graph.play(e.id, 0L) }, small = true, line = true, icon = GuguIcon.RotateCcw, tag = "d-ep-restart")
                    DAction(if (seen) "标记未看" else "标记已看", { graph.togglePlayed(chrome, e.id, seen) }, tag = "d-ep-seen") { ProofTick(seen, size = Guga.rem(1.4f)) }
                }
                if (tech.isNotEmpty()) {
                    Rule(Modifier.padding(top = Guga.rem(1.6f)))
                    BasicText(tech.joinToString("　") { "${it.label} ${it.text}" }, Modifier.padding(top = Guga.rem(1.2f)).testTag("d-ep-tech"), style = Guga.song(rsp(1.2f), color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Rule(strong = true)
    }
}





@Composable
internal fun DOverview(text: String, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val box = modifier.widthIn(max = Guga.rem(86f))
    when {
        text.isEmpty() -> BasicText("暂无简介", box.testTag("d-overview-none"), style = Guga.song(rsp(2.2f), color = colors.faint, lineHeight = rsp(3.96f)), maxLines = 2)
        text.length < DetailSpec.SHORT -> {
            val cap = dropCapLength(text)
            Row(box.testTag("d-overview-short"), verticalAlignment = Alignment.CenterVertically) {
                BasicText(text.substring(0, cap), Modifier.padding(end = Guga.rem(1.4f)), style = Guga.song(rsp(7.4f), FontWeight.Black, colors.spot, lineHeight = rsp(7.4f)), maxLines = 1)
                BasicText(text.substring(cap), Modifier.weight(1f), style = Guga.song(rsp(2.2f), lineHeight = rsp(3.96f)), maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
        else -> Overview(Rules.fold(text, DetailSpec.FOLD), box)
    }
}


@Composable
internal fun DSimilar(of: Title) {
    val graph = LocalGraph.current
    val similar = rememberLoad("similar", of.id) { com.gugaart.ui.data.loadSimilar(it, of.id, limit = 14) }
    val list = similar.value.orEmpty()
    if (list.isEmpty()) return
    val m = Guga.dimens.margin
    val gut = Guga.dimens.gutter
    val w = LocalWindowDp.current.width
    val n = when (dWidth()) {
        DWidth.Sm -> 6
        DWidth.Md -> 7
        DWidth.Xl -> 11
    }
    val card = (w - m * 2 - gut * (n - 1)) / n
    val scroll = rememberScrollState()
    Column(Modifier.padding(top = Guga.rem(DetailSpec.SECTION)).testTag("d-similar")) {
        DSec("相似", Modifier.padding(horizontal = m), trailing = "${list.size} 部")
        Box(Modifier.fillMaxWidth()) {
            KeepCardsInMargin(m) {
                Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = m), horizontalArrangement = Arrangement.spacedBy(gut)) {
                    for (t in list) com.gugaart.ui.components.PosterCard(t, card, { graph.open(t.id) }, Modifier.contextClick(t).deskFocusFrame(card * 1.5f))
                }
            }
            ScrollArrows(scroll, card, gut, m, top = card * 1.5f / 2 - Guga.rem(DeskSpec.ROW_ARROW) / 2, size = Guga.rem(DeskSpec.ROW_ARROW), tag = "d-similar")
        }
    }
}
