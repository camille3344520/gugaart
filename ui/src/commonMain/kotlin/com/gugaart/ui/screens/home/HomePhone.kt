package com.gugaart.ui.screens.home

import androidx.compose.foundation.layout.widthIn
import com.gugaart.ui.presswork.PlateLook
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.gugaart.ui.theme.GugaMotion
import com.gugaart.ui.data.Art
import com.gugaart.ui.presswork.meltingRail
import com.gugaart.ui.presswork.issueOverprint
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.heightIn
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.rememberPressState
import com.gugaart.ui.components.Thumb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import com.gugaart.ui.presswork.rememberInkRoll
import com.gugaart.ui.presswork.paperStock
import com.gugaart.ui.presswork.issueSlot
import com.gugaart.ui.presswork.inked
import com.gugaart.ui.presswork.LocalInkRoll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.CoverFlow
import com.gugaart.ui.presswork.asCover
import com.gugaart.ui.components.CoverFlowSpec
import com.gugaart.ui.components.EndOfPage
import com.gugaart.ui.components.PhoneBleed
import com.gugaart.ui.components.IssueOdometer
import com.gugaart.ui.components.Kicker
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.components.OfflineBar
import com.gugaart.ui.components.OnNewFront
import com.gugaart.ui.components.PageDots
import com.gugaart.ui.components.PosterCard
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SealSlot
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.components.backToStart
import com.gugaart.ui.components.rememberCoverFlowState
import com.gugaart.ui.components.spot
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.mascot.EditorNote
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.mascot.editorNoteShown
import com.gugaart.ui.mascot.rememberNoteVoice
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.ReportScroll
import com.gugaart.ui.screens.StatusBand
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.servers.MastheadServerLine
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.coverScale
import com.gugaart.ui.theme.feel
import com.gugaart.ui.components.PictureSlot
import com.gugaart.ui.components.pictureRow
import com.gugaart.ui.components.bleedUrl
import com.gugaart.ui.components.rememberCoverBox
import com.gugaart.ui.components.rememberCoverPoster
import com.gugaart.ui.data.ImageSizing
import com.gugaart.ui.components.rememberPictureRow
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph


private object HomePhoneSpec {
    val COVER = 188.dp
    val COVER_TOP = 22.dp
    val BACKDROP = 500.dp
    val LOGO_W = 250.dp
    val LOGO_H = 62.dp

    val LOGO_UP = 26.dp
    val NUMERAL = 104.dp

    val CARD = 158.dp
    val CARD_GAP = 12.dp

    val POSTER = 128.dp
    val POSTER_GAP = 16.dp
}








