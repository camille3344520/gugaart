package com.gugaart.ui.tv.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.drawCover
import com.gugaart.ui.components.hatch
import com.gugaart.ui.data.Art
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import com.gugaart.ui.tv.detail.TvTitleStand
import com.gugaart.ui.components.rememberLogoSwap
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.mascot.MascotPose
import com.gugaart.ui.player.PLAY_ERROR_TITLE
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.PlayWait
import com.gugaart.ui.player.ReopeningPicture
import com.gugaart.ui.player.nextPictureCaption
import com.gugaart.ui.player.panNotSignedIn
import com.gugaart.ui.player.plainWords
import com.gugaart.ui.player.playErrorActions
import com.gugaart.ui.player.playErrorReason
import com.gugaart.ui.player.rememberNextPicture
import com.gugaart.ui.player.withoutAddresses
import com.gugaart.ui.presswork.rememberArrival
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaMotion
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvActionButton
import com.gugaart.ui.tv.detail.TvBackdrop
import com.gugaart.ui.tv.detail.TvDetailSpec
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.LocalTvGroups
import com.gugaart.ui.tv.detail.tvFirstSentence
import com.gugaart.ui.tv.detail.tvMember
import com.gugaart.ui.tvbox.SpiderPanPrompt
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.TvBoxTries
import com.gugaart.ui.tvbox.TvBoxWorks
import com.gugaart.ui.tvbox.rememberLivePic
import com.gugaart.ui.wide.FrostStand
import com.gugaart.ui.wide.drawStanding
import com.gugaart.ui.wide.rememberPosterRim
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.player.ErrorActionId
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.components.PageBackdrops
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.GlassScene
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlinx.coroutines.delay








@Composable
internal fun BoxScope.TvSkipPill(label: String, raised: Boolean, reach: com.gugaart.ui.player.SubtitleReach, onSkip: () -> Unit) {
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    val clear = remember { PageBackdrops.solid(TvPlayerSpec.DARK) }
    val bottom by androidx.compose.animation.core.animateDpAsState(
        reach.standing(if (raised) TvPlayerSpec.SKIP_BOTTOM_SEEK else TvPlayerSpec.SKIP_BOTTOM, TvPlayerSpec.SKIP_H, TvPlayerSpec.SCREEN_H, TvPlayerSpec.SKIP_GAP),
        androidx.compose.animation.core.tween(220), label = "skip-bottom",
    )
    TvGroup("skip", listOf("skip"))
    Box(Modifier.align(Alignment.BottomEnd).padding(end = 96.dp, bottom = bottom).width(368.dp).height(TvPlayerSpec.SKIP_H).testTag("tv-player-skip")) {
        GlassScene(backend = GlassBackend.Plates, backdrop = clear, modifier = Modifier.matchParentSize(), backdropVisible = false) {
            Box(Modifier.matchParentSize().glass(MaterialName.Bar, 50.dp).padding(8.dp)) {
                TvFocusable(onSkip, Modifier.matchParentSize().tvMember(groups, "skip"), TvFocusKind.OnGlass, "skip", label = label, frame = false) { focused ->
                    Row(
                        Modifier.matchParentSize().then(if (focused) Modifier.background(colors.ink, androidx.compose.foundation.shape.RoundedCornerShape(42.dp)) else Modifier),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                    ) {
                        val ink = if (focused) colors.onInk else Color.White
                        Icon(GuguIcon.SkipForward, ink, 32.dp)
                        BasicText(label, style = Guga.song(31.sp, FontWeight.Black, ink, letterSpacing = 0.08.em), maxLines = 1)
                    }
                }
            }
        }
    }
}









