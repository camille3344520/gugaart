package com.gugaart.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.RadioMark
import com.gugaart.ui.desktop.deskFocusRing
import com.gugaart.ui.screens.detail.specLine
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.tv.player.TvPanelLines
import com.gugaart.ui.tvbox.PhoneBackCloses
import com.gugaart.ui.tvbox.TvBoxLineKind
import com.gugaart.ui.tvbox.TvBoxLineRow
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.ViaTags
import com.gugaart.ui.tvbox.tvboxNameBesideVia
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState








internal const val LINE_WORD = "线路"





internal fun qualityWordValue(snap: PlayerSnapshot, lines: TvPanelLines?): String? = when {
    lines != null -> lines.current
    snap.maxBitrateMbps > 0 && !TvBoxRef.isTvBox(snap.itemId) -> "${snap.maxBitrateMbps.toInt()} Mbps"
    else -> specLine(snap.resolved?.mediaSource)?.substringBefore(" · ") ?: "原画"
}





@Composable
internal fun TvBoxQualityPanel(lines: TvPanelLines?, onDone: () -> Unit) {
    if (lines != null) {
        PhoneLinePanel(lines, onDone)
        return
    }
    PanelHeader(PlayerPanel.Quality)
    BasicText("仅有原画", Modifier.padding(top = 10.dp * Guga.player.k).testTag("panel-quality-only"), style = Guga.song(Guga.player.body, color = Guga.colors.dim))
}




@Composable
internal fun PhoneLinePanel(lines: TvPanelLines, onDone: () -> Unit, modifier: Modifier = Modifier, onAuto: () -> Unit = {}) {
    val colors = Guga.colors
    val k = Guga.player.k
    var page by remember(lines.work) { mutableStateOf("") }
    PhoneBackCloses(page.isNotEmpty()) { page = "" }
    val table = lines.table
    Column(modifier.fillMaxWidth().testTag("panel-line")) {
        when (page) {
            "" -> PanelHeader(PlayerPanel.Quality, title = LINE_WORD, kicker = "LINES")
            else -> LineBack(if (page == "all") "全部线路" else "网盘分享") { page = "" }
        }
        val rows = when (page) {
            "all" -> table.all
            "shares" -> table.shares
            else -> table.rows
        }
        if (rows.isEmpty()) BasicText("正在加载线路", Modifier.padding(top = 10.dp * k), style = Guga.song(Guga.player.body, color = colors.dim))
        for (r in rows) if (r.kind == TvBoxLineKind.Heading) LineSite(r) else LineOption(r) {
            when (r.kind) {
                TvBoxLineKind.All -> page = "all"
                TvBoxLineKind.Shares -> page = "shares"
                TvBoxLineKind.Auto -> {
                    lines.auto()
                    onAuto()
                    onDone()
                }

                else -> r.key?.let { k -> if (!lines.openShare(k) && lines.switch(k)) onDone() }
            }
        }
    }
}


@Composable
private fun LineBack(title: String, onBack: () -> Unit) {
    val colors = Guga.colors
    val k = Guga.player.k
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp * k).pressGraphics(press).deskFocusRing(press).pressable(press, label = "返回线路", onClick = onBack).testTag("panel-line-back"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(GuguIcon.ChevronLeft, colors.spot, 12.dp * k)
        BasicText(title, Modifier.padding(start = 9.dp * k), style = Guga.song(17.sp * k, FontWeight.Black, colors.spot), maxLines = 1)
    }
}


@Composable
private fun LineSite(r: TvBoxLineRow) {
    val colors = Guga.colors
    val k = Guga.player.k
    Row(Modifier.fillMaxWidth().padding(top = 14.dp * k, bottom = 2.dp * k), verticalAlignment = Alignment.Bottom) {
        BasicText(r.name, Modifier.weight(1f), style = Guga.song(12.5.sp * k, FontWeight.Bold, colors.spot), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(r.note, Modifier.padding(start = 8.dp * k), style = Guga.note(12.sp * k, colors.dim), maxLines = 1)
    }
}


@Composable
private fun LineOption(r: TvBoxLineRow, onClick: () -> Unit) {
    val colors = Guga.colors
    val k = Guga.player.k
    val press = rememberPressState()
    val opens = r.kind == TvBoxLineKind.All || r.kind == TvBoxLineKind.Shares || r.kind == TvBoxLineKind.Share
    val note = r.note.removeSuffix("›").trim()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp * k).pressGraphics(press).deskFocusRing(press)
            .pressable(press, enabled = !r.missing, label = (listOf(r.name) + r.vias + note).filter { it.isNotEmpty() }.joinToString("，"), onClick = onClick)
            .testTag(if (r.selected) "panel-line-on" else "panel-line-row")
            .drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .then(if (r.dead) Modifier.alpha(GugaColors.UNAVAILABLE_ALPHA) else Modifier).padding(vertical = 6.dp * k),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (opens) {
            BasicText(r.name, Modifier.weight(1f), style = Guga.song(14.sp * k, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note.isNotEmpty()) BasicText(note, Modifier.padding(horizontal = 6.dp * k), style = Guga.note(12.sp * k, colors.dim), maxLines = 1)
            Icon(GuguIcon.ChevronRight, colors.dim, 11.dp * k)
            return@Row
        }
        Box(Modifier.width(17.dp * k)) { RadioMark(r.selected, size = 7.dp * k) }
        Column(Modifier.weight(1f)) {
            BasicText(
                tvboxNameBesideVia(r.name, r.vias), style = Guga.song(14.sp * k, if (r.selected || r.playing) FontWeight.Black else FontWeight.SemiBold, if (r.playing) colors.spot else colors.ink),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (r.vias.isNotEmpty() || note.isNotEmpty()) Row(Modifier.padding(top = 3.dp * k), verticalAlignment = Alignment.CenterVertically) {
                if (r.kind != TvBoxLineKind.Auto) ViaTags(r.vias, colors.dim, colors.spot, 10.5.sp * k, 17.dp * k, Modifier.padding(end = 7.dp * k), max = 2)
                if (note.isNotEmpty()) BasicText(note, style = Guga.song(12.sp * k, color = if (r.playing) colors.spot else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
