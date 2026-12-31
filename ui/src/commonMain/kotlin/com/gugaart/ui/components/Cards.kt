package com.gugaart.ui.components

import com.gugaart.ui.data.Art
import com.gugaart.ui.presswork.issueSlot
import com.gugaart.ui.presswork.asCover
import com.gugaart.ui.presswork.IssueCover
import androidx.compose.runtime.remember
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.UiMode


@Composable
fun episodeNoSize(n: Int): TextUnit {
    val k = if (Guga.uiMode == UiMode.Tv) 1.6f else 1f
    return when (Rules.episodeNoTier(n)) {
        0 -> 28.sp
        1 -> 21.sp
        else -> 16.5.sp
    } * k
}







@Composable
fun PosterCard(
    title: Title?,
    width: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = title?.let { listOfNotNull(it.year?.toString(), it.genres.firstOrNull()).joinToString(" · ") },
    highlight: IntRange? = null,

    evenTitle: Boolean = false,
) {
    val colors = Guga.colors
    val type = Guga.type
    val press = rememberPressState()
    val longPress: (() -> Unit)? = if (title != null && Guga.uiMode == UiMode.Phone) ({ com.gugaart.ui.screens.PhoneItemMenu.open(title) }) else null
    Column(modifier.width(width).then(if (title != null) Modifier.pressable(press, label = title.name, onLongClick = longPress, onClick = onClick) else Modifier).testTag("poster-card")) {

        Box(Modifier.pressGraphics(press).fillMaxWidth().aspectRatio(2f / 3f).issueSlot(remember(title) { title?.asCover() })) {
            if (title == null) {
                Skeleton(Modifier.fillMaxSize())
            } else {
                CoverImage(title.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
                    HatchPlate(Rules.monogram(title.name, person = title.kind == Kind.Person), Modifier.fillMaxSize(), caption = title.name.takeIf { title.kind != Kind.Person })
                }
                if (title.favorite) Seal(Modifier.align(Alignment.BottomEnd).padding(5.dp), size = width * 0.2f)
                if (title.played) ProofTick(true, Modifier.align(Alignment.TopEnd), size = 13.dp, box = false)

                if (evenTitle) title.rating?.let { RatingTag(it, Modifier.align(Alignment.TopStart)) }
            }
        }
        if (title == null) {
            Skeleton(Modifier.padding(top = 10.dp).fillMaxWidth(0.8f).height(14.dp))
            Skeleton(Modifier.padding(top = 6.dp).fillMaxWidth(0.5f).height(10.dp))
        } else {
            val titleStyle = Guga.song(type.caption * 1.12f, FontWeight.Bold, lineHeight = type.caption * 1.5f)
            BasicText(

                if (highlight == null) AnnotatedString(title.name) else highlighted(title.name, highlight, colors.spot),
                Modifier.padding(top = 9.dp),
                style = titleStyle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            val sub = subtitle?.takeIf { it.isNotEmpty() }
            if (sub != null || evenTitle) {
                BasicText(sub ?: "", Modifier.padding(top = 3.dp).testTag("poster-sub"), style = Guga.note(type.fine * 1.1f, colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}





@Composable
private fun RatingTag(rating: String, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val type = Guga.type
    BasicText(
        buildAnnotatedString {
            withStyle(SpanStyle(color = colors.spot)) { append("★ ") }
            append(rating)
        },
        modifier.background(colors.paper.copy(alpha = 0.76f)).padding(horizontal = 6.dp, vertical = 2.dp).testTag("poster-rating"),
        style = Guga.numeral(type.fine * 1.15f, colors.ink),
        maxLines = 1,
    )
}


fun highlighted(text: String, range: IntRange?, color: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    if (range == null || range.first < 0 || range.last >= text.length) {
        append(text)
    } else {
        append(text.substring(0, range.first))
        withStyle(SpanStyle(color = color)) { append(text.substring(range.first, range.last + 1)) }
        append(text.substring(range.last + 1))
    }
}





@Composable
fun Thumb(url: String?, fallback: String, width: Dp, modifier: Modifier = Modifier, progress: Float = 0f) {
    val colors = Guga.colors
    Box(modifier.width(width).aspectRatio(16f / 9f).progressLine(progress, colors.spot, outside = false)) {
        val box = with(LocalDensity.current) { width.roundToPx() }.let { IntSize(it, (it * 9 + 15) / 16) }
        CoverImage(url, Modifier.fillMaxSize(), Framing(0.5f, 0.35f), knownSize = box, strip = true) { HatchPlate(fallback, Modifier.fillMaxSize(), textSize = 13.sp) }
    }
}




@Composable
fun TocRow(
    number: Int,
    title: String,
    subtitle: String,
    thumbUrl: String?,
    thumbFallback: String,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,

    onLongClick: (() -> Unit)? = null,

    cover: IssueCover? = null,
) {
    val colors = Guga.colors
    val type = Guga.type
    val press = rememberPressState()
    Row(
        modifier.fillMaxWidth().heightIn(min = 86.dp).pressGraphics(press).pressable(press, label = title, onLongClick = onLongClick, onClick = onClick).padding(vertical = 14.dp).testTag("toc-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(Rules.episodeNo(number), Modifier.width(60.dp), style = Guga.numeral(episodeNoSize(number), colors.spot), maxLines = 1)
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            BasicText(title, style = Guga.song(type.row, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(subtitle, Modifier.padding(top = 5.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Thumb(thumbUrl, thumbFallback, 122.dp, Modifier.issueSlot(cover), progress = progress)
    }
}









@Composable
fun EpisodeRow(
    number: Int,
    name: String,
    subtitle: String?,
    thumbUrl: String?,
    current: Boolean,
    played: Boolean,
    progress: Float,
    onClick: () -> Unit,
    onTick: () -> Unit,
    modifier: Modifier = Modifier,
    unaired: Boolean = false,

    download: (@Composable () -> Unit)? = null,
) {
    val colors = Guga.colors
    val type = Guga.type
    val press = rememberPressState()
    Row(modifier.fillMaxWidth().heightIn(min = 86.dp).alpha(if (unaired) com.gugaart.ui.theme.GugaColors.UNAVAILABLE_ALPHA else 1f).testTag(if (unaired) "episode-row-unaired" else if (current) "episode-row-current" else "episode-row"), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).pressGraphics(press).pressable(press, enabled = !unaired, label = "第 $number 集 $name", onClick = onClick).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {

            Box(Modifier.width(maxOf(46.dp, 43.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale))) {
                BasicText(
                    number.toString(),
                    style = Guga.numeral(episodeNoSize(number), if (current) colors.spot else colors.dim).copy(
                        textDecoration = TextDecoration.None,
                    ),
                    modifier = if (played) Modifier.drawBehind { drawLine(colors.seal, Offset(-2.dp.toPx(), size.height * 0.56f), Offset(size.width + 2.dp.toPx(), size.height * 0.5f), 1.5.dp.toPx()) } else Modifier,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                BasicText(name, style = Guga.song(type.row, FontWeight.Bold, if (current) colors.spot else colors.ink), maxLines = if (Guga.largeText) 4 else 3, overflow = TextOverflow.Ellipsis)
                if (unaired) OutlineTag("未播出", type.fine, 1.dp, colors.dim, Modifier.padding(top = 6.dp))
                else if (!subtitle.isNullOrEmpty()) BasicText(subtitle, Modifier.padding(top = 5.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Thumb(thumbUrl, Rules.episodeNo(number), 104.dp, progress = if (current) progress else 0f)
        }
        download?.invoke()
        if (unaired) Spacer(Modifier.width(38.dp)) else {
            val tick = rememberPressState()
            Box(Modifier.width(38.dp).height(48.dp).pressable(tick, label = if (played) "标记未看" else "标记已看", onClick = onTick), contentAlignment = Alignment.CenterEnd) {
                ProofTick(played)
            }
        }
    }
}




@Composable
fun PersonChip(person: Person, width: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val type = Guga.type
    val press = rememberPressState()
    val lines = if (Guga.uiMode == UiMode.Tv) 2 else 1
    Column(modifier.width(width).pressable(press, label = person.name, onClick = onClick).testTag("person-chip")) {
        Box(Modifier.pressGraphics(press).size(width).issueSlot(remember(person) { IssueCover(person.id, Title(person.id, Kind.Person, person.name, art = Art(poster = person.photo))) })) {
            CoverImage(person.photo, Modifier.fillMaxSize(), Framing(0.5f, 0.22f)) { HatchPlate(Rules.monogram(person.name, person = true), Modifier.fillMaxSize()) }
        }
        BasicText(person.name, Modifier.padding(top = 8.dp), style = Guga.song(type.caption * 1.08f, FontWeight.Bold), maxLines = lines, overflow = TextOverflow.Ellipsis)
        person.role?.let { BasicText(it, Modifier.padding(top = 2.dp), style = Guga.song(type.fine * 1.1f, color = colors.faint), maxLines = lines, overflow = TextOverflow.Ellipsis) }
    }
}


@Composable
fun Skeleton(modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val reduced = com.gugugaga.ds.physics.LocalMotionPrefs.current.reducedMotion
    val a = if (reduced) 0.5f else {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
        t.animateFloat(0.35f, 0.8f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(600), androidx.compose.animation.core.RepeatMode.Reverse), label = "breath").value
    }
    Box(modifier.drawBehind {
        drawRect(colors.line.copy(alpha = colors.line.alpha * a))
        hatch(colors.line.copy(alpha = 0.06f), 7.dp.toPx(), 1.dp.toPx())
    }.testTag("skeleton"))
}


@Composable
fun VolumeCell(label: String, sub: String?, selected: Boolean, watching: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, latin: Boolean = true) {
    val colors = Guga.colors
    val press = rememberPressState()
    Box(
        modifier
            .pressGraphics(press)
            .heightIn(min = 52.dp)
            .then(if (selected) Modifier.background(colors.ink) else Modifier.border(1.dp, colors.line))
            .pressable(press, label = label, onClick = onClick)
            .testTag(if (selected) "volume-selected" else "volume"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)) {
            val ink = if (selected) colors.onInk else colors.ink
            if (latin) BasicText(label, style = Guga.numeral(19.sp, ink), maxLines = 1)
            else BasicText(label, style = Guga.song(11.sp, FontWeight.Bold, ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub != null) BasicText(sub, style = Guga.song(9.5.sp, color = if (selected) colors.onInk.copy(alpha = 0.7f) else colors.faint), maxLines = 1)
        }
        if (watching) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(5.dp).background(colors.seal, androidx.compose.foundation.shape.CircleShape))
    }
}


@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val press = rememberPressState()
    Box(
        modifier
            .pressGraphics(press)
            .heightIn(min = 34.dp)
            .then(if (selected) Modifier.background(colors.ink) else Modifier.border(1.dp, colors.line))
            .pressable(press, label = text, onClick = onClick)
            .padding(horizontal = CHIP_SIDE),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = chipStyle(selected), maxLines = 1)
    }
    Spacer(Modifier.width(0.dp))
}


internal val CHIP_SIDE = 12.dp

@Composable
internal fun chipStyle(selected: Boolean) = Guga.song(12.5.sp, if (selected) FontWeight.Bold else FontWeight.Normal, if (selected) Guga.colors.onInk else Guga.colors.ink)
