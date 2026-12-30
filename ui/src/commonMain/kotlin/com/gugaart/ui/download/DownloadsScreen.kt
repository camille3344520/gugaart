package com.gugaart.ui.download

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.Thumb
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.screens.TitlePage
import com.gugaart.ui.screens.play
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState








const val DOWNLOADS_TAB = "downloads"


fun downloadRowLine(r: DownloadRow): String {
    val e = r.entry
    val kind = if (e.private) null else e.episodeLine ?: "电影"
    val size = when {
        e.status == DlStatus.Done -> sizeLabel(maxOf(e.total, e.done))
        e.total > 0 && e.done > 0 -> "${sizeLabel(e.done)} / ${sizeLabel(e.total)}"
        else -> sizeLabel(e.total)
    }
    val why = if (e.status == DlStatus.Failed) e.error?.let { "下载失败：$it" } ?: "下载失败" else null
    return listOfNotNull(kind, size, why).joinToString(" · ")
}


@Composable
private fun thumbOf(ui: DownloadUi, r: DownloadRow): String? = remember(r.entry.key, r.entry.itemJson.length, r.entry.private) {
    if (r.entry.private) null else Downloads.storedItem(r.entry)?.let { item ->
        val t = ui.session.client.titleOf(item)
        t.art.still ?: t.art.thumb ?: t.art.backdrop ?: t.art.poster
    }
}

private fun open(g: com.gugugaga.app.AppGraph, r: DownloadRow) {
    when (r.entry.status) {
        DlStatus.Done -> g.play(r.entry.itemId, r.entry.positionTicks?.let { it / 10_000 })
        DlStatus.Failed -> Downloads.retry(r.key)
        DlStatus.Queued -> Unit
    }
}

@Composable
fun DownloadsScreen() {
    val g = LocalGraph.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val type = Guga.type
    val ui = rememberDownloads()
    val rows = ui?.mine.orEmpty()
    TitlePage("我的 · DOWNLOADS", "下载", onBack = { g.nav.backOrHome() }, barTitle = "我的", tag = "downloads-page") {
        Column(Modifier.padding(horizontal = dimens.margin)) {
            if (ui == null || rows.isEmpty()) {
                StateView("state-downloads-empty", "捧白纸", "暂无下载", null)
            } else {
                SectionHeader("占用", "STORAGE", Modifier.padding(top = 18.dp).testTag("downloads-total"), trailing = downloadsHint(rows.map { it.entry }))
                Rule(Modifier.padding(top = 10.dp), strong = true)
                for (r in rows) {
                    val press = rememberPressState()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 86.dp).pressGraphics(press)
                            .pressable(press, label = r.entry.shownName, onLongClick = { DownloadSheet.remove(r) }) { open(g, r) }
                            .padding(vertical = 12.dp).testTag("download-row"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Thumb(thumbOf(ui, r), Rules.monogram(r.entry.shownName, person = false), 104.dp, progress = if (r.entry.status == DlStatus.Done) 0f else r.entry.fraction)
                        Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) {
                            BasicText(r.entry.shownName, style = Guga.song(type.row, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            BasicText(downloadRowLine(r), Modifier.padding(top = 5.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        val done = r.entry.status == DlStatus.Done
                        BasicText(downloadLabel(r), style = Guga.song(type.caption, if (done) FontWeight.Bold else FontWeight.Normal, if (done) colors.ink else colors.dim), maxLines = 1)
                    }
                    Rule()
                }
            }
        }
        Spacer(Modifier.height(150.dp + dimens.tabLift))
    }
}


@Composable
fun DownloadsShelf(modifier: Modifier = Modifier) {
    val ui = rememberDownloads() ?: return
    val done = ui.mine.filter { it.entry.status == DlStatus.Done && !it.entry.private }
    if (done.isEmpty()) return
    val g = LocalGraph.current
    val dimens = Guga.dimens
    val type = Guga.type
    val colors = Guga.colors
    Column(modifier.testTag("home-downloads")) {
        SectionHeader("下载", "DOWNLOADS", Modifier.padding(horizontal = dimens.margin), trailing = "${done.size} 项")
        Row(Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (r in done) {
                val press = rememberPressState()
                Column(
                    Modifier.width(SHELF_THUMB).pressGraphics(press)
                        .pressable(press, label = r.entry.displayName, onLongClick = { DownloadSheet.remove(r) }) { open(g, r) }
                        .testTag("home-download-card"),
                ) {
                    Thumb(thumbOf(ui, r), Rules.monogram(r.entry.displayName, person = false), SHELF_THUMB)
                    BasicText(r.entry.displayName, Modifier.padding(top = 8.dp), style = Guga.song(type.caption * 1.08f, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(r.entry.episodeLine ?: sizeLabel(maxOf(r.entry.total, r.entry.done)).orEmpty(), Modifier.padding(top = 2.dp), style = Guga.song(type.fine, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}


private val SHELF_THUMB = 168.dp
