package com.gugaart.ui.screens.detail

import com.gugaart.ui.presswork.meltingRail
import com.gugaart.ui.presswork.typeset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.Kicker
import com.gugaart.ui.components.PersonChip
import com.gugaart.ui.components.PosterCard
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SealSlot
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.data.Fold
import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.loadSimilar
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.open
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon


const val PHONE_FOLD_CHARS = 170
const val PHONE_FOLD_LINES = 6


private const val DROP_LINES = 2


private val RATING_NOTE_MAX = 136.dp





@Composable
fun TitleBlock(title: Title, kicker: List<String>, ratingNote: String?, modifier: Modifier = Modifier, sealed: Boolean = false) {
    val colors = Guga.colors
    val type = Guga.type
    val textOnly = LocalPreset.current.textTitles
    Column(modifier.fillMaxWidth()) {
        SealSlot(sealed, Modifier.align(Alignment.End).padding(bottom = 6.dp), size = 44.dp)
        Kicker(kicker, Modifier.typeset(0, onArt = true))
        Row(Modifier.padding(top = 8.dp).fillMaxWidth().typeset(1, onArt = true), verticalAlignment = Alignment.Bottom) {
            if (title.rating != null) {

                BoxWithConstraints(Modifier.weight(1f)) {
                    TitleLogo(title.name, title.art.logo, width = minOf(230.dp, maxWidth), height = 84.dp, alignX = 0f, textOnly = textOnly)
                }
                Column(Modifier.widthIn(max = RATING_NOTE_MAX), horizontalAlignment = Alignment.End) {

                    BasicText(title.rating, style = Guga.numeral(type.issue * 0.9f), maxLines = 1, modifier = Modifier.testTag("rating"))

                    if (ratingNote != null) for ((i, part) in (if (Guga.largeText) ratingNote.split(" · ") else listOf(ratingNote)).withIndex()) {
                        BasicText(part, if (i == 0) Modifier.testTag("rating-note") else Modifier, style = Guga.song(type.fine * 1.15f, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    title.critic?.let { BasicText("影评人 $it", Modifier.testTag("critic"), style = Guga.song(type.fine * 1.15f, color = colors.dim), maxLines = 1) }
                }
            } else {
                TitleLogo(title.name, title.art.logo, width = 364.dp, height = 84.dp, alignX = 0f, textOnly = textOnly)
                if (ratingNote != null) {
                    Spacer(Modifier.weight(1f))
                    BasicText(listOfNotNull(ratingNote, title.critic?.let { "影评人 $it" }).joinToString(" · "), style = Guga.song(type.fine * 1.15f, color = colors.dim), maxLines = 1)
                }
            }
        }
    }
}





@Composable
fun FactsRow(leftLabel: String?, left: String?, rightLabel: String?, right: String?, modifier: Modifier = Modifier, stack: Boolean = false) {
    val colors = Guga.colors
    val type = Guga.type
    Column(modifier) {
        Rule(strong = true)

        if (left == null && right == null) return@Column
        @Composable
        fun Fact(label: String?, text: String?) {
            Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                if (text == null) return@Row
                if (label != null) BasicText("$label  ", style = Guga.song(type.caption, color = colors.dim), maxLines = 1)
                BasicText(text, style = Guga.song(type.caption, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Layout({ Fact(leftLabel, left); Fact(rightLabel, right) }, Modifier.fillMaxWidth()) { (l, r), c ->
            val w = c.maxWidth
            val gap = 12.dp.roundToPx()
            val each = Constraints(maxWidth = w)
            val apart = stack && left != null && right != null && l.maxIntrinsicWidth(c.maxHeight) + gap + r.maxIntrinsicWidth(c.maxHeight) > w
            val b = r.measure(each)
            val a = l.measure(if (apart || right == null) each else Constraints(maxWidth = (w - b.width - gap).coerceAtLeast(0)))
            if (apart) {
                layout(w, a.height + b.height) { a.place(0, 0); b.place(0, a.height) }
            } else {
                val h = maxOf(a.height, b.height)
                layout(w, h) { a.place(0, (h - a.height) / 2); b.place(w - b.width, (h - b.height) / 2) }
            }
        }
        Rule()
    }
}





@Composable
fun ActionsRow(playedLabel: String, played: Boolean, onPlayed: () -> Unit, modifier: Modifier = Modifier, restart: (() -> Unit)? = null, onMore: (() -> Unit)? = null, extra: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        if (restart != null) TextLink("从头播放", restart, Modifier.testTag("play-restart"), icon = GuguIcon.RotateCcw)
        TextLink(if (played) "标记未看" else playedLabel, onPlayed, icon = GuguIcon.Check)
        extra?.invoke()
        Spacer(Modifier.weight(1f))
        if (onMore != null) TextLink("更多", onMore, Modifier.testTag("detail-more"), icon = GuguIcon.Ellipsis)
    }
}





fun dropCapLength(text: String): Int {
    if (text.isEmpty()) return 0
    val marks = dropCapMarks(text)
    val digits = text.drop(marks).takeWhile { it in '0'..'9' }.length
    return marks + if (digits in 2..4) digits else 1
}


fun dropCapMarks(text: String): Int {
    var i = 0
    while (i < 2 && i < text.length - 1 && text[i] in "《「『“‘（〈【(\"'") i++
    return i
}







@Composable
fun Overview(fold: Fold, modifier: Modifier = Modifier, foldLines: Int = PHONE_FOLD_LINES) {
    if (fold.text.isEmpty()) return
    val colors = Guga.colors
    val type = Guga.type
    var open by remember(fold.text) { mutableStateOf(false) }
    val measurer = rememberTextMeasurer()

    val capLen = dropCapLength(fold.text)
    val marks = dropCapMarks(fold.text)
    val body = fold.text.substring(capLen)
    val style = Guga.song(type.lead, lineHeight = type.leadLine)

    val capSize = type.leadLine * (DROP_LINES * 0.86f)
    val capStyle = Guga.song(capSize, FontWeight.Black, colors.spot)
    val cap = androidx.compose.ui.text.buildAnnotatedString {
        if (marks > 0) {
            pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = capSize * 0.5f))
            append(fold.text.substring(0, marks))
            pop()
        }
        append(fold.text.substring(marks, capLen))
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val gap = with(LocalDensity.current) { CAP_GAP.roundToPx() }

        val split = remember(measurer, cap, capStyle.fontSize, body, style, width, gap) {
            val room = width - gap - measurer.measure(cap, capStyle, maxLines = 1).size.width
            val r = measurer.measure(body, style, maxLines = DROP_LINES, constraints = Constraints(maxWidth = room.coerceAtLeast(0)))
            r.getLineEnd(minOf(DROP_LINES, r.lineCount) - 1, visibleEnd = false).coerceIn(0, body.length)
        }
        Column(Modifier.fillMaxWidth().testTag(if (fold.folded && !open) "overview-folded" else "overview")) {
            Row(verticalAlignment = Alignment.Top) {
                BasicText(
                    cap,
                    Modifier.padding(end = CAP_GAP).height(with(LocalDensity.current) { (type.leadLine * DROP_LINES.toFloat()).toDp() }).wrapContentHeight(Alignment.CenterVertically, unbounded = true),
                    style = capStyle,
                    maxLines = 1,
                )
                BasicText(body.substring(0, split), Modifier.weight(1f), style = style, maxLines = DROP_LINES)
            }
            val rest = body.substring(split)
            if (rest.isNotEmpty()) {
                BasicText(rest, style = style, maxLines = if (fold.folded && !open) foldLines - DROP_LINES else Int.MAX_VALUE, overflow = TextOverflow.Clip)
            }
            if (fold.folded) {
                TextLink(if (open) "收起" else "展开全文（${fold.chars} 字）", { open = !open }, Modifier.padding(top = 2.dp), color = colors.dim)
            }
        }
    }
}


@Composable
fun SimilarBand(of: Title, modifier: Modifier = Modifier) {
    val graph = LocalGraph.current
    val dimens = Guga.dimens
    val list = rememberLoad("phone-similar", of.id) { loadSimilar(it, of.id) }.value.orEmpty()
    if (list.isEmpty()) return
    Column(modifier.testTag("similar-band")) {
        SectionHeader("相似", "SIMILAR", Modifier.padding(horizontal = dimens.margin), trailing = "${list.size} 部")
        Row(Modifier.padding(top = 16.dp).meltingRail().padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (t in list) PosterCard(t, 104.dp, { graph.open(t.id) }, subtitle = null)
        }
    }
}


private val CAP_GAP = 10.dp


@Composable
fun CastBand(people: List<Person>, onOpen: (Person) -> Unit, modifier: Modifier = Modifier) {
    if (people.isEmpty()) return
    val dimens = Guga.dimens
    Column(modifier) {
        SectionHeader("演职人员", "CAST", Modifier.padding(horizontal = dimens.margin), trailing = "${people.size} 位")
        Row(Modifier.padding(top = 16.dp).meltingRail().padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (p in people) PersonChip(p, 92.dp, { onOpen(p) })
        }
    }
}
