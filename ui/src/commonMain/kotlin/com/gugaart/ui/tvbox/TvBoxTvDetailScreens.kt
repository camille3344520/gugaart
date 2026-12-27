package com.gugaart.ui.tvbox

import com.gugaart.ui.tv.detail.TvStandPoster
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.LogoPicture
import com.gugaart.ui.components.LogoSwap
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvClock
import com.gugaart.ui.tv.TvServerSpec
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvChip
import com.gugaart.ui.tv.detail.TvChipRow
import com.gugaart.ui.tv.detail.TvDetailSpec
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.TvDownHint
import com.gugaart.ui.tv.detail.TvRunHead
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.detail.TvTitleStand
import com.gugaart.tvbox.SpiderPan
import com.gugaart.ui.tv.TvFocusSpec










internal object TvBoxDetailSpec {
    val FACTS_TOP = 720.dp
    val LEAD_TOP = 778.dp
    val CTA_TOP = 892.dp


    val CTA_GAP = TvFocusSpec.BUTTON_GAP


    val QR_LEFT = 1504.dp
    val QR_TOP = 176.dp


    val BODY_GAP = 40.dp
    val NOTE_GAP = 24.dp


    val TOP_NAME_GAP = 28.dp
    val NOTE_H = 30.dp
    val EXTRAS_GAP = 36.dp


    val PANEL_TOP = 48.dp

    val QR = 320.dp


    const val NAME_MAX = 18


    const val CELL_CHARS = 14
}


internal class TvBoxHeroText(
    val title: String,
    val kick: String = "",
    val facts: String = "",
    val lead: String = "",

    val quiet: Boolean = false,
)


internal fun tvboxShort(name: String, max: Int = TvBoxDetailSpec.NAME_MAX): String = if (name.length <= max) name else name.take(max - 1).trimEnd() + "…"


@Composable
internal fun TvBoxHero(text: TvBoxHeroText, english: String, today: Today, hint: List<String>, modifier: Modifier = Modifier, qr: String? = null, poster: String? = null, posterStays: Boolean = true, bare: Boolean = false, art: LogoSwap, foreign: Boolean = false, buttons: @Composable RowScope.() -> Unit) {
    val colors = Guga.colors
    @Composable
    fun at(top: Dp, content: @Composable () -> Unit) = Box(Modifier.padding(start = TvSpec.LEFT, top = top).width(TvDetailSpec.HERO_WIDTH)) { content() }
    Box(modifier.fillMaxSize()) {
        TvRunHead(english, null, today)
        TvStandPoster(poster, text.title, Modifier.testTag("tvbox-detail-poster"), fallback = posterStays, bare = bare)
        if (qr != null) Box(Modifier.padding(start = TvBoxDetailSpec.QR_LEFT, top = TvBoxDetailSpec.QR_TOP).size(TvBoxDetailSpec.QR).testTag("tvbox-detail-qr")) {
            SpiderPanQr(qr, Modifier.fillMaxSize())
        }
        TvTitleStand(text.kick, text.title, foreign, art)
        if (text.facts.isNotEmpty()) at(TvBoxDetailSpec.FACTS_TOP) {
            BasicText(text.facts, Modifier.testTag("tvbox-detail-facts"), style = Guga.song(26.sp, FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (text.lead.isNotEmpty()) at(TvBoxDetailSpec.LEAD_TOP) {
            BasicText(
                text.lead, Modifier.testTag("tvbox-detail-lead"),
                style = Guga.song(28.sp, FontWeight.SemiBold, if (text.quiet) colors.dim else colors.ink, lineHeight = 43.sp), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvBoxDetailSpec.CTA_TOP).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TvBoxDetailSpec.CTA_GAP), content = buttons,
        )
        TvDownHint(hint)
    }
}





internal fun tvboxRangeNote(episodes: List<TvBoxUnifiedEpisode>, shown: IntRange, seen: TvBoxUnifiedEpisode?, finished: Boolean): String {
    if (episodes.isEmpty()) return ""
    val named = tvEpisodesNamed(episodes)
    val unit = tvEpisodesUnit(episodes)
    val paged = shown.last - shown.first + 1 < episodes.size
    val from = episodes.getOrNull(shown.first)
    val to = episodes.getOrNull(shown.last)
    val what = when {
        !named && paged && from != null && to != null -> "第 ${from.number}–${to.number} $unit"
        else -> "共 ${episodes.size} $unit"
    }
    val where = when {
        seen == null -> null
        finished -> "已看完"
        named -> "已看至${seen.label}".takeIf { seen.label.length <= TvBoxDetailSpec.CELL_CHARS }
        else -> "已看至第 ${seen.number} $unit"
    }
    return listOfNotNull(what, where).joinToString(" · ")
}


internal fun tvboxGridNote(episodes: List<TvBoxUnifiedEpisode>, needs: Map<Int, String>, focused: TvBoxUnifiedEpisode?): String? {
    val missing = episodes.filter { it.missing }.map { it.number }
    if (!tvEpisodesNamed(episodes)) return tvboxEpisodeNote(missing, needs, tvEpisodesUnit(episodes))
    if (episodes.any { it.label.length > TvBoxDetailSpec.CELL_CHARS }) {
        val e = focused ?: return ""
        return listOfNotNull(e.label, "暂无资源".takeIf { e.missing }, needs[e.number]?.let { "需登录$it" }).joinToString(" · ")
    }
    val unit = tvEpisodesUnit(episodes)
    return (listOfNotNull("${missing.size} ${unit}暂无资源".takeIf { missing.isNotEmpty() }) + needs.values.groupingBy { it }.eachCount().map { (pan, n) -> "$n ${unit}需登录$pan" })
        .joinToString("；").ifEmpty { null }
}


@Composable
internal fun TvBoxEpisodesScreen(
    title: String,
    list: TvBoxEpisodeList,
    seen: TvBoxUnifiedEpisode?,
    finished: Boolean,
    status: Map<SpiderPan, Boolean>?,
    grid: TvBoxEpisodeGridState,
    today: Today,
    art: LogoSwap,
    foreign: Boolean,
    extrasGroup: String,
    onPlay: (Int) -> Unit,
    onExtra: (TvBoxCandidate) -> Unit,
    onExit: (TvDir) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val eps = list.episodes
    val many = eps.size > 1

    val needs = remember(list, status) { eps.mapNotNull { e -> tvboxEpisodeNeeds(e, status)?.let { e.number to tvboxPanShort(it) } }.toMap() }
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = TvDetailSpec.EH_HEIGHT + TvBoxDetailSpec.BODY_GAP)) {
            if (many) {
                Column(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT)) {
                    TvBoxEpisodeGrid(eps, seen?.number, onPlay, needs = needs, state = grid, autoFocus = false, onExit = onExit)
                    val note = tvboxGridNote(eps, needs, grid.focused)
                    if (note != null) Box(Modifier.padding(top = TvBoxDetailSpec.NOTE_GAP).height(TvBoxDetailSpec.NOTE_H), contentAlignment = Alignment.CenterStart) {
                        BasicText(note, Modifier.testTag("tvbox-ep-note"), style = Guga.note(24.sp, Guga.colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(TvBoxDetailSpec.EXTRAS_GAP))
            }
            if (list.extras.isNotEmpty()) {
                TvSecHead("预告花絮", "EXTRAS", Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT), trailing = "${list.extras.size} 个", small = true)
                Spacer(Modifier.height(10.dp))
                val keys = remember(list.extras.size) { list.extras.indices.map { "ex-$it" } }
                TvChipRow(extrasGroup, keys) { i, key ->
                    val c = list.extras[i]
                    TvChip(key, tvboxShort(tvboxFileTitle(c.name).ifEmpty { "花絮 ${i + 1}" }), false, { onExtra(c) })
                }
            }
        }

        val note = if (many) tvboxRangeNote(eps, grid.range, seen, finished) else ""
        DetailTop(title, note, today, art, foreign)
    }
}





