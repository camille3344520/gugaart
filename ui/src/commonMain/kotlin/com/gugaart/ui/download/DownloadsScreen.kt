package com.gugaart.ui.download

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.Thumb
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.desktop.DesktopPage
import com.gugaart.ui.desktop.detail.rsp
import com.gugaart.ui.screens.TITLE_BAR_ONCE
import com.gugaart.ui.screens.TitlePage
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.rememberPresetScroll
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import kotlin.math.roundToInt
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState








const val DOWNLOADS_TAB = "downloads"


fun downloadRowLine(r: DownloadRow): String {
    val e = r.entry
    val kind = if (e.private) null else e.episodeLine ?: "电影"
    return listOfNotNull(kind, downloadRowNote(r)).joinToString(" · ")
}


fun downloadRowNote(r: DownloadRow): String {
    val e = r.entry
    val size = when {
        e.status == DlStatus.Done -> sizeLabel(maxOf(e.total, e.done))
        e.total > 0 && e.done > 0 -> "${sizeLabel(e.done)} / ${sizeLabel(e.total)}"
        else -> sizeLabel(e.total)
    }
    val why = when {
        e.status == DlStatus.Failed -> e.error?.let { "下载失败：$it" } ?: "下载失败"
        e.subsMissing -> "字幕未能下载"
        e.restarted && e.status == DlStatus.Queued -> "服务器不支持续传，已重新下载"
        else -> null
    }
    return listOfNotNull(size, why).joinToString(" · ")
}


data class SeriesDownloads(val id: String, val name: String, val private: Boolean, val rows: List<DownloadRow>) {

    val hint: String
        get() = listOfNotNull("${rows.size} 集", sizeLabel(rows.sumOf { it.entry.let { e -> if (e.status == DlStatus.Done) maxOf(e.total, e.done) else e.done } })).joinToString(" · ")
}


data class DownloadList(val films: List<DownloadRow>, val series: List<SeriesDownloads>, val open: String?)

fun downloadList(rows: List<DownloadRow>): DownloadList {
    val (episodes, films) = rows.partition { it.entry.kind == "Episode" && it.entry.seriesId != null }
    val series = episodes.groupBy { it.entry.seriesId!! }.map { (id, list) ->
        val private = list.any { it.entry.private }
        SeriesDownloads(
            id = id,
            name = if (private) PRIVATE_NAME else list.first().entry.displayName,
            private = private,
            rows = list.sortedWith(compareBy({ it.entry.seasonNo ?: Int.MAX_VALUE }, { it.entry.episodeNo ?: Int.MAX_VALUE })),
        )
    }
    val open = episodes.filter { it.entry.playedAt > 0 }.maxByOrNull { it.entry.playedAt }?.entry?.seriesId
    return DownloadList(films, series, open)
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
    val dimens = Guga.dimens
    val ui = rememberDownloads()
    val scroll = rememberPresetScroll()
    TitlePage("我的 · DOWNLOADS", "下载", onBack = { g.nav.backOrHome() }, barTitle = "我的", scroll = scroll, tag = "downloads-page") {
        DownloadsBody(ui, scroll, dimens.margin)
        Spacer(Modifier.height(150.dp + dimens.tabLift))
    }
}


@Composable
fun DownloadsBody(ui: DownloadUi?, scroll: ScrollState?, margin: Dp, deletable: Boolean = false) {
    val rows = ui?.mine.orEmpty()
    if (ui == null || rows.isEmpty()) {
        Column(Modifier.padding(horizontal = margin)) { StateView("state-downloads-empty", "捧白纸", "暂无下载", null) }
        return
    }
    val list = downloadList(rows)

    val opened = remember { mutableStateMapOf<String, Boolean>().apply { list.open?.let { put(it, true) } } }
    var columnY by remember { mutableFloatStateOf(-1f) }
    var headY by remember { mutableFloatStateOf(-1f) }
    var placed by remember { mutableStateOf(list.open == null || scroll == null) }
    val top = with(LocalDensity.current) { (Guga.dimens.statusBar + TITLE_BAR_ONCE).toPx() }
    LaunchedEffect(columnY, headY) {
        if (!placed && columnY >= 0 && headY >= 0 && scroll != null) {
            placed = true

            if (scroll.value == 0 && columnY + headY > scroll.viewportSize * 0.6f) scroll.scrollTo((columnY + headY - top).roundToInt().coerceAtLeast(0))
        }
    }
    Column(Modifier.padding(horizontal = margin).onGloballyPositioned { columnY = it.positionInParent().y }) {
        SectionHeader("占用", "STORAGE", Modifier.padding(top = 18.dp).testTag("downloads-total"), trailing = downloadsHint(rows.map { it.entry }))
        val waiting = rows.filter { it.entry.status == DlStatus.Queued }
        if (waiting.isNotEmpty()) {
            val all = waiting.all { it.entry.paused }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                TextLink(
                    if (all) "全部继续" else "全部暂停",
                    {
                        if (all) Downloads.resumeAll(ui.session.serverId, ui.session.userId)
                        else Downloads.pauseAll(ui.session.serverId, ui.session.userId)
                    },
                    Modifier.testTag("downloads-pause-all"),
                )
            }
        }
        Rule(Modifier.padding(top = 10.dp), strong = true)
        for (r in list.films) DownloadRowItem(ui, r, inSeries = false, deletable = deletable)
        for (block in list.series) {
            val isOpen = opened[block.id] == true
            SeriesHead(
                ui, block, isOpen, deletable,
                Modifier.onGloballyPositioned { if (block.id == list.open) headY = it.positionInParent().y },
            ) { opened[block.id] = !isOpen }
            if (isOpen) for (r in block.rows) DownloadRowItem(ui, r, inSeries = true, deletable = deletable)
        }
    }
}