@Composable
internal fun TvPlayerNext(play: PlaySession, snap: PlayerSnapshot, art: Art, live: Boolean, duration: Double, engine: @Composable (Modifier) -> Unit, onStay: () -> Unit) {
    val clock by play.controller.clock.collectAsState()
    val position = clock.positionMs
    val g = LocalGraph.current
    val colors = Guga.colors
    val next = snap.next
    val face = rememberPlayedArt(snap, art)

    val wide = rememberImage(face.backdrop, keepPrevious = true)
    val wideGone = rememberLivePic(remember(face.backdrop) { listOfNotNull(face.backdrop) }) >= (if (face.backdrop == null) 0 else 1)
    val posterFirst = remember(face.poster) { face.backdrop == null }
    val stands = face.poster != null && (wideGone || posterFirst && wide == null)
    val stand = rememberImage(face.poster.takeIf { stands || posterFirst })
    val rim = rememberPosterRim(stand, colors.paper)
    val wideUp = rememberArrival(wide, PressSpec.ARRIVE_MS)

    val behind = remember(face, wide != null) { if (wide != null) setOfNotNull(face.backdrop) else setOfNotNull(face.backdrop, face.poster) }
    val picture = rememberNextPicture(snap, face, behind)
    val similar = if (live) emptyList() else com.gugaart.ui.player.rememberEndedSimilar(snap)
    LaunchedEffect(next?.id, live) { g.focus.awaitRequest("next-play") }

    val sleepEnded = if (live) false else com.gugaart.ui.player.rememberSleepEnded(play)
    androidx.compose.runtime.DisposableEffect(play, live) { onDispose { if (!live) play.clearSleepEnded() } }
    val again: @Composable () -> Unit = {
        val go = { play.play() }
        TvActionButton("next-again", com.gugaart.ui.player.replayLabel(play), go, Modifier.playKey(go), icon = GuguIcon.RotateCcw)
    }
    Box(Modifier.fillMaxSize().testTag(if (live) "tv-player-next-live" else "tv-player-ended")) {
        ReopeningPicture(play)
        Canvas(Modifier.fillMaxSize().liveHole(live).testTag(if (wide != null) "tv-next-wide" else if (rim != null) "tv-next-stand" else "tv-next-bare")) {
            val p = colors.paper
            drawRect(p)
            if (face.backdrop == null && face.poster == null) hatch(colors.line.copy(alpha = 0.06f), 9.dp.toPx(), 1.dp.toPx())
            if (stand != null && rim != null) {
                val k = size.width / 1920f
                val at = FrostStand.frame(rim.part.width, rim.part.height, if (live) TvPlayerSpec.NEXT_STAND else TvDetailSpec.STAND)
                drawStanding(stand, rim, Rect(at.left * k, at.top * k, at.right * k, at.bottom * k), if (wide == null) 1f else 1f - wideUp.value)
            }

            if (wide == null) return@Canvas

            val up = wideUp.value
            drawCover(wide, Framing(0.5f, 0.12f), alpha = 0.55f * up)
            drawRect(Brush.horizontalGradient(0f to p.copy(alpha = 0.94f), 0.36f to p.copy(alpha = 0.8f), 0.70f to p.copy(alpha = 0.35f), 1f to p.copy(alpha = 0.5f)), alpha = up)
            drawRect(Brush.verticalGradient(0f to p.copy(alpha = 0.5f), 0.30f to Color.Transparent, 1f to p.copy(alpha = 0.85f)), alpha = up)
        }

        if (live) Column(Modifier.align(Alignment.TopEnd).padding(end = TvPlayerSpec.WINDOW_END, top = TvPlayerSpec.WINDOW_TOP).width(TvPlayerSpec.WINDOW_W)) {
            Box(Modifier.width(TvPlayerSpec.WINDOW_W).height(TvPlayerSpec.WINDOW_H).border(1.dp, colors.line).clipToBounds()) { engine(Modifier.matchParentSize()) }
            BasicText("片尾 · 播放中　${Rules.clock(position.toLong())} / ${Rules.clock(duration.toLong())}", Modifier.padding(top = 10.dp), style = Guga.song(21.sp, color = colors.dim), maxLines = 1)
        }
        val shot = picture.image
        val kind = picture.kind
        if (next != null && shot != null && kind != null) Column(
            Modifier.align(Alignment.TopEnd).padding(end = TvPlayerSpec.WINDOW_END, top = TvPlayerSpec.NEXT_TOP).width(TvPlayerSpec.WINDOW_W).graphicsLayer { alpha = picture.alpha.value }.testTag("tv-next-picture"),
        ) {
            val frame = if (picture.tall) Modifier.height(TvPlayerSpec.NEXT_TALL).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true) else Modifier.size(TvPlayerSpec.WINDOW_W, TvPlayerSpec.WINDOW_H)
            Canvas(frame.border(3.dp, colors.ink).clipToBounds().testTag("tv-next-picture-frame")) { drawCover(shot, Framing(0.5f, if (picture.tall) 0.2f else 0.3f)) }
            val word = next.indexNumber?.let { com.gugaart.ui.player.episodeWord(it, next.name) }
            BasicText(nextPictureCaption(kind, word, next.seriesName, picture.tall), Modifier.padding(top = 10.dp).testTag("tv-next-picture-caption"), style = Guga.song(21.sp, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.padding(start = 136.dp, top = 150.dp).width(1060.dp)) {
            if (next != null) {

                val said = com.gugaart.ui.player.episodeLines(next.indexNumber, next.name)

                val asking = snap.stillWatching && !live
                BasicText(
                    when {
                        asking -> "继续观看？· STILL WATCHING"
                        sleepEnded -> listOfNotNull(com.gugaart.ui.player.SLEEP_ENDED_LINE, "下一集" + (said.number?.let { " · $it" } ?: "")).joinToString("　")
                        else -> listOfNotNull("下一集 · NEXT", listOfNotNull(said.number, Rules.ticksToSec(next.runTimeTicks)?.let { "${(it + 30) / 60} 分钟" }).joinToString(" · ").ifEmpty { null }).joinToString("　")
                    },
                    style = Guga.song(24.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.16.em), maxLines = 1,
                )
                BasicText(said.title, Modifier.padding(top = 14.dp).testTag("tv-next-title"), style = Guga.song(88.sp, FontWeight.Black, lineHeight = 101.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val lead = tvFirstSentence(Rules.cleanOverview(next.overview), 96)
                if (lead.isNotEmpty()) BasicText(lead, Modifier.padding(top = 20.dp).width(980.dp).testTag("tv-next-lead"), style = Guga.song(28.sp, FontWeight.SemiBold, lineHeight = 43.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)

                val left = if (live) com.gugaart.ui.player.rememberNextCountdown(play, snap, { play.controller.clock.value.positionMs }, duration) else null
                val keys = listOfNotNull("next-play", "next-cancel".takeIf { live }, "next-exit", "next-again".takeIf { !live && !asking })
                TvGroup("next", keys, default = "next-play")
                Row(Modifier.padding(top = NEXT_AIR), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                    if (asking) {
                        val more = { play.controller.answerStillWatching(true) }
                        TvActionButton("next-play", "继续播放", more, Modifier.playKey(more), icon = GuguIcon.Play, primary = true, default = true)
                        TvActionButton("next-exit", "退出播放", {
                            play.controller.answerStillWatching(false)
                            play.exit()
                        }, icon = GuguIcon.ChevronLeft)
                    } else {
                        val go = { play.controller.playNext() }
                        TvActionButton("next-play", com.gugaart.ui.player.nextButtonLabel(left), go, Modifier.playKey(go), icon = GuguIcon.Play, primary = true, default = true)
                        if (live) TvActionButton("next-cancel", "取消", onStay)
                        TvActionButton("next-exit", "返回详情", play.exit, icon = GuguIcon.ChevronLeft)
                        if (!live) again()
                    }
                }
            } else {
                BasicText(if (sleepEnded) com.gugaart.ui.player.SLEEP_ENDED_LINE else com.gugaart.ui.player.endedKicker(snap.item?.seriesName), style = Guga.song(24.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.16.em), maxLines = 1)
                BasicText(snap.item?.let { com.gugaart.ui.player.episodeLines(it.indexNumber, it.name).title } ?: snap.title, Modifier.padding(top = 14.dp, bottom = NEXT_AIR).testTag("tv-next-title"), style = Guga.song(88.sp, FontWeight.Black, lineHeight = 101.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                TvGroup("next", listOf("next-play", "next-again"), default = "next-play")
                Row(horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                    TvActionButton("next-play", "返回详情", play.exit, icon = GuguIcon.ChevronLeft, default = true)
                    again()
                }
            }

            MascotPose("G13", 110.dp, Modifier.padding(top = if (similar.isEmpty()) NEXT_AIR else TvEndedSimilarSpec.HER_AIR), label = "鼓掌")
        }
        if (similar.isNotEmpty()) TvEndedSimilar(similar, beside = stands, Modifier.align(Alignment.BottomStart).padding(start = TvSpec.LEFT, bottom = TvEndedSimilarSpec.BOTTOM))
    }
}


private fun Modifier.liveHole(live: Boolean): Modifier = if (!live) this else drawWithContent {
    val right = size.width - TvPlayerSpec.WINDOW_END.toPx()
    val top = TvPlayerSpec.WINDOW_TOP.toPx()
    clipRect(right - TvPlayerSpec.WINDOW_W.toPx(), top, right, top + TvPlayerSpec.WINDOW_H.toPx(), ClipOp.Difference) { this@drawWithContent.drawContent() }
}


private val NEXT_AIR = 54.dp









@Suppress("UNUSED_PARAMETER")
@Composable
internal fun TvPlayerOpening(
    play: PlaySession, snap: PlayerSnapshot, art: Art, wait: PlayWait, resumeMs: Long, speed: State<String?>, onSkip: () -> Unit, onLines: (() -> Unit)?,
    up: Boolean = true,
) {
    val shown = remember { OpeningShown() }
    val fact = openingFact(snap, wait)
    if (up) {
        val tries = TvBoxTries.now?.takeIf { it.itemId == snap.itemId }
        shown.snap = snap
        shown.art = art
        shown.fact = fact
        shown.count = tries?.takeIf { it.total > 1 }?.let { "第 ${it.index} / ${it.total} 条" }
        shown.resumeMs = if (resumeMs > 0) resumeMs else openingResumeMs(play, snap, openingItem(snap))
    }
    val fade = openingFadeMs()

    AnimatedVisibility(up, Modifier.fillMaxSize(), enter = EnterTransition.None, exit = fadeOut(tween(fade))) {
        val was = shown.snap ?: return@AnimatedVisibility
        Box(Modifier.fillMaxSize().testTag("tv-player-opening")) {
            TvOpeningPage(was, shown.art, shown.resumeMs, shown.fact, shown.count, speed, onSkip = onSkip.takeIf { up && wait.canSkip })
        }
    }
}


@Composable
internal fun openingFadeMs(): Int = if (LocalMotionPrefs.current.reducedMotion) 0 else TvOpeningSpec.FADE_MS


private class OpeningShown {
    var snap: PlayerSnapshot? = null
    var art = Art()
    var fact: String? = null
    var count: String? = null
    var resumeMs = 0L
}




@Composable
private fun openingFact(snap: PlayerSnapshot, wait: PlayWait): String? {
    val ref = remember(snap.itemId) { TvBoxRef.parse(snap.itemId) } ?: return wait.fact?.let(::plainFact)
    val looking = TvBoxTries.now == null && TvBoxTries.lines.isNotEmpty() && TvBoxTries.lines.all { it.state in TRIED_IN_VAIN }
    var long by remember(snap.itemId, looking) { mutableStateOf(false) }

    LaunchedEffect(snap.itemId, looking) {
        if (looking) {
            delay(LOOKING_MS)
            long = true
        }
    }
    com.gugaart.ui.tvbox.tvboxSeeking(snap.itemId)?.let { return it }
    return if (looking && long) "正在查找其他线路" else wait.fact?.let(::plainFact) ?: plainWords(TvBoxWorks.siteName(ref)).takeIf { it.isNotEmpty() }
}

private const val LOOKING_MS = 500L
private val TRIED_IN_VAIN = setOf(TvBoxTries.State.Dead, TvBoxTries.State.Silent, TvBoxTries.State.NeedLogin, TvBoxTries.State.Failed, TvBoxTries.State.Skipped)


internal fun plainFact(fact: String): String? = fact.split(" · ").map(::plainWords).filter { it.isNotEmpty() }.joinToString(" · ").takeIf { it.isNotEmpty() }


@Composable
internal fun BoxScope.TvOpeningPage(snap: PlayerSnapshot, art: Art, resumeMs: Long, fact: String?, count: String?, speed: State<String?>?, onSkip: (() -> Unit)?) {
    val colors = Guga.colors
    val facts = rememberTvOpeningFacts(snap, art)
    TvOpeningSheet(facts, facts.kick, resumeMs)

    TvOpeningAt(TvOpeningSpec.FACT_TOP) {
        Box(Modifier.width(TvOpeningSpec.LINE_W).height(40.dp)) {
            Row(Modifier.align(Alignment.CenterStart).padding(end = TvOpeningSpec.SPEED_W).testTag("tv-opening-fact"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                if (fact != null) BasicText(fact, Modifier.weight(1f, fill = false), style = Guga.song(28.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (count != null) BasicText(count, style = Guga.song(24.sp, color = colors.dim), maxLines = 1)
            }
            if (speed != null) Box(Modifier.align(Alignment.CenterEnd)) { TvWaitFact(null, speed, Guga.numeral(28.sp, colors.dim)) }
        }
    }
    TvOpeningAt(852.dp) { TvWaitLine(TvOpeningSpec.LINE_W, TvOpeningSpec.SEGMENT) }
    if (onSkip != null) TvOpeningAt(TvOpeningSpec.KEYS_TOP) { TvWaitSkip(onSkip) }
}


@Composable
private fun TvOpeningAt(top: Dp, content: @Composable () -> Unit) = Box(Modifier.padding(start = TvSpec.LEFT, top = top).width(TvDetailSpec.HERO_WIDTH)) { content() }





@Composable
private fun BoxScope.TvOpeningSheet(facts: TvOpeningFacts, kick: String, resumeMs: Long) {
    val colors = Guga.colors
    TvBackdrop(facts.art, deep = false)
    TvChannelMark(rememberImage(facts.mark), facts.title)
    val swap = rememberLogoSwap(facts.art.logo)
    TvTitleStand(kick, facts.title, facts.foreignLogo, swap, titleTag = "tv-opening-title", kickTag = "tv-opening-kick")
    val from = listOfNotNull(facts.episode?.let { com.gugaart.ui.player.episodeWord(it, facts.episodeName) }, openingFrom(resumeMs)).joinToString(" · ")
    if (from.isNotEmpty()) TvOpeningAt(720.dp) { BasicText(from, Modifier.testTag("tv-opening-from"), style = Guga.song(28.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis) }
}


@Composable
private fun BoxScope.TvChannelMark(mark: ImageBitmap?, name: String) {
    val ms = if (LocalMotionPrefs.current.reducedMotion) 0 else GugaMotion.COVER_FADE_MS
    Crossfade(mark, Modifier.align(Alignment.CenterEnd).padding(end = TvSpec.RIGHT).size(TvOpeningSpec.MARK_W, TvOpeningSpec.MARK_H), tween(ms), label = "tv-channel-mark") { m ->
        if (m != null) Image(m, name, Modifier.fillMaxSize().testTag("tv-opening-mark"), contentScale = ContentScale.Fit)
    }
}




private fun Modifier.playKey(run: () -> Unit): Modifier = onKeyEvent { e ->
    val mine = e.key == Key.MediaPlayPause || e.key == Key.MediaPlay
    if (mine && e.type == KeyEventType.KeyDown) run()
    mine
}


private object TvOpeningSpec {
    val LINE_W = 940.dp
    val SEGMENT = 240.dp
    val SPEED_W = 200.dp


    val MARK_W = 480.dp
    val MARK_H = 270.dp


    val FACT_TOP = 796.dp
    val FACT_GAP = 28.dp


    val KEYS_TOP = 892.dp


    val KEYS_GAP = 40.dp


    val MASCOT = 156.dp
    val MASCOT_BOTTOM = 24.dp


    const val FADE_MS = 420
}








@Composable
internal fun TvPlayerError(play: PlaySession, snap: PlayerSnapshot, onLines: (() -> Unit)?, retried: Int = 0, onManualRetry: () -> Unit = {}) {
    val g = LocalGraph.current
    val controller = play.controller
    val groups = LocalTvGroups.current
    groups.edge = { _, _ -> TvGroups.STAY }
    val ref = remember(snap.itemId) { TvBoxRef.parse(snap.itemId) }
    val item = openingItem(snap)
    val facts = rememberTvOpeningFacts(snap, openingItemArt(item))
    val resumeMs = remember(snap.itemId, item) { openingResumeMs(play, snap, item) }
    val reason = playErrorReason(snap)
    val pan = remember(reason, ref) { if (ref != null) panNotSignedIn(reason) else null }

    val keys = buildList {
        if (pan != null) add(TvErrorKey("err-login", "登录", GuguIcon.LogIn) { SpiderPanPrompt.ask(SpiderPanPrompt.Ask(snap.itemId, pan, ref?.line ?: 0, canSwitch = false)) })
        else if (onLines != null) add(TvErrorKey("err-lines", "切换线路", GuguIcon.Layers, run = onLines))
        val actions = playErrorActions(snap).filter { ref == null || it == ErrorActionId.Retry || it == ErrorActionId.Exit }
        for ((i, a) in actions.withIndex()) add(
            TvErrorKey("err-$i", a.label, if (a == ErrorActionId.Retry) GuguIcon.RotateCcw else null, again = a == ErrorActionId.Retry) {
                when (a) {
                    ErrorActionId.Retry -> { onManualRetry(); play.retry() }
                    ErrorActionId.SwitchVersion -> snap.versions.firstOrNull { it.id != snap.sourceId }?.id?.let { controller.setSource(it) }
                    ErrorActionId.SwitchCore -> controller.switchCore()
                    ErrorActionId.UseEmbedded -> controller.useEmbedded()
                    ErrorActionId.External -> controller.openExternalNow()
                    ErrorActionId.Exit -> play.exit()
                    ErrorActionId.UseWeb -> {}
                }
            },
        )
    }
    val first = keys.first().key
    LaunchedEffect(first) { g.focus.awaitRequest(first) }
    if (ref != null) LaunchedEffect(snap.failure, snap.error) {
        (snap.failure?.message ?: snap.error)?.takeIf { it.isNotBlank() }?.let { g.log.add("warn", "TVBox 放不了：$reason（${withoutAddresses(it).take(RAW_LOG_MAX)}）") }
    }

    Box(Modifier.fillMaxSize().testTag("tv-player-error-page")) {
        TvOpeningSheet(facts, PLAY_ERROR_TITLE, resumeMs)
        TvOpeningAt(TvOpeningSpec.FACT_TOP) {
            Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TvOpeningSpec.FACT_GAP)) {
                BasicText(reason, Modifier.weight(1f, fill = false).testTag("tv-error-reason"), style = Guga.song(28.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)

                if (retried > 0) BasicText("已重试 $retried 次", Modifier.testTag("tv-error-retried"), style = Guga.song(24.sp, color = Guga.colors.dim), maxLines = 1)
            }
        }
        TvGroup("error", keys.map { it.key }, default = first)
        TvOpeningAt(TvOpeningSpec.KEYS_TOP) {
            Row(horizontalArrangement = Arrangement.spacedBy(TvOpeningSpec.KEYS_GAP)) {
                for (k in keys) key(k.key) { TvActionButton(k.key, k.label, k.run, if (k.again) Modifier.playKey(k.run) else Modifier, icon = k.icon, primary = k.key == first, default = k.key == first) }
            }
        }

        MascotPose("G21", TvOpeningSpec.MASCOT, Modifier.align(Alignment.BottomEnd).padding(end = TvSpec.RIGHT, bottom = TvOpeningSpec.MASCOT_BOTTOM).testTag("tv-error-mascot"), label = "看印花稿纸")
    }
}


private class TvErrorKey(val key: String, val label: String, val icon: GuguIcon?, val again: Boolean = false, val run: () -> Unit)


private const val RAW_LOG_MAX = 400


@Composable
internal fun TvPlayInfo(controller: com.gugugaga.app.player.PlayController, snap: PlayerSnapshot, speed: String?) {
    val colors = Guga.colors
    val rows = com.gugaart.ui.player.rememberPlayInfo(controller, snap, speed)

    val into = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    LaunchedEffect(rows.size) { into.bringIntoView() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(into).padding(start = 24.dp, top = 10.dp, bottom = 14.dp).testTag("play-info")) {
        for (r in rows) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("play-info-${r.key}"), verticalAlignment = Alignment.CenterVertically) {
            BasicText(r.label, Modifier.width(96.dp), style = Guga.song(22.sp, color = colors.dim), maxLines = 1)
            BasicText(r.value, Modifier.weight(1f), style = Guga.song(22.sp, color = colors.ink), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}