@Composable
private fun DetailTop(title: String, note: String, today: Today, art: LogoSwap, foreign: Boolean) {
    val colors = Guga.colors
    Row(
        Modifier.fillMaxWidth().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT).height(TvDetailSpec.EH_HEIGHT)
            .drawBehind { drawLine(colors.ink, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) }
            .padding(top = TvSpec.TOP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val size = if (title.length <= 22) 44.sp else 32.sp
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            BasicText(
                title, Modifier.graphicsLayer { alpha = art.textAlpha }.testTag("tvbox-detail-top"),
                style = Guga.song(size, FontWeight.Black, lineHeight = size * 1.12f, letterSpacing = 0.04.em), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (art.image != null) Row(verticalAlignment = Alignment.CenterVertically) {
                LogoPicture(art, TvDetailSpec.EH_LOGO_W, TvDetailSpec.EH_LOGO_H, Modifier.testTag("tvbox-detail-top-logo"))
                if (foreign) BasicText(
                    title, Modifier.padding(start = TvBoxDetailSpec.TOP_NAME_GAP).graphicsLayer { alpha = art.logoAlpha }.testTag("tvbox-detail-top-name"),
                    style = Guga.song(28.sp, FontWeight.Bold, colors.dim, letterSpacing = 0.04.em), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        BasicText(note, Modifier.padding(start = 32.dp, end = 24.dp), style = Guga.note(24.sp, colors.dim), maxLines = 1)
        TvClock(today)
    }
}


@Composable
internal fun TvBoxLinePanel(table: TvBoxLineTable, onPick: (TvBoxLineKey?) -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().testTag("tvbox-line-panel").padding(start = TvServerSpec.PAD, end = TvSpec.RIGHT, top = TvBoxDetailSpec.PANEL_TOP)) {
        TvLineList(table, onPick, onExit = { dir ->
            if (dir == TvDir.Left) onClose()
            true
        })
    }
}
