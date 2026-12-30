package com.gugaart.ui.components

import com.gugaart.ui.presswork.inked
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.UiMode


@Composable
fun Rule(modifier: Modifier = Modifier, strong: Boolean = false) {
    val colors = Guga.colors
    val dimens = Guga.dimens
    Box(modifier.fillMaxWidth().height(if (strong) dimens.ruleStrong else dimens.ruleHair).background(if (strong) colors.ink else colors.line))
}


@Composable
fun Kicker(parts: List<String>, modifier: Modifier = Modifier) {
    if (parts.isEmpty()) return
    BasicText(parts.take(4).joinToString(" · "), modifier.inked(), style = Guga.kicker(), maxLines = 1, overflow = TextOverflow.Ellipsis)
}






@Composable
fun SectionHeader(title: String, english: String, modifier: Modifier = Modifier, number: String? = null, trailing: String? = null, onTrailing: (() -> Unit)? = null, link: String? = null) {
    val colors = Guga.colors
    val type = Guga.type
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        if (number != null) {
            BasicText(number, Modifier.padding(end = 10.dp), style = Guga.numeral(type.section, colors.spot))
        }
        HeadLine(Modifier.weight(1f)) {
            BasicText(title, style = Guga.song(type.section, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(english, Modifier.padding(start = 12.dp, bottom = 3.dp).inked(), style = Guga.numeral(type.kicker * 1.05f, colors.spot, letterSpacing = 0.24.em), maxLines = 1)

            Box(Modifier.fillMaxWidth().padding(start = 12.dp, end = if (trailing != null) 12.dp else 0.dp).padding(bottom = 8.dp).height(Guga.dimens.ruleHair).background(colors.line))
        }
        if (trailing != null) {
            val press = rememberPressState()
            BasicText(
                linked(trailing, link, colors.ink),
                Modifier.padding(bottom = 3.dp).then(if (onTrailing != null) Modifier.then(if (link != null) Modifier.tallTouch() else Modifier).pressGraphics(press).pressable(press, label = trailing, onClick = onTrailing).padding(vertical = if (link != null) TALL_TOUCH else 0.dp) else Modifier),
                style = Guga.note(type.caption, colors.dim),
                maxLines = 1,
            )
        }
    }
}


@Composable
private fun HeadLine(modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { (title, english, rule), c ->
    val loose = c.copy(minWidth = 0, minHeight = 0)
    val small = english.measure(loose.copy(maxWidth = Constraints.Infinity))
    val name = title.measure(loose)

    val whole = !c.hasBoundedWidth || name.width + small.width <= c.maxWidth
    val after = name.width + if (whole) small.width else 0
    val wide = if (c.hasBoundedWidth) c.maxWidth else after
    val line = rule.measure(loose.copy(maxWidth = (wide - after).coerceAtLeast(0)))
    val h = maxOf(name.height, if (whole) small.height else 0, line.height)
    layout(wide, h) {
        name.place(0, h - name.height)
        if (whole) small.place(name.width, h - small.height)
        line.place(after, h - line.height)
    }
}


fun Modifier.wholeOrNone(): Modifier = layout { measurable, c ->
    val p = measurable.measure(c.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    if (p.width > c.maxWidth) layout(0, 0) {} else layout(p.width, p.height) { p.place(0, 0) }
}


fun linked(text: String, link: String?, ink: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val at = if (link == null) -1 else text.lastIndexOf(link)
    if (link != null && at >= 0) addStyle(SpanStyle(color = ink, textDecoration = TextDecoration.Underline), at, at + link.length)
}


private val TALL_TOUCH = 14.dp


private fun Modifier.tallTouch(): Modifier = layout { measurable, c ->
    val p = measurable.measure(c)
    val more = TALL_TOUCH.roundToPx()
    layout(p.width, p.height - more * 2) { p.place(0, -more) }
}


fun Modifier.progressLine(progress: Float, color: Color, track: Color? = null, thickness: Dp = 2.dp, outside: Boolean = true): Modifier = drawWithContent {
    drawContent()
    val t = thickness.toPx()
    val y = if (outside) size.height + t / 2 else size.height - t / 2
    if (track != null) drawLine(track, Offset(0f, y), Offset(size.width, y), t)
    if (progress > 0f) drawLine(color, Offset(0f, y), Offset(size.width * progress.coerceIn(0f, 1f), y), t)
}





@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float = 0f,
    icon: GuguIcon? = GuguIcon.Play,
    trailing: String? = null,
    enabled: Boolean = true,
) {
    val colors = Guga.colors
    val press = rememberPressState()
    val tv = Guga.uiMode == UiMode.Tv
    val solid = !tv || press.focused
    Row(
        modifier
            .pressGraphics(press)
            .heightIn(min = if (tv) 64.dp else 46.dp)
            .then(if (solid) Modifier.background(if (enabled) colors.ink else colors.faint) else Modifier.border(Guga.dimens.ruleStrong, colors.ink))
            .progressLine(progress, colors.spot)
            .pressable(press, enabled = enabled, label = text, onClick = onClick)
            .padding(horizontal = if (tv) 28.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (solid) colors.onInk else colors.ink
        if (icon != null) {
            Icon(icon, ink, if (tv) 22.dp else 14.dp, filled = icon == GuguIcon.Play)
            Spacer(Modifier.width(if (tv) 14.dp else 12.dp))
        }
        BasicText(text, Modifier.weight(1f, fill = trailing != null), style = Guga.song(Guga.type.lead, FontWeight.Bold, ink, letterSpacing = 0.06.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            BasicText(trailing, style = Guga.note(Guga.type.caption, ink.copy(alpha = 0.72f)), maxLines = 1)
        }
    }
}


@Composable
fun TextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: GuguIcon? = null, color: Color = Guga.colors.ink, onLongClick: (() -> Unit)? = null) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        modifier
            .pressGraphics(press)
            .heightIn(min = 40.dp)
            .pressable(press, label = text, onLongClick = onLongClick, onClick = onClick)
            .drawBehind { drawLine(colors.line, Offset(0f, size.height - 6.dp.toPx()), Offset(size.width, size.height - 6.dp.toPx()), 1.dp.toPx()) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, color, 14.dp)
        BasicText(text, style = Guga.song(14.sp, FontWeight.Bold, color), maxLines = 1)
    }
}





@Composable
fun BoxButton(icon: GuguIcon, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, onImage: Boolean = false, selected: Boolean = false) {
    val colors = Guga.colors
    val press = rememberPressState()
    Box(modifier.size(48.dp).pressable(press, label = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .pressGraphics(press)
                .size(40.dp)
                .then(if (onImage) Modifier.background(colors.inkWell) else Modifier)
                .border(1.dp, if (onImage) colors.ink.copy(alpha = 0.5f) else colors.line),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, if (selected) colors.seal else colors.ink, 18.dp, filled = selected)
        }
    }
}