@Composable
private fun SeriesHead(ui: DownloadUi, block: SeriesDownloads, open: Boolean, deletable: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val colors = Guga.colors
    val type = Guga.type
    val press = rememberPressState()
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 86.dp).pressGraphics(press)
                .pressable(press, label = block.name, onLongClick = { DownloadSheet.removeSeries(block) }, onClick = onToggle)
                .padding(vertical = 12.dp).testTag("download-series"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Thumb(thumbOf(ui, block.rows.first()), Rules.monogram(block.name, person = false), 104.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) {
                BasicText(block.name, style = Guga.song(type.row, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText(block.hint, Modifier.padding(top = 5.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 1)
            }

            if (deletable) TextLink("删除", { DownloadSheet.removeSeries(block) }, Modifier.padding(end = 18.dp).testTag("download-delete-series"), color = colors.dim)
            Icon(if (open) GuguIcon.ChevronUp else GuguIcon.ChevronDown, colors.dim, 16.dp)
        }
        Rule()
    }
}

@Composable
private fun DownloadRowItem(ui: DownloadUi, r: DownloadRow, inSeries: Boolean, deletable: Boolean) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val type = Guga.type
    val press = rememberPressState()
    val name = when {
        r.entry.private -> r.entry.shownName
        inSeries -> r.entry.episodeLine ?: r.entry.name
        else -> r.entry.shownName
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 86.dp).pressGraphics(press)
            .pressable(press, label = r.entry.shownName, onLongClick = { DownloadSheet.remove(r) }) { open(g, r) }
            .padding(start = if (inSeries) 14.dp else 0.dp, top = 12.dp, bottom = 12.dp).testTag("download-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(thumbOf(ui, r), Rules.monogram(r.entry.shownName, person = false), if (inSeries) 90.dp else 104.dp, progress = if (r.entry.status == DlStatus.Done) 0f else r.entry.fraction)
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) {
            BasicText(name, style = Guga.song(type.row, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(if (inSeries) downloadRowNote(r) else downloadRowLine(r), Modifier.padding(top = 5.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        val done = r.entry.status == DlStatus.Done
        val failed = r.entry.status == DlStatus.Failed
        Column(horizontalAlignment = Alignment.End) {
            if (!failed) BasicText(downloadLabel(r), style = Guga.song(type.caption, if (done) FontWeight.Bold else FontWeight.Normal, if (done) colors.ink else colors.dim), maxLines = 1)
            when {
                failed -> TextLink("重试", { Downloads.retry(r.key) }, Modifier.testTag("download-retry"))
                r.entry.subsMissing -> TextLink("重试字幕", { Downloads.retrySubs(r.key) }, Modifier.testTag("download-retry-subs"))
                r.entry.status == DlStatus.Queued && r.entry.paused -> TextLink("继续", { Downloads.resume(r.key) }, Modifier.testTag("download-resume"))
                r.entry.status == DlStatus.Queued -> TextLink("暂停", { Downloads.pause(r.key) }, Modifier.testTag("download-pause"))
            }
        }
        if (deletable) TextLink("删除", { DownloadSheet.remove(r) }, Modifier.padding(start = 18.dp).testTag("download-delete"), color = colors.dim)
    }
    Rule()
}


@Composable
fun DesktopDownloads() {
    val ui = rememberDownloads()
    val m = Guga.dimens.margin
    DesktopPage(Modifier.testTag("desktop-downloads")) {
        Column(Modifier.widthIn(max = Guga.rem(96f))) {
            BasicText("下载", Modifier.padding(start = m, top = Guga.rem(1.2f), bottom = Guga.rem(0.6f)), style = Guga.song(rsp(3.4f), FontWeight.Black, letterSpacing = 0.14.em), maxLines = 1)
            DownloadsBody(ui, null, m, deletable = true)
        }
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
