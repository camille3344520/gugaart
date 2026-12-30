package com.gugaart.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.data.OtherServerHealth
import com.gugaart.ui.data.OtherServers
import com.gugaart.ui.data.upstreamText
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tvbox.TvBoxPlayNotice
import com.gugaart.ui.tvbox.TvBoxTries
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.app.player.Notice
import com.gugugaga.app.player.NoticeTone
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map









const val NOTICE_FLASH_MS = 4_000L





fun switchFailedLine(n: Notice?): String? {
    if (n == null || n.tone != NoticeTone.Warning) return null
    Regex("^切换到「(.+)」失败$").matchEntire(n.title.trim())?.let { return "切换到「${it.groupValues[1]}」失败" }
    if (n.title.trim() == "切回原服务器失败") return "切回原服务器失败"
    return null
}


private val PRESS_FAILED = setOf("收藏失败", "取消收藏失败", "无法用外部播放器打开")


fun pressFailedLine(n: Notice?): String? = n?.takeIf { it.tone == NoticeTone.Warning || it.tone == NoticeTone.Danger }?.title?.trim()?.takeIf { it in PRESS_FAILED }


const val SLEEP_ENDED_LINE = "定时关闭 · 本集播放完毕"


fun sleepTimerLine(n: Notice?): String? =
    n?.takeIf { it.title == "定时关闭" }?.let { listOfNotNull(it.title, it.description?.takeIf { d -> d.isNotBlank() }?.let(::upstreamText)).joinToString(" · ") }

private val JUST_CHANGED = Regex("^(?:已)?切换到「(.+)」$")
private val NAMED = Regex("「([^「」]*)」")





internal fun lineChangeLine(text: String, tries: List<TvBoxTries.Line>): String? {
    JUST_CHANGED.matchEntire(text.trim())?.let { m ->
        val now = tries.indexOfLast { it.name == m.groupValues[1] }
        val before = tries.filterIndexed { i, _ -> i != now }.lastOrNull()?.state
        if (before == TvBoxTries.State.Skipped || before == TvBoxTries.State.Playing) return null
    }
    return NAMED.replace(text.trim()) { m -> "「" + plainWords(m.groupValues[1]).ifEmpty { "未命名线路" } + "」" }
}

private val PLAIN_CHANGE = Regex("^(?:.*无法播放，)?(?:已)?切换到「.+」$")





internal fun writtenWhileOpening(text: String): Boolean = PLAIN_CHANGE.matches(text.trim())


private class Flash(val text: String, val line: Boolean)








@Composable
fun PlayerNoticeFlash(play: PlaySession, scale: Float, modifier: Modifier = Modifier, maxWidth: Dp = 420.dp, on: Boolean = true, lines: Boolean = false, opening: Boolean = false, held: String? = null) {
    val g = LocalGraph.current
    val controller = play.controller
    val item by remember(controller) { controller.snapshot.map { it.itemId }.distinctUntilChanged() }.collectAsState(controller.value.itemId)
    var flash by remember(play, item) { mutableStateOf<Flash?>(null) }
    val seq = play.noticeSeq
    LaunchedEffect(seq) {

        if (seq <= play.flashedSeq) return@LaunchedEffect
        play.flashedSeq = seq
        val n = play.notice
        val line = switchFailedLine(n) ?: pressFailedLine(n) ?: sleepTimerLine(n) ?: n?.title?.takeIf { it == play.flashText } ?: return@LaunchedEffect

        if (n?.title?.startsWith("切换到「") == true) RemotePlay.lastTried?.let { id ->
            val pool = OtherServers.poolFor(g)
            if (pool.health.value[id] != OtherServerHealth.NeedsLogin) pool.report(id, null)
        }
        flash = Flash(line, line = false)
    }
    if (lines) {

        val framed by remember(controller) { controller.snapshot.map { it.framedItemId == it.itemId }.distinctUntilChanged() }.collectAsState(controller.value.let { it.framedItemId == it.itemId })
        val seen = remember(play, item) { booleanArrayOf(false) }
        val hadPicture = seen[0]
        SideEffect { seen[0] = framed }

        val old = remember(play) { TvBoxPlayNotice.last }
        val said = TvBoxPlayNotice.last
        LaunchedEffect(said) {
            if (said === old && said != null) return@LaunchedEffect
            if (said == null) {
                flash = flash?.takeUnless { it.line }
                return@LaunchedEffect
            }
            if (!hadPicture && writtenWhileOpening(said.text)) return@LaunchedEffect
            lineChangeLine(said.text, TvBoxTries.lines)?.let { flash = Flash(it, line = true) }
        }
    }
    val show = on && held == null && !(opening && flash?.line == true)


    val lit = flash
    LaunchedEffect(lit, show) {
        val mine = lit
        if (mine == null || !show) return@LaunchedEffect
        try {
            delay(NOTICE_FLASH_MS)
        } finally {

            if (flash === mine) flash = null
        }
    }
    val now = held ?: flash?.takeIf { show }?.text

    LaunchedEffect(now != null) { play.noticeShowing = now != null }
    DisposableEffect(play) { onDispose { play.noticeShowing = false } }
    key(item, on) {

        val text = remember { mutableStateOf("") }
        if (now != null) text.value = now
        AnimatedVisibility(now != null, modifier, enter = fadeIn(tween(260)), exit = fadeOut(tween(600))) {
            NoticeChip(text.value, scale, maxWidth)
        }
    }
}


@Composable
fun NoticeChip(text: String, scale: Float, maxWidth: Dp) {
    val colors = Guga.colors
    Row(
        Modifier.testTag("player-notice-flash").widthIn(max = maxWidth).background(colors.inkWell).border(1.dp, colors.line)
            .padding(horizontal = 12.dp * scale, vertical = 7.dp * scale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text, style = Guga.song(12.sp * scale, FontWeight.Bold, colors.ink, letterSpacing = 0.04.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
