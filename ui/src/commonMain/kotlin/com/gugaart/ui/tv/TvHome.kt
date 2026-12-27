package com.gugaart.ui.tv

import com.gugaart.ui.screens.withoutHidden
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.screens.home.HomeRows
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverFlow
import com.gugaart.ui.components.EndOfPage
import com.gugaart.ui.components.IssueOdometer
import com.gugaart.ui.components.SealSlot
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.components.rememberCoverFlowState
import com.gugaart.ui.components.rememberSpotColor
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.Load
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.mascot.Byline
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.mascot.MascotPoseNamed
import com.gugaart.ui.mascot.rememberNoteVoice
import com.gugaart.ui.presswork.asCover
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.home.HomeFirstContent
import com.gugaart.ui.screens.home.HomeData
import com.gugaart.ui.screens.home.HomeShelf
import com.gugaart.ui.screens.home.libraryShelfKind
import com.gugaart.ui.screens.home.TocBobGlyph
import com.gugaart.ui.screens.home.rememberTocHint
import com.gugaart.ui.screens.home.coverAction
import com.gugaart.ui.screens.home.coverKicker
import com.gugaart.ui.screens.home.coverNote
import com.gugaart.ui.screens.home.loadHome
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaFonts
import com.gugaart.ui.tv.detail.TvCta
import com.gugaart.ui.tv.detail.rememberCtaNotes
import com.gugaart.ui.wide.FrostPlates
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.withCover
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.ImageType
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.ds.focus.RemoteKey
import com.gugugaga.ds.focus.remoteKeyOf
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch






object TvHomeSpec {

    val ROWS_TOP = 713.dp
    val ROWS_TOP_PREVIEW = 460.dp

    const val PLATE_FOLLOW = 0.35f

    val STAGE_X = 816.dp
    val STAGE_Y = 112.dp
    val STAGE_W = 1104.dp
    val STAGE_H = 600.dp
    val COVER_W = 368.dp
    val FLOW_W = 1048.dp

    val COVER_TOP = 126.dp
    val COVER_BOTTOM = 678.dp

    val ISSUE_LIFT = 36.dp

    val LOGO_W = 540.dp
    val LOGO_H = 140.dp
    val TEXT_W = 700.dp
    val LEAD_W = 590.dp

    val CTA_W = 896.dp

    val PV_KICKER_Y = 128.dp
    val PV_KICKER_W = 760.dp
    val PV_LOGO_Y = 172.dp
    val PV_LOGO_W = 520.dp
    val PV_LOGO_H = 126.dp
    val PV_LEAD_Y = 318.dp
    val PV_LEAD_W = 700.dp
    val PV_META_Y = 412.dp

    val FOLLOW = 72.dp
    const val FADE_MS = 280

    const val INK_SPLIT = 0.45f

    const val FIRST_MS = 600L

    const val TURN_STIFFNESS = 260f

    const val PRESS_MS = 1700L
}




internal fun coverInk(k: Float): Float = (1f - k / TvHomeSpec.INK_SPLIT).coerceIn(0f, 1f)

internal fun previewInk(k: Float): Float = ((k - TvHomeSpec.INK_SPLIT) / (1f - TvHomeSpec.INK_SPLIT)).coerceIn(0f, 1f)


@Immutable
private data class TvPreview(
    val key: String,
    val name: String,
    val art: Art,
    val kicker: String,
    val meta: String,
    val lead: String,

    val sheetWide: Boolean = false,
)





@Composable
fun TvHomeScreen(today: Today) {


    val g = LocalGraph.current
    val wide = LocalWideNav.current
    TvHomeMenuLeaf(g, wide)
    val load: Load<HomeData> = rememberLoad("home") { loadHome(it) }
    com.gugaart.ui.screens.home.RefreshOnReturn(load)
    val data = load.value?.withoutHidden(LocalChrome.current.resumeHidden)
    com.gugaart.ui.data.BootContentMark(data != null)
    if (data != null) TvHomeFirstContentMark()
    when {
        data != null -> {
            val sess by g.session.session.collectAsState()
            val acct = sess?.let { "${it.serverId}/${it.userId}" }
            remember(acct, data) {
                TvTitlePeekCache.putAll(acct, data.covers)
                TvTitlePeekCache.putAll(acct, data.resume)
                for (b in data.shelves) TvTitlePeekCache.putAll(acct, b.titles)
            }

            val fresh = load.error == null
            LaunchedEffect(sess?.serverId, sess?.userId, data, fresh) {
                val s = sess ?: return@LaunchedEffect
                if (fresh) TvWatchNext.sync("${s.serverId}|${s.userId}", data.resume, com.gugugaga.core.currentTimeMillis())
            }
            TvHome(data, today, offline = load.error != null, onRefresh = { com.gugaart.ui.screens.home.CoverDeck.requestNew(); load.retry() })
        }
        load.error != null -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvSpec.TOP)) { TvMasthead(today) }
            TvStateView("tv-home-error", "摊手", load.error!!, null, action = "重试", onAction = load::retry)
        }
        else -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvSpec.TOP)) { TvMasthead(today) }
            if (load.showSkeleton) TvStateView("tv-home-loading", "摆稿纸", "正在加载", MascotLines.pick("wall.loading", hour = LocalHour.current, seed = today.day))
        }
    }
}

