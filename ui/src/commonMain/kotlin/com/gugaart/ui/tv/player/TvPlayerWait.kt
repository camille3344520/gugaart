package com.gugaart.ui.tv.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.data.Art
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.PlayWait
import com.gugaart.ui.player.WaitSpec
import com.gugaart.ui.player.rememberWaitSpeed
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.detail.TvActionButton
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.LocalTvGroups
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlin.math.roundToInt


private class TvWaitSizes(val headline: TextUnit, val headlineBox: Dp, val line: Dp, val fact: TextUnit)

private val WAIT_FULL = TvWaitSizes(headline = 44.sp, headlineBox = 64.dp, line = 420.dp, fact = 26.sp)
private val WAIT_SMALL = TvWaitSizes(headline = 34.sp, headlineBox = 50.dp, line = 300.dp, fact = 22.sp)


private const val WAIT_CENTER = 0.45f


private val WAIT_SHADE = listOf(0f to 0.54f, 0.15f to 0.51f, 0.3f to 0.43f, 0.45f to 0.31f, 0.6f to 0.18f, 0.75f to 0.08f, 0.88f to 0.02f, 1f to 0f)





@Composable
internal fun BoxScope.TvWaitBlock(wait: PlayWait, speed: State<String?>, small: Boolean, onSkip: (() -> Unit)? = null) {
    val s = if (small) WAIT_SMALL else WAIT_FULL
    Column(
        Modifier.align(Alignment.TopCenter).layout { m, c ->
            val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
            layout(p.width, c.maxHeight) { p.place(0, (c.maxHeight * WAIT_CENTER - s.headlineBox.toPx() / 2).roundToInt()) }
        }.waitShade(s.headlineBox + 86.dp).testTag("tv-wait"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(s.headlineBox), contentAlignment = Alignment.Center) {
            wait.headline?.let { BasicText(it, style = Guga.song(s.headline, FontWeight.Black, letterSpacing = 0.12.em), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        TvWaitLine(s.line, s.line / 3, Modifier.padding(top = 26.dp))
        Box(Modifier.padding(top = 16.dp).height(40.dp), contentAlignment = Alignment.Center) { TvWaitFact(wait.fact, speed, Guga.song(s.fact, FontWeight.SemiBold)) }
        if (onSkip != null) TvWaitSkip(onSkip, Modifier.padding(top = 24.dp))
    }
}





private fun Modifier.waitShade(words: Dp): Modifier = drawBehind {
    val c = Offset(size.width / 2, words.toPx() / 2)
    val rx = size.width * 2.2f
    val stops = WAIT_SHADE.map { (at, alpha) -> at to TvPlayerSpec.DARK.copy(alpha = alpha) }.toTypedArray()
    scale(1f, words.toPx() * 3.1f / rx, c) { drawCircle(Brush.radialGradient(*stops, center = c, radius = rx), rx, c) }
}


@Composable
internal fun TvWaitFact(fact: String?, speed: State<String?>, style: TextStyle) {
    val text = listOfNotNull(fact, rememberWaitSpeed(speed)).joinToString(" · ")
    if (text.isNotEmpty()) BasicText(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}




@Composable
internal fun TvWaitLine(width: Dp, segment: Dp, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val still = LocalMotionPrefs.current.reducedMotion
    val t = rememberInfiniteTransition(label = "tv-wait").animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (still) WaitSpec.SLIDE_MS else WaitSpec.SLIDE_MS / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "tv-wait-line",
    )

    Box(modifier.width(width).height(4.dp).background(colors.ink.copy(alpha = 0.25f)).testTag("tv-wait-line")) {
        Box(
            Modifier.width(if (still) width else segment).height(4.dp)
                .graphicsLayer { if (still) alpha = 0.25f + 0.75f * t.value else translationX = (width - segment).toPx() * t.value }
                .background(colors.spot).testTag("tv-wait-seg"),
        )
    }
}


@Composable
internal fun TvWaitSkip(onSkip: () -> Unit, modifier: Modifier = Modifier) {
    TvGroup("wait", listOf("wait-skip"), default = "wait-skip")
    TvActionButton("wait-skip", "下一条线路", onSkip, modifier, icon = GuguIcon.SkipForward, primary = true)
}

@Composable
internal fun TvPlayerSpiderWait(play: PlaySession) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    groups.edge = { _, _ -> TvGroups.STAY }
    LaunchedEffect(Unit) { g.focus.awaitRequest("wait-back") }
    Box(Modifier.fillMaxSize().background(TvPlayerSpec.DARK).testTag("tv-player-spider-wait-page")) {
        Column(Modifier.padding(start = 136.dp, top = 260.dp).width(1180.dp)) {
            BasicText(com.gugaart.ui.tvbox.SPIDER_WAIT_TITLE, style = Guga.song(64.sp, FontWeight.Black), maxLines = 1)
            BasicText(
                com.gugaart.ui.tvbox.SPIDER_WAIT_SUBTITLE,
                Modifier.padding(top = 30.dp, bottom = 36.dp),
                style = Guga.song(30.sp, FontWeight.SemiBold, colors.dim, lineHeight = 48.sp),
                maxLines = 2,
            )
            TvGroup("spider-wait", listOf("wait-back"), default = "wait-back")
            TvActionButton("wait-back", "返回", { play.exit() }, primary = false, default = true)
        }
    }
}


@Composable
internal fun TvPlayerPanLogin(play: PlaySession, ask: com.gugaart.ui.tvbox.SpiderPanPrompt.Ask) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    groups.edge = { _, _ -> TvGroups.STAY }
    val h = com.gugaart.ui.tvbox.rememberSpiderPanLogin(ask.pan) {
        com.gugaart.ui.tvbox.SpiderPanPrompt.clear()
        play.retry()
    }
    val st = h.state
    val keys = buildList {
        if (st.viaPage) add("pan-done")
        if (st.canRetry) add("pan-retry")
        if (ask.canSwitch) add("pan-switch")
        add("pan-back")
    }
    LaunchedEffect(keys.first()) { g.focus.awaitRequest(keys.first()) }
    Box(Modifier.fillMaxSize().background(TvPlayerSpec.DARK).testTag("tv-player-pan-login-page")) {
        Row(Modifier.padding(start = 136.dp, end = 136.dp, top = 200.dp)) {
            Box(Modifier.size(420.dp).background(Color.White), contentAlignment = Alignment.Center) {
                val q = st.qr
                if (q != null) com.gugaart.ui.tvbox.SpiderPanQr(q, Modifier.size(396.dp))
                else BasicText("正在加载二维码", style = Guga.song(24.sp, color = Color(0xFF555555)))
            }
            Column(Modifier.padding(start = 64.dp).width(1000.dp)) {
                BasicText("此线路需登录${ask.pan.label}", style = Guga.song(56.sp, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(st.line, Modifier.padding(top = 26.dp, bottom = 40.dp), style = Guga.song(30.sp, FontWeight.SemiBold, colors.dim, lineHeight = 48.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                TvGroup("pan-login", keys, default = keys.first())
                Row(horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                    if (st.viaPage) TvActionButton("pan-done", "完成", { h.recheck() }, primary = true, default = keys.first() == "pan-done")
                    if (st.canRetry) TvActionButton("pan-retry", "刷新二维码", { st.retry() }, icon = GuguIcon.RotateCcw, primary = !st.viaPage, default = keys.first() == "pan-retry")
                    if (ask.canSwitch) TvActionButton("pan-switch", "切换线路", {
                        com.gugaart.ui.tvbox.SpiderPanPrompt.skipLogin(ask.itemId)
                        play.retry()
                    }, primary = keys.first() == "pan-switch", default = keys.first() == "pan-switch")
                    TvActionButton("pan-back", "返回", { play.exit() }, default = keys.first() == "pan-back")
                }
            }
        }
    }
}





@Composable
internal fun TvPlayerSwitching(play: PlaySession, snap: PlayerSnapshot, art: Art) {
    Box(Modifier.fillMaxSize().testTag("tv-player-switching-page")) {
        TvOpeningPage(snap, art, resumeMs = openingResumeMs(play, snap, openingItem(snap)), fact = "当前线路无法播放，正在切换", count = null, speed = null, onSkip = null)
    }
}
