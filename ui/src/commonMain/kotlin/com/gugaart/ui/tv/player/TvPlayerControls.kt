package com.gugaart.ui.tv.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Rules
import com.gugaart.ui.mascot.Byline
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.player.EndTime
import com.gugaart.ui.player.Fading
import com.gugaart.ui.player.HeatSpec
import com.gugaart.ui.player.LocalDayClock
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.PlayerPanel
import com.gugaart.ui.player.LingeringLift
import com.gugaart.ui.player.PlayerSubtitleLift
import com.gugaart.ui.player.chapterTicks
import com.gugaart.ui.player.drawHeatColumns
import com.gugaart.ui.player.endTimeOf
import com.gugaart.ui.player.episodeHeadline
import com.gugaart.ui.player.realChapters
import com.gugaart.ui.player.rememberMinute
import com.gugaart.ui.player.rememberSeekThumbs
import com.gugaart.ui.player.seekDeltaLabel
import com.gugaart.ui.player.sleepBadgeText
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.detail.LocalTvGroups
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.tvMember
import com.gugaart.ui.tvbox.TvBoxDetails
import com.gugaart.ui.tvbox.TvBoxPlaying
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.TvBoxWorks
import com.gugugaga.app.player.ClockSnapshot
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.ChapterEntry
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.resolutionLabel
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import kotlinx.coroutines.flow.StateFlow





internal object TvOsdSpec {
    val WIDTH = 1920.dp
    val EDGE = 96.dp
    val TOP = 44.dp
    val TOP_SCRIM = 200.dp
    val BOTTOM_SCRIM = 300.dp


    val TAIL_GAP = 16.dp
    val SPEED_W = 128.dp
    val SLEEP_W = 142.dp


    val SEEK_SCRIM = 420.dp


    val BAR_BOTTOM = 176.dp
    val BAR_H = 64.dp
    val BAR_GAP = 24.dp
    val NOW_W = 168.dp

    val NOW_W_PLAIN = 120.dp
    val TOTAL_W = 112.dp

    val TIME_H = 46.dp
    val BAR_FOOT = 4.dp


    val KEYS_BOTTOM = 60.dp
    val KEY_H = 84.dp
    val KEY_GAP = 20.dp
    val KEY_W = 84.dp
    val PLAY_W = 120.dp


    val READOUT_BOTTOM = 244.dp
    val READOUT_H = 68.dp
    val PREVIEW_BOTTOM = 324.dp
    val PREVIEW_W = 320.dp
    val PREVIEW_H = 180.dp


    const val LIFT_CONTROLS = 0.269
    const val LIFT_SEEK = 0.306
    const val LIFT_PREVIEW = 0.487


    fun wordWidth(id: String): Dp = when (id) {
        "guide" -> 260.dp
        "sub", "audio", "line" -> 210.dp
        "eps", "quality" -> 140.dp
        "speed", "dm" -> 120.dp
        else -> 150.dp
    }
}


fun seekPlayhead(frac: Float, live: Boolean = false): Dp {
    val start = TvOsdSpec.EDGE + TvOsdSpec.NOW_W + TvOsdSpec.BAR_GAP
    val end = TvOsdSpec.WIDTH - TvOsdSpec.EDGE - if (live) 0.dp else TvOsdSpec.TOTAL_W + TvOsdSpec.BAR_GAP
    return start + (end - start) * frac.coerceIn(0f, 1f)
}


fun seekFollowLeft(playhead: Dp, width: Dp): Dp {
    val right = TvOsdSpec.WIDTH - TvOsdSpec.EDGE - width
    return if (right <= TvOsdSpec.EDGE) TvOsdSpec.EDGE else (playhead - width / 2).coerceIn(TvOsdSpec.EDGE, right)
}





fun timelineTextSize(positionMs: Double, durationMs: Double): TextUnit {
    val longest = maxOf(Rules.clock(positionMs.toLong()).length, Rules.clock(durationMs.toLong()).length)
    return if (longest <= 7) 30.sp else if (longest == 8) 26.sp else 22.sp
}


