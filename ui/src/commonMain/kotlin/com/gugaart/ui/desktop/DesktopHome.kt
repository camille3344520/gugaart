package com.gugaart.ui.desktop

import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverFlow
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.IssueOdometer
import com.gugaart.ui.components.KeepCardsInMargin
import com.gugaart.ui.components.ScrollArrows
import com.gugaart.ui.components.SealSlot
import com.gugaart.ui.components.Skeleton
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.components.progressLine
import com.gugaart.ui.components.rememberCoverFlowState
import com.gugaart.ui.components.spot
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.ErrorKind
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.errorKindOf
import com.gugaart.ui.mascot.Byline
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.mascot.MascotPoseNamed
import com.gugaart.ui.mascot.NoteVoice
import com.gugaart.ui.mascot.rememberNoteVoice
import com.gugaart.ui.player.episodeLines
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.home.HomeData
import com.gugaart.ui.screens.home.HomeRows
import com.gugaart.ui.screens.home.HomeShelf
import com.gugaart.ui.screens.home.coverAction
import com.gugaart.ui.screens.home.coverKicker
import com.gugaart.ui.screens.home.coverNote
import com.gugaart.ui.screens.home.GAP_FAILED
import com.gugaart.ui.screens.home.HomeGap
import com.gugaart.ui.screens.home.HomeRetry
import com.gugaart.ui.screens.home.HomeStage
import com.gugaart.ui.screens.home.HomeStore
import com.gugaart.ui.screens.home.RETRY
import com.gugaart.ui.screens.home.RETRYING
import com.gugaart.ui.screens.home.RetrySlot
import com.gugaart.ui.screens.home.ShelfKind
import com.gugaart.ui.screens.home.WarmNextCovers
import com.gugaart.ui.screens.home.gap
import com.gugaart.ui.screens.home.gapPlate
import com.gugaart.ui.screens.home.onPage
import com.gugaart.ui.screens.home.rememberHome
import com.gugaart.ui.screens.home.rememberHomeRetry
import com.gugaart.ui.screens.home.staleLink
import com.gugaart.ui.screens.home.staleNote
import com.gugaart.ui.screens.home.rememberTocHint
import com.gugaart.ui.screens.home.tocBob
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.screens.withoutHidden
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.FrostPlates
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.withCover
import com.gugaart.ui.components.PictureSlot
import com.gugaart.ui.components.pictureRow
import com.gugaart.ui.components.rememberCoverBox
import com.gugaart.ui.components.rememberCoverPoster
import com.gugaart.ui.data.ImageSizing
import com.gugaart.ui.components.rememberPictureRow
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalWindowDp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.gugaart.ui.presswork.asCover
import com.gugaart.ui.wide.WhileOnTop





object DeskHomeSpec {

    const val KEY_PAPER = 0.62f

    const val SPREAD_MIN = 62f
    const val NAV = 11.6f





    const val COVER_MAX = 46f


    const val COVER_OF_COLUMN = 0.46f


    const val LEFT = 7f
    const val RIGHT = 5f


    const val STRIP_GAP = 2.4f
    const val STRIP_HEAD = 5.2f
    const val STRIP_CAPTION = 3f


    const val ROW_TOP = 0.4f
    const val ROW_CAPTION = 6.3f


    const val FEATURE_CAPTION = 7.6f
    const val STRIP_BOTTOM = 1.8f


    const val TIGHT = 46f


    const val LOGO_W = 40f
    const val LOGO_H = 11f
    const val LOGO_H_TIGHT = 8.6f
    const val LOGO_W_OF_COVER = 0.8f
    const val LOGO_H_OF_COVER = 0.21f


    val SECTION_NUDGE = 6.dp


    const val FEATURE_FROM = 0.5f


    const val FEATURE_SIDE_ROWS = 5


    const val FOLLOW = 5f


    const val SNAP_NEAR = 0.3f


    fun stripCount(windowWidthDp: Float): Int = when {
        windowWidthDp >= 2700f -> 8
        windowWidthDp >= 1900f -> 6
        else -> 5
    }
}


@Immutable
data class DeskSpread(val spread: Float, val cover: Float, val card: Float, val strip: Float) {
    val coverHeight: Float get() = cover * 1.5f
}


fun deskSpread(windowW: Float, windowH: Float, rem: Float, margin: Float, gutter: Float, resume: Boolean): DeskSpread {
    val spread = maxOf(windowH, DeskHomeSpec.SPREAD_MIN * rem)
    val n = DeskHomeSpec.stripCount(windowW)
    val card = if (resume) (windowW - margin * 2 - gutter * (n - 1)) / n else 0f
    val strip = (DeskHomeSpec.STRIP_HEAD + DeskHomeSpec.STRIP_BOTTOM + if (resume) DeskHomeSpec.STRIP_CAPTION else 0f) * rem + card * 9f / 16f
    val high = spread - (DeskHomeSpec.NAV + DeskHomeSpec.STRIP_GAP) * rem - strip
    val left = (windowW - margin * 2 - gutter * 2 - 1f) * DeskHomeSpec.LEFT / (DeskHomeSpec.LEFT + DeskHomeSpec.RIGHT)
    return DeskSpread(spread, minOf(DeskHomeSpec.COVER_MAX * rem, high / 1.5f, left * DeskHomeSpec.COVER_OF_COLUMN), card, strip)
}


fun deskTocSub(t: Title): String {
    val head = when {
        t.kind == Kind.Episode && t.episodeNo != null -> listOf(episodeLines(t.episodeNo, t.name.takeIf { it != t.seriesName }).line)
        t.kind == Kind.Movie -> listOfNotNull("电影", t.runtimeSec?.let { Rules.minutes(it) })
        else -> listOf("剧集")
    }
    val tail = if (t.progress <= 0f) "未看" else Rules.remaining(t.progress, t.runtimeSec) ?: "${t.pct}%"
    return (head + tail).joinToString(" · ")
}