@Composable
fun HomePhone(data: HomeData, volume: Int, date: String, day: Int, offline: Boolean, onRefresh: () -> Unit, retry: HomeRetry = HomeRetry(false, onRefresh), initialIssue: Int = 0, initialScroll: Int = 0) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val type = Guga.type
    val scroll = rememberScrollState(initialScroll)
    ReportScroll(scroll)

    val k = coverScale(com.gugugaga.ds.theme.LocalWindowDp.current.height.value - dimens.statusBar.value)
    val covers = data.covers
    val flow = rememberCoverFlowState(covers.size, initialIssue)

    val coverPosters = remember(covers) { covers.map { it.art.poster } }
    val coverNames = remember(covers) { covers.map { it.displayName } }
    val coverIssues = remember(covers) { covers.map { it.asCover() } }

    val phoneHost = com.gugaart.ui.theme.LocalPhoneHost.current
    val lastIssue = remember { intArrayOf(flow.settled) }
    LaunchedEffect(flow.settled) {
        if (flow.settled != lastIssue[0]) {
            lastIssue[0] = flow.settled
            phoneHost.feel(com.gugaart.ui.theme.HapticStyle.Selection)
        }
    }
    val issue = covers.getOrNull(flow.settled)
    val voice = rememberNoteVoice()
    val hour = LocalHour.current

    com.gugaart.ui.idle.CoverAutoFlip(flow, visible = { scroll.value < 300 })
    com.gugaart.ui.idle.CoverRotation {
        onRefresh()
        flow.animateTo(0)
    }


    val tocHint = rememberTocHint(com.gugugaga.ds.theme.UiMode.Phone, voice)
    val scope = rememberCoroutineScope()
    val lineupTop = remember { intArrayOf(0) }
    LaunchedEffect(tocHint.show) {
        if (tocHint.show) {
            snapshotFlow { scroll.value }.first { it > TOC_SEEN_PX }
            tocHint.seen()
        }
    }


    val poster = rememberCoverPoster(issue?.art?.poster, HomePhoneSpec.COVER * k)
    LaunchedEffect(poster, issue?.id) { if (poster != null || issue?.art?.poster == null) chrome.spot = poster?.spot() }


    val coverBox = rememberCoverBox(HomePhoneSpec.COVER * k)
    val bleedPx = with(LocalDensity.current) { (HomePhoneSpec.BACKDROP * k).roundToPx() }
    WarmNextCovers { next -> listOfNotNull(next.firstOrNull()?.art?.backdrop?.let { bleedUrl(it, bleedPx) }) + next.take(2).mapNotNull { t -> t.art.poster?.let { ImageSizing.sized(it, coverBox.width, coverBox.height) } } }


    val mixed = remember { HashMap<String, androidx.compose.ui.graphics.Color>() }
    val inks = remember(coverPosters) { mutableStateListOf<androidx.compose.ui.graphics.Color?>().also { l -> coverPosters.mapTo(l) { mixed[it] } } }
    val follows = com.gugaart.ui.mascot.LocalGugaPrefs.current.spotColorFollowsCover
    val roll = rememberInkRoll(inks) { flow.position }
    val still = com.gugugaga.ds.physics.LocalMotionPrefs.current.reducedMotion

    CompositionLocalProvider(LocalInkRoll provides roll.takeIf { follows && !still }) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).paperStock().testTag("home-phone")) {
            if (issue != null) {

                Box(Modifier.fillMaxWidth()) {

                    HomeBackdrop(issue, HomePhoneSpec.BACKDROP * k)
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(dimens.statusBar + 8.dp))
                        if (offline) OfflineBar(onRetry = retry.go, busy = retry.busy)
                        PhoneMasthead(volume, date)
                        CoverFlow(
                            flow,
                            coverPosters,
                            Modifier.padding(top = HomePhoneSpec.COVER_TOP * k),
                            cardWidth = HomePhoneSpec.COVER * k,
                            names = coverNames,
                            issues = coverIssues,
                            onPoster = { i, b ->
                                val ink = b.spot()
                                if (i in inks.indices) inks[i] = ink
                                coverPosters.getOrNull(i)?.let { mixed[it] = ink }
                            },
                            onClick = { i -> covers.getOrNull(i)?.let { graph.open(it.seriesId ?: it.id) } },



                            touchInsetTop = (SERVER_LINE_DROP + com.gugaart.ui.servers.SERVER_LINE_TOUCH_EXTRA - HomePhoneSpec.COVER_TOP * k).coerceAtLeast(0.dp),
                        )

                        val shift = with(LocalDensity.current) { CoverFlowSpec.PARALLAX_LOGO_DP.dp.toPx() }
                        TitleLogo(
                            issue.displayName,
                            issue.art.logo,
                            width = HomePhoneSpec.LOGO_W * k,
                            height = HomePhoneSpec.LOGO_H * k,
                            modifier = Modifier.align(Alignment.CenterHorizontally).offset(y = -HomePhoneSpec.LOGO_UP).graphicsLayer {
                                translationX = -flow.pointer.x * shift
                                translationY = -flow.pointer.y * shift
                            }.issueOverprint(coverIssues.getOrNull(flow.settled)),
                            alignX = 0.5f,
                        )
                        PageDots(flow.settled, covers.size, Modifier.align(Alignment.CenterHorizontally).offset(y = -HomePhoneSpec.LOGO_UP / 2))
                        Column(Modifier.padding(horizontal = dimens.margin)) {

                            Row(Modifier.height(IntrinsicSize.Min)) {
                                IssueOdometer({ flow.position }, covers.size, Modifier.widthIn(min = HomePhoneSpec.NUMERAL).padding(end = 6.dp).align(Alignment.Top), spot = true)
                                Box(Modifier.padding(vertical = 6.dp).width(1.dp).fillMaxHeight().background(colors.line))
                                Column(Modifier.weight(1f).padding(start = 16.dp, top = 6.dp)) {
                                    Kicker(coverKicker(issue))
                                    issue.lead?.let {
                                        BasicText(it, Modifier.padding(top = 4.dp), style = Guga.song(type.lead, lineHeight = type.leadLine), minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }

                            val favId = issue.seriesId ?: issue.id
                            val fav = chrome.isFavorite(favId, issue.favorite && issue.kind != Kind.Episode)
                            val left = Rules.remaining(issue.progress, issue.runtimeSec)?.takeIf { issue.progress > 0f } ?: Rules.progressLabel(issue.progress, issue.runtimeSec, phone = true, played = issue.played)
                            ActionLine(Modifier.fillMaxWidth().padding(top = 10.dp), left) {
                                PrimaryButton(coverAction(issue), { graph.play(issue.id, issue.positionSec?.times(1000)) }, progress = issue.progress)
                                TextLink(if (fav) "已收藏" else "收藏", {
                                    graph.toggleFavorite(chrome, favId, fav)
                                    voice.say(MascotLines.pick(if (fav) "fav.off" else "fav.on", hour = hour, seed = issue.id.hashCode() + day))
                                })
                                SealSlot(fav)
                            }
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(dimens.statusBar + 8.dp))
                PhoneMasthead(volume, date)
            }


            if (offline) com.gugaart.ui.download.DownloadsShelf(Modifier.padding(top = 26.dp))

            val homePrefs by com.gugaart.ui.screens.settings.rememberGugaStore().prefs.collectAsState()
            val shown = HomeRows.shown(homePrefs, HomeRows.PHONE)
            val rows = shown.filter { id -> data.gap(id, shown) != null || if (id == HomeRows.RESUME) data.resume.isNotEmpty() else data.shelves.any { it.key == id } }

            if (rows.isNotEmpty()) {
                val under = with(LocalDensity.current) { (dimens.statusBar + 8.dp).roundToPx() }
                LineupRule(tocHint.show, Modifier.onPlaced { lineupTop[0] = it.positionInParent().y.toInt() }.padding(horizontal = dimens.margin).padding(top = 10.dp)) {
                    tocHint.seen()
                    scope.launch { scroll.animateScrollTo((lineupTop[0] - under).coerceAtLeast(0)) }
                }
            }


            val notes = remember(covers, data.arrivals, hour, day) { covers.map { coverNote(it, data.arrivals, hour, day) } }
            val note = notes.getOrNull(flow.settled)
            val noteShown = issue != null && editorNoteShown(notes.firstOrNull { it != null })
            for ((n, id) in rows.withIndex()) androidx.compose.runtime.key(id) {
                val top = if (n == 0) 4.dp else dimens.sectionGap

                val gap = data.gap(id, shown)
                val stale = staleNote(gap, retry.busy)
                if (id == HomeRows.RESUME) {

                    SectionHeader(
                        "继续观看",
                        "RESUME",
                        Modifier.padding(horizontal = dimens.margin).padding(top = top).testTag("home-resume"),
                        trailing = if (data.resume.isEmpty()) null else stale ?: "全部 ${data.resumeTotal} 条  →",
                        onTrailing = if (stale != null) retry.go else ({ graph.nav.navigate(Route.History()) }),
                        link = if (stale != null) staleLink(retry.busy) else null,
                    )
                    val rail = rememberScrollState()
                    OnNewFront(remember(data.resume) { data.resume.map { it.id } }) { rail.backToStart() }
                    val turns = rememberPictureRow(scroll, rail, HomePhoneSpec.CARD, HomePhoneSpec.CARD_GAP, dimens.margin)
                    if (data.resume.isEmpty() && gap != null) PhoneGap(id, gap, retry, HomePhoneSpec.CARD, HomePhoneSpec.CARD_GAP, wide = true, Modifier.padding(top = 10.dp))
                    else Row(Modifier.padding(top = 10.dp).pictureRow(turns).meltingRail(rail).padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(HomePhoneSpec.CARD_GAP)) {
                        for ((i, t) in data.resume.withIndex()) PictureSlot(turns, i) { ResumeCard(t, HomePhoneSpec.CARD) { graph.open(t.seriesId ?: t.id) } }
                    }
                }

                else {
                    val kind = ShelfKind.entries.first { it.name.lowercase() == id }
                    val titles = data.shelves.firstOrNull { it.kind == kind }?.titles.orEmpty()
                    SectionHeader(
                        kind.label, kind.english, Modifier.padding(top = top).padding(horizontal = dimens.margin).testTag("home-shelf-$id"),
                        trailing = if (titles.isEmpty()) null else stale ?: "最近添加", onTrailing = if (stale != null) retry.go else null, link = if (stale != null) staleLink(retry.busy) else null,
                    )

                    val rail = rememberScrollState()
                    val turns = rememberPictureRow(scroll, rail, HomePhoneSpec.POSTER, HomePhoneSpec.POSTER_GAP, dimens.margin)
                    if (titles.isEmpty() && gap != null) PhoneGap(id, gap, retry, HomePhoneSpec.POSTER, HomePhoneSpec.POSTER_GAP, wide = false, Modifier.padding(top = 16.dp))
                    else Row(Modifier.padding(top = 16.dp).pictureRow(turns).meltingRail(rail).padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(HomePhoneSpec.POSTER_GAP)) {
                        for ((i, t) in titles.withIndex()) PictureSlot(turns, i) { PosterCard(t, HomePhoneSpec.POSTER, { graph.open(t.id) }) }
                    }
                }

                if (n == 0 && noteShown) EditorNote(note, Modifier.padding(horizontal = dimens.margin).padding(top = 24.dp), voice = voice)
            }
            if (rows.isEmpty() && noteShown) EditorNote(note, Modifier.padding(horizontal = dimens.margin).padding(top = 24.dp), voice = voice)
            EndOfPage(seed = day)

            Spacer(Modifier.height(150.dp + dimens.tabLift))
        }


        val solidAt = with(LocalDensity.current) { 2.dp.toPx() }
        val solid by remember(scroll, solidAt) { derivedStateOf { scroll.value > solidAt } }
        StatusBand(solid = solid)
    }
    }
}


