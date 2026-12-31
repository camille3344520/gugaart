package com.gugaart.ui.player

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.RadioMark
import com.gugaart.ui.components.Rule
import com.gugaart.ui.data.Rules
import com.gugaart.ui.theme.Guga
import com.gugugaga.core.ChapterEntry
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlin.math.pow
import kotlin.math.roundToInt


enum class PlayerPanel(val id: String, val word: String, val english: String) {
    Eps("eps", "选集", "EPISODES"),


    Channels("channels", "频道", "CHANNELS"),


    Chapters("chapters", "章节", "CHAPTERS"),
    Sub("sub", "字幕", "SUBTITLES"),
    Audio("audio", "音轨", "AUDIO"),
    Speed("speed", "倍速", "SPEED"),
    Quality("quality", "画质", "QUALITY"),
    Core("core", "内核", "ENGINE"),
    Dm("dm", "弹幕", "DANMAKU"),
    Next("next", "下一集", "NEXT"),


    Cast("cast", "投屏", "CAST");

    companion object {

        val WORDS = listOf(Eps, Chapters, Sub, Audio, Speed, Quality, Core, Dm)



        fun words(episodes: Boolean, chapters: Boolean, live: Boolean = false): List<PlayerPanel> = listOfNotNull(Channels.takeIf { live }) + WORDS.filter { if (live && (it == Speed || it == Dm)) false else if (it == Eps) episodes else it != Chapters || chapters && !episodes }
        fun of(id: String?): PlayerPanel? = entries.firstOrNull { it.id == id }
    }
}


object PlayerSpec {

    val MARGIN = 198.dp


    val INSET = 20.dp
    val INSET_TOP = 14.dp


    val STRIP = 96.dp


    val TOP = 58.dp


    val NEXT_TALL = 176.dp


    val KEY = 56.dp


    val SKIP_TALL = 48.dp


    const val LIFT_MOST = 0.72





    const val PLATE = 0.70f


    const val SOFT_INK = 0.92f


    const val PAUSE_DIM = 0.18f
    const val BUFFER_DIM = 0.40f


    const val HEAT_DOTS = 96


    val RAIL_BOX = 56.dp
    val RAIL_FROM_BOTTOM = 24.dp
    val TOUCH = 48.dp
}


fun slowDragFactor(upDp: Float): Float = if (upDp >= 120f) 0.25f else if (upDp >= 60f) 0.5f else 1f


enum class ViewportMode { Inset, Overlay }