fun featureOf(resume: List<Title>): Title? =
    resume.firstOrNull { it.progress > DeskHomeSpec.FEATURE_FROM && (it.art.thumb ?: it.art.backdrop) != null } ?: resume.firstOrNull()


fun homeSnapTarget(scroll: Float, tocY: Float): Float? {
    if (tocY <= 0f || scroll <= 0f || scroll >= tocY) return null
    return when {
        scroll < tocY * DeskHomeSpec.SNAP_NEAR -> 0f
        scroll > tocY * (1f - DeskHomeSpec.SNAP_NEAR) -> tocY
        else -> null
    }
}





@Composable
fun DesktopHomeScreen(today: Today) {
    val load = rememberHome()
    com.gugaart.ui.screens.home.RefreshOnReturn(load)

    com.gugaart.ui.data.BootContentMark(load.value != null)
    val data = load.onPage()?.withoutHidden(LocalChrome.current.resumeHidden)
    val forceLoading = LocalPreset.current.state == "load"
    when {
        data != null && !forceLoading -> DesktopHome(data, today, rememberHomeRetry(load.refreshing, load::retry), offline = load.error?.let { errorKindOf(it) != ErrorKind.Auth } == true, onRefresh = { com.gugaart.ui.screens.home.CoverDeck.requestNew(); load.retry() })
        load.error != null && !forceLoading -> DesktopErrorPage(load.error!!, load::retry)
        else -> DesktopHomeLoading(quiet = (!load.showSkeleton || HomeStore.reading) && !forceLoading)
    }
}