fun endClock(hour: Int, minute: Int, remainMs: Double, rate: Double): String {
    val total = hour * 60 + minute + (remainMs / 60_000.0 / rate.coerceAtLeast(0.1)).let { kotlin.math.ceil(it).toInt() }
    val h = (total / 60) % 24
    val m = total % 60
    return "$h:${if (m < 10) "0$m" else m.toString()}"
}


fun seasonSize(seasons: List<Int?>, season: Int?): Int = seasons.count { it == season }.takeIf { season != null && it > 0 } ?: seasons.size


fun playerTopLine(season: Int?, episodes: Int, line: String?, transcoding: Boolean, resolution: String?): String = listOfNotNull(
    season?.let { "第 $it 季" },
    episodes.takeIf { it > 0 }?.let { "$it 集" },
    line?.takeIf { it.isNotBlank() },
    "转码".takeIf { transcoding },
    resolution?.takeIf { it.isNotBlank() },
).joinToString(" · ")


fun topSpeedText(label: String): String = label.substringAfterLast(" · ")


private fun tvboxLineName(itemId: String): String? {
    val work = TvBoxRef.parse(itemId)?.item ?: return null
    val now = TvBoxPlaying.of(itemId) ?: return null
    val flag = TvBoxDetails.get(now.source)?.lines?.getOrNull(now.line)?.flag
    val site = if (now.source.item == work) null else TvBoxWorks.siteName(now.source)
    return listOfNotNull(site, flag).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotEmpty() }
}


val LocalTvPlayerClock = staticCompositionLocalOf<Pair<Int, Int>?> { null }


internal data class TvSeek(val fromMs: Double, val toMs: Double, val dir: Int, val level: Int)










@Composable
internal fun BoxScope.TvPlayerControls(
    play: PlaySession,
    snap: PlayerSnapshot,
    art: Art,
    clock: StateFlow<ClockSnapshot>,
    duration: Double,
    heat: FloatArray,
    osd: Boolean,
    seek: TvSeek?,
    rows: List<TvOsdRow>,
    seekStepSec: Int,
    speed: State<String?>,
    sleepLeft: String?,
    chapters: List<ChapterEntry>,
    pick: TvChapterPick,
    quiet: Boolean,
    bump: () -> Unit,
) {
    val g = LocalGraph.current
    val controller = play.controller
    val groups = LocalTvGroups.current


    val thumbs = key(snap.itemId, snap.sourceId) { rememberSeekThumbs() }
    LaunchedEffect(thumbs, seek != null) { if (seek != null) thumbs.prepare(play, g) }

    val seeks = if (osd) null else seek
    val strip = remember { mutableDoubleStateOf(TvOsdSpec.LIFT_SEEK) }

    val chapterLift = remember { mutableDoubleStateOf(TvOsdSpec.LIFT_SEEK) }
    LingeringLift(play, if (osd) (if (chapters.isEmpty()) TvOsdSpec.LIFT_CONTROLS else chapterLift.doubleValue) else if (seeks != null) strip.doubleValue else 0.0)
    Fading(osd, Modifier.matchParentSize()) {
        TvLivePlayerTop(clock, snap, art, duration, speed, sleepLeft, play.queueLine?.label(snap.itemId))
        if (chapters.isEmpty()) Scrim(TvOsdSpec.BOTTOM_SCRIM, 0.55f to 0.75f, 1f to 0.95f) else SeekScrim()
        TvGroup("bar", listOf("osd-bar"))
        TvFocusable(
            { controller.userGesture(); controller.togglePlay(); bump() },
            Modifier.align(Alignment.BottomStart).padding(start = TvOsdSpec.EDGE, end = TvOsdSpec.EDGE, bottom = TvOsdSpec.BAR_BOTTOM).fillMaxWidth().tvMember(groups, "osd-bar"),

            TvFocusKind.OnGlass, "osd-bar", label = "进度条", frame = false,
        ) { focused -> TvLiveTimeline(clock, duration, heat, snap, focused, sign = true, aimMs = pick.at?.let { chapters.getOrNull(it)?.startMs?.toDouble() }) }
        if (chapters.isNotEmpty()) TvChapterLine(play, snap, chapters, pick, clock, duration, quiet, { chapterLift.doubleValue = it }, bump)
        TvOsdButtons(play, snap, controller, rows, fav = { controller.toggleFavorite(); bump() }, bump = bump)
    }
    Fading(seeks != null, Modifier.matchParentSize()) {
        if (seeks != null) TvSeekStrip(snap, duration, heat, seeks, thumbs.image(seeks.toMs)) { strip.doubleValue = it }
    }
}