@Composable
private fun TvHome(data: HomeData, today: Today, offline: Boolean, onRefresh: () -> Unit) {
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val preset = LocalPreset.current
    val scope = rememberCoroutineScope()
    val voice = rememberNoteVoice()

    val covers = data.covers
    val coverPosters = remember(covers) { covers.map { it.art.poster } }
    val coverNames = remember(covers) { covers.map { it.displayName } }
    val start = preset.homeIssue.coerceIn(0, (covers.size - 1).coerceAtLeast(0))
    val flow = rememberCoverFlowState(covers.size, start)
    var want by remember { mutableIntStateOf(start) }

    var inRows by remember { mutableStateOf(false) }
    var flowFocused by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<TvPreview?>(null) }
    val pv = preview.takeIf { inRows }

    var pressing by remember { mutableStateOf(preset.state == "press") }
    var reprints by remember { mutableIntStateOf(0) }

    val firstRow = remember { TvRowState() }
    val flowFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val volFocus = remember { FocusRequester() }


    TvHomeRowBackLeaf(inRows, flowFocus)

    val still = LocalMotionPrefs.current.reducedMotion
    val turn = animateFloatAsState(if (inRows) 1f else 0f, remember(inRows, still) { if (still || TvPerfGovernor.degraded) snap() else spring(1f, TvHomeSpec.TURN_STIFFNESS) }, label = "tv-home-turn")
    val ink = animateFloatAsState(if (inRows) 1f else 0f, remember(inRows) { if (TvPerfGovernor.degraded) snap() else tween(TvHomeSpec.FADE_MS) }, label = "tv-home-ink")
    val rise = TvHomeSpec.ROWS_TOP - TvHomeSpec.ROWS_TOP_PREVIEW

    val plateSheet = remember(turn, ink) { Modifier.graphicsLayer { translationY = -rise.toPx() * TvHomeSpec.PLATE_FOLLOW * turn.value; alpha = coverInk(ink.value) } }
    val coverSheet = remember(turn, ink) { Modifier.graphicsLayer { translationY = -rise.toPx() * turn.value; alpha = coverInk(ink.value) } }


    val tocHint = rememberTocHint(com.gugugaga.ds.theme.UiMode.Tv, voice)
    LaunchedEffect(tocHint.show, inRows) { if (tocHint.show && inRows) tocHint.seen() }

    com.gugaart.ui.idle.CoverAutoFlip(flow, visible = { flowFocused && !inRows && TvFlipProbe.autoFlip }, flip = {
        want = it
        flow.animateTo(it)
    })
    com.gugaart.ui.idle.CoverRotation {
        reprints++
        onRefresh()
        want = 0
        flow.animateTo(0)
    }
    TvRegisterHost(Modifier.fillMaxSize().testTag(if (inRows) "tv-home-preview" else "tv-home-cover")) {

        TvHomeBleedAndSpot(covers, flow, pv, preview, offline, chrome, plateSheet, ink, data.resume.firstOrNull()?.art)


        Box(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvSpec.TOP)) {
            TvMasthead(today.copy(volume = today.volume + reprints))
            TvFocusable(
                onClick = {
                    if (!pressing) {
                        pressing = true
                        scope.launch {
                            delay(TvHomeSpec.PRESS_MS)
                            pressing = false
                            reprints++
                            onRefresh()
                            want = 0
                            flow.animateTo(0)
                            runCatching { flowFocus.requestFocus() }
                            voice.say(REPRINT_DONE)
                        }
                    }
                },
                modifier = Modifier.align(Alignment.CenterStart).focusRequester(volFocus).focusProperties { down = flowFocus },
                kind = TvFocusKind.Row,
                key = "home-vol",
                label = "刷新首页",
                frame = false,
            ) { focused ->
                if (focused) {
                    Row(Modifier.offset(x = (-12).dp).background(colors.ink).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText("VOL. ${today.volume + reprints}", style = Guga.numeral(Guga.type.kicker, colors.onInk, letterSpacing = 0.14.em), maxLines = 1)
                        BasicText("　刷新首页", style = Guga.song(23.sp, FontWeight.Bold, colors.onInk, letterSpacing = 0.1.em), maxLines = 1)
                    }
                } else {

                    Box(Modifier.size(150.dp, 42.dp))
                }
            }
        }


        if (covers.isNotEmpty()) {
            Box(Modifier.fillMaxSize().then(coverSheet).testTag("tv-cover")) {
                TvHomeCoverBody(
                    covers = covers,
                    coverPosters = coverPosters,
                    coverNames = coverNames,
                    flow = flow,
                    want = want,
                    onWant = { want = it },
                    flowFocused = flowFocused,
                    onFlowFocused = { flowFocused = it },
                    flowFocus = flowFocus,
                    playFocus = playFocus,
                    volFocus = volFocus,
                    firstRow = firstRow,
                    offline = offline,
                    onRetry = onRefresh,
                    today = today,
                    voice = voice,
                )
            }
        }


        val pvOn = remember(ink) { androidx.compose.runtime.derivedStateOf { ink.value > 0f } }
        val shown = pv ?: preview
        if (shown != null && pvOn.value) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = previewInk(ink.value); translationY = TvHomeSpec.FOLLOW.toPx() * (1f - turn.value) }.testTag("tv-home-pv")) {
                BasicText(shown.kicker, Modifier.offset(x = TvSpec.LEFT, y = TvHomeSpec.PV_KICKER_Y).width(TvHomeSpec.PV_KICKER_W), style = Guga.song(24.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.16.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                TvHeadline(shown.name, shown.art.logo, TvHomeSpec.PV_LOGO_W, TvHomeSpec.PV_LOGO_H, Modifier.offset(x = TvSpec.LEFT, y = TvHomeSpec.PV_LOGO_Y), textOnly = preset.textTitles)
                if (shown.lead.isNotEmpty()) {
                    BasicText(shown.lead, Modifier.offset(x = TvSpec.LEFT, y = TvHomeSpec.PV_LEAD_Y).width(TvHomeSpec.PV_LEAD_W), style = Guga.song(28.sp, FontWeight.SemiBold, lineHeight = 42.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (shown.meta.isNotEmpty()) BasicText(shown.meta, Modifier.offset(x = TvSpec.LEFT, y = TvHomeSpec.PV_META_Y), style = Guga.song(22.sp, color = colors.dim, letterSpacing = 0.1.em), maxLines = 1)
            }
        }


        TvHomeDirectory(
            data = data,
            today = today,
            turn = turn,
            aside = {
                TvHomeAside(
                    line = covers.getOrNull(flow.settled)?.let { coverNote(it, data.arrivals, LocalHour.current, today.day) },
                    voice = voice,
                    pressing = pressing,
                    first = tocHint.show,
                    modifier = Modifier.graphicsLayer { alpha = 1f - ink.value },
                )
            },
            inRows = inRows,
            onInRows = { inRows = it },
            firstRow = firstRow,
            playFocus = playFocus,
            onPreview = { preview = it },
        )
    }
}






@Composable
private fun TvHomeBleedAndSpot(
    covers: List<Title>,
    flow: com.gugaart.ui.components.CoverFlowState,
    pv: TvPreview?,
    lastPreview: TvPreview?,
    offline: Boolean,
    chrome: com.gugaart.ui.screens.PageChrome,
    plateSheet: Modifier,
    ink: androidx.compose.runtime.State<Float>,

    below: Art?,
) {
    val colors = Guga.colors
    val issue = covers.getOrNull(flow.settled)
    val spotArt = pv?.art ?: issue?.art
    val shown = com.gugaart.ui.idle.LocalPageShown.current
    val spotImage = rememberImage(spotArt?.poster ?: spotArt?.thumb ?: spotArt?.backdrop, keepPrevious = true)
    val tvSpot = rememberSpotColor(spotImage, tv = true)
    if (shown) androidx.compose.runtime.SideEffect { chrome.spot = tvSpot }
    LaunchedEffect(tvSpot, shown) { if (shown) chrome.spot = tvSpot }
    DisposableEffect(Unit) { onDispose { chrome.spot = null } }

    val probeFirst = remember { arrayOfNulls<Art>(1) }
    if (probeFirst[0] == null) probeFirst[0] = issue?.art
    val coverArt = when (TvFlipProbe.bleed) {
        "off" -> null
        "static" -> probeFirst[0]
        else -> issue?.art
    }
    val plates = remember { FrostPlates(4) }
    Box(Modifier.fillMaxSize().then(plateSheet)) {
        TvBleed(
            coverArt?.backdrop, poster = null, TvHomeSpec.ROWS_TOP, kind = TvPlates.COVER, grey = offline,
            plates = plates, reportBackdrop = shown && pv == null,
        )
    }
    if (TvFlipProbe.prefetch && pv == null) {
        TvFlipPrefetch(covers, flow.settled, plates)
        if (lastPreview == null) TvFirstPrefetch(below)
    }
    if (lastPreview != null) {
        val a = lastPreview.art
        Box(Modifier.graphicsLayer { alpha = ink.value }) {
            TvBleed(a.backdrop, if (lastPreview.sheetWide) a.thumb else a.poster ?: a.thumb, TvHomeSpec.ROWS_TOP_PREVIEW, kind = TvPlates.STORY, grey = offline, reportBackdrop = shown && pv != null)
        }
    }
}


@Composable
private fun TvFlipPrefetch(covers: List<Title>, at: Int, plates: FrostPlates) {
    val paper = Guga.colors.paper
    for (d in intArrayOf(1, -1)) {
        val a = covers.getOrNull(at + d)?.art ?: continue
        val url = a.backdrop?.let(::tvBleedUrl) ?: continue
        androidx.compose.runtime.key(d) {
            val img = rememberImage(url, keepPrevious = false)
            LaunchedEffect(img) { if (img != null) plates.make(img, TvPlates.COVER.job(TvHomeSpec.ROWS_TOP, paper, poster = false)) }
        }
    }
}


@Composable
private fun TvFirstPrefetch(art: Art?) {
    if (art == null) return
    val loader = LocalGraph.current.images
    LaunchedEffect(art) {
        delay(TvHomeSpec.FIRST_MS)
        art.logo?.let { loader.load(it, com.gugugaga.app.data.ImagePriority.Prefetch) }
        art.backdrop?.let { loader.load(tvBleedUrl(it), com.gugugaga.app.data.ImagePriority.Prefetch)?.prepareToDraw() }
    }
}

@Composable
private fun TvHomeCoverBody(
    covers: List<Title>,
    coverPosters: List<String?>,
    coverNames: List<String>,
    flow: com.gugaart.ui.components.CoverFlowState,
    want: Int,
    onWant: (Int) -> Unit,
    flowFocused: Boolean,
    onFlowFocused: (Boolean) -> Unit,
    flowFocus: FocusRequester,
    playFocus: FocusRequester,
    volFocus: FocusRequester,
    firstRow: TvRowState,
    offline: Boolean,
    onRetry: () -> Unit,
    today: Today,
    voice: com.gugaart.ui.mascot.NoteVoice,
) {
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val preset = LocalPreset.current
    val hour = LocalHour.current
    val issue = covers.getOrNull(flow.settled) ?: return
    val retryFocus = remember { FocusRequester() }

    TvFocusable(
        onClick = { g.open(issue.seriesId ?: issue.id) },
        modifier = Modifier
            .offset(x = TvHomeSpec.STAGE_X, y = TvHomeSpec.STAGE_Y)
            .size(TvHomeSpec.STAGE_W, TvHomeSpec.STAGE_H)
            .focusRequester(flowFocus)
            .focusProperties {
                canFocus = nav.tv.homeActive
                down = playFocus
                up = volFocus
            }
            .onFocusChanged { onFlowFocused(it.isFocused) }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (remoteKeyOf(e.key)) {
                    RemoteKey.Left -> {
                        if (want <= 0) nav.openRail(g.focus.lastFocusedPress) else {
                            val next = want - 1
                            onWant(next)
                            flow.animateTo(next)
                        }
                        true
                    }
                    RemoteKey.Right -> {
                        if (want < covers.size - 1) {
                            val next = want + 1
                            onWant(next)
                            flow.animateTo(next)
                        }
                        true
                    }
                    else -> false
                }
            },
        kind = TvFocusKind.Row,
        key = "home-flow",
        default = true,
        label = "封面 · ${issue.displayName}",
        onLongClick = { TvLongPressMenu.open(issue) },
        frame = false,
    ) { focused ->
        Box(Modifier.padding(top = 14.dp).width(TvHomeSpec.FLOW_W)) {
            CoverFlow(flow, coverPosters, cardWidth = TvHomeSpec.COVER_W, draggable = false, names = coverNames, issues = remember(covers) { covers.map { it.asCover() } })

            if (focused) Box(
                Modifier.align(Alignment.Center).size(TvHomeSpec.COVER_W, TvHomeSpec.COVER_W * 1.5f).testTag("tv-home-gate")
                    .drawBehind { tvGate(Rect(Offset.Zero, size), colors.ink, colors.seal, open = (kotlin.math.abs(flow.position - flow.settled) * 2.4f).coerceIn(0f, 1f), frame = 0.7f) }
                    .tvHeldPicture(true),
            )
        }
    }

    if (offline) TvHomeOffline(onRetry, retryFocus, volFocus, playFocus, flowFocus)
    else IssueOdometer({ flow.position }, covers.size, Modifier.offset(x = TvSpec.LEFT, y = TvHomeSpec.COVER_TOP - TvHomeSpec.ISSUE_LIFT))


    val favId = issue.seriesId ?: issue.id
    val fav = chrome.isFavorite(favId, issue.favorite && issue.kind != Kind.Episode)
    val follow = Modifier.withCover(flow, TvHomeSpec.FOLLOW)
    Column(
        Modifier.offset(x = TvSpec.LEFT, y = TvHomeSpec.COVER_TOP).height(TvHomeSpec.COVER_BOTTOM - TvHomeSpec.COVER_TOP),
        verticalArrangement = Arrangement.Bottom,
    ) {
        BasicText(
            (coverKicker(issue) + listOfNotNull(issue.rating?.let { "★ $it" })).joinToString(" · "),
            follow.width(640.dp),
            style = Guga.song(24.sp, FontWeight.Bold, letterSpacing = 0.16.em),
            color = { colors.spot },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TvHeadline(issue.displayName, issue.art.logo, TvHomeSpec.LOGO_W, TvHomeSpec.LOGO_H, follow.padding(top = 14.dp), textOnly = preset.textTitles)
        issue.lead?.let {
            BasicText(
                it,
                follow.padding(top = 18.dp).width(TvHomeSpec.LEAD_W),
                style = Guga.song(Guga.type.lead, FontWeight.SemiBold, lineHeight = 45.sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val down = Modifier.onKeyEvent { e -> e.type == KeyEventType.KeyDown && remoteKeyOf(e.key) == RemoteKey.Down && firstRow.enter() }
        Row(Modifier.padding(top = 28.dp).then(down).focusGroup().testTag("tv-home-cta"), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
            val up = Modifier.focusProperties { up = if (offline) retryFocus else flowFocus }
            val pad = PaddingValues(horizontal = 24.dp)
            val shell = LocalWideNav.current.tv
            val rest = if (issue.progress > 0f) Rules.remaining(issue.progress, issue.runtimeSec) else null
            val note = rememberCtaNotes(listOf(TvCta(coverAction(issue), listOfNotNull(rest)), TvCta("详情"), TvCta("收藏", slot = true)), TvHomeSpec.CTA_W).first()
            TvButton(
                coverAction(issue), { shell.playCard(g, issue) }, up.focusRequester(playFocus),
                icon = GuguIcon.Play, trailing = note,
                key = "home-play", progress = issue.progress, padding = pad,
            )
            TvButton("详情", { g.open(issue.seriesId ?: issue.id) }, up, icon = GuguIcon.Info, key = "home-detail", padding = pad)

            TvButton(
                "收藏",
                {
                    g.toggleFavorite(chrome, favId, fav)
                    voice.say(MascotLines.pick(if (fav) "fav.off" else "fav.on", hour = hour, seed = issue.id.hashCode() + today.day))
                },
                up, icon = GuguIcon.Heart, key = "home-fav", padding = pad,
                slot = { SealSlot(fav, Modifier.padding(start = 4.dp), size = 42.dp) },
            )
        }
    }
}





@Composable
private fun TvHomeOffline(onRetry: () -> Unit, retryFocus: FocusRequester, volFocus: FocusRequester, playFocus: FocusRequester, flowFocus: FocusRequester) {
    val g = LocalGraph.current
    val colors = Guga.colors
    Column(Modifier.offset(x = TvSpec.LEFT, y = TvHomeSpec.COVER_TOP).width(660.dp).testTag("tv-home-offline")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            BasicText("离线", Modifier.background(colors.seal).padding(start = 18.dp, end = 10.dp, top = 5.dp, bottom = 5.dp), style = Guga.song(26.sp, FontWeight.Black, colors.ink, letterSpacing = 0.3.em), maxLines = 1)
            BasicText("无法连接服务器，显示缓存内容", style = Guga.song(25.sp, color = colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.padding(top = 18.dp).focusGroup(), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
            val path = Modifier.focusProperties { up = volFocus; down = playFocus }
            TvButton("重试", onRetry, path.focusRequester(retryFocus), icon = GuguIcon.RefreshCw, key = "home-retry")
            TvButton("切换服务器", { g.nav.navigate(Route.Servers) }, path.focusProperties { right = flowFocus }, icon = GuguIcon.Server, key = "home-servers")
        }
    }
}





@Composable
private fun TvHomeAside(line: String?, voice: com.gugaart.ui.mascot.NoteVoice, pressing: Boolean, first: Boolean, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val prefs = LocalGugaPrefs.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (pressing) {
            Row(Modifier.testTag("tv-home-press"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MascotPoseNamed("摇印刷机", 50.dp)
                BasicText(REPRINTING, style = Guga.song(24.sp, color = colors.ink), maxLines = 1)
            }
        } else if (prefs.showMascot) {
            val text = if (prefs.mascotSpeaks) voice.spoken ?: line else null
            Row(Modifier.testTag("editor-note"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Byline(42.dp)
                if (text != null) BasicText(text, Modifier.widthIn(max = 760.dp), style = Guga.song(24.sp, color = colors.dim).copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val ink = if (first) colors.onInk else colors.dim
        Row(
            Modifier.padding(start = 14.dp).testTag("tv-home-toc-hint").then(if (first) Modifier.background(colors.ink).padding(horizontal = 14.dp, vertical = 5.dp) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TocBobGlyph("▼", first, 5.dp, Guga.song(Guga.type.fine, FontWeight.Black, if (first) ink else colors.spot))
            BasicText("片单", style = Guga.song(Guga.type.fine, FontWeight.Bold, ink), maxLines = 1)
        }
    }
}


@Composable
internal fun TvHeadline(name: String, logo: String?, width: Dp, height: Dp, modifier: Modifier = Modifier, textOnly: Boolean = false) {
    if (logo != null && !textOnly) {
        TitleLogo(name, logo, width, height, modifier, baseSize = (height.value * 0.72f).sp)
        return
    }
    val tier = Rules.titleTier(name)
    val latin = Rules.isLatinTitle(name)
    val top = (height.value * 0.72f * Rules.TITLE_SCALE[tier] * (if (latin) 0.86f else 1f)).sp
    val style = Guga.song(top, FontWeight.Black, lineHeight = 1.18.em)
    Box(modifier.size(TvHomeSpec.TEXT_W, height).semantics { heading(); contentDescription = name }.testTag("title-text"), contentAlignment = Alignment.CenterStart) {
        BasicText(
            name,
            style = if (latin) style.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontFamily = GugaFonts.numeral) else style,
            maxLines = if (tier >= 2) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 34.sp, maxFontSize = top, stepSize = 2.sp),
        )
    }
}

@Composable
private fun TvHomeDirectory(
    data: HomeData,
    today: Today,
    turn: androidx.compose.runtime.State<Float>,
    aside: @Composable () -> Unit,
    inRows: Boolean,
    onInRows: (Boolean) -> Unit,
    firstRow: TvRowState,
    playFocus: FocusRequester,
    onPreview: (TvPreview) -> Unit,
) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val session by g.session.session.collectAsState()
    val scroll = rememberScrollState()
    var rowsFocused by remember { mutableStateOf(false) }

    val subInk = remember(turn) { { turn.value } }
    TvHomeCoverReturnLeaf({ rowsFocused }, scroll, onReturn = { onInRows(false) })
    TvSnap(TvKitSpec.SECTION_H + TvKitSpec.SECTION_TO_ROW) {
        Column(

            Modifier.padding(top = TvHomeSpec.ROWS_TOP_PREVIEW).fillMaxSize()
                .graphicsLayer { translationY = (TvHomeSpec.ROWS_TOP - TvHomeSpec.ROWS_TOP_PREVIEW).toPx() * (1f - turn.value) }
                .onFocusChanged {
                    rowsFocused = it.hasFocus
                    if (it.hasFocus) onInRows(true)
                }
                .onKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && remoteKeyOf(e.key) == RemoteKey.Up && firstRow.hasFocus) runCatching { playFocus.requestFocus() }.getOrDefault(false) else false
                }
                .focusGroup().verticalScroll(scroll).testTag("tv-home-rows"),
        ) {
            var headed = false

            fun asideOnce(): (@Composable () -> Unit)? = if (headed) null else aside.also { headed = true }
            var first = true
            fun rowState(s: TvRowState): TvRowState = if (first) firstRow.also { first = false } else s
            val entryMem = g.focusMemory.recall(LocalWideNav.current.tv.entry)
            var rowsExpanded by remember { mutableStateOf(false) }
            if (inRows || (entryMem != null && !entryMem.startsWith("home-") && !entryMem.startsWith("cw-") && !entryMem.startsWith("new0-"))) {
                rowsExpanded = true
            }


            val homePrefs by com.gugaart.ui.screens.settings.rememberGugaStore().prefs.collectAsState()
            val collapsed = com.gugaart.ui.idle.LocalIdleClock.current != null && !rowsExpanded
            var anyRow = false
            for (id in HomeRows.shown(homePrefs, HomeRows.TV)) androidx.compose.runtime.key(id) {
                when (id) {
                    HomeRows.RESUME -> {
                        if (data.resume.isNotEmpty() && (!collapsed || !anyRow)) {
                            anyRow = true
                            TvHomeSection("继续观看", "${data.resumeTotal} 部", asideOnce()) {
                                TvRow(data.resume, state = rowState(remember { TvRowState() }), tag = "tv-row-resume", key = { it.id }, kin = { it.seriesId }, onHeir = { gone, now -> moveHomeFocus(g, "cw-$gone", "cw-${now.id}") }) { _, t, _ ->
                                    TvLandscapeCard(
                                        image = t.art.thumb ?: t.art.backdrop,
                                        title = t.displayName,
                                        tail = tvResumeTail(t),
                                        sub = tvResumeSub(t),
                                        subInk = subInk,
                                        onClick = remember(t.id, t.positionSec) { { g.play(t.id, t.positionSec?.times(1000)) } },
                                        key = "cw-${t.id}",
                                        onLongClick = remember(t) { { TvLongPressMenu.open(t) } },
                                        onFocus = remember(t) { { onPreview(previewOfResume(t)) } },
                                        number = t.episodeNo?.let { "E$it" },
                                        cover = remember(t) { t.asCover() },
                                        progress = t.progress,
                                        origin = TvKitSpec.LEAD_ORIGIN,
                                    )
                                }
                            }
                        }
                    }
                    HomeRows.LIBS -> {
                        if (rowsExpanded && data.libraries.isNotEmpty()) {
                            TvHomeSection("媒体库", "${data.libraries.size} 个", asideOnce()) {
                                TvRow(data.libraries, state = rowState(remember { TvRowState() }), tag = "tv-row-libs") { _, lib, _ ->
                                    val image = session?.client?.imageUrl(lib.id, ImageType.Primary, ImageUrlOptions(maxWidth = 960))
                                    TvLandscapeCard(
                                        image = image,
                                        title = lib.name,
                                        sub = lib.titles?.let { "$it ${if (lib.kind == "boxsets") "套" else "部"}" },
                                        onClick = remember(lib.id) { { g.nav.navigate(Route.Library(lib.id)) } },
                                        key = "lib-${lib.id}",
                                        onFocus = remember(lib, image) { { onPreview(previewOfLibrary(lib, image)) } },
                                        framing = Framing(0.5f, 0.3f),
                                        origin = TvKitSpec.LEAD_ORIGIN,
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        val b = data.shelves.indexOfFirst { it.key == id }
                        val band = data.shelves.getOrNull(b)
                        if (band != null) {
                            val st = rowState(remember { TvRowState() })
                            if (!collapsed || !anyRow) {
                                anyRow = true
                                TvHomeSection(band.name, tvShelfNote(data.shelves, band), asideOnce()) {
                                    TvRow(band.titles, state = st, tag = "tv-row-new$b") { _, t, _ ->
                                        TvPosterCard(
                                            t, remember(t.id) { { g.open(t.id) } },
                                            key = "new$b-${t.id}",
                                            onLongClick = remember(t) { { TvLongPressMenu.open(t) } },
                                            onFocus = remember(t) { { onPreview(previewOfTitle(t)) } },
                                            origin = TvKitSpec.LEAD_ORIGIN,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (rowsExpanded) {
                Column(Modifier.fillMaxWidth().height(900.dp).padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 30.dp)) {
                    Box(Modifier.fillMaxWidth().height(2.dp).background(colors.ink))
                    EndOfPage(seed = today.day)
                }
            }
        }
    }
}


internal fun tvResumeTail(t: Title): String? = if (t.kind == Kind.Episode) t.episodeNo?.let { "第 $it 集" } else null


internal fun tvResumeSub(t: Title): String = when {
    t.progress <= 0f -> "未看"
    else -> listOfNotNull(Rules.remaining(t.progress, t.runtimeSec), t.pct?.let { "$it%" }).joinToString(" · ")
}





internal fun tvShelfNote(shelves: List<HomeShelf>, band: HomeShelf): String {
    val lib = band.library ?: return "最近添加"

    val mine = libraryShelfKind(lib) == band.kind || lib.kind == "movies" || shelves.none { it !== band && (it.library == null || it.library.id == lib.id) }
    return lib.titles?.takeIf { mine }?.let { "$it 部" } ?: "最近添加"
}


@Composable
private fun TvHomeSection(title: String, trailing: String?, aside: (@Composable () -> Unit)?, row: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = TvKitSpec.SECTION_GAP)) {
        TvSectionHeader(title, trailing = trailing, aside = if (aside == null) null else { { aside() } })
        Spacer(Modifier.height(TvKitSpec.SECTION_TO_ROW))
        row()
    }
}


private const val REPRINTING = "正在刷新首页…"
private const val REPRINT_DONE = "首页已刷新"


private fun previewOfResume(t: Title): TvPreview {
    val where = when {
        t.kind == Kind.Episode -> listOfNotNull(t.seasonNo?.let { "第 $it 季" }, t.episodeNo?.let { "第 $it 集" }).joinToString(" ") + if (t.name.isNotEmpty() && t.name != t.seriesName) "《${t.name}》" else ""
        else -> "电影"
    }
    val at = if (t.progress > 0f && t.positionSec != null) " · 已看至 ${Rules.clock(t.positionSec * 1000)}" else " · 未看"
    return TvPreview("cw-${t.id}", t.displayName, t.art, where + at, listOfNotNull(t.officialRating, t.studios.firstOrNull()).joinToString(" · "), cut(t.overview, 86))
}


private fun previewOfTitle(t: Title): TvPreview = TvPreview(
    t.id,
    t.name,
    t.art,
    (t.kicker(if (t.kind == Kind.Movie) "电影" else "剧集", t.count?.takeIf { t.kind == Kind.Series }?.let { "全 $it 集" }) + listOfNotNull(t.rating?.let { "★ $it" })).joinToString(" · "),
    listOfNotNull(t.officialRating, t.studios.firstOrNull()).joinToString(" · "),
    cut(t.overview, 86),
)


private fun previewOfLibrary(lib: LibraryEntry, image: String?): TvPreview = TvPreview(
    "lib-${lib.id}",
    lib.name,
    Art(thumb = image),
    "媒体库",
    "",
    lib.titles?.let { "$it ${if (lib.kind == "boxsets") "套" else "部"}" } ?: "",
    sheetWide = true,
)

private fun cut(text: String, max: Int): String = if (text.length > max) text.take(max - 1) + "…" else text





@Composable
fun TvStateView(tag: String, pose: String, title: String, line: String?, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null, size: Dp = 150.dp, inset: Boolean = true, second: String? = null, onSecond: (() -> Unit)? = null) {
    val colors = Guga.colors
    Row(modifier.fillMaxWidth().padding(start = if (inset) TvSpec.LEFT else 0.dp, end = if (inset) TvSpec.RIGHT else 0.dp, top = 60.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        MascotPoseNamed(pose, size)
        Column(Modifier.weight(1f)) {
            BasicText(title, style = Guga.song(Guga.type.section, FontWeight.Black), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line != null) BasicText(line, Modifier.padding(top = 8.dp), style = Guga.song(28.sp, color = colors.dim, lineHeight = 42.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (action != null && onAction != null) Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                TvButton(action, onAction, key = "$tag-action", default = true)
                if (second != null && onSecond != null) TvButton(second, onSecond, key = "$tag-second")
            }
        }
    }
}

@Composable
private fun TvHomeMenuLeaf(g: com.gugugaga.app.AppGraph, wide: com.gugaart.ui.wide.WideNav) {
    val shown = com.gugaart.ui.idle.LocalPageShown.current
    TvMenuKey(enabled = shown) {
        when {
            TvServerPanel.open || TvLongPressMenu.target != null -> false
            !wide.railOpen && wide.tv.focusedLongClick != null -> false
            wide.railOpen -> {
                TvServerPanel.show(wide.tv.railReturn)
                wide.closeRail(restore = false)
                true
            }
            else -> {
                TvServerPanel.show(g.focus.lastFocusedPress)
                true
            }
        }
    }
}

@Composable
private fun TvHomeFirstContentMark() {
    if (com.gugaart.ui.idle.LocalPageShown.current) LaunchedEffect(Unit) { HomeFirstContent.reached() }
}







@Composable
private fun TvHomeCoverReturnLeaf(rowsFocused: () -> Boolean, scroll: ScrollState, onReturn: () -> Unit) {
    val shown = com.gugaart.ui.idle.LocalPageShown.current
    val tv = LocalWideNav.current.tv
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect

        withFrameNanos { }
        snapshotFlow { tv.pageHasFocus && !rowsFocused() }.collectLatest { back ->
            if (!back) return@collectLatest
            onReturn()
            if (scroll.value == 0) return@collectLatest
            if (TvPerfGovernor.degraded) scroll.scrollTo(0) else scroll.animateScrollTo(0, spring(1f, TvHomeSpec.TURN_STIFFNESS))
        }
    }
}

@Composable
private fun TvHomeRowBackLeaf(inRows: Boolean, flowFocus: FocusRequester) {
    val shown = com.gugaart.ui.idle.LocalPageShown.current
    TvBack(inRows && shown) { runCatching { flowFocus.requestFocus() } }
}