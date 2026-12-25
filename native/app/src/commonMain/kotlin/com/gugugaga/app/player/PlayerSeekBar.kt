package com.gugugaga.app.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.core.ChapterEntry
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


fun chapterAt(chapters: List<ChapterEntry>, ms: Double): ChapterEntry? {
    var hit: ChapterEntry? = null
    for (c in chapters) if (c.startMs <= ms) hit = c
    return hit
}






@Composable
fun seekRailHeight(): Dp {
    val d = GuguTheme.dimens
    return if (d.isTv) d.r(2f) else d.r(1.75f)
}






@Composable
fun PlayerSeekBar(
    position: State<Double>,
    durationMs: Double,
    bufferedMs: Double,
    chapters: List<ChapterEntry>,
    stepMs: Double,
    enabled: Boolean,
    onScrubbing: (Boolean) -> Unit,
    onCommit: (Double) -> Unit,
    modifier: Modifier = Modifier,
    heat: (@Composable (HeatStripHost, Modifier) -> Unit)? = null,
    heatEnabled: Boolean = true,

    heatQuery: HeatQuery? = null,




    chapterThumb: ((ChapterEntry) -> String?)? = null,

    onScrubMove: ((Double) -> Unit)? = null,
) {
    val d = GuguTheme.dimens
    val tv = d.isTv
    val focus = LocalPlayerFocus.current

    val previewState = LocalSeekPreview.current
    var scrub by remember { mutableStateOf<Double?>(null) }
    var hover by remember { mutableStateOf<Double?>(null) }
    var focused by remember { mutableStateOf(false) }
    val repeat = remember { intArrayOf(0) }
    val commitJob = remember { arrayOfNulls<Job>(1) }
    val scope = rememberCoroutineScope()
    val dur by rememberUpdatedState(durationMs)
    val commit by rememberUpdatedState(onCommit)
    val scrubbing by rememberUpdatedState(onScrubbing)
    val scrubMove by rememberUpdatedState(onScrubMove)
    val query by rememberUpdatedState(heatQuery)





    val enabledNow by rememberUpdatedState(enabled)

    val previewHover = LocalPlayerPreview.current?.hoverSeek
    LaunchedEffect(previewHover, durationMs) { if (previewHover != null && durationMs > 0) hover = previewHover * durationMs }
    val active = scrub != null || hover != null || focused
    val railH by animateDpAsState(if (active) d.r(0.375f) else d.r(0.25f), tween(PressConfig.DUR_BASE, easing = PressConfig.EaseSpring), label = "rail")
    val shown by remember { derivedStateOf { scrub ?: position.value } }
    val barH: Dp = seekRailHeight()





    val knobD: Dp = if (tv && focused) d.r(1.3f) else d.r(1f)
    val edgePx = with(LocalDensity.current) { (knobD / 2).toPx() }




    val band: Dp = if (heat != null && durationMs > 0 && heatEnabled) (heatQuery?.reach ?: 0.dp) else 0.dp
    val fill = Color.White

    fun begin(ms: Double) {
        if (scrub == null) scrubbing(true)
        scrub = ms
        scrubMove?.invoke(ms)
    }

    fun end(ms: Double) {
        commitJob[0]?.cancel()
        commitJob[0] = null
        scrub = null
        scrubbing(false)
        commit(ms)
    }

    BoxWithConstraints(
        modifier





            .height(maxOf(barH + band, 32.dp, if (d.isPhone) 48.dp else 0.dp))
            .testTag("player-seek")

            .then(
                if (previewState != null) Modifier.onGloballyPositioned { c ->
                    val at = c.positionInRoot()
                    previewState.barTopPx = at.y


                    previewState.barLeftPx = at.x + edgePx
                    previewState.barWidthPx = (c.size.width - 2f * edgePx).coerceAtLeast(1f)
                } else Modifier,
            )
            .semantics {
                contentDescription = "播放进度"
                stateDescription = "${PlayerFormat.formatClock(shown)} / ${PlayerFormat.formatClock(durationMs)}"
                progressBarRangeInfo = ProgressBarRangeInfo(shown.toFloat(), 0f..maxOf(1f, durationMs.toFloat()))
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) focus.kind = KeyTarget.Slider else if (focus.kind == KeyTarget.Slider) focus.kind = KeyTarget.Other
            }
            .onKeyEvent { e ->
                if (!enabled || dur <= 0) return@onKeyEvent false
                val k = e.key
                if (e.type == KeyEventType.KeyUp) {
                    if (k == Key.DirectionLeft || k == Key.DirectionRight || k == Key.MoveHome || k == Key.MoveEnd) repeat[0] = 0
                    return@onKeyEvent false
                }
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val accel = 1 + repeat[0] / 6
                repeat[0]++
                val base = scrub ?: position.value
                val next = when (k) {
                    Key.DirectionRight -> base + stepMs * accel
                    Key.DirectionLeft -> base - stepMs * accel
                    Key.MoveHome -> 0.0
                    Key.MoveEnd -> dur
                    else -> return@onKeyEvent false
                }.coerceIn(0.0, dur)
                begin(next)
                commitJob[0]?.cancel()
                commitJob[0] = scope.launch {
                    delay(450)
                    end(next)
                }
                true
            }
            .focusable(enabled)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var dragging = false

                    var snapMs: Double? = null
                    var snapX = 0f
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull() ?: continue
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val ms = ((ch.position.x / w).coerceIn(0f, 1f) * dur.coerceAtLeast(0.0))
                        when (ev.type) {
                            PointerEventType.Press -> if (enabledNow && dur > 0) {
                                dragging = true
                                val peak = query?.peakNear(ms, PEAK_SNAP_DP * density / w * dur)
                                snapMs = peak?.timeMs
                                snapX = ch.position.x
                                begin(snapMs ?: ms)
                                ch.consume()
                            }
                            PointerEventType.Move -> if (dragging) {
                                if (snapMs != null && kotlin.math.abs(ch.position.x - snapX) > 4f * density) snapMs = null
                                begin(snapMs ?: ms)
                                ch.consume()
                            } else if (ch.type == androidx.compose.ui.input.pointer.PointerType.Mouse && dur > 0) {
                                hover = ms
                            }
                            PointerEventType.Release -> if (dragging) {
                                dragging = false
                                end(snapMs ?: ms)
                                snapMs = null
                                ch.consume()
                            }
                            PointerEventType.Exit -> hover = null
                            else -> Unit
                        }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val widthPx = constraints.maxWidth
        val total = maxOf(durationMs, 1.0)
        fun frac(ms: Double) = (ms / total).toFloat().coerceIn(0f, 1f)

        if (heat != null && durationMs > 0) {
            heat(
                HeatStripHost(durationMs, position, active, heatEnabled) { ms -> commit(ms) },

                Modifier.padding(horizontal = knobD / 2).fillMaxWidth().align(Alignment.BottomStart).offset(y = -(barH / 2)),
            )
        }
        val p = frac(shown)
        val b = frac(bufferedMs)

        Box(
            Modifier.align(Alignment.BottomStart).padding(horizontal = knobD / 2).fillMaxWidth().height(barH),
            contentAlignment = Alignment.CenterStart,
        ) {


            val railShape = RoundedCornerShape(percent = 50)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(railH)
                    .testTag("player-seek-rail")
                    .shadow(2.dp, railShape, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
                    .clip(railShape)
                    .background(Color(0x730A0A0E))
                    .drawBehind {
                        val w = size.width
                        if (b > 0f) drawRect(Color.White.copy(alpha = 0.34f), size = Size(w * b, size.height))
                        drawRect(fill, size = Size(w * p, size.height))

                        for (c in chapters.drop(1)) {
                            val x = w * frac(c.startMs.toDouble())
                            drawRect(Color(0xB308080A), topLeft = Offset(x - 1.dp.toPx(), 0f), size = Size(2.dp.toPx(), size.height))
                        }
                    }
                    .border(1.dp, Color.White.copy(alpha = 0.32f), railShape),
            )



            if (active && durationMs > 0) {
                val knob = knobD
                val xDp = with(LocalDensity.current) { trackThumbStart(widthPx - 2f * edgePx, p, (knob).toPx()).toDp() }
                val knobMod = if (tv && focused) {
                    Modifier.offset(x = xDp).size(knob)
                        .border(2.dp, Color.White, CircleShape)
                        .shadow(6.dp, CircleShape, ambientColor = Color.White.copy(alpha = 0.8f), spotColor = Color.White.copy(alpha = 0.8f))
                        .clip(CircleShape).background(Color.White)
                } else {
                    Modifier.offset(x = xDp).size(knob)
                        .shadow(4.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))
                        .clip(CircleShape).background(Color.White)
                }
                Box(knobMod.testTag("player-seek-knob"))
            }
        }


        if (previewState != null) {
            val preview = scrub ?: hover


            val chapter = if (preview != null && durationMs > 0) chapterAt(chapters, preview) else null
            val q = heatQuery
            val peak = if (preview != null && durationMs > 0 && q != null && widthPx > 0) q.peakNear(preview, PEAK_SNAP_DP * LocalDensity.current.density / widthPx * durationMs) else null
            val rate = if (preview != null && durationMs > 0) q?.rateAt(preview) else null
            val clock = if (preview != null) PlayerFormat.formatClock(preview) else ""
            val time = when {
                peak != null -> "高能 · ${PlayerFormat.formatClock(peak.timeMs)}"
                rate != null -> "$clock · 约 $rate 条/分钟"
                else -> clock
            }
            val lines = listOfNotNull(peak?.let { "约 ${it.perMinute} 条/分钟" }, chapter?.name?.takeIf { it.isNotEmpty() }?.let { com.gugugaga.app.model.chapterTitle(it) })

            val thumbUrl = remember(chapter, chapterThumb) { chapter?.let { chapterThumb?.invoke(it) } }
            val image = com.gugugaga.app.data.rememberImage(thumbUrl)
            LaunchedEffect(preview, time, lines, image, widthPx) {
                previewState.preview = if (preview != null && durationMs > 0) SeekPreview(time, lines, frac(preview), image) else null
            }
        }
    }

    if (previewState != null) DisposableEffect(previewState) { onDispose { previewState.preview = null } }
}


private const val PEAK_SNAP_DP = 8f


val SeekTimeMinWidth: Dp = 44.dp