@Composable
internal fun BoxScope.TvSeekNote(fromMs: Double, toMs: () -> Double) {
    Row(
        Modifier.align(Alignment.TopEnd).padding(top = TvOsdSpec.TOP, end = TvOsdSpec.EDGE).background(TvPlayerSpec.DARK.copy(alpha = 0.85f)).padding(horizontal = 24.dp, vertical = 10.dp).testTag("tv-player-seek-note"),
    ) { SeekWords(toMs(), fromMs) }
}


@Composable
private fun RowScope.SeekWords(toMs: Double, fromMs: Double) {
    BasicText(Rules.clock(toMs.toLong()), Modifier.alignByBaseline(), style = Guga.numeral(56.sp), maxLines = 1, softWrap = false)
    BasicText(seekDeltaLabel(toMs, fromMs), Modifier.padding(start = 18.dp).alignByBaseline(), style = Guga.numeral(30.sp, Guga.colors.dim), maxLines = 1, softWrap = false)
}


@Composable
private fun BoxScope.Scrim(height: Dp, vararg stops: Pair<Float, Float>) {
    val colors = arrayOf(0f to Color.Transparent, *stops.map { (at, alpha) -> at to TvPlayerSpec.DARK.copy(alpha = alpha) }.toTypedArray())
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(height).background(Brush.verticalGradient(*colors)))
}


@Composable
private fun BoxScope.SeekScrim() = Scrim(TvOsdSpec.SEEK_SCRIM, 0.3f to 0.6f, 0.55f to 0.8f, 1f to 0.95f)


private fun Modifier.followPlayhead(frac: Float, live: Boolean = false): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0))
    layout(p.width, p.height) { p.place(seekFollowLeft(seekPlayhead(frac, live), p.width.toDp()).roundToPx(), 0) }
}


@Composable
private fun isLive(snap: PlayerSnapshot): Boolean = remember(snap.itemId) { com.gugaart.ui.tvbox.TvBoxLives.isLive(snap.itemId) }





@Composable
private fun BoxScope.TvSeekStrip(snap: PlayerSnapshot, duration: Double, heat: FloatArray, seek: TvSeek, frame: ImageBitmap?, lift: (Double) -> Unit) {

    val last = remember(snap.itemId, snap.sourceId) { mutableStateOf<ImageBitmap?>(null) }
    if (frame != null) last.value = frame
    val shown = frame ?: last.value
    val up = if (shown != null) TvOsdSpec.LIFT_PREVIEW else TvOsdSpec.LIFT_SEEK
    SideEffect { lift(up) }
    SeekScrim()
    TvTimeline(
        seek.toMs, duration, heat, snap, focused = true, sign = true, ghostMs = seek.fromMs, boxMs = seek.fromMs,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = TvOsdSpec.EDGE, end = TvOsdSpec.EDGE, bottom = TvOsdSpec.BAR_BOTTOM).fillMaxWidth().testTag("tv-player-seek"),
    )
    val frac = if (duration > 0) (seek.toMs / duration).toFloat().coerceIn(0f, 1f) else 0f
    val live = isLive(snap)
    Box(
        Modifier.align(Alignment.BottomStart).padding(bottom = TvOsdSpec.READOUT_BOTTOM).followPlayhead(frac, live).height(TvOsdSpec.READOUT_H).testTag("tv-player-seek-delta"),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.wrapContentHeight(unbounded = true)) { SeekWords(seek.toMs, seek.fromMs) }
    }
    if (shown != null) TvPreviewFrame(shown, frac, live)
}


@Composable
internal fun BoxScope.TvPreviewFrame(image: ImageBitmap, frac: Float, live: Boolean = false) {
    Box(Modifier.align(Alignment.BottomStart).padding(bottom = TvOsdSpec.PREVIEW_BOTTOM).followPlayhead(frac, live).size(TvOsdSpec.PREVIEW_W, TvOsdSpec.PREVIEW_H).background(TvPlayerSpec.DARK).border(3.dp, Guga.colors.ink).testTag("tv-player-preview")) {
        Image(image, "预览", Modifier.fillMaxSize().padding(3.dp).testTag("tv-player-seek-thumb"), contentScale = ContentScale.Crop)
    }
}





@Composable
private fun BoxScope.TvLivePlayerTop(clockFlow: StateFlow<ClockSnapshot>, snap: PlayerSnapshot, art: Art, duration: Double, speed: State<String?>, sleep: String?, place: String?) {
    val clock by clockFlow.collectAsState()
    TvPlayerTop(snap, art, clock.positionMs, duration, clock.rate, speed, sleep, place)
}

@Composable
private fun BoxScope.TvPlayerTop(snap: PlayerSnapshot, art: Art, position: Double, duration: Double, rate: Double, speed: State<String?>, sleep: String?, place: String?) {
    val colors = Guga.colors
    val preset = LocalPreset.current

    val fixed = LocalTvPlayerClock.current
    val dayClock = LocalDayClock.current
    val now = fixed ?: rememberMinute(dayClock).let { it / 60 to it % 60 }
    val lastEnd = remember(snap.itemId) { arrayOfNulls<EndTime>(1) }
    Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(TvOsdSpec.TOP_SCRIM).background(Brush.verticalGradient(listOf(TvPlayerSpec.DARK.copy(alpha = 0.88f), Color.Transparent))))
    Row(Modifier.align(Alignment.TopStart).padding(start = TvOsdSpec.EDGE, end = TvOsdSpec.EDGE, top = TvOsdSpec.TOP).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
        Row(Modifier.weight(1f).testTag("tv-player-top-left"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            val showLogo = snap.item?.seriesName != null || (art.logo != null && !preset.textTitles)
            if (showLogo) TitleLogo(snap.item?.seriesName ?: snap.title, art.logo, 230.dp, 72.dp, textOnly = preset.textTitles, baseSize = 40.sp)
            Column {
                BasicText(listOfNotNull(episodeHeadline(snap.item?.indexNumber, snap.item?.name ?: snap.title), place).joinToString("　"), style = Guga.song(32.sp, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)

                val tvboxLine = remember(snap.itemId, snap.resolved) { tvboxLineName(snap.itemId) }
                val video = snap.resolved?.mediaSource?.mediaStreams?.firstOrNull { it.type == "Video" }
                val line = playerTopLine(
                    snap.item?.parentIndexNumber, seasonSize(snap.episodes.map { it.parentIndexNumber }, snap.item?.parentIndexNumber), tvboxLine, snap.mode == PlaybackMode.Transcode,
                    resolutionLabel(video?.width ?: snap.videoSize?.width, video?.height ?: snap.videoSize?.height),
                )
                if (line.isNotEmpty()) BasicText(line, Modifier.padding(top = 4.dp).testTag("tv-player-line"), style = Guga.song(24.sp, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        val paused = snap.paused && snap.phase == PlayPhase.Ready
        val live = isLive(snap)
        if (paused) {
            Row(Modifier.height(76.dp).testTag("tv-pause-seat"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (LocalGugaPrefs.current.showMascot) Byline(56.dp, live = false)
                Column {
                    BasicText("暂停", style = Guga.song(28.sp, FontWeight.Black), maxLines = 1)
                    if (!live) BasicText("进度 ${Rules.clock(position.toLong())}", style = Guga.note(22.sp, colors.dim), maxLines = 1)
                }
                Box(Modifier.padding(start = 14.dp).width(1.dp).height(76.dp).background(colors.line))
            }
        } else Spacer(Modifier.size(1.dp).testTag("tv-pause-seat-empty"))
        Column(Modifier.testTag("tv-player-top-right"), horizontalAlignment = Alignment.End) {
            BasicText("${now.first}:${if (now.second < 10) "0" else ""}${now.second}", style = Guga.numeral(40.sp), maxLines = 1)
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(TvOsdSpec.TAIL_GAP)) {
                val end = if (live) "直播" else if (duration > 0) {
                    val dayMs = if (fixed != null) (fixed.first * 60L + fixed.second) * 60_000L else dayClock()
                    endTimeOf(dayMs, (duration - position).coerceAtLeast(0.0), rate, lastEnd[0]).also { lastEnd[0] = it }.text
                } else null
                end?.let { BasicText(it, style = Guga.song(24.sp, color = colors.dim), maxLines = 1) }
                if (sleep != null) TvTopTail(sleepBadgeText(sleep), colors.spot, TvOsdSpec.SLEEP_W, "tv-player-sleep")
                else TvSpeedTail(speed)
            }
        }
    }
}


@Composable
private fun TvTopTail(text: String, color: Color, width: Dp, tag: String) =
    BasicText(text, Modifier.widthIn(min = width).testTag(tag), style = Guga.song(24.sp, color = color).copy(textAlign = TextAlign.End), maxLines = 1, softWrap = false)


@Composable
private fun TvSpeedTail(speed: State<String?>) {
    speed.value?.let { TvTopTail(topSpeedText(it), Guga.colors.ink, TvOsdSpec.SPEED_W, "tv-player-speed") }
}







@Composable
internal fun TvLiveTimeline(clockFlow: StateFlow<ClockSnapshot>, duration: Double, heat: FloatArray, snap: PlayerSnapshot, focused: Boolean, modifier: Modifier = Modifier, sign: Boolean = false, aimMs: Double? = null) {
    val clock by clockFlow.collectAsState()
    TvTimeline(aimMs ?: clock.positionMs, duration, heat, snap, focused, modifier, sign, ghostMs = aimMs?.let { clock.positionMs })
}


@Composable
private fun TvTimeline(position: Double, duration: Double, heat: FloatArray, snap: PlayerSnapshot, focused: Boolean, modifier: Modifier = Modifier, sign: Boolean = false, ghostMs: Double? = null, boxMs: Double = position) {
    val colors = Guga.colors

    if (isLive(snap)) {
        Box(modifier.height(TvOsdSpec.BAR_H).testTag(if (focused) "tv-timeline-focused" else "tv-timeline"), contentAlignment = Alignment.BottomStart) {
            Box(Modifier.padding(bottom = TvOsdSpec.BAR_FOOT).height(TvOsdSpec.TIME_H).then(if (focused) Modifier.background(colors.ink) else Modifier).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                BasicText("直播", Modifier.testTag("tv-timeline-live"), style = Guga.song(28.sp, FontWeight.Black, if (focused) colors.onInk else colors.ink), maxLines = 1)
            }
        }
        return
    }
    val p = if (duration > 0) (position / duration).toFloat().coerceIn(0f, 1f) else 0f
    val size = timelineTextSize(maxOf(position, boxMs), duration)
    val ticks = remember(snap.markers.chapters, duration) { chapterTicks(realChapters(snap.markers.chapters, duration), duration) }
    Row(modifier.height(TvOsdSpec.BAR_H).testTag(if (focused) "tv-timeline-focused" else "tv-timeline"), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(TvOsdSpec.BAR_GAP)) {
        Box(
            Modifier.padding(bottom = TvOsdSpec.BAR_FOOT).size(if (sign) TvOsdSpec.NOW_W else TvOsdSpec.NOW_W_PLAIN, TvOsdSpec.TIME_H)
                .then(if (focused) Modifier.background(colors.ink) else Modifier).testTag("tv-timeline-now"),
        ) {
            val ink = if (focused) colors.onInk else colors.ink
            if (sign && snap.phase == PlayPhase.Ready) Icon(if (snap.paused) GuguIcon.Play else GuguIcon.Pause, ink, 26.dp, Modifier.align(Alignment.CenterStart).padding(start = 12.dp), filled = true)
            BasicText(
                Rules.clock(boxMs.toLong()),
                (if (sign) Modifier.align(Alignment.CenterEnd).padding(end = 8.dp) else Modifier.align(Alignment.CenterStart)).testTag("tv-timeline-now-text"),
                style = Guga.numeral(size, ink), maxLines = 1, softWrap = false,
            )
        }
        Canvas(Modifier.weight(1f).height(TvOsdSpec.BAR_H).testTag("tv-timeline-track")) {
            val w = this.size.width
            val h = this.size.height
            val lineH = (if (focused) 10.dp else 6.dp).toPx()
            val lineY = h - TvOsdSpec.BAR_FOOT.toPx() - lineH

            drawHeatColumns(heat, p, h - 16.dp.toPx(), minOf(HeatSpec.TV_MAX.toPx(), h - 20.dp.toPx()), colors.spot, colors.ink)
            drawRect(colors.ink.copy(alpha = 0.25f), Offset(0f, lineY), Size(w, lineH))
            drawRect(colors.spot, Offset(0f, lineY), Size(w * p, lineH))

            for (t in ticks) drawRect(colors.paper, Offset(w * t - 1.dp.toPx(), lineY), Size(2.dp.toPx(), lineH))

            if (duration > 0) {
                snap.markers.intro?.let { m -> drawRect(colors.ink.copy(alpha = 0.55f), Offset((m.startMs / duration).toFloat() * w, lineY + 12.dp.toPx()), Size(((m.endMs - m.startMs) / duration).toFloat() * w, 3.dp.toPx())) }
                snap.markers.credits?.let { m -> drawRect(colors.ink.copy(alpha = 0.55f), Offset((m.startMs / duration).toFloat() * w, lineY + 12.dp.toPx()), Size(((duration - m.startMs) / duration).toFloat().coerceAtLeast(0f) * w, 3.dp.toPx())) }
                ghostMs?.let { gms ->
                    val gx = (gms / duration).toFloat().coerceIn(0f, 1f) * w
                    drawRect(colors.dim, Offset(gx - 3.dp.toPx(), lineY + lineH / 2 - 16.dp.toPx()), Size(6.dp.toPx(), 32.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))))
                }
            }

            val hw = (if (focused) 16.dp else 6.dp).toPx()
            val hh = (if (focused) 44.dp else 32.dp).toPx()
            val hx = w * p - hw / 2
            val hy = lineY + lineH / 2 - hh / 2
            if (focused) drawRect(colors.seal, Offset(hx - 4.dp.toPx(), hy - 4.dp.toPx()), Size(hw + 8.dp.toPx(), hh + 8.dp.toPx()))
            drawRect(colors.ink, Offset(hx, hy), Size(hw, hh))
        }

        Box(Modifier.padding(bottom = TvOsdSpec.BAR_FOOT).size(TvOsdSpec.TOTAL_W, TvOsdSpec.TIME_H).testTag("tv-timeline-total"), contentAlignment = Alignment.CenterEnd) {
            if (duration > 0) BasicText(Rules.clock(duration.toLong()), Modifier.testTag("tv-timeline-total-text"), style = Guga.numeral(size, colors.dim), maxLines = 1, softWrap = false)
        }
    }
}


internal class TvOsdRow(val id: String, val word: String, val value: String?, val open: () -> Unit)





@Composable
private fun BoxScope.TvOsdButtons(play: PlaySession, snap: PlayerSnapshot, controller: PlayController, rows: List<TvOsdRow>, fav: () -> Unit, bump: () -> Unit) {
    val colors = Guga.colors
    val words = rows.filter { it.id != PlayerPanel.Core.id }
    val transport = listOfNotNull("osd-prev".takeIf { snap.prev != null }, "osd-play", "osd-next".takeIf { snap.next != null })
    TvGroup("brow", transport + words.map { "fn-${it.id}" } + "osd-fav", default = "osd-play")
    Row(
        Modifier.align(Alignment.BottomStart).padding(start = TvOsdSpec.EDGE, end = TvOsdSpec.EDGE, bottom = TvOsdSpec.KEYS_BOTTOM).fillMaxWidth().height(TvOsdSpec.KEY_H),
        horizontalArrangement = Arrangement.spacedBy(TvOsdSpec.KEY_GAP),
    ) {
        if (snap.prev != null) TvOsdKey("osd-prev", GuguIcon.SkipBack, "上一${com.gugaart.ui.player.stepWord(snap.item)}") { play.prev() }
        TvOsdKey("osd-play", if (snap.paused) GuguIcon.Play else GuguIcon.Pause, if (snap.paused) "继续" else "暂停", width = TvOsdSpec.PLAY_W, iconSize = 42.dp) { controller.userGesture(); controller.togglePlay(); bump() }
        if (snap.next != null) TvOsdKey("osd-next", GuguIcon.SkipForward, "下一${com.gugaart.ui.player.stepWord(snap.item)}") { play.next() }
        Spacer(Modifier.weight(1f))
        for (r in words) TvOsdWord(r)

        TvOsdKey("osd-fav", GuguIcon.Heart, if (snap.favorite == true) "取消收藏" else "收藏", tint = if (snap.favorite == true) colors.seal else null, filled = snap.favorite == true, onClick = fav)
    }
}


@Composable
private fun TvOsdWord(r: TvOsdRow) {
    val colors = Guga.colors
    TvBlockFocus("fn-${r.id}", r.open, Modifier.drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx()) }, label = r.word) { focused ->
        Column(Modifier.size(TvOsdSpec.wordWidth(r.id), TvOsdSpec.KEY_H).padding(start = 22.dp, end = 8.dp), verticalArrangement = Arrangement.Center) {
            BasicText(r.word, style = Guga.song(29.sp, FontWeight.Black, if (focused) colors.onInk else colors.ink, letterSpacing = 0.1.em), maxLines = 1)
            BasicText(r.value.orEmpty(), style = Guga.note(22.sp, if (focused) colors.onInk.copy(alpha = 0.65f) else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}


@Composable
private fun TvOsdKey(key: String, icon: GuguIcon, label: String, width: Dp = TvOsdSpec.KEY_W, iconSize: Dp = 36.dp, tint: Color? = null, filled: Boolean = false, onClick: () -> Unit) {
    val colors = Guga.colors
    val focusedNow = LocalTvGroups.current.current == key
    TvBlockFocus(key, onClick, if (focusedNow) Modifier else Modifier.background(TvPlayerSpec.DARK.copy(alpha = 0.4f)).border(2.dp, (tint ?: colors.ink).copy(alpha = if (tint != null) 1f else 0.5f)), label = label, default = key == "osd-play") { focused ->
        Box(Modifier.size(width, TvOsdSpec.KEY_H), contentAlignment = Alignment.Center) {
            Icon(icon, if (focused) colors.onInk else tint ?: colors.ink, iconSize, filled = filled || icon == GuguIcon.Play || icon == GuguIcon.Pause)
        }
    }
}