@Composable
private fun DesktopHome(data: HomeData, today: Today, retry: HomeRetry, offline: Boolean, onRefresh: () -> Unit) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val nav = LocalWideNav.current
    val shell = LocalDesktopShell.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val preset = LocalPreset.current
    val density = LocalDensity.current
    val win = LocalWindowDp.current
    val hour = LocalHour.current
    val scroll = rememberScrollState()
    val covers = data.covers
    val flow = rememberCoverFlowState(covers.size, preset.homeIssue)
    val issue = covers.getOrNull(flow.settled)
    val voice = rememberNoteVoice()
    val scope = rememberCoroutineScope()


    val anchors = remember { mutableStateMapOf<String, Float>() }
    val navPx = with(density) { (Guga.rem(DeskHomeSpec.NAV) + DeskHomeSpec.SECTION_NUDGE).toPx() }
    fun Modifier.anchor(key: String): Modifier = onGloballyPositioned { anchors[key] = it.positionInRoot().y + scroll.value }
    fun jump(key: String) {
        val y = anchors[key] ?: return
        scope.launch { scroll.animateScrollTo((y - navPx).toInt().coerceAtLeast(0)) }
    }


    WhileOnTop(issue?.id) {
        DesktopKeys.pageTarget = issue
        DesktopKeys.onArrow = { d ->
            if (scroll.value < 200) {
                flow.animateTo(flow.settled + d)
                true
            } else false
        }
        DesktopKeys.onEnter = {
            if (scroll.value < 200 && issue != null) {
                graph.play(issue.id, issue.positionSec?.times(1000))
                true
            } else false
        }
        onDispose {
            DesktopKeys.pageTarget = null
            DesktopKeys.onArrow = null
            DesktopKeys.onEnter = null
        }
    }
    WhileOnTop {
        nav.onReprint = {

            shell.reprints++
            flow.animateTo(0)
            scope.launch { scroll.animateScrollTo(0) }
            onRefresh()
            voice.say("首页已刷新")
        }
        onDispose { nav.onReprint = null }
    }



    val tocHint = rememberTocHint(com.gugugaga.ds.theme.UiMode.Desktop, voice)
    LaunchedEffect(tocHint.show) {
        if (tocHint.show) {
            snapshotFlow { scroll.value > 200 }.first { it }
            tocHint.seen()
        }
    }
    com.gugaart.ui.idle.CoverAutoFlip(flow, visible = { scroll.value < 200 })
    com.gugaart.ui.idle.CoverRotation {
        shell.reprints++
        flow.animateTo(0)
        onRefresh()
    }


    val state = preset.state


    val prefs = com.gugaart.ui.screens.settings.rememberGugaStore().prefs.collectAsState()
    val shown by remember(prefs) {
        derivedStateOf(structuralEqualityPolicy()) {
            com.gugaart.ui.screens.home.HomeRows.shown(prefs.value, com.gugaart.ui.screens.home.HomeRows.DESKTOP)
        }
    }
    val listed = remember(data, shown) { homeSections(data, shown) }

    val strip = issue != null && listed.firstOrNull() is HomeSection.Resume
    val sections = if (strip) listed.drop(1) else listed
    LaunchedEffect(state) { if (state == "mid") flow.anim.snapTo((preset.homeIssue + 0.45f).coerceAtMost((covers.size - 1).toFloat())) }
    LaunchedEffect(state, issue?.id) { if (state == "fav" && issue != null) chrome.favorites[issue.seriesId ?: issue.id] = true }
    val stateAnchor = when (state) {
        "toc" -> sections.firstOrNull()?.key
        "new", "hover", "focus" -> "new"
        "rows" -> "libs"
        "resume" -> "resume"
        else -> null
    }
    if (stateAnchor != null || state == "end") {
        val target = if (state == "end") Int.MAX_VALUE else anchors[stateAnchor]?.let { (it - navPx).toInt() }
        LaunchedEffect(target, scroll.maxValue) { if (target != null) scroll.scrollTo(target.coerceIn(0, scroll.maxValue)) }
    } else {

        LaunchedEffect(scroll) {
            snapshotFlow { scroll.isScrollInProgress to scroll.value }.collectLatest { (moving, v) ->
                if (moving) return@collectLatest
                val toc = anchors[sections.firstOrNull()?.key ?: "toc"]?.let { it - navPx } ?: return@collectLatest
                val to = homeSnapTarget(v.toFloat(), toc) ?: return@collectLatest
                delay(140)
                scroll.animateScrollTo(to.toInt())
            }
        }
    }

    val spread = deskSpread(win.width.value, win.height.value, Guga.rem(1f).value, dimens.margin.value, dimens.gutter.value, strip)
    val coverH = spread.coverHeight.dp


    val poster = rememberCoverPoster(issue?.art?.poster, spread.cover.dp)
    LaunchedEffect(poster, issue?.id) { chrome.spot = poster?.spot() }
    val coverBox = rememberCoverBox(spread.cover.dp)
    WarmNextCovers { next -> listOfNotNull(next.firstOrNull()?.art?.backdrop) + next.take(2).mapNotNull { t -> t.art.poster?.let { ImageSizing.sized(it, coverBox.width, coverBox.height) } } }

    DesktopPage(bleed = issue != null, scroll = scroll, bottom = Guga.rem(12f), modifier = Modifier.testTag("desktop-home")) {
        if (issue != null) {

            Box(Modifier.fillMaxWidth().height(spread.spread.dp).testTag("desktop-spread")) {

                val plates = remember { FrostPlates() }
                val plateW = win.width * (1f - DeskPlates.START)
                val storyW = (win.width - dimens.margin * 2 - dimens.gutter * 2) * (DeskHomeSpec.RIGHT / (DeskHomeSpec.LEFT + DeskHomeSpec.RIGHT))
                val issueW = with(LocalDensity.current) { Guga.type.issue.toDp() } * DeskPlates.ISSUE_W

                val words = ((1f - (dimens.margin + storyW - issueW) / plateW) * 100f).roundToInt() / 100f
                DeskPlate(
                    issue.art.backdrop, plateW, (spread.spread - spread.strip).dp * DeskPlates.SHARE, remember(words) { DeskPlates.cover(words) },
                    Modifier.align(Alignment.TopEnd).testTag("home-backdrop"), plates,
                )
                Row(
                    Modifier.padding(top = Guga.rem(DeskHomeSpec.NAV)).fillMaxWidth().height((spread.spread - spread.strip).dp - Guga.rem(DeskHomeSpec.NAV + DeskHomeSpec.STRIP_GAP)).padding(horizontal = dimens.margin),
                    verticalAlignment = Alignment.CenterVertically,
                ) {

                    Box(Modifier.weight(DeskHomeSpec.LEFT).height(coverH).clipToBounds(), contentAlignment = Alignment.Center) {
                        CoverFlow(
                            flow,
                            remember(covers) { covers.map { it.art.poster } },
                            cardWidth = spread.cover.dp,
                            names = remember(covers) { covers.map { it.displayName } },
                            onClick = { i -> covers.getOrNull(i)?.let { graph.open(it.seriesId ?: it.id) } },
                            issues = remember(covers) { covers.map { it.asCover() } },
                        )
                    }
                    Spacer(Modifier.width(dimens.gutter))

                    Box(Modifier.width(1.dp).height(coverH).background(colors.line).testTag("desktop-spine"))
                    Spacer(Modifier.width(dimens.gutter))
                    CoverStory(issue, covers.size, flow, coverH, Modifier.weight(DeskHomeSpec.RIGHT), voice, hour, today)
                }
                HomeStrip(
                    data, sections, scroll, retry, offline, resume = strip, card = spread.card.dp, first = tocHint.show,
                    note = coverNote(issue, data.arrivals, hour, today.day), voice = voice,
                    onJump = { key ->
                        tocHint.seen()
                        jump(key)
                    },
                    modifier = Modifier.align(Alignment.BottomStart).height(spread.strip.dp),
                )
            }
            Spacer(Modifier.height(dimens.sectionGap))
        }


        Column(Modifier.fillMaxWidth()) {

            if (offline && issue == null) DeskOffline(retry, Modifier.padding(horizontal = dimens.margin).padding(bottom = Guga.rem(2f)))
            var first = true
            for (s in sections) androidx.compose.runtime.key(s.key) {
                val top = if (first) 0.dp else dimens.sectionGap
                first = false
                when (s) {
                    is HomeSection.Resume -> Column(Modifier.padding(top = top).padding(horizontal = dimens.margin).anchor(s.key)) {
                        val xl = win.width.value >= DeskSpec.XL_FROM
                        DeskSection("继续观看") { ResumeNotes(data, retry, noteFirst = true) }

                        if (data.resume.isEmpty()) DeskGap(s.key, data.gap(HomeRows.RESUME), retry, 2, 16f / 9f * if (xl) 1.2f else 1f, margin = 0.dp, gutter = dimens.gutter * 2, foot = DeskHomeSpec.FEATURE_CAPTION)
                        else ResumeBlock(data.resume, xl)
                    }
                    is HomeSection.Latest -> Column(Modifier.padding(top = top).anchor(s.key)) {

                        var picked by rememberSaveable { mutableStateOf<String?>(null) }
                        val band = data.arrivals.firstOrNull { it.library.id == picked } ?: data.arrivals.firstOrNull()
                        DeskSection("最近添加", Modifier.padding(horizontal = dimens.margin)) {

                            staleNote(data.gaps[band?.library?.id], retry.busy)?.let { SectionNote(it, retry.go, staleLink(retry.busy)) }
                            Row(Modifier.alignByBaseline(), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.8f))) {
                                for (a in data.arrivals) SegTab(a.library.name, a === band) { picked = a.library.id }
                            }
                        }
                        if (band == null) DeskGap(s.key, data.gap(HomeRows.LATEST), retry, DeskSpec.rowCount(win.width.value), 2f / 3f, caption = true)
                        else PosterRow(band.titles, hoverIndex = if (state == "hover") 2 else -1, focusIndex = if (state == "focus") 2 else -1, key = band.library.id, page = scroll)
                    }
                    is HomeSection.Libraries -> Column(Modifier.padding(top = top).padding(horizontal = dimens.margin).anchor(s.key)) {
                        DeskSection("媒体库") { SectionNote("${data.libraries.size} 个媒体库") }
                        LibraryCells(data, mini = win.width.value > 1280f, scroll)
                    }
                    is HomeSection.Shelf -> Column(Modifier.padding(top = top).anchor(s.key)) {
                        DeskSection(s.foldLabel, Modifier.padding(horizontal = dimens.margin)) {

                            val lib = s.shelf.library
                            staleNote(data.gap(s.shelf.key), retry.busy)?.let { SectionNote(it, retry.go, staleLink(retry.busy)) }
                            if (lib != null) SectionNote(lib.titles?.let { "全部 $it 部 →" } ?: "全部 →", { graph.nav.navigate(Route.Library(lib.id)) }) else SectionNote("最近添加")
                        }
                        PosterRow(s.shelf.titles, key = s.key, page = scroll)
                    }
                    is HomeSection.Blank -> Column(Modifier.padding(top = top).anchor(s.key)) {
                        DeskSection(s.foldLabel, Modifier.padding(horizontal = dimens.margin)) { }
                        DeskGap(s.key, s.gap, retry, DeskSpec.rowCount(win.width.value), 2f / 3f, caption = true)
                    }
                }
            }

            Row(
                Modifier
                    .padding(top = Guga.rem(7f))
                    .padding(horizontal = dimens.margin)
                    .fillMaxWidth()
                    .drawBehind { drawLine(colors.ink, Offset(0f, 0.5.dp.toPx()), Offset(size.width, 0.5.dp.toPx()), 1.dp.toPx()) }
                    .padding(top = Guga.rem(2.4f))
                    .testTag("desktop-home-end"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MascotPoseNamed("打盹", Guga.rem(9f))
                Spacer(Modifier.width(Guga.rem(1.6f)))
                Column(Modifier.weight(1f)) {
                    val total = data.libraries.sumOf { it.titles ?: 0 }
                    BasicText("片单根据媒体库自动生成" + (if (total > 0) " · 共 $total 部" else ""), style = Guga.song(rsp(1.3f), color = colors.dim, lineHeight = rsp(2.2f)))
                    if (LocalGugaPrefs.current.mascotSpeaks) {
                        MascotLines.pick("home.end", hour = hour, seed = today.day)?.let { BasicText(it, style = Guga.note(rsp(1.3f), colors.dim)) }
                    }
                }
                BasicText("咕咕嘎嘎 · VOL. ${today.volume + shell.reprints}\n${today.date}", style = Guga.note(rsp(1.2f), colors.dim).copy(textAlign = TextAlign.End, lineHeight = rsp(2.16f)))
            }
        }
    }
}


private sealed interface HomeSection {
    val key: String
    val foldLabel: String

    data class Resume(val count: Int) : HomeSection {
        override val key = "resume"
        override val foldLabel = "继续观看"
    }

    data object Latest : HomeSection {
        override val key = "new"
        override val foldLabel = "最近添加"
    }

    data object Libraries : HomeSection {
        override val key = "libs"
        override val foldLabel = "媒体库"
    }

    data class Shelf(val shelf: HomeShelf) : HomeSection {
        override val key = "shelf-${shelf.key}"
        override val foldLabel = shelf.name
    }


    data class Blank(val kind: ShelfKind, val gap: HomeGap) : HomeSection {
        override val key = "shelf-${kind.name.lowercase()}"
        override val foldLabel = kind.label
    }
}

private fun homeSections(data: HomeData, shown: List<String>): List<HomeSection> = shown.mapNotNull { id ->
    when (id) {
        HomeRows.RESUME -> HomeSection.Resume(data.resumeTotal).takeIf { data.resume.isNotEmpty() || data.gap(id) != null }
        HomeRows.LATEST -> HomeSection.Latest.takeIf { data.arrivals.isNotEmpty() || data.gap(id, shown) != null }
        HomeRows.LIBS -> HomeSection.Libraries.takeIf { data.libraries.isNotEmpty() }
        else -> data.shelves.firstOrNull { it.key == id }?.let { HomeSection.Shelf(it) }
            ?: data.gap(id, shown)?.let { gap -> HomeSection.Blank(ShelfKind.entries.first { it.name.lowercase() == id }, gap) }
    }
}