fun heatDots(values: DoubleArray?, dots: Int = PlayerSpec.HEAT_DOTS): FloatArray {
    val out = FloatArray(dots)
    if (values == null || values.isEmpty()) return out
    for (i in 0 until dots) {
        val a = i * values.size / dots
        val b = minOf(maxOf(a + 1, (i + 1) * values.size / dots), values.size)
        var sum = 0.0
        for (j in a until b) sum += values[j]
        out[i] = (sum / (b - a).coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
    }
    return stretchHeat(out)
}


const val HEAT_FLOOR = 0.12f


const val HEAT_MEDIAN_AT = 0.45f








fun stretchHeat(v: FloatArray): FloatArray {
    val positive = v.filter { it > 0f }.sorted()
    if (positive.isEmpty()) return v
    val lo = positive[((positive.size - 1) * 0.10f).toInt()]
    val hi = positive.last()
    if (hi - lo < 0.02f) return v
    val median = ((positive[positive.size / 2] - lo) / (hi - lo)).coerceIn(0f, 1f)
    val k = if (median > HEAT_MEDIAN_AT && median < 1f) (kotlin.math.ln(HEAT_MEDIAN_AT) / kotlin.math.ln(median)).coerceIn(1f, 3f) else 1f
    return FloatArray(v.size) { i ->
        val x = v[i]
        when {
            x <= 0f -> 0f
            x <= lo -> HEAT_FLOOR * (x / lo)
            else -> HEAT_FLOOR + (1f - HEAT_FLOOR) * ((x - lo) / (hi - lo)).toDouble().pow(k.toDouble()).toFloat()
        }
    }
}


object HeatSpec {

    val PHONE_MAX = 20.dp
    val DESKTOP_MAX = 26.dp
    val TV_MAX = 44.dp

    val MIN = 2.dp

    const val FILL = 0.62f

    const val REST_ALPHA = 0.5f

    const val GAMMA = 0.8f
}


fun heatColumnHeight(v: Float, maxPx: Float, minPx: Float): Float = minPx + v.coerceIn(0f, 1f).toDouble().pow(HeatSpec.GAMMA.toDouble()).toFloat() * (maxPx - minPx)






fun DrawScope.drawHeatColumns(heat: FloatArray, frac: Float, baseY: Float, maxPx: Float, played: Color, rest: Color) {
    val n = heat.size
    if (n == 0 || heat.none { it > 0f }) return
    val slot = size.width / n
    val w = (slot * HeatSpec.FILL).coerceAtLeast(1f)
    val minPx = HeatSpec.MIN.toPx()
    val restInk = rest.copy(alpha = rest.alpha * HeatSpec.REST_ALPHA)
    for (i in 0 until n) {
        val h = heatColumnHeight(heat[i], maxPx, minPx)
        val x = slot * i + (slot - w) / 2
        drawRect(if ((i + 0.5f) / n <= frac) played else restInk, Offset(x, baseY - h), Size(w, h))
    }
}


private class RailHand {
    var fromY = 0f
    var lag = 0f
}









@Composable
fun Timeline(

    positionMs: () -> Double,
    durationMs: Double,
    heat: FloatArray,
    marks: List<Double>,
    onScrubStart: () -> Unit,
    onScrub: (Double) -> Unit,
    onScrubEnd: (Double) -> Unit,
    modifier: Modifier = Modifier,

    thumbAt: ((Double) -> androidx.compose.ui.graphics.ImageBitmap?)? = null,

    onCancel: () -> Unit = {},

    onTouch: (Boolean) -> Unit = {},
    chapters: List<ChapterEntry> = emptyList(),

    onRise: (Dp) -> Unit = {},
) {
    val colors = Guga.colors
    var drag by remember { mutableStateOf<Double?>(null) }

    var slow by remember { mutableStateOf(1f) }
    var above by remember { mutableStateOf(0f) }
    val hand = remember { RailHand() }
    val shown = drag ?: positionMs()
    val dur = rememberUpdatedState(durationMs)
    val ticks = remember(chapters, durationMs) { chapterTicks(chapters, durationMs) }

    val startNow by rememberUpdatedState(onScrubStart)
    val scrubNow by rememberUpdatedState(onScrub)
    val endNow by rememberUpdatedState(onScrubEnd)
    val cancelNow by rememberUpdatedState(onCancel)
    val touchNow by rememberUpdatedState(onTouch)
    val riseNow by rememberUpdatedState(onRise)
    val dropDrag = {
        if (drag != null) {
            drag = null
            cancelNow()
        }
    }
    Row(modifier.fillMaxWidth().height(PlayerSpec.RAIL_BOX).testTag("player-timeline"), verticalAlignment = Alignment.Bottom) {

        val time = Modifier.padding(bottom = PlayerSpec.RAIL_FROM_BOTTOM - 9.dp)

        val plate = hintPlate()

        val timeW = 58.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Column(Modifier.width(timeW)) {
            if (drag != null && slow < 1f) BasicText(if (slow <= 0.25f) "微调 1/4" else "微调 1/2", Modifier.padding(bottom = 2.dp).drawBehind { drawRect(plate, Offset(-SLOW_PLATE.toPx(), 0f), Size(size.width + SLOW_PLATE.toPx() * 2, size.height)) }.testTag("player-slow"), style = Guga.song(11.sp, FontWeight.Bold), maxLines = 1, softWrap = false)
            BasicText(Rules.clock(shown.toLong()), time, style = Guga.numeral(13.sp).copy(lineHeight = 18.sp), maxLines = 1)
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).height(PlayerSpec.RAIL_BOX)) {

        val thumb = drag?.let { d -> thumbAt?.invoke(d) }

        val up = (above + SEEK_THUMB_CLEAR).coerceIn(0f, SEEK_THUMB_UP_MAX).dp
        val th = if (thumb == null) 0.dp else SEEK_THUMB_PHONE_W * thumb.height.toFloat() / thumb.width.coerceAtLeast(1)
        val named = durationMs > 0 && chaptersNamed(chapters)
        val overThumb = if (thumb == null) 2.dp else th + 6.dp
        val rise = when {
            drag == null || durationMs <= 0 -> 0.dp
            named -> riseStep(up) + overThumb + with(LocalDensity.current) { SEEK_CHAPTER_LINE.toDp() } + 6.dp
            thumb != null -> riseStep(up) + th + 2.dp
            else -> 0.dp
        }
        LaunchedEffect(rise) { riseNow(rise) }

        drag?.takeIf { named }?.let { d ->
            Row(
                Modifier.overRail((d / durationMs).toFloat(), up + overThumb).background(plate).padding(horizontal = 8.dp, vertical = 3.dp).testTag("player-seek-chapter"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(Rules.clock(d.toLong()), style = Guga.numeral(13.sp), maxLines = 1)
                BasicText(chapterName(chapters, chapterIndexAt(chapters, d)), Modifier.widthIn(max = SEEK_CHAPTER_MAX), style = Guga.song(13.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (thumb != null && durationMs > 0) {
            val f = (drag!! / durationMs).toFloat().coerceIn(0f, 1f)
            val tw = SEEK_THUMB_PHONE_W
            androidx.compose.foundation.Image(
                thumb, "预览",

                Modifier.offset(x = (maxWidth * f - tw / 2).coerceIn(0.dp, (maxWidth - tw).coerceAtLeast(0.dp)), y = -th - 2.dp - up)
                    .wrapContentSize(Alignment.TopStart, unbounded = true).size(tw, th).border(1.dp, colors.ink).testTag("player-seek-thumb"),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val frac = if (durationMs > 0) (shown / durationMs).toFloat().coerceIn(0f, 1f) else 0f
            val railY = size.height - PlayerSpec.RAIL_FROM_BOTTOM.toPx()

            drawHeatColumns(heat, frac, railY - 2.dp.toPx(), HeatSpec.PHONE_MAX.toPx(), colors.spot, colors.ink)

            drawLine(colors.faint, Offset(0f, railY), Offset(size.width, railY), 1.dp.toPx())
            drawLine(colors.spot, Offset(0f, railY), Offset(size.width * frac, railY), 2.dp.toPx())
            if (durationMs <= 0) return@Canvas

            for (t in ticks) drawLine(colors.faint, Offset(size.width * t, railY + 3.dp.toPx()), Offset(size.width * t, railY + 8.dp.toPx()), 1.dp.toPx())

            for (m in marks) {
                val x = size.width * (m / durationMs).toFloat().coerceIn(0f, 1f)
                drawLine(colors.ink, Offset(x, railY - 14.dp.toPx()), Offset(x, railY + 3.dp.toPx()), 1.dp.toPx())
            }

            val x = size.width * frac
            val top = railY - HeatSpec.PHONE_MAX.toPx() - 12.dp.toPx()
            drawLine(colors.ink, Offset(x, top + 6.dp.toPx()), Offset(x, railY + 4.dp.toPx()), 1.dp.toPx())
            drawPath(
                Path().apply {
                    moveTo(x - 5.dp.toPx(), top)
                    lineTo(x + 5.dp.toPx(), top)
                    lineTo(x, top + 8.dp.toPx())
                    close()
                },
                colors.ink,
            )
        }

        Box(
            Modifier
                .align(Alignment.BottomCenter).fillMaxWidth().height(PlayerSpec.TOUCH)
                .semantics { contentDescription = "进度 ${Rules.clock(shown.toLong())} / ${Rules.clock(durationMs.toLong())}" }
                .pointerInput(Unit) {


                    awaitEachGesture {
                        hand.fromY = awaitFirstDown(requireUnconsumed = false).position.y
                        touchNow(true)
                        try {
                            do { val e = awaitPointerEvent(PointerEventPass.Final) } while (e.changes.any { it.pressed })
                        } finally {
                            dropDrag()
                            touchNow(false)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { p -> if (dur.value > 0) endNow((p.x / size.width).coerceIn(0f, 1f) * dur.value) }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { p ->
                            if (dur.value > 0) {
                                hand.lag = 0f
                                slow = 1f
                                above = 0f
                                drag = (p.x / size.width).coerceIn(0f, 1f) * dur.value
                                startNow()
                            }
                        },
                        onDragEnd = { drag?.let(endNow); drag = null },
                        onDragCancel = dropDrag,
                    ) { change, _ ->
                        if (dur.value > 0) {
                            val w = size.width.toFloat()
                            val at = change.position

                            slow = slowDragFactor((hand.fromY - at.y) / density)
                            hand.lag += (at.x - change.previousPosition.x) * (1f - slow)
                            var x = at.x - hand.lag
                            if (hand.lag != 0f) {

                                val end = x.coerceIn(0f, w)
                                hand.lag += x - end
                                x = end
                            }
                            above = -at.y / density - (PlayerSpec.RAIL_BOX - PlayerSpec.TOUCH).value
                            val ms = (x / w).coerceIn(0f, 1f) * dur.value
                            drag = ms
                            scrubNow(ms)
                        }
                    }
                },
        )
        }
        BasicText(if (durationMs > 0) Rules.clock(durationMs.toLong()) else "", time.width(timeW).padding(start = 12.dp).testTag("player-duration"), style = Guga.numeral(13.sp).copy(lineHeight = 18.sp), maxLines = 1)
    }
}


private val SLOW_PLATE = 4.dp


private val SEEK_THUMB_PHONE_W = 128.dp
private const val SEEK_THUMB_CLEAR = 24f
private const val SEEK_THUMB_UP_MAX = 140f


private fun riseStep(up: Dp): Dp = (kotlin.math.ceil(up.value / SEEK_THUMB_CLEAR) * SEEK_THUMB_CLEAR).dp


private val SEEK_CHAPTER_MAX = 220.dp
private val SEEK_CHAPTER_LINE = 20.sp


private fun Modifier.overRail(frac: Float, lift: Dp): Modifier = layout { measurable, limits ->
    val p = measurable.measure(Constraints(maxWidth = limits.maxWidth))
    layout(0, 0) { p.place((limits.maxWidth * frac - p.width / 2f).roundToInt().coerceIn(0, (limits.maxWidth - p.width).coerceAtLeast(0)), -lift.roundToPx() - p.height) }
}


internal object WordSpec {
    val SIZE = 15.sp
    val VALUE = 12.sp


    const val TRACKING = 0.12f


    const val INNER = 8f
    const val DOT = 5f


    const val APART = 12f
    const val APART_VALUES = 16f


    const val VALUES_FROM = 600f
    const val VALUE_LEAST = 3.5f
}


@androidx.compose.runtime.Immutable
internal data class WordRow(val valueMax: Float?, val unset: Boolean, val size: Float, val spaced: Boolean)






internal fun wordRow(width: Float, chars: List<Int>, values: List<Float>, em: Float, unset: Float?, dot: Boolean): WordRow {
    val s = WordSpec
    val between = (chars.size - 1).coerceAtLeast(0)
    val words = chars.sum() * em * (1f + s.TRACKING)
    val mark = if (dot) s.INNER + s.DOT else 0f
    if (width >= s.VALUES_FROM && values.isNotEmpty()) {
        val room = width - words - mark - values.size * s.INNER - between * s.APART_VALUES
        val cap = valueCap(values, room)
        if (cap >= minOf(values.max(), s.VALUE_LEAST * em * s.VALUE.value / s.SIZE.value)) return WordRow(cap, unset != null, em, true)
    }
    val free = width - mark - between * s.APART
    return when {
        unset != null && words + s.INNER + unset <= free -> WordRow(null, true, em, true)
        words <= free -> WordRow(null, false, em, true)
        else -> WordRow(null, false, minOf(em, free / chars.sum().coerceAtLeast(1)), false)
    }
}


private fun valueCap(values: List<Float>, room: Float): Float {
    if (values.sum() <= room) return Float.POSITIVE_INFINITY
    var left = room
    val sorted = values.sorted()
    for ((i, v) in sorted.withIndex()) {
        val each = left / (sorted.size - i)
        if (v > each) return each
        left -= v
    }
    return Float.POSITIVE_INFINITY
}





@Composable
fun FunctionWord(
    panel: PlayerPanel,
    value: String?,
    active: Boolean,
    warn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    word: String = panel.word,
    valueMax: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp.Unspecified,
    wordSize: androidx.compose.ui.unit.TextUnit = WordSpec.SIZE,
    spaced: Boolean = true,
    said: String? = value,
) {
    val colors = Guga.colors
    val press = rememberPressState()
    val ink = if (active) colors.spot else colors.ink
    Row(
        modifier
            .pressGraphics(press)
            .heightIn(min = 40.dp)
            .pressable(press, label = word + (said?.let { " $it" } ?: ""), onClick = onClick)
            .drawBehind { if (active) drawLine(colors.spot, Offset(0f, size.height - 2.dp.toPx()), Offset(size.width, size.height - 2.dp.toPx()), 1.5.dp.toPx()) }
            .testTag(if (active) "word-on" else "word"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WordSpec.INNER.dp),
    ) {
        BasicText(word, style = Guga.song(wordSize, FontWeight.Bold, ink, letterSpacing = if (spaced) WordSpec.TRACKING.em else 0.em), maxLines = 1, softWrap = false)
        if (value != null) BasicText(value, Modifier.widthIn(max = valueMax), style = Guga.note(WordSpec.VALUE, if (active) colors.spot else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)

        if (warn) Box(Modifier.size(WordSpec.DOT.dp).background(colors.seal, androidx.compose.foundation.shape.CircleShape))
    }
}


@Composable
private fun rowHeight(min: Dp): Dp = (min * Guga.player.k).let { if (Guga.uiMode == com.gugugaga.ds.theme.UiMode.Phone) maxOf(it, 48.dp) else it }


@Composable
fun PanelHeader(panel: PlayerPanel, title: String = panel.word, kicker: String = panel.english, titles: (@Composable () -> Unit)? = null) {
    val colors = Guga.colors
    val t = Guga.player
    Rule(strong = true)
    BasicText(kicker, Modifier.padding(top = 8.dp * t.k), style = Guga.numeral(t.panelKicker, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
    if (titles != null) titles() else PanelTitle(title)
}


@Composable
internal fun PanelTitle(text: String, color: Color = Guga.colors.ink) {
    val t = Guga.player
    BasicText(text, Modifier.padding(top = 2.dp * t.k, bottom = 6.dp * t.k), style = Guga.song(t.panelTitle, FontWeight.Black, color), maxLines = 1)
}






@Composable
fun PanelOption(text: String, selected: Boolean, onClick: () -> Unit, note: String? = null, number: String? = null, sub: String? = null, tags: (@Composable () -> Unit)? = null, lead: (@Composable () -> Unit)? = null, tagsBelow: Boolean = false) {
    val colors = Guga.colors
    val press = rememberPressState()
    val t = Guga.player
    val twoLines = sub != null || tags != null || lead != null
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = rowHeight(34.dp)).pressGraphics(press).pressable(press, label = text, onClick = onClick)
                .then(if (twoLines) Modifier.padding(vertical = 5.dp * t.k) else Modifier)
                .testTag(if (selected) "panel-option-on" else "panel-option"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp * t.k),
        ) {
            if (number != null) BasicText(number, Modifier.width(30.dp * t.k), style = Guga.numeral(if (number.length >= 4) t.numberLong else t.number, if (selected) colors.spot else colors.dim), maxLines = 1)
            else RadioMark(selected, size = 6.dp * t.k)
            val style = Guga.song(t.option, if (selected) FontWeight.Bold else FontWeight.Normal, if (selected) (if (number != null) colors.spot else colors.ink) else colors.dim)
            if (!twoLines) BasicText(text, Modifier.weight(1f), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    lead?.invoke()
                    BasicText(text, Modifier.weight(1f, fill = false), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!tagsBelow) tags?.invoke()
                }
                if (tagsBelow && tags != null) Row(Modifier.padding(top = 2.dp * t.k), verticalAlignment = Alignment.CenterVertically) { tags() }
                if (!sub.isNullOrEmpty()) BasicText(sub, Modifier.padding(top = 2.dp * t.k), style = Guga.song(t.note, color = colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (note != null) BasicText(note, style = Guga.note(t.note, colors.faint), maxLines = 1)
        }
        Rule()
    }
}




@Composable
fun PanelStepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, cycle: Boolean = false, labelAbove: Boolean = false, below: String? = null) {
    val colors = Guga.colors
    val t = Guga.player

    if (labelAbove) BasicText(label, Modifier.padding(top = 6.dp * t.k), style = Guga.song(t.label, color = colors.dim), maxLines = 1)
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp * t.k).testTag("panel-stepper"), verticalAlignment = Alignment.CenterVertically) {

        if (!labelAbove) BasicText(label, Modifier.widthIn(min = 48.dp * t.k), style = Guga.song(t.label, color = colors.dim), maxLines = 1)
        if (!cycle) Spacer(Modifier.weight(1f))
        StepKey(if (cycle) GuguIcon.ChevronLeft else GuguIcon.Minus, if (cycle) "$label 上一个" else "$label 减", onMinus)

        Column(if (cycle) Modifier.weight(1f) else Modifier.width(52.dp * t.k)) {
            val center = androidx.compose.ui.text.style.TextAlign.Center
            BasicText(value, Modifier.fillMaxWidth(), style = Guga.song(t.option, FontWeight.Bold).copy(textAlign = center), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (below != null) BasicText(below, Modifier.fillMaxWidth(), style = Guga.song(t.note, color = colors.dim).copy(textAlign = center), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        StepKey(if (cycle) GuguIcon.ChevronRight else GuguIcon.Plus, if (cycle) "$label 下一个" else "$label 加", onPlus)
    }
}





@Composable
fun SubtitleTimingRow(ms: Long, onStep: (Long) -> Unit, onReset: () -> Unit) {
    val colors = Guga.colors
    val t = Guga.player
    val narrow = Guga.dimens.uiMode == com.gugugaga.ds.theme.UiMode.Phone
    val label: @Composable () -> Unit = { BasicText("字幕时间", style = Guga.song(t.label, color = colors.dim), maxLines = 1) }
    val reset: @Composable () -> Unit = {
        if (ms != 0L) {
            val press = rememberPressState()
            Box(Modifier.padding(start = 8.dp * t.k).heightIn(min = rowHeight(36.dp)).pressable(press, label = "复位", onClick = onReset).testTag("subtitle-timing-reset"), contentAlignment = Alignment.Center) {
                BasicText("复位", Modifier.pressGraphics(press).border(1.dp, colors.dim).padding(horizontal = 8.dp * t.k, vertical = 3.dp * t.k), style = Guga.song(t.note, color = colors.ink), maxLines = 1)
            }
        }
    }
    val keys: @Composable () -> Unit = {
        StepKey(GuguIcon.Minus, "字幕时间 减", { onStep(-100) }, onHold = { held -> onStep(-subtitleTimingStep(held)) })
        BasicText(
            subtitleTimingText(ms),
            Modifier.width(60.dp * t.k).testTag("subtitle-timing-value"),
            style = Guga.song(t.option, FontWeight.Bold).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
            maxLines = 1,
        )
        StepKey(GuguIcon.Plus, "字幕时间 加", { onStep(100) }, onHold = { held -> onStep(subtitleTimingStep(held)) })
    }
    if (narrow) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp).testTag("subtitle-timing")) {
            Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                label()
                Spacer(Modifier.weight(1f))
                reset()
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { keys() }
        }
    } else {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp * t.k).testTag("subtitle-timing"), verticalAlignment = Alignment.CenterVertically) {
            label()
            reset()
            Spacer(Modifier.weight(1f))
            keys()
        }
    }
}

@Composable
private fun StepKey(icon: GuguIcon, label: String, onClick: () -> Unit, onHold: ((heldMs: Long) -> Unit)? = null) {
    val colors = Guga.colors
    val press = rememberPressState()
    val k = Guga.player.k

    var repeated by remember { mutableStateOf(false) }
    if (onHold != null) {
        val hold by rememberUpdatedState(onHold)
        androidx.compose.runtime.LaunchedEffect(press.pressed) {
            if (!press.pressed) return@LaunchedEffect
            repeated = false
            kotlinx.coroutines.delay(SUBTITLE_TIMING_HOLD_START_MS)
            var held = SUBTITLE_TIMING_HOLD_START_MS
            while (true) {
                repeated = true
                hold(held)
                kotlinx.coroutines.delay(SUBTITLE_TIMING_HOLD_TICK_MS)
                held += SUBTITLE_TIMING_HOLD_TICK_MS
            }
        }
    }
    val click = { if (repeated) repeated = false else onClick() }
    Box(Modifier.width(36.dp * k).height(rowHeight(36.dp)).pressable(press, label = label, onClick = click), contentAlignment = Alignment.Center) {
        Box(Modifier.pressGraphics(press).size(26.dp * k).border(1.dp, colors.dim), contentAlignment = Alignment.Center) { Icon(icon, colors.ink, 12.dp * k) }
    }
}


@Composable
fun PanelSection(text: String) {
    val t = Guga.player
    BasicText(text, Modifier.padding(top = 12.dp * t.k, bottom = 2.dp * t.k), style = Guga.song(t.section, color = Guga.colors.spot, letterSpacing = 0.3.em), maxLines = 1)
}


@Composable
fun PanelLink(text: String, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val t = Guga.player
    Row(Modifier.fillMaxWidth().heightIn(min = rowHeight(38.dp)).pressGraphics(press).pressable(press, label = text, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        BasicText(text, Modifier.weight(1f), style = Guga.song(t.body, color = colors.ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Icon(GuguIcon.ChevronRight, colors.dim, 12.dp * t.k)
    }
    Rule()
}



@Composable
fun SeekStepIcon(
    forward: Boolean,
    seconds: Int,
    tint: Color,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 0.34f).toSp() }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(if (forward) GuguIcon.RotateCw else GuguIcon.RotateCcw, tint, size)
        BasicText(
            seconds.toString(),
            Modifier.padding(top = size * 0.06f),
            style = Guga.numeral(fontSize, tint).copy(
                fontWeight = FontWeight.Bold,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Normal,
                lineHeight = fontSize,
            ),
            maxLines = 1,
        )
    }
}

fun pct(v: Double): String = "${(v * 100).roundToInt()}%"


fun rateLabel(r: Double): String {
    val hundredths = (r * 100).roundToInt()
    return if (hundredths % 10 == 0) "${hundredths / 100}.${hundredths % 100 / 10}×" else "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}×"
}