fun DrawScope.hatch(color: Color, gap: Float, stroke: Float) {
    drawRect(HatchTiles.brush(color, gap, stroke))
}


private object HatchTiles {
    private val cache = HashMap<Triple<ULong, Int, Int>, androidx.compose.ui.graphics.ShaderBrush>()

    fun brush(color: Color, gap: Float, stroke: Float): androidx.compose.ui.graphics.ShaderBrush {
        val t = kotlin.math.max(2, kotlin.math.round(gap).toInt())
        val key = Triple(color.value, t, kotlin.math.round(stroke * 100).toInt())
        return cache.getOrPut(key) {
            val tile = tile(color, t, stroke)
            androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(tile, androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated))
        }
    }


    fun tile(color: Color, t: Int, stroke: Float): androidx.compose.ui.graphics.ImageBitmap {
        val img = androidx.compose.ui.graphics.ImageBitmap(t, t)
        val f = t.toFloat()
        val e = stroke * 2
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
            androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr,
            androidx.compose.ui.graphics.Canvas(img), Size(f, f),
        ) {
            drawLine(color, Offset(-e, f + e), Offset(f + e, -e), stroke)
            drawLine(color, Offset(-e, e), Offset(e, -e), stroke)
            drawLine(color, Offset(f - e, f + e), Offset(f + e, f - e), stroke)
        }
        return img
    }
}





@Composable
fun HatchPlate(text: String, modifier: Modifier = Modifier, caption: String? = null, textSize: androidx.compose.ui.unit.TextUnit = Guga.type.section, captionLines: Int = 2, captionColor: Color = Guga.colors.faint) {
    val colors = Guga.colors
    Box(
        modifier
            .clipToBounds()
            .drawBehind {
                hatch(colors.line.copy(alpha = 0.10f), 7.dp.toPx(), 1.dp.toPx())
                drawRect(colors.line, size = Size(size.width, size.height), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
            .testTag("hatch-plate"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(6.dp)) {
            BasicText(text, style = Guga.song(textSize, FontWeight.Black, colors.dim), maxLines = 1)
            if (caption != null) BasicText(caption, Modifier.padding(top = 4.dp), style = Guga.song(Guga.type.fine, color = captionColor), maxLines = captionLines, overflow = TextOverflow.Ellipsis)
        }
    }
}


@Composable
fun RadioMark(selected: Boolean, modifier: Modifier = Modifier, size: Dp = 9.dp) {
    val colors = Guga.colors
    Box(modifier.size(size).then(if (selected) Modifier.background(colors.spot) else Modifier.border(1.dp, colors.dim)))
}





@Composable
fun OutlineTag(text: String, size: androidx.compose.ui.unit.TextUnit, line: Dp, color: Color, modifier: Modifier = Modifier) {
    BasicText(
        text,
        modifier.border(line, color).padding(horizontal = 6.dp * (size.value / 11f), vertical = 1.dp * (size.value / 11f)),
        style = Guga.song(size, FontWeight.Bold, color, letterSpacing = 0.08.em),
        maxLines = 1,
        softWrap = false,
    )
}


@Composable
fun Stack(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(modifier.fillMaxSize(), content = content)


@Composable
fun RowScope.Tally(text: String) {
    Spacer(Modifier.weight(1f))
    BasicText(text, style = Guga.note(Guga.type.caption, Guga.colors.dim), maxLines = 1)
}