@Composable
private fun CoverStory(issue: Title, count: Int, flow: com.gugaart.ui.components.CoverFlowState, height: Dp, modifier: Modifier, voice: NoteVoice, hour: Int, today: Today) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val tight = height < Guga.rem(DeskHomeSpec.TIGHT)
    val follow = Modifier.withCover(flow, Guga.rem(DeskHomeSpec.FOLLOW))
    Column(modifier.height(height)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.8f))) {

            val lift = with(LocalDensity.current) { (Guga.type.issue.toPx() * 0.24f).toDp() }
            IssueOdometer({ flow.position }, count, Modifier.offset(y = -lift))
            if (count > 1) Row(Modifier.padding(start = Guga.rem(1.2f)).offset(y = -lift - Guga.rem(1.5f)).testTag("cover-ticks"), horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.8f))) {
                ArrowKey("←", "上一部") { flow.animateTo(flow.settled - 1) }
                ArrowKey("→", "下一部") { flow.animateTo(flow.settled + 1) }
            }
        }
        Spacer(Modifier.weight(1f))
        BasicText(
            (coverKicker(issue) + listOfNotNull(issue.rating?.let { "★ $it" })).joinToString(" · "),
            follow,
            style = Guga.song(rsp(1.3f), FontWeight.SemiBold, letterSpacing = 0.2.em),
            color = { colors.spot },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val logoPress = rememberPressState()
        TitleLogo(
            issue.displayName,
            issue.art.logo,

            width = maxOf(Guga.rem(DeskHomeSpec.LOGO_W), height * DeskHomeSpec.LOGO_W_OF_COVER),
            height = if (tight) Guga.rem(DeskHomeSpec.LOGO_H_TIGHT) else maxOf(Guga.rem(DeskHomeSpec.LOGO_H), height * DeskHomeSpec.LOGO_H_OF_COVER),
            modifier = follow.padding(top = Guga.rem(1.2f)).pressable(logoPress, label = issue.displayName, focusable = false) { graph.open(issue.seriesId ?: issue.id) },
            textOnly = LocalPreset.current.textTitles,
        )
        issue.lead?.let {
            BasicText(
                it,
                follow.padding(top = Guga.rem(1.6f)).widthIn(max = Guga.rem(54f)),
                style = Guga.song(rsp(1.7f), lineHeight = rsp(1.7f * 1.75f)),
                maxLines = if (tight) 2 else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val favId = issue.seriesId ?: issue.id
        val fav = chrome.isFavorite(favId, issue.favorite && issue.kind != Kind.Episode)
        Row(Modifier.fillMaxWidth().padding(top = Guga.rem(2.2f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.8f))) {
            DeskButton(coverAction(issue), { graph.play(issue.id, issue.positionSec?.times(1000)) }, Modifier.progressLine(issue.progress, colors.spot))
            DeskLink("详情", { graph.open(favId) })
            DeskLink("收藏", {
                graph.toggleFavorite(chrome, favId, fav)
                voice.say(MascotLines.pick(if (fav) "fav.off" else "fav.on", hour = hour, seed = issue.id.hashCode() + today.day))
            }, active = fav)
            SealSlot(fav, size = Guga.rem(3.6f))
            Spacer(Modifier.weight(1f))
            BasicText(Rules.progressLabel(issue.progress, issue.runtimeSec, phone = false, played = issue.played), style = Guga.note(rsp(1.3f), colors.dim), maxLines = 1)
        }
    }
}





@Composable
private fun HomeStrip(data: HomeData, sections: List<HomeSection>, page: ScrollState, retry: HomeRetry, offline: Boolean, resume: Boolean, card: Dp, first: Boolean, note: String?, voice: NoteVoice, onJump: (String) -> Unit, modifier: Modifier = Modifier) {
    val graph = LocalGraph.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    Column(modifier.fillMaxWidth().testTag("desktop-fold")) {
        Row(
            Modifier.padding(horizontal = dimens.margin).fillMaxWidth().height(Guga.rem(DeskHomeSpec.STRIP_HEAD)).deskTwinRule(colors.ink).padding(top = DeskSpec.RULE_THICK + DeskSpec.RULE_GAP),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.8f)),
        ) {
            if (resume) Row(horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                BasicText("继续观看", Modifier.alignByBaseline(), style = Guga.song(rsp(2.2f), FontWeight.Black, letterSpacing = 0.1.em), maxLines = 1)
                ResumeNotes(data, retry, noteFirst = false)
            } else FoldTitle(first) { sections.firstOrNull()?.let { onJump(it.key) } }

            if (offline) DeskOffline(retry, Modifier.weight(1f))
            else Row(Modifier.weight(1f).testTag("editor-note"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.9f))) {
                val prefs = LocalGugaPrefs.current
                if (prefs.showMascot) {
                    Byline(Guga.rem(3f))
                    val text = if (prefs.mascotSpeaks) voice.spoken ?: note else null
                    if (text != null) BasicText(text, style = Guga.note(rsp(1.35f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            for (s in sections) FoldEntry(s.foldLabel) { onJump(s.key) }
            if (resume && sections.isNotEmpty()) FoldTitle(first) { onJump(sections.first().key) }
        }
        if (resume && data.resume.isEmpty()) DeskGap("resume", data.gap(HomeRows.RESUME), retry, DeskHomeSpec.stripCount(LocalWindowDp.current.width.value), 16f / 9f)
        else if (resume) ResumeStrip(data.resume, card, page)
    }
}


@Composable
private fun RowScope.ResumeNotes(data: HomeData, retry: HomeRetry, noteFirst: Boolean) {
    val graph = LocalGraph.current
    if (data.resume.isEmpty()) return
    val stale = staleNote(data.gap(HomeRows.RESUME), retry.busy)
    if (stale != null && noteFirst) SectionNote(stale, retry.go, staleLink(retry.busy))
    SectionNote("${data.resumeTotal} 部", { graph.nav.navigate(Route.History()) })
    if (stale != null && !noteFirst) SectionNote(stale, retry.go, staleLink(retry.busy))
}


@Composable
private fun DeskOffline(retry: HomeRetry, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Row(modifier.testTag("desktop-offline"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.9f))) {
        BasicText("离线", Modifier.background(colors.seal).padding(horizontal = Guga.rem(0.6f), vertical = Guga.rem(0.2f)), style = Guga.song(rsp(1.2f), FontWeight.Black, colors.ink), maxLines = 1)
        BasicText("无法连接服务器，显示缓存内容", Modifier.weight(1f, fill = false), style = Guga.song(rsp(1.35f), color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        DeskLink(if (retry.busy) RETRYING else RETRY, retry.go)
    }
}





@Composable
private fun DeskGap(key: String, gap: HomeGap?, retry: HomeRetry, n: Int, shape: Float, margin: Dp = Guga.dimens.margin, caption: Boolean = false, gutter: Dp = Guga.dimens.gutter, foot: Float = 0f) {
    val card = (LocalWindowDp.current.width - Guga.dimens.margin * 2 - gutter * (n - 1)) / n
    val room = if (caption) Modifier.padding(top = Guga.rem(DeskHomeSpec.ROW_TOP), bottom = Guga.rem(DeskHomeSpec.ROW_CAPTION)) else Modifier.padding(bottom = Guga.rem(foot))
    Box(room.padding(horizontal = margin).fillMaxWidth().height(card / shape).testTag("desktop-gap-$key"), contentAlignment = Alignment.Center) {
        if (gap != HomeGap.Failed) Row(horizontalArrangement = Arrangement.spacedBy(gutter)) { repeat(n) { Skeleton(Modifier.width(card).aspectRatio(shape)) } }
        else {
            Box(Modifier.matchParentSize().gapPlate())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.8f))) {
                BasicText(GAP_FAILED, style = Guga.song(rsp(1.5f), color = Guga.colors.dim), maxLines = 1)
                RetrySlot(Guga.song(rsp(1.4f), FontWeight.SemiBold)) { DeskLink(if (retry.busy) RETRYING else RETRY, retry.go, Modifier.testTag("home-gap-retry")) }
            }
        }
    }
}


@Composable
private fun ResumeStrip(resume: List<Title>, card: Dp, page: ScrollState) {
    val dimens = Guga.dimens
    val scroll = rememberStripScroll(with(LocalDensity.current) { (card + dimens.gutter).toPx() }, front = remember(resume) { resume.map { it.id } })
    val turns = rememberPictureRow(page, scroll, card, dimens.gutter, dimens.margin)
    Box(Modifier.fillMaxWidth().pictureRow(turns, direct = false)) {
        KeepCardsInMargin(dimens.margin) {
            Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = dimens.margin).testTag("desktop-resume-row"), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                for ((i, t) in resume.withIndex()) PictureSlot(turns, i) { ResumeStill(t, card) }
            }
        }
        ScrollArrows(scroll, card, dimens.gutter, dimens.margin, top = card * 9f / 32f - Guga.rem(DeskSpec.ROW_ARROW) / 2, size = Guga.rem(DeskSpec.ROW_ARROW), tag = "desk-resume")
    }
}