@Composable
private fun HomeBackdrop(issue: Title, height: Dp) {
    val last = remember { arrayOfNulls<Title>(1) }
    val has = issue.art.backdrop != null
    if (has) last[0] = issue
    val shown = last[0] ?: return
    val alpha by animateFloatAsState(if (has) 1f else 0f, tween(GugaMotion.COVER_FADE_MS), label = "home-backdrop")
    PhoneBleed(
        Art(backdrop = shown.art.backdrop), height, Modifier.graphicsLayer { this.alpha = alpha }.testTag("home-backdrop"),
        framing = Framing.of(shown.seriesId ?: shown.id), look = PlateLook.Cover, blank = false,
    )
}




@Composable
private fun LineupRule(first: Boolean, modifier: Modifier = Modifier, onJump: () -> Unit) {
    val type = Guga.type
    val colors = Guga.colors
    val press = rememberPressState()
    val bob = tocBob(first)
    Row(
        modifier.fillMaxWidth().pressGraphics(press).pressable(press, label = "片单", onClick = onJump).heightIn(min = 34.dp).testTag("home-toc-jump"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            "片单",
            if (first) Modifier.background(colors.ink).padding(horizontal = 8.dp, vertical = 3.dp) else Modifier,
            style = Guga.song(type.caption, FontWeight.Black, if (first) colors.onInk else colors.ink, letterSpacing = 0.12.em),
            maxLines = 1,
        )
        BasicText("LINEUP", Modifier.padding(start = 8.dp).inked(), style = Guga.numeral(type.kicker, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
        Rule(Modifier.weight(1f).padding(horizontal = 12.dp), strong = true)
        BasicText("↓", Modifier.graphicsLayer { translationY = 4.dp.toPx() * bob() }.inked(), style = Guga.song(type.caption, FontWeight.Black, colors.spot), maxLines = 1)
    }
}


@Composable
internal fun ResumeCard(t: Title, width: Dp, onClick: () -> Unit) {
    val colors = Guga.colors
    val type = Guga.type
    val press = rememberPressState()
    Column(Modifier.width(width).pressGraphics(press).pressable(press, label = t.displayName, onLongClick = { com.gugaart.ui.screens.PhoneItemMenu.open(t) }, onClick = onClick).testTag("resume-card")) {
        Thumb(t.art.thumb ?: t.art.backdrop, Rules.monogram(t.displayName, person = false), width, Modifier.issueSlot(remember(t) { t.asCover() }), progress = t.progress)
        BasicText(t.displayName, Modifier.padding(top = 8.dp), style = Guga.song(type.caption * 1.12f, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(tocSubtitle(t, phone = true), Modifier.padding(top = 2.dp), style = Guga.song(type.kicker * 1.05f, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}





@Composable
private fun PhoneMasthead(volume: Int, date: String) {
    val dimens = Guga.dimens
    Box(Modifier.padding(horizontal = dimens.margin)) {
        Masthead(volume = "VOL. $volume", date = date, issue = volume, dateSlot = { com.gugaart.ui.screens.me.RankChip(date, it) })

        MastheadServerLine(Modifier.align(Alignment.BottomStart).offset(y = SERVER_LINE_DROP))
    }
}


@Composable
private fun ActionLine(modifier: Modifier, said: String, actions: @Composable RowScope.() -> Unit) {
    val note = Guga.note(Guga.type.caption, Guga.colors.dim)
    Layout(
        {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), content = actions)
            BasicText(said, style = note, maxLines = 1)
        },
        modifier,
    ) { (row, text), c ->
        val gap = 14.dp.roundToPx()
        val keys = row.measure(c.copy(minWidth = 0, minHeight = 0))
        val words = text.measure(Constraints(maxWidth = c.maxWidth))
        val beside = keys.width + gap + words.width <= c.maxWidth
        val h = if (beside) maxOf(keys.height, words.height) else keys.height + 8.dp.roundToPx() + words.height
        layout(c.maxWidth, h) {
            keys.place(0, if (beside) (h - keys.height) / 2 else 0)
            words.place(if (beside) c.maxWidth - words.width else 0, if (beside) (h - words.height) / 2 else h - words.height)
        }
    }
}


@Composable
internal fun hasFinishedDownloads(): Boolean =
    com.gugaart.ui.download.rememberDownloads()?.mine?.any { it.entry.status == com.gugaart.ui.download.DlStatus.Done } == true





@Composable
internal fun OfflineHome(volume: Int, date: String, onRetry: () -> Unit) {
    val dimens = Guga.dimens
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("home-offline")) {
            Spacer(Modifier.height(dimens.statusBar + 8.dp))
            OfflineBar(onRetry = onRetry, cachedList = false)
            PhoneMasthead(volume, date)
            com.gugaart.ui.download.DownloadsShelf(Modifier.padding(top = 40.dp))
            Spacer(Modifier.height(150.dp + dimens.tabLift))
        }
        StatusBand(solid = false)
    }
}


private const val TOC_SEEN_PX = 300


private val SERVER_LINE_DROP = com.gugaart.ui.servers.SERVER_LINE_TEXT


@Composable
fun HomeWide(data: HomeData, volume: Int, date: String) {
    val dimens = Guga.dimens
    Box(Modifier.fillMaxSize().padding(horizontal = dimens.margin).padding(top = if (dimens.statusBar.value == 0f && dimens.mastheadHeight > 44.dp) 40.dp else 0.dp)) {
        Masthead(volume = "VOL. $volume", date = date, issue = volume, dateSlot = { com.gugaart.ui.screens.me.RankChip(date, it) })
        BasicText(
            "媒体库 ${data.libraries.size} · " + data.libraries.joinToString(" · ") { l -> if (l.titles != null) "${l.name} ${l.titles}" else l.name },
            Modifier.align(Alignment.Center),
            style = Guga.song(Guga.type.lead, color = Guga.colors.dim),
        )
    }
}
