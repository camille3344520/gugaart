package com.gugaart.ui.cast

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import com.gugaart.ui.player.panelScroll
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugaart.ui.player.PanelHeader
import com.gugaart.ui.player.PanelLink
import com.gugaart.ui.player.PanelOption
import com.gugaart.ui.player.PanelSection
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.desktop.LocalDesktopHost
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.launch


fun castStateWord(st: CastStatus?): String = when {
    st == null -> "正在连接"
    st.playing -> "播放中"
    st.paused -> "已暂停"
    st.state == "TRANSITIONING" -> "正在缓冲"
    st.stopped -> "已停止"
    else -> st.state
}






@Composable
fun CastPanelBody(play: PlaySession) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val p = Guga.player
    val scope = rememberCoroutineScope()
    val session by g.session.session.collectAsState()
    LaunchedEffect(Unit) { if (Cast.active == null && Cast.devices.isEmpty()) Cast.search() }
    Column(Modifier.fillMaxSize().panelScroll().testTag("panel-cast")) {
        PanelHeader(com.gugaart.ui.player.PlayerPanel.Cast)
        val active = Cast.active
        if (active != null) {
            val st = Cast.status
            BasicText("正在「${active.name}」上播放", Modifier.padding(top = 10.dp), style = Guga.song(p.body, FontWeight.Bold, colors.ink), maxLines = 2)
            BasicText(
                listOfNotNull(castStateWord(st), st?.positionSec?.let { pos -> hms(pos) + (st.durationSec?.let { " / " + hms(it) } ?: "") }).joinToString(" · "),
                Modifier.padding(top = 6.dp).testTag("cast-status"),
                style = Guga.note(p.note, colors.dim),
                maxLines = 1,
            )
            PanelSection("遥控")
            PanelLink(if (st?.playing == true) "暂停" else "继续") { Cast.togglePause(g.scope) }
            PanelLink("退 10 秒") { Cast.seekBy(g.scope, -10) }
            PanelLink("进 30 秒") { Cast.seekBy(g.scope, 30) }
            PanelSection("结束")
            PanelLink("结束投屏，在本机继续") { Cast.stop(g.scope, play, resume = true) }
            PanelLink("结束投屏") { Cast.stop(g.scope, play, resume = false) }
        } else {
            PanelSection(if (Cast.searching) "搜索电视中…" else "同一网络里的电视")
            for (d in Cast.devices) {
                PanelOption(d.name, false, {
                    val client = session?.client ?: return@PanelOption
                    Cast.start(g.scope, play, client, d)
                }, note = d.model)
            }
            if (!Cast.searching) PanelLink("重新搜索") { scope.launch { Cast.search() } }
        }
        Cast.message?.let { BasicText(it, Modifier.padding(top = 12.dp).testTag("cast-message"), style = Guga.note(p.note, colors.dim), maxLines = 5) }

        val macHint = if (!Cast.searching && Cast.devices.isEmpty()) castLocalNetworkHint(LocalDesktopHost.current.platformName) else null
        BasicText(
            "DLNA：需在同一网络，电视开启投屏；弹幕不投到电视" + (macHint ?: ""),
            Modifier.padding(top = 16.dp).testTag("cast-dlna-note"),
            style = Guga.note(p.note, colors.faint),
            maxLines = 5,
        )
    }
}


fun castLocalNetworkHint(platformName: String): String? =
    if (platformName == "macOS") " · 或没有本地网络权限：系统设置 › 隐私与安全性 › 本地网络" else null