internal fun resumeTail(t: Title, fits: (String) -> Boolean): String {
    if (t.progress <= 0f) return "未看"
    val left = Rules.remaining(t.progress, t.runtimeSec) ?: return "${t.pct}%"
    return if (t.pct == null || fits(left)) left else "${t.pct}%"
}


@Composable
private fun ResumeStill(t: Title, width: Dp) {
    val graph = LocalGraph.current
    val colors = Guga.colors
    val hover = rememberHover()
    val press = rememberPressState()
    Column(Modifier.width(width).hover(hover).onRightClick { DesktopContextMenu.open(t, it) }.testTag("desktop-resume-card")) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).deskFocusRing(press).pressGraphics(press)
                .pressable(press, label = playLabel(t.displayName, t.progress)) { graph.play(t.id, t.positionSec?.times(1000)) }
                .border(1.dp, colors.ink.copy(alpha = if (hover.over) 0.5f else 0.2f)).progressLine(t.progress, colors.spot, thickness = Guga.rem(0.3f), outside = false),
        ) {
            CoverImage(t.art.thumb ?: t.art.backdrop, Modifier.fillMaxSize(), Framing(0.5f, 0.35f)) { HatchPlate(Rules.monogram(t.displayName, person = false), Modifier.fillMaxSize()) }
            if (hover.over) PlayMark(true, Modifier.align(Alignment.Center))
        }
        val words = rememberPressState()
        val over = rememberHover()
        val name = Guga.song(rsp(1.5f), FontWeight.Bold)
        val note = Guga.note(rsp(1.25f), colors.dim)
        val no = if (t.kind == Kind.Episode) t.episodeNo?.let { "第 $it 集" } else null
        val gap = Guga.rem(0.8f)
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val tail = remember(t, width, name, note, density) {
            fun w(text: String, style: TextStyle) = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width
            val room = with(density) { width.toPx() - gap.toPx() * if (no == null) 2 else 3 } - w(t.displayName, name) - (no?.let { w(it, name) } ?: 0)
            resumeTail(t) { w(it, note) <= room }
        }
        Row(
            Modifier.fillMaxWidth().height(Guga.rem(DeskHomeSpec.STRIP_CAPTION)).hover(over).pressable(words, label = t.displayName, focusable = false) { graph.open(t.seriesId ?: t.id) },
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            val ink = if (over.over) colors.spot else colors.ink
            BasicText(t.displayName, Modifier.weight(1f, fill = false).alignByBaseline(), style = name.copy(color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (no != null) BasicText(no, Modifier.alignByBaseline(), style = name.copy(color = ink), maxLines = 1)
            Spacer(Modifier.weight(0.001f))
            BasicText(tail, Modifier.alignByBaseline(), style = note, maxLines = 1)
        }
    }
}

@Composable
private fun ArrowKey(text: String, label: String, onClick: () -> Unit) {
    val press = rememberPressState()
    Box(Modifier.pressGraphics(press).pressable(press, label = label, focusable = false, onClick = onClick)) { Kbd(text, Modifier.background(Guga.colors.paper.copy(alpha = DeskHomeSpec.KEY_PAPER))) }
}

@Composable
private fun FoldEntry(label: String, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()

    BasicText(label, Modifier.hover(hover).deskFocusRing(press).pressable(press, label = label, onClick = onClick), style = Guga.song(rsp(1.45f), FontWeight.SemiBold, if (hover.over) colors.spot else colors.ink), maxLines = 1)
}


@Composable
private fun FoldTitle(first: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val bob = tocBob(first)
    val bobAmp = Guga.rem(0.4f)
    val ink = if (first) colors.onInk else colors.ink
    Row(
        Modifier
            .deskFocusRing(press)
            .pressable(press, label = "片单", onClick = onClick)
            .then(if (first) Modifier.background(colors.ink).padding(horizontal = Guga.rem(1.2f), vertical = Guga.rem(0.4f)) else Modifier)
            .testTag("fold-title"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.9f)),
    ) {
        BasicText("片单", style = Guga.song(rsp(1.5f), FontWeight.Black, ink, letterSpacing = 0.16.em), maxLines = 1)
        BasicText("↓", Modifier.graphicsLayer { translationY = bobAmp.toPx() * bob() }, style = Guga.song(rsp(1.5f), FontWeight.Black, if (first) ink else colors.spot), maxLines = 1)
    }
}


