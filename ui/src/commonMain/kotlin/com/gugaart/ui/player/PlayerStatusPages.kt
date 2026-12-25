package com.gugaart.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.BoxButton
import com.gugaart.ui.components.FullBleed
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.Thumb
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.artOf
import com.gugaart.ui.mascot.LineFacts
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.player.ErrorActionId
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon


internal fun endedKicker(series: String?): String = if (series != null) "本集完 · THE END" else "放完了 · THE END"


internal fun endedHeadline(snap: PlayerSnapshot): String? =
    snap.item?.takeIf { it.seriesName != null }?.let { episodeHeadline(it.indexNumber, it.name.orEmpty()) }?.takeIf { it.isNotBlank() }


internal fun endedLine(snap: PlayerSnapshot, hour: Int): String? {
    if (snap.item?.seriesName == null) return "结尾了。要不要去挑下一部？"
    val next = snap.next
    return MascotLines.pick(if (next == null) "player.ended.last" else "player.ended", LineFacts(ep = snap.item?.indexNumber, next = next?.indexNumber), hour, snap.itemId.hashCode())
}





@Composable
internal fun EndedPage(play: PlaySession, snap: PlayerSnapshot, art: Art) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val hour = LocalHour.current
    val client = g.session.session.collectAsState().value?.client
    val next = snap.next
    androidx.compose.runtime.DisposableEffect(play) { onDispose { play.clearSleepEnded() } }
    Box(Modifier.fillMaxSize().background(colors.paper).testTag("player-ended")) {
        FullBleed(Art(backdrop = art.backdrop, poster = art.poster), 412.dp, Modifier.fillMaxSize(), framing = Framing.of(snap.item?.seriesId ?: snap.itemId), dim = 0.46f)
        BoxButton(GuguIcon.ChevronLeft, "返回", play.exit, Modifier.align(Alignment.TopStart).padding(8.dp), onImage = true)
        Row(Modifier.fillMaxSize().padding(start = 72.dp, end = 40.dp, top = 56.dp, bottom = 36.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {

                val asking = snap.stillWatching && next != null
                BasicText(
                    when {
                        asking -> "还在看吗？· STILL WATCHING"
                        play.sleepEnded -> SLEEP_ENDED_LINE
                        else -> endedKicker(snap.item?.seriesName)
                    },
                    style = Guga.kicker(), maxLines = 1,
                )
                TitleLogo(snap.item?.seriesName ?: snap.title, art.logo, 220.dp, 76.dp, Modifier.padding(top = 8.dp))
                endedHeadline(snap)?.let { BasicText(it, Modifier.padding(top = 8.dp), style = Guga.song(15.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (LocalGugaPrefs.current.showMascot) {
                    Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        com.gugaart.ui.mascot.MascotPose("G13", 64.dp, label = "鼓掌")
                        val line = endedLine(snap, hour)
                        if (line != null && LocalGugaPrefs.current.mascotSpeaks) {
                            BasicText(line, Modifier.padding(start = 12.dp), style = Guga.song(13.sp, color = colors.ink).copy(fontStyle = FontStyle.Italic), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Column(Modifier.width(230.dp)) {
                if (next != null) {
                    Thumb(client?.artOf(next)?.thumb, Rules.episodeNo(next.indexNumber ?: 0), 230.dp)
                    BasicText(next.indexNumber?.let { episodeWord(it, next.name) } ?: "下一集", Modifier.padding(top = 10.dp), style = Guga.note(14.sp, colors.spot), maxLines = 1)
                    BasicText(next.name, Modifier.padding(top = 2.dp, bottom = 12.dp), style = Guga.song(15.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (snap.stillWatching) {
                        PrimaryButton("继续看", { play.controller.answerStillWatching(true) }, Modifier.fillMaxWidth().testTag("still-watching-yes"))
                        com.gugaart.ui.components.TextLink("不看了", {
                            play.controller.answerStillWatching(false)
                            play.exit()
                        }, Modifier.align(Alignment.End).padding(top = 6.dp).testTag("still-watching-no"), color = colors.dim)
                    } else PrimaryButton("播放下一集", { play.controller.playNext() }, Modifier.fillMaxWidth())
                } else {
                    PrimaryButton("回到详情", play.exit, Modifier.fillMaxWidth(), icon = null)
                }
            }
        }
    }
}

@Composable
internal fun SpiderWaitPage(play: PlaySession) {
    val colors = Guga.colors
    Box(Modifier.fillMaxSize().background(colors.paper).testTag("player-spider-wait")) {
        Row(Modifier.fillMaxSize().padding(start = 72.dp, end = 48.dp, top = 40.dp, bottom = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(com.gugaart.ui.tvbox.SPIDER_WAIT_TITLE, style = Guga.song(30.sp, FontWeight.Black), maxLines = 1)
                BasicText(com.gugaart.ui.tvbox.SPIDER_WAIT_SUBTITLE, Modifier.padding(top = 10.dp), style = Guga.song(14.sp, color = colors.dim, lineHeight = 24.sp), maxLines = 2)
                Row(Modifier.padding(top = 20.dp)) {
                    TextLink("返回", play.exit)
                }
            }
        }
        BoxButton(GuguIcon.ChevronLeft, "返回", play.exit, Modifier.align(Alignment.TopStart).padding(8.dp))
    }
}


@Composable
internal fun PanLoginPage(play: PlaySession, ask: com.gugaart.ui.tvbox.SpiderPanPrompt.Ask) {
    val colors = Guga.colors
    val h = com.gugaart.ui.tvbox.rememberSpiderPanLogin(ask.pan) {
        com.gugaart.ui.tvbox.SpiderPanPrompt.clear()
        play.retry()
    }
    val st = h.state
    val qr: @Composable () -> Unit = {
        Box(Modifier.size(200.dp).background(androidx.compose.ui.graphics.Color.White), contentAlignment = Alignment.Center) {
            val q = st.qr
            if (q != null) com.gugaart.ui.tvbox.SpiderPanQr(q, Modifier.size(188.dp))
            else BasicText("正在取二维码", style = Guga.song(13.sp, color = androidx.compose.ui.graphics.Color(0xFF555555)))
        }
    }
    val text: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            BasicText("这条线路要${ask.pan.label}登录", style = Guga.song(24.sp, FontWeight.Black), maxLines = 2)
            BasicText(st.line, Modifier.padding(top = 10.dp), style = Guga.song(14.sp, color = colors.dim, lineHeight = 24.sp), maxLines = 3)
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (st.viaPage) TextLink("好了", h.recheck)
                if (st.canRetry) TextLink("换一张", { st.retry() })
                if (ask.canSwitch) TextLink("换一条线路", {
                    com.gugaart.ui.tvbox.SpiderPanPrompt.skipLogin(ask.itemId)
                    play.retry()
                })
                TextLink("返回", play.exit)
            }
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(colors.paper).testTag("player-pan-login")) {
        if (maxWidth < maxHeight) {
            Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 72.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                qr()
                text(Modifier.padding(top = 28.dp).fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxSize().padding(start = 72.dp, end = 48.dp, top = 40.dp, bottom = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                qr()
                text(Modifier.padding(start = 28.dp).weight(1f))
            }
        }
        BoxButton(GuguIcon.ChevronLeft, "返回", play.exit, Modifier.align(Alignment.TopStart).padding(8.dp))
    }
}





@Composable
internal fun ErrorPage(play: PlaySession, snap: PlayerSnapshot, lines: com.gugaart.ui.tv.player.TvPanelLines? = null, onManualRetry: () -> Unit = {}) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val controller = play.controller
    val retry = { onManualRetry(); play.retry() }

    val several = lines != null && lines.several
    var picking by remember(snap.itemId) { mutableStateOf(false) }
    val words: @Composable (Modifier) -> Unit = { m ->
        Column(m) {

            BasicText(PLAY_ERROR_TITLE, style = Guga.song(30.sp, FontWeight.Black), maxLines = 1)
            BasicText(playErrorReason(snap), Modifier.padding(top = 10.dp).testTag("player-error-reason"), style = Guga.song(14.sp, color = colors.dim, lineHeight = 24.sp), maxLines = 2)
            FlowRow(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                if (several) PrimaryButton(if (picking) "收起线路" else "换线路", { picking = !picking }, Modifier.testTag("player-error-lines"), icon = null)
                for ((i, a) in playErrorActions(snap).withIndex()) {
                    val run: () -> Unit = {
                        when (a) {
                            ErrorActionId.Retry -> retry()
                            ErrorActionId.SwitchVersion -> snap.versions.firstOrNull { it.id != snap.sourceId }?.id?.let { controller.setSource(it) }
                            ErrorActionId.SwitchCore -> controller.switchCore()
                            ErrorActionId.UseEmbedded -> controller.useEmbedded()
                            ErrorActionId.External -> controller.openExternalNow()
                            ErrorActionId.Exit -> play.exit()
                            ErrorActionId.UseWeb -> {}
                        }
                    }
                    if (i == 0 && !several) PrimaryButton(a.label, run, icon = null) else TextLink(a.label, run)
                }
                g.deps.copyText?.let { copy -> snap.error?.let { raw -> TextLink("复制错误信息", { copy(raw) }, color = colors.dim) } }
            }
        }
    }
    val table: @Composable (Modifier) -> Unit = { m ->
        if (lines != null) Column(m.panelScroll()) { PhoneLinePanel(lines, { picking = false }, onAuto = retry) }
    }
    val her: @Composable () -> Unit = {
        Column(Modifier.width(210.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            com.gugaart.ui.mascot.MascotPose("G21", 110.dp, label = "看印花稿纸")
            if (LocalGugaPrefs.current.mascotSpeaks) {
                MascotLines.pick("player.error", hour = LocalHour.current, seed = snap.itemId.hashCode())?.let {
                    BasicText(it, Modifier.padding(top = 10.dp), style = Guga.song(12.5.sp, color = colors.dim).copy(fontStyle = FontStyle.Italic, textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 3)
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.paper).testTag("player-error")) {

        if (maxWidth < 560.dp) Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 72.dp + com.gugaart.ui.theme.LocalPhoneInsets.current.top, bottom = 24.dp)) {
            words(Modifier.fillMaxWidth())
            if (picking) table(Modifier.fillMaxWidth().padding(top = 18.dp).weight(1f))
            else Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { her() }
        } else Row(Modifier.fillMaxSize().padding(start = 72.dp, end = if (picking) 24.dp else 48.dp, top = if (picking) 0.dp else 40.dp, bottom = if (picking) 0.dp else 28.dp), verticalAlignment = Alignment.CenterVertically) {
            words(Modifier.weight(1f))
            if (picking) table(Modifier.padding(start = 24.dp).width(300.dp).fillMaxHeight().padding(vertical = 18.dp)) else her()
        }
        BoxButton(GuguIcon.ChevronLeft, "返回", play.exit, Modifier.align(Alignment.TopStart).padding(top = if (maxWidth < 560.dp) com.gugaart.ui.theme.LocalPhoneInsets.current.top else 0.dp).padding(8.dp))
    }
}
