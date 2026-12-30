package com.gugaart.ui.components

import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.presswork.unfoldIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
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
import kotlin.math.ceil







object SettingSpec {

    val ROW = 68.dp

    val CELL_H = 34.dp
    val CELL_W = 40.dp

    val SEGMENT_W = 30.dp
    val LINE = 1.dp

    const val LABEL_LEAST = 5

    val STACKED = 10.dp

    const val VALUE_SHARE = 0.68f

    val STEP = 34.dp

    val STEP_VALUE = 74.dp
}


@Composable
fun SettingGroup(title: String, english: String, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val type = Guga.type
    Row(modifier.fillMaxWidth().padding(top = 34.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        BasicText(title, style = Guga.song(type.section * 0.96f, FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
        Spacer(Modifier.width(12.dp))
        BasicText(english, Modifier.padding(bottom = 3.dp), style = Guga.numeral(type.kicker * 1.05f, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
    }
}





@Composable
fun SettingRow(
    label: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
    control: (@Composable () -> Unit)? = null,
) {
    val colors = Guga.colors
    val type = Guga.type
    val press = rememberPressState()
    Column(modifier.fillMaxWidth().then(if (tag != null) Modifier.testTag(tag) else Modifier)) {
        Layout(
            {
                BasicText(label, style = Guga.song(type.row, FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Box {
                    if (!note.isNullOrEmpty()) BasicText(note, Modifier.padding(top = 4.dp), style = Guga.song(type.caption * 0.96f, color = colors.faint, lineHeight = type.caption * 1.5f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically) { control?.invoke() }
            },
            Modifier.fillMaxWidth().heightIn(min = SettingSpec.ROW)
                .then(if (onClick != null) Modifier.pressGraphics(press).pressable(press, label = label, onClick = onClick) else Modifier)
                .padding(vertical = 12.dp),
        ) { (name, more, right), c ->
            val w = c.maxWidth
            val ctl = right.measure(Constraints(maxWidth = w))
            val beside = w - 14.dp.roundToPx() - ctl.width

            val em = type.row.roundToPx()
            val stacked = beside < em * SettingSpec.LABEL_LEAST || name.maxIntrinsicWidth(Constraints.Infinity) > beside * 2 - em
            val room = Constraints(maxWidth = if (stacked) w else beside)
            val title = name.measure(room)
            val said = more.measure(room)
            val words = title.height + said.height
            val h = (if (stacked) words + SettingSpec.STACKED.roundToPx() + ctl.height else maxOf(words, ctl.height)).coerceAtLeast(c.minHeight)
            layout(w, h) {
                val top = if (stacked) 0 else (h - words) / 2
                title.place(0, top)
                said.place(0, top + title.height)
                ctl.place(w - ctl.width, if (stacked) h - ctl.height else (h - ctl.height) / 2)
            }
        }
        Rule()
    }
}


@Composable
fun InfoRow(label: String, value: String?, modifier: Modifier = Modifier, note: String? = null) {
    if (value.isNullOrEmpty()) return
    SettingRow(label, modifier, note = note) {
        BasicText(
            value,
            Modifier.layout { text, c -> text.measure(c.copy(minWidth = 0, maxWidth = (c.maxWidth * SettingSpec.VALUE_SHARE).toInt())).let { p -> layout(p.width, p.height) { p.place(0, 0) } } },
            style = valueStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun valueStyle() = Guga.note(Guga.type.row * 0.94f, Guga.colors.dim).copy(textAlign = TextAlign.End)


@Composable
fun ValueText(text: String, modifier: Modifier = Modifier) {
    BasicText(text, modifier.widthIn(max = 190.dp), style = valueStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
}


@Composable
fun ValueChevron(text: String?, open: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!text.isNullOrEmpty()) ValueText(text)
        Spacer(Modifier.width(8.dp))
        Icon(if (open) GuguIcon.ChevronDown else GuguIcon.ChevronRight, Guga.colors.dim, 13.dp)
    }
}


@Composable
fun ActionWord(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false) {
    val colors = Guga.colors
    val press = rememberPressState()
    Box(modifier.pressGraphics(press).heightIn(min = 44.dp).pressable(press, enabled = enabled, label = text, onClick = onClick).padding(start = 10.dp), contentAlignment = Alignment.CenterEnd) {
        BasicText(text, style = Guga.note(Guga.type.row * 0.94f, if (!enabled) colors.faint else if (danger) colors.seal else colors.ink), maxLines = 1)
    }
}

@Composable
private fun Cell(text: String, selected: Boolean, onClick: () -> Unit, minWidth: Dp, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val press = rememberPressState()
    Box(
        modifier.pressGraphics(press).heightIn(min = SettingSpec.CELL_H).widthIn(min = minWidth)
            .then(if (selected) Modifier.background(if (enabled) colors.ink else colors.faint) else Modifier)
            .pressable(press, enabled = enabled, label = text, onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(if (selected) "cell-selected" else "cell"),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = Guga.song(13.sp, if (selected) FontWeight.Bold else FontWeight.Normal, if (selected) colors.onInk else colors.dim), maxLines = 1)
    }
}


@Composable
fun OnOff(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(modifier.border(1.dp, Guga.colors.line).testTag(if (on) "onoff-on" else "onoff-off")) {
        Cell("开", on, { if (!on) onChange(true) }, SettingSpec.CELL_W, enabled)
        Cell("关", !on, { if (on) onChange(false) }, SettingSpec.CELL_W, enabled)
    }
}


@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val line = Guga.colors.line
    Layout(
        { for ((value, label) in options) Cell(label, value == selected, { onSelect(value) }, SettingSpec.SEGMENT_W, enabled, Modifier.border(SettingSpec.LINE, line)) },
        modifier.testTag("segmented"),
    ) { cells, c ->

        val lap = ceil(SettingSpec.LINE.toPx()).toInt()
        val rows = segmentRows(cells.map { it.maxIntrinsicWidth(Constraints.Infinity) }, c.maxWidth, lap)
        val wide = rows.maxOfOrNull { r -> r.sum() - lap * (r.size - 1) }?.coerceAtMost(c.maxWidth) ?: 0
        var next = 0
        val placed = rows.map { r ->

            val more = wide - (r.sum() - lap * (r.size - 1))
            r.mapIndexed { i, w -> cells[next++].measure(Constraints.fixedWidth((w + more * (i + 1) / r.size - more * i / r.size).coerceIn(0, c.maxWidth))) }
        }
        val tall = placed.map { r -> r.maxOf { it.height } }
        layout(wide, tall.sum() - lap * (rows.size - 1).coerceAtLeast(0)) {
            var y = 0
            placed.forEachIndexed { k, r ->
                var x = 0
                for (p in r) { p.place(x, y); x += p.width - lap }
                y += tall[k] - lap
            }
        }
    }
}


internal fun segmentRows(widths: List<Int>, max: Int, lap: Int): List<List<Int>> {
    for (rows in 1..widths.size) {
        val split = widths.chunked((widths.size + rows - 1) / rows)
        if (split.all { r -> r.sum() - lap * (r.size - 1) <= max }) return split
    }
    return widths.map { listOf(it) }
}


@Composable
fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, canMinus: Boolean = true, canPlus: Boolean = true) {
    val colors = Guga.colors
    @Composable
    fun key(icon: GuguIcon, label: String, enabled: Boolean, onClick: () -> Unit) {
        val press = rememberPressState()
        Box(Modifier.pressGraphics(press).size(SettingSpec.STEP).border(1.dp, if (enabled) colors.dim else colors.line).pressable(press, enabled = enabled, label = label, onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, if (enabled) colors.ink else colors.faint, 13.dp)
        }
    }
    Row(modifier.testTag("stepper"), verticalAlignment = Alignment.CenterVertically) {
        key(GuguIcon.Minus, "减小", canMinus, onMinus)
        BasicText(value, Modifier.width(SettingSpec.STEP_VALUE), style = Guga.song(Guga.type.row * 0.96f, FontWeight.Bold).copy(textAlign = TextAlign.Center), maxLines = 1)
        key(GuguIcon.Plus, "增大", canPlus, onPlus)
    }
}


@Composable
fun MoveKeys(canUp: Boolean, canDown: Boolean, onUp: () -> Unit, onDown: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    @Composable
    fun key(icon: GuguIcon, label: String, enabled: Boolean, onClick: () -> Unit) {
        val press = rememberPressState()
        Box(Modifier.pressGraphics(press).size(SettingSpec.STEP).border(1.dp, if (enabled) colors.dim else colors.line).pressable(press, enabled = enabled, label = label, onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, if (enabled) colors.ink else colors.faint, 13.dp)
        }
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        key(GuguIcon.ChevronUp, "上移", canUp, onUp)
        key(GuguIcon.ChevronDown, "下移", canDown, onDown)
    }
}


@Composable
fun CheckWord(text: String, checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(modifier.pressGraphics(press).heightIn(min = 44.dp).pressable(press, label = text, onClick = onToggle).testTag(if (checked) "check-on" else "check-off"), verticalAlignment = Alignment.CenterVertically) {
        RadioMark(checked)
        BasicText(text, Modifier.padding(start = 7.dp), style = Guga.song(13.5.sp, if (checked) FontWeight.Bold else FontWeight.Normal, if (checked) colors.ink else colors.dim), maxLines = 1)
    }
}


data class PickOption<T>(val value: T, val label: String, val note: String? = null)





@Composable
fun <T> PickList(options: List<PickOption<T>>, selected: Collection<T>, onPick: (T) -> Unit, modifier: Modifier = Modifier, order: Boolean = false) {
    val colors = Guga.colors
    val type = Guga.type
    Column(modifier.fillMaxWidth().drawBehind { drawLine(colors.seal, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), 2.dp.toPx()) }.padding(start = 20.dp).testTag("pick-list")) {
        for (o in options) {
            val on = o.value in selected
            val press = rememberPressState()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).pressGraphics(press).pressable(press, label = o.label, onClick = { onPick(o.value) }).testTag(if (on) "pick-selected" else "pick-option"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioMark(on)
                BasicText(o.label, Modifier.weight(1f).padding(start = 18.dp, end = 10.dp), style = Guga.song(type.row, if (on) FontWeight.Bold else FontWeight.Normal, if (on) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)

                val place = if (order && on) "第 ${selected.indexOf(o.value) + 1} 位" else o.note
                if (!place.isNullOrEmpty()) BasicText(place, style = Guga.note(type.caption, colors.faint), maxLines = 1)
            }
            Rule()
        }
    }
}




@Composable
fun <T> PickRow(
    label: String,
    value: String?,
    options: List<PickOption<T>>,
    selected: Collection<T>,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    tag: String? = null,
    multi: Boolean = false,
    startOpen: Boolean = false,
) {
    var open by remember { mutableStateOf(startOpen) }
    Column(modifier) {
        SettingRow(label, note = note, tag = tag, onClick = { open = !open }) { ValueChevron(value, open) }
        AnimatedVisibility(open, enter = unfoldIn(), exit = unfoldOut()) {
            PickList(options, selected, {
                onPick(it)
                if (!multi) open = false
            }, order = multi)
        }
    }
}





@Composable
fun InputLine(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, secret: Boolean = false, tag: String? = null) {
    val colors = Guga.colors
    val style = Guga.song(Guga.type.row * 0.92f)
    Box(
        modifier.fillMaxWidth().heightIn(min = 44.dp).drawBehind { drawLine(colors.dim, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 1.dp.toPx()) }
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) BasicText(placeholder, style = style.copy(color = colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicTextField(
            value,
            onChange,
            Modifier.fillMaxWidth().typingTarget(),
            textStyle = style,
            singleLine = true,
            cursorBrush = SolidColor(colors.ink),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        )
    }
}