@Composable
internal fun RowScope.SegTab(text: String, on: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    BasicText(
        text,
        Modifier
            .hover(hover)
            .deskFocusRing(press)
            .pressable(press, label = text, onClick = onClick)
            .drawBehind { if (on) drawLine(colors.spot, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
            .padding(bottom = Guga.rem(0.3f))
            .testTag(if (on) "seg-on" else "seg-off"),
        style = Guga.song(rsp(1.25f), FontWeight.SemiBold, if (on || hover.over) colors.ink else colors.dim),
        maxLines = 1,
    )
}


@Composable
private fun ResumeRow(number: Int, t: Title, modifier: Modifier = Modifier) {
    val graph = LocalGraph.current
    DeskTocRow(
        Rules.episodeNo(number), t.displayName, deskTocSub(t), t.art.thumb ?: t.art.backdrop, t.progress, { graph.open(t.seriesId ?: t.id) }, modifier, menu = t,
        onPlay = { graph.play(t.id, t.positionSec?.times(1000)) },
    )
}




@Composable
private fun ResumeBlock(resume: List<Title>, xl: Boolean) {
    val feat = featureOf(resume) ?: return
    val rest = resume.filter { it !== feat }
    val gap = Guga.dimens.gutter * 2
    if (xl) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            FeatureCard(feat, Modifier.weight(5f))
            Column(Modifier.weight(7f)) { TwoColumns(rest, 2, gap) }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            FeatureCard(feat, Modifier.weight(1f))
            Column(Modifier.weight(1f)) {
                for ((i, t) in rest.take(DeskHomeSpec.FEATURE_SIDE_ROWS).withIndex()) ResumeRow(i + 2, t)
            }
        }
        TwoColumns(rest.drop(DeskHomeSpec.FEATURE_SIDE_ROWS), DeskHomeSpec.FEATURE_SIDE_ROWS + 2, gap)
    }
}

@Composable
private fun TwoColumns(rows: List<Title>, firstNumber: Int, gap: Dp) {
    for ((r, pair) in rows.chunked(2).withIndex()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            for ((c, t) in pair.withIndex()) ResumeRow(firstNumber + r * 2 + c, t, Modifier.weight(1f))
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}


@Composable
private fun FeatureCard(t: Title, modifier: Modifier = Modifier) {
    val graph = LocalGraph.current
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val play = { graph.play(t.id, t.positionSec?.times(1000)) }
    Column(modifier.hover(hover).onRightClick { DesktopContextMenu.open(t, it) }.testTag("desktop-feature")) {
        val picturePress = rememberPressState()
        val picture = rememberHover()
        Box(

            Modifier.fillMaxWidth().aspectRatio(16f / 9f).hover(picture).pressGraphics(picturePress).pressable(picturePress, label = playLabel(t.displayName, t.progress), focusable = false, onClick = play)
                .border(1.dp, colors.line).progressLine(t.progress, colors.spot, thickness = Guga.rem(0.4f), outside = false).testTag("desktop-feature-play"),
        ) {
            CoverImage(t.art.thumb ?: t.art.backdrop, Modifier.fillMaxSize(), Framing(0.5f, 0.35f)) { HatchPlate(Rules.monogram(t.displayName, person = false), Modifier.fillMaxSize()) }
            if (hover.over) PlayMark(picture.over, Modifier.align(Alignment.Center), size = DeskSpec.PLAY_MARK_L)
        }
        Row(Modifier.fillMaxWidth().padding(top = Guga.rem(1.6f)), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Guga.rem(2f))) {
            BasicText("01", style = Guga.numeral(rsp(6f)).copy(lineHeight = rsp(5.4f)), maxLines = 1)
            val words = rememberHover()
            Column(Modifier.weight(1f).hover(words).deskFocusRing(press).pressGraphics(press).pressable(press, label = t.displayName) { graph.open(t.seriesId ?: t.id) }.testTag("desktop-feature-open")) {
                BasicText(t.displayName, style = Guga.song(rsp(2.4f), FontWeight.Black, if (words.over) colors.spot else colors.ink, letterSpacing = 0.04.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(deskTocSub(t), Modifier.padding(top = Guga.rem(0.4f)), style = Guga.note(rsp(1.35f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DeskButton(if (t.progress > 0f) "续看" else "播放", play, small = true)
        }
    }
}






@Composable
internal fun PosterRow(titles: List<Title>, hoverIndex: Int = -1, focusIndex: Int = -1, key: Any? = null, numbered: Boolean = true, page: ScrollState? = null) {
    val graph = LocalGraph.current
    val dimens = Guga.dimens
    val win = LocalWindowDp.current
    val n = DeskSpec.rowCount(win.width.value)
    val cardW = (win.width - dimens.margin * 2 - dimens.gutter * (n - 1)) / n
    val scroll = rememberStripScroll(with(LocalDensity.current) { (cardW + dimens.gutter).toPx() }, key)
    val top = Guga.rem(DeskHomeSpec.ROW_TOP)
    val turns = if (page == null) null else rememberPictureRow(page, scroll, cardW, dimens.gutter, dimens.margin)
    Box(Modifier.fillMaxWidth().then(if (turns == null) Modifier else Modifier.pictureRow(turns, direct = false))) {
        KeepCardsInMargin(dimens.margin) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = dimens.margin).padding(top = top, bottom = Guga.rem(1f)).testTag("desktop-poster-row"),
                horizontalArrangement = Arrangement.spacedBy(dimens.gutter),
            ) {
                for ((i, t) in titles.withIndex()) PictureSlot(turns, i) {
                    DeskPosterCard(t, cardW, number = if (numbered) Rules.episodeNo(i + 1) else null, forceHover = i == hoverIndex, forceFocus = i == focusIndex) { graph.open(it.id) }
                }
            }
        }

        ScrollArrows(scroll, cardW, dimens.gutter, dimens.margin, top = top + cardW * 1.5f / 2 - Guga.rem(DeskSpec.ROW_ARROW) / 2, size = Guga.rem(DeskSpec.ROW_ARROW), tag = "desk-row")
    }
}


@Composable
private fun LibraryCells(data: HomeData, mini: Boolean, page: ScrollState) {
    val graph = LocalGraph.current
    val nav = LocalWideNav.current
    val colors = Guga.colors

    val turns = rememberPictureRow(page, data.libraries.size) { 0 }

    val counting = data.stage != HomeStage.Full
    Row(Modifier.fillMaxWidth().pictureRow(turns, direct = false).height(IntrinsicSize.Min).drawBehind { drawLine(colors.ink, Offset(0f, 0.5.dp.toPx()), Offset(size.width, 0.5.dp.toPx()), 1.dp.toPx()) }.testTag("desktop-lib-cells")) {
        for ((i, lib) in data.libraries.withIndex()) {
            val press = rememberPressState()
            val hover = rememberHover()
            val posters = data.arrivals.firstOrNull { it.library.id == lib.id }?.titles.orEmpty().take(4)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .hover(hover)
                    .drawBehind {
                        if (hover.over) drawRect(colors.ink.copy(alpha = 0.05f))
                        val w = 1.dp.toPx()
                        if (i == 0) drawLine(colors.line, Offset(w / 2, 0f), Offset(w / 2, size.height), w)
                        drawLine(colors.line, Offset(size.width - w / 2, 0f), Offset(size.width - w / 2, size.height), w)
                        drawLine(colors.line, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
                    }
                    .deskFocusRing(press)
                    .pressable(press, label = lib.name) { graph.nav.navigate(Route.Library(lib.id)) }
                    .padding(start = Guga.rem(2f), end = Guga.rem(2f), top = Guga.rem(2f), bottom = Guga.rem(1.8f))
                    .testTag("desktop-lib-cell"),
            ) {
                BasicText(lib.name, Modifier.padding(bottom = Guga.rem(1.4f)), style = Guga.song(rsp(2.6f), FontWeight.Black, if (hover.over) colors.spot else colors.ink, letterSpacing = 0.1.em), maxLines = 1, overflow = TextOverflow.Ellipsis)

                Row(verticalAlignment = Alignment.Bottom) {
                    if (lib.titles == null && counting) BasicText(" ", style = Guga.numeral(rsp(4f)).copy(lineHeight = rsp(4f)), maxLines = 1)
                    lib.titles?.let {
                        BasicText(it.toString(), style = Guga.numeral(rsp(4f)).copy(lineHeight = rsp(4f)), maxLines = 1)
                        BasicText(if (lib.kind == "boxsets") "套" else "部", Modifier.padding(start = Guga.rem(0.6f), bottom = Guga.rem(0.5f)), style = Guga.song(rsp(1.2f), color = colors.dim), maxLines = 1)
                    }
                }

                if (mini && (posters.isNotEmpty() || data.gaps[lib.id] != null)) {
                    Row(Modifier.fillMaxWidth().padding(top = Guga.rem(1.6f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.6f))) {
                        for (p in posters) PictureSlot(turns, i) { CoverImage(p.art.poster, Modifier.weight(1f).aspectRatio(2f / 3f), Framing(0.5f, 0.5f), alpha = 0.85f) { HatchPlate("", Modifier.fillMaxSize()) } }
                        repeat(4 - posters.size) { Spacer(Modifier.weight(1f).aspectRatio(2f / 3f)) }
                    }
                }
            }
        }
    }
}


@Composable
private fun DesktopHomeLoading(quiet: Boolean) {
    val colors = Guga.colors
    val dimens = Guga.dimens
    val win = LocalWindowDp.current
    val spread = deskSpread(win.width.value, win.height.value, Guga.rem(1f).value, dimens.margin.value, dimens.gutter.value, resume = true)
    val coverH = spread.coverHeight.dp
    Box(Modifier.fillMaxWidth().height(spread.spread.dp).testTag("desktop-home-loading")) {
        if (quiet) return@Box
        Row(
            Modifier.padding(top = Guga.rem(DeskHomeSpec.NAV)).fillMaxWidth().height((spread.spread - spread.strip).dp - Guga.rem(DeskHomeSpec.NAV + DeskHomeSpec.STRIP_GAP)).padding(horizontal = dimens.margin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(DeskHomeSpec.LEFT), contentAlignment = Alignment.Center) { Skeleton(Modifier.size(spread.cover.dp, coverH)) }
            Spacer(Modifier.width(dimens.gutter))
            Box(Modifier.width(1.dp).height(coverH).background(colors.line))
            Spacer(Modifier.width(dimens.gutter))
            Column(Modifier.weight(DeskHomeSpec.RIGHT).height(coverH)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MascotPoseNamed("摆稿纸", Guga.rem(9f))
                    Spacer(Modifier.width(Guga.rem(1.6f)))
                    Column {
                        BasicText("正在加载", style = Guga.song(rsp(2f), FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1)
                        if (LocalGugaPrefs.current.mascotSpeaks) {
                            MascotLines.pick("wall.loading", hour = LocalHour.current, seed = 0)?.let {
                                BasicText(it, Modifier.padding(top = Guga.rem(0.4f)), style = Guga.song(rsp(1.3f), color = colors.dim, lineHeight = rsp(2.2f)))
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Skeleton(Modifier.fillMaxWidth(0.6f).height(Guga.rem(8f)))
                Skeleton(Modifier.padding(top = Guga.rem(2.4f)).fillMaxWidth(0.9f).height(Guga.rem(1.6f)))
                Skeleton(Modifier.padding(top = Guga.rem(1.2f)).fillMaxWidth(0.84f).height(Guga.rem(1.6f)))
                Skeleton(Modifier.padding(top = Guga.rem(2.4f)).size(Guga.rem(10f), Guga.rem(4.6f)))
            }
        }
        Column(Modifier.align(Alignment.BottomStart).height(spread.strip.dp).padding(horizontal = dimens.margin)) {
            Box(Modifier.fillMaxWidth().height(Guga.rem(DeskHomeSpec.STRIP_HEAD)).deskTwinRule(colors.ink))
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                repeat(DeskHomeSpec.stripCount(win.width.value)) { Skeleton(Modifier.width(spread.card.dp).aspectRatio(16f / 9f)) }
            }
        }
    }
}
