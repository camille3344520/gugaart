package com.gugugaga.app.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.data.rememberTmdbLogo
import com.gugugaga.app.ui.rememberUrlContext
import com.gugugaga.core.ImageKind
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.formatBitrate
import com.gugugaga.core.itemImageUrl
import com.gugugaga.core.resolutionLabel
import com.gugugaga.core.videoCodecLabel
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme






















internal val PhoneGlassH: Dp = 44.dp


internal val PhonePlayH: Dp = 56.dp


private val PhoneEdge: Dp = 16.dp


private val ScrimTopH: Dp = 96.dp


private const val ScrimBottomStart = 0.5f


private const val ScrimBottomEdge = 0.45f









@Composable
internal fun PlayerScrims(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val top = ScrimTopH.toPx().coerceAtMost(size.height)
        drawRect(
            Brush.verticalGradient(
                colorStops = arrayOf(0f to Color.Black.copy(alpha = 0.28f), 1f to Color.Black.copy(alpha = 0f)),
                startY = 0f,
                endY = top,
            ),
            size = androidx.compose.ui.geometry.Size(size.width, top),
        )
        val start = size.height * ScrimBottomStart
        val bottom = (size.height - start).coerceAtLeast(1f)

        val stops = SmoothstepStops.map { (t, a) -> t to Color.Black.copy(alpha = a * ScrimBottomEdge) }.toTypedArray()
        drawRect(
            brush = Brush.verticalGradient(colorStops = stops, startY = start, endY = size.height),
            topLeft = androidx.compose.ui.geometry.Offset(0f, start),
            size = androidx.compose.ui.geometry.Size(size.width, bottom),
        )
    }
}


private val SmoothstepStops: List<Pair<Float, Float>> = (0..16).map { i ->
    val t = i / 16f
    t to t * t * (3f - 2f * t)
}






















@Composable
internal fun PhoneTopBar(
    snap: PlayerSnapshot,
    danmakuOn: Boolean,
    actions: PlayerActions,
    panels: PanelState,
    platform: PlayerPlatform,
    slots: PlayerSlots,
    speed: String?,
    modifier: Modifier = Modifier,
    onBottomEdge: (Float) -> Unit = {},
) {
    val d = GuguTheme.dimens
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    SubcomposeLayout(
        modifier.fillMaxWidth()
            .padding(top = top + 8.dp, start = d.safeX + PhoneEdge, end = d.safeX + PhoneEdge)
            .onGloballyPositioned { onBottomEdge(it.boundsInRoot().bottom) },
    ) { constraints ->
        val gap = PhoneControlGap.roundToPx()
        val lineGap = PhoneLineGap.roundToPx()
        val backW = PhoneGlassH.roundToPx()
        val minTitle = PhoneTitleMinWidth.roundToPx()

        val probeH = if (constraints.hasBoundedHeight) constraints.maxHeight else backW * 2
        val back = subcompose(TopBarSlot.Back) {
            PlayerIconButton("返回", actions::exitNow, Modifier.testTag("player-back"), size = PhoneGlassH, glass = true) {
                PIcon(GuguIcon.ArrowLeft)
            }
        }.first()
        val title = subcompose(TopBarSlot.Title) {
            PlayerTitleBlock(
                snap,
                onVersions = { panels.show(PanelId.Quality) },
                modifier = Modifier.testTag("player-title-block").sceneAnchor(panels.anchor(PanelId.Quality)),
            )
        }.first()
        val options = subcompose(TopBarSlot.Options) {
            PhoneOptionsRow(snap, danmakuOn, actions, panels, platform, slots, speed)
        }.first()


        val optionsW = options.maxIntrinsicWidth(probeH)
        val avail = constraints.maxWidth
        if (backW + gap + minTitle + gap + optionsW <= avail) {
            val backP = back.measure(Constraints(minWidth = backW, maxWidth = backW))
            val titleP = title.measure(Constraints(maxWidth = avail - backW - gap - gap - optionsW))


            val optionsP = options.measure(Constraints(maxWidth = optionsW + 1))
            val h = maxOf(backP.height, titleP.height, optionsP.height)
            layout(avail, h) {
                backP.place(0, 0)
                titleP.place(backW + gap, 0)
                optionsP.place(avail - optionsP.width, 0)
            }
        } else {

            val backP = back.measure(Constraints(maxWidth = backW))
            val titleP = title.measure(Constraints(maxWidth = avail - backW - gap))
            val optionsP = options.measure(Constraints(minWidth = avail, maxWidth = avail))
            val first = maxOf(backP.height, titleP.height)
            layout(avail, first + lineGap + optionsP.height) {
                backP.place(0, 0)
                titleP.place(backW + gap, 0)
                optionsP.place(0, first + lineGap)
            }
        }
    }
}




internal val PhoneTitleMinWidth: Dp = 160.dp


internal val PhoneControlGap: Dp = 12.dp


internal val PhoneLineGap: Dp = 8.dp


private enum class TopBarSlot { Back, Title, Options }






internal class TitleMetrics(
    val lineH: Dp,
    val logoH: Dp,
    val logoW: Dp,
    val titleRem: Float,
    val subRem: Float,
    val versionLine: Boolean,
)


internal val PhoneTitleMetrics = TitleMetrics(PhoneGlassH, 36.dp, 220.dp, 1.25f, 0.75f, versionLine = true)


@Composable
internal fun tvTitleMetrics(): TitleMetrics = TitleMetrics(48.dp, 48.dp, 320.dp, 1.6f, 0.875f, versionLine = false)







@Composable
internal fun PlayerTitleBlock(
    snap: PlayerSnapshot,
    onVersions: () -> Unit,
    metrics: TitleMetrics = PhoneTitleMetrics,
    modifier: Modifier = Modifier,
    subtitle: String? = null,

    subtitleCandidates: List<String>? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PlayerTitleLine(snap, metrics, Modifier.testTag("player-title-line"))
        val line = when {
            snap.phase == PlayPhase.Error && metrics.versionLine -> null
            subtitleCandidates != null -> null
            subtitle != null -> subtitle
            metrics.versionLine -> versionLine(snap)
            else -> tvSubtitleLine(snap)
        }
        if (subtitleCandidates != null) {
            SubtitleThatFits(subtitleCandidates, metrics)
        } else if (!line.isNullOrEmpty()) {
            val many = metrics.versionLine && snap.versions.size > 1
            val press = rememberPressState(PressKind.Button)
            val base = Modifier.testTag("player-version")
            Text(
                if (many) "$line ›" else line,
                if (many) base.pressable(press, label = "版本与线路", onClick = onVersions) else base,
                color = Color.White.copy(alpha = 0.7f), weight = FontWeight.SemiBold,
                size = remSp(metrics.subRem), maxLines = 1,
                style = GuguTheme.type.caption.copy(shadow = playerTextShadow()),
            )
        }
    }
}





@Composable
private fun SubtitleThatFits(candidates: List<String>, metrics: TitleMetrics) {
    if (candidates.isEmpty()) return
    val style = GuguTheme.type.caption.copy(shadow = playerTextShadow())
    val textStyle = style.copy(fontSize = remSp(metrics.subRem), fontWeight = FontWeight.SemiBold)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val avail = constraints.maxWidth
        val chosen = candidates.firstOrNull { c ->
            measurer.measure(androidx.compose.ui.text.AnnotatedString(c), textStyle, maxLines = 1).size.width <= avail
        } ?: candidates.last()
        Text(chosen, Modifier.testTag("player-version"), color = Color.White.copy(alpha = 0.7f), weight = FontWeight.SemiBold, size = remSp(metrics.subRem), maxLines = 1, style = style)
    }
}






@Composable
internal fun tvSubtitleCandidates(snap: PlayerSnapshot, engine: String? = null): List<String> {
    val queue = LocalPlayQueue.current?.takeIf { it.meaningful }
    val base = snap.subtitle
    val q = queue?.label.orEmpty()
    val e = engine.orEmpty()
    return listOf(
        listOf(base, e, q).filter { it.isNotEmpty() }.joinToString(" · "),
        listOf(base, q).filter { it.isNotEmpty() }.joinToString(" · "),
        base,
    ).filter { it.isNotEmpty() }.distinct()
}


@Composable
internal fun tvSubtitleLine(snap: PlayerSnapshot, engine: String? = null): String = tvSubtitleCandidates(snap, engine).firstOrNull().orEmpty()







@Composable
internal fun PlayerTitleLine(snap: PlayerSnapshot, metrics: TitleMetrics = PhoneTitleMetrics, modifier: Modifier = Modifier) {
    val ctx = rememberUrlContext()
    val item = snap.item
    val url = remember(ctx, item?.id, item?.imageTags, item?.parentLogoImageTag) {
        if (ctx == null || item == null) null else itemImageUrl(ctx, item, ImageKind.Logo, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Logo))
    }

    val noLogo = LocalPlayerPreview.current?.noLogo == true
    val embyLogo = rememberImage(if (noLogo) null else url)

    val tmdbLogo = if (url == null || noLogo) rememberTmdbLogo(item) else null
    val bitmap = embyLogo ?: tmdbLogo
    val alpha by animateFloatAsState(if (bitmap != null) 1f else 0f, tween(160), label = "logo")


    Box(modifier) {
        Box(Modifier.height(metrics.lineH).widthIn(max = metrics.logoW).testTag("player-logo"), contentAlignment = Alignment.CenterStart) {

            Text(
                itemHeadline(snap).ifEmpty { "正在加载…" },
                Modifier.testTag("player-logo-title").graphicsLayer { this.alpha = 1f - alpha },
                color = Color.White,
                weight = FontWeight.Bold,
                size = remSp(metrics.titleRem),
                maxLines = 1,
                style = GuguTheme.type.title.copy(shadow = playerTextShadow()),
            )
            if (bitmap != null) {
                Image(
                    bitmap,
                    contentDescription = null,
                    modifier = Modifier.heightIn(max = metrics.logoH).widthIn(max = metrics.logoW).graphicsLayer { this.alpha = alpha }
                        .testTag("player-logo-image"),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                )
            }
        }
    }
}


internal fun itemHeadline(snap: PlayerSnapshot): String {
    val item = snap.item
    val series = item?.seriesName?.takeIf { it.isNotBlank() }
    if (series != null) return series
    return item?.name?.takeIf { it.isNotBlank() } ?: snap.title
}






internal fun versionLine(snap: PlayerSnapshot): String {
    val selected = snap.versions.firstOrNull { it.id == snap.sourceId } ?: snap.versions.firstOrNull()
    val video = (selected ?: snap.resolved?.mediaSource)?.mediaStreams?.firstOrNull { it.type == "Video" }
    return listOf(resolutionLabel(video?.width, video?.height), videoCodecLabel(video?.codec))
        .filter { it.isNotEmpty() }
        .joinToString(" · ")
}










@Composable
private fun PhoneOptionsRow(
    snap: PlayerSnapshot,
    danmakuOn: Boolean,
    actions: PlayerActions,
    panels: PanelState,
    platform: PlayerPlatform,
    slots: PlayerSlots,
    speed: String?,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val gap = with(density) { PhoneControlGap.roundToPx() }
    val lineGap = with(density) { PhoneLineGap.roundToPx() }
    val policy = remember(gap, lineGap) { OptionsRowPolicy(gap, lineGap) }
    Layout(
        content = { PhoneOptionsControls(snap, danmakuOn, actions, panels, platform, slots, speed) },
        modifier = modifier.testTag("player-options"),
        measurePolicy = policy,
    )
}


@Composable
private fun PhoneOptionsControls(
    snap: PlayerSnapshot,
    danmakuOn: Boolean,
    actions: PlayerActions,
    panels: PanelState,
    platform: PlayerPlatform,
    slots: PlayerSlots,
    speed: String?,
) {


    PlayerIconButton(
        if (danmakuOn) "弹幕（长按关闭）" else "弹幕（长按开启）",
        { panels.show(PanelId.Danmaku) },
        Modifier.testTag("player-danmaku").sceneAnchor(panels.anchor(PanelId.Danmaku)),
        toggled = danmakuOn, size = PhoneGlassH, glass = true, onLongClick = actions::toggleDanmaku,
    ) { DanmakuButtonGlyph(danmakuOn, slots.danmakuWarns?.invoke() == true) }

    PlayerTextButton(
        "清晰度与转码", qualityLabel(snap), { panels.show(PanelId.Quality) }, Modifier.testTag("player-quality").sceneAnchor(panels.anchor(PanelId.Quality)),
        size = PhoneGlassH, glass = true,
    )

    PlayerIconButton("设置", { panels.show(PanelId.More) }, Modifier.testTag("player-more").sceneAnchor(panels.anchor(PanelId.More)), size = PhoneGlassH, glass = true) {
        PIcon(GuguIcon.Settings)
    }

    FavoriteButton(snap.favorite, snap.favoriteBusy, actions::toggleFavorite, Modifier.testTag("player-favorite"), size = PhoneGlassH, glass = true)
}






private class OptionsRowPolicy(private val gap: Int, private val lineGap: Int) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {

        val places = measurables.map { it.measure(Constraints()) }
        val natural = places.sumOf { it.width } + gap * (places.size - 1).coerceAtLeast(0)
        val oneLine = !constraints.hasBoundedWidth || natural <= constraints.maxWidth
        val width = (if (oneLine) natural else constraints.maxWidth).coerceIn(constraints.minWidth, constraints.maxWidth)
        val lines = if (oneLine) listOf(places.indices.toList()) else breakLines(places.map { it.width }, width)
        val lineH = places.maxOfOrNull { it.height } ?: 0
        val height = (lineH * lines.size + lineGap * (lines.size - 1).coerceAtLeast(0))
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        return layout(width, height) {
            lines.forEachIndexed { i, line ->
                val lineW = line.sumOf { places[it].width } + gap * (line.size - 1).coerceAtLeast(0)
                var x = width - lineW
                val y = i * (lineH + lineGap)
                for (j in line) {
                    places[j].place(x, y + (lineH - places[j].height) / 2)
                    x += places[j].width + gap
                }
            }
        }
    }


    private fun breakLines(widths: List<Int>, maxWidth: Int): List<List<Int>> {
        val lines = mutableListOf<List<Int>>()
        var line = mutableListOf<Int>()
        var used = 0
        for (i in widths.indices) {
            val add = if (line.isEmpty()) widths[i] else widths[i] + gap
            if (line.isNotEmpty() && used + add > maxWidth) {
                lines += line
                line = mutableListOf(i)
                used = widths[i]
            } else {
                line += i
                used += add
            }
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }


    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.sumOf { it.maxIntrinsicWidth(height) } + gap * (measurables.size - 1).coerceAtLeast(0)

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        maxIntrinsicWidth(measurables, height)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.maxOfOrNull { it.maxIntrinsicHeight(width) } ?: 0

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0
}


internal fun qualityLabel(snap: PlayerSnapshot): String {
    if (snap.maxBitrateMbps > 0) {
        val video = snap.resolved?.mediaSource?.mediaStreams?.firstOrNull { it.type == "Video" }
        return resolutionLabel(video?.width, video?.height).ifEmpty { "${snap.maxBitrateMbps.toInt()} Mbps" }
    }
    return "Auto"
}


internal fun versionLabel(snap: PlayerSnapshot): String {
    val selected = snap.versions.firstOrNull { it.id == snap.sourceId } ?: snap.versions.firstOrNull()
    val name = selected?.name?.takeIf { it.isNotBlank() }
    if (name != null) return name
    val video = (selected ?: snap.resolved?.mediaSource)?.mediaStreams?.firstOrNull { it.type == "Video" }
    val res = resolutionLabel(video?.width, video?.height)
    if (res.isNotEmpty()) return res
    return when (snap.mode) {
        PlaybackMode.Direct -> "直连"
        PlaybackMode.Remux -> "转封装"
        PlaybackMode.Transcode -> "转码"
        null -> "线路"
    }
}














@Composable
internal fun PhoneSideControls(
    locked: Boolean,
    canRotate: Boolean,
    onLock: () -> Unit,
    onUnlock: () -> Unit,
    onRotate: () -> Unit,
    modifier: Modifier = Modifier,
    bandTop: Dp = 0.dp,
    bandBottom: Dp? = null,
) {
    val d = GuguTheme.dimens
    BoxWithConstraints(modifier.fillMaxSize()) {
        val top = bandTop.coerceIn(0.dp, maxHeight)
        val bottom = (bandBottom ?: maxHeight).coerceIn(top, maxHeight)
        val band = bottom - top
        val room = PhoneGlassH + SideControlsGap * 2
        val y = if (band >= room) top + (band - PhoneGlassH) / 2 else top + SideControlsGap
        PlayerIconButton(
            if (locked) "解锁屏幕" else "锁定屏幕", if (locked) onUnlock else onLock,
            Modifier.align(Alignment.TopStart).padding(start = d.safeX + PhoneEdge).offset(y = y)
                .testTag(if (locked) "player-unlock" else "player-lock"),
            size = PhoneGlassH, glass = true,
        ) {
            if (locked) GlyphIcon(PlayerGlyph.Unlock, Color.White, playerIconSize() * 0.9f, strokeWidth = 2.1f)
            else PIcon(GuguIcon.Lock)
        }
        if (canRotate && !locked) {
            PlayerIconButton(
                "旋转屏幕", onRotate,
                Modifier.align(Alignment.TopEnd).padding(end = d.safeX + PhoneEdge).offset(y = y).testTag("player-rotate"),
                size = PhoneGlassH, glass = true,
            ) { PIcon(GuguIcon.RotateCw) }
        }
    }
}



internal val SideControlsGap: Dp = 8.dp






internal fun nextCardEndPadding(safeX: Dp): Dp = safeX + PhoneEdge + PhoneGlassH + 8.dp













@Composable
internal fun PhoneInfoBlock(snap: PlayerSnapshot, modifier: Modifier = Modifier, showTech: Boolean = true) {
    val item = snap.item
    val series = item?.seriesName?.takeIf { it.isNotBlank() } ?: snap.title
    val episode = listOf(if (item != null) PlayerFormat.episodeLabel(item) else "", item?.name?.takeIf { it.isNotBlank() } ?: snap.subtitle)
        .filter { it.isNotEmpty() }.joinToString(" ")
    val queue = LocalPlayQueue.current?.takeIf { it.meaningful }
    val shadow = InfoTextShadow()
    Column(modifier.testTag("player-info"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val head = listOfNotNull(series.takeIf { it.isNotEmpty() }, queue?.label?.takeIf { it.isNotEmpty() }).joinToString(" · ")
        if (head.isNotEmpty()) {
            Text(head, Modifier.testTag("player-title"), style = GuguTheme.type.caption.copy(shadow = shadow), color = InfoText, maxLines = 1)
        }
        Text(
            episode.ifEmpty { snap.subtitle }, Modifier.testTag("player-episode"), style = GuguTheme.type.body.copy(shadow = shadow),
            color = Color.White, weight = FontWeight.Bold, size = remSp(1.35f), maxLines = 1,
        )
        val tech = playerTechLine(snap)
        if (showTech && tech.isNotEmpty()) {
            Text(tech, Modifier.testTag("player-tech"), style = GuguTheme.type.caption.copy(shadow = shadow), color = InfoText, maxLines = 1)
        }
    }
}


@Composable
private fun InfoTextShadow(): Shadow = playerTextShadow()


private val InfoText = Color.White.copy(alpha = 0.7f)





internal fun playerTechLine(snap: PlayerSnapshot): String {
    val source = snap.resolved?.mediaSource
    val video = source?.mediaStreams?.firstOrNull { it.type == "Video" }
    val engine = when (snap.engineId?.id) {
        null -> null
        "mpv" -> "MPV"
        "exoplayer" -> "ExoPlayer"
        "vlc" -> "libVLC"
        "web" -> "网页"
        else -> snap.engineId.id.uppercase()
    }
    val fps = video?.realFrameRate ?: video?.averageFrameRate
    return listOfNotNull(
        engine,
        source?.container?.uppercase()?.takeIf { it.isNotBlank() },
        formatBitrate(video?.bitRate ?: source?.bitrate).takeIf { it.isNotEmpty() },
        fps?.takeIf { it > 0 }?.let { "${round2(it)} fps" },
    ).joinToString("  ")
}


internal fun round2(v: Double): String {
    val scaled = kotlin.math.round(v * 100).toLong()
    return "${scaled / 100}.${(scaled % 100).toString().padStart(2, '0')}"
}


@Composable
internal fun PlayerClock(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(26.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(PlayerColors.Card)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, weight = FontWeight.SemiBold, style = GuguTheme.type.caption.copy(fontFeatureSettings = "tnum"), maxLines = 1)
    }
}








@Composable
internal fun PhoneProgressRow(controller: PlayController, snap: PlayerSnapshot, stepMs: Double, ui: PlayerUi, slots: PlayerSlots, modifier: Modifier = Modifier) {
    val clock by controller.clock.collectAsState()
    val pos = rememberUpdatedState(clock.positionMs)
    val dur = clock.durationMs.takeIf { it > 0 } ?: snap.resolved?.durationMs?.toDouble() ?: 0.0
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SeekRailSlot { PlayerClock(PlayerFormat.formatClock(clock.positionMs), Modifier.widthIn(min = SeekTimeMinWidth).testTag("player-time")) }
        PlayerSeekBar(
            position = pos,
            durationMs = dur,
            bufferedMs = clock.bufferedMs,
            chapters = snap.markers.chapters,
            stepMs = stepMs,
            enabled = snap.phase == PlayPhase.Ready,

            onScrubbing = {
                ui.scrubbing = it
                controller.setScrubbing(it)
            },
            onScrubMove = { ms -> controller.scrubTo(ms) },
            onCommit = { ms -> controller.seekTo(ms) },
            modifier = Modifier.weight(1f),
            heat = slots.heatStrip,
            heatQuery = slots.heatQuery,
            chapterThumb = rememberChapterThumb(snap.itemId),
        )
        SeekRailSlot { PlayerClock(PlayerFormat.formatClock(dur), Modifier.widthIn(min = SeekTimeMinWidth).testTag("player-duration")) }
    }
}





@Composable
internal fun PhoneTransport(actions: PlayerActions, snap: PlayerSnapshot, modifier: Modifier = Modifier) {
    val queue = LocalPlayQueue.current
    val qPrev = queue != null && queue.meaningful && queue.hasPrev
    val qNext = queue != null && queue.meaningful && queue.hasNext
    Row(modifier.testTag("player-transport"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PlayerIconButton(
            if (snap.prev == null && qPrev) "上一项" else "上一集", { actions.run(PlayerKeyCommand.Prev) },
            Modifier.testTag("player-prev"), enabled = snap.prev != null || qPrev, size = PhoneGlassH, glass = true,
        ) { PIcon(GuguIcon.SkipBack) }
        PlayerIconButton(
            if (snap.paused) "播放" else "暂停",
            { actions.run(PlayerKeyCommand.PlayPause) },
            Modifier.testTag("player-play"),
            size = PhonePlayH,
            glass = true,
        ) { PIcon(if (snap.paused) GuguIcon.Play else GuguIcon.Pause, filled = true) }
        PlayerIconButton(
            if (snap.next == null && qNext) "下一项" else "下一集", { actions.run(PlayerKeyCommand.Next) },
            Modifier.testTag("player-next"), enabled = snap.next != null || qNext, size = PhoneGlassH, glass = true,
        ) { PIcon(GuguIcon.SkipForward) }
    }
}





@Composable
internal fun PhoneTray(snap: PlayerSnapshot, actions: PlayerActions, panels: PanelState, modifier: Modifier = Modifier) {
    Row(
        modifier.testTag("player-tray"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (snap.episodes.size > 1 || snap.markers.chapters.isNotEmpty()) {
            PlayerIconButton("选集", { panels.show(PanelId.Episodes) }, Modifier.testTag("player-episodes").sceneAnchor(panels.anchor(PanelId.Episodes)), size = PhoneGlassH, glass = true) {
                PIcon(GuguIcon.ListVideo)
            }
        }
        PlayerIconButton("音频", { panels.show(PanelId.Audio) }, Modifier.testTag("player-audio").sceneAnchor(panels.anchor(PanelId.Audio)), enabled = snap.phase == PlayPhase.Ready, size = PhoneGlassH, glass = true) {
            PIcon(GuguIcon.AudioLines)
        }
        PlayerIconButton("字幕", { panels.show(PanelId.Subtitles) }, Modifier.testTag("player-subtitles").sceneAnchor(panels.anchor(PanelId.Subtitles)), enabled = snap.phase == PlayPhase.Ready, size = PhoneGlassH, glass = true) {
            PIcon(GuguIcon.Captions)
        }
        PlayerIconButton(
            "倍速 ${PlayerFormat.rateLabel(snap.rate)}", { panels.show(PanelId.Speed) },
            Modifier.testTag("player-speed").sceneAnchor(panels.anchor(PanelId.Speed)), size = PhoneGlassH, glass = true,
        ) {
            if (kotlin.math.abs(snap.rate - 1.0) < 0.01) PIcon(GuguIcon.Gauge)
            else Text(PlayerFormat.rateLabel(snap.rate), color = Color.White, weight = FontWeight.Bold, size = remSp(0.72f), maxLines = 1)
        }
    }
}









@Composable
internal fun PhoneBottomBar(
    controller: PlayController,
    snap: PlayerSnapshot,
    actions: PlayerActions,
    ui: PlayerUi,
    panels: PanelState,
    stepMs: Double,
    slots: PlayerSlots,
    modifier: Modifier = Modifier,
    showTech: Boolean = true,
    showInfo: Boolean = true,
    onInfoTop: (Float) -> Unit = {},
) {
    val d = GuguTheme.dimens
    val bottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(modifier.fillMaxWidth().padding(bottom = bottom + 12.dp)) {
        val narrow = maxWidth < 720.dp
        val side = d.safeX + PhoneEdge
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {


            if (showInfo) {
                Box(Modifier.fillMaxWidth().padding(horizontal = side).onGloballyPositioned { onInfoTop(it.positionInRoot().y) }) {
                    PhoneInfoBlock(snap, showTech = showTech)
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = side)) { PhoneProgressRow(controller, snap, stepMs, ui, slots) }
            if (narrow) {
                Box(Modifier.fillMaxWidth().padding(horizontal = side)) { PhoneTransport(actions, snap) }
                Row(Modifier.fillMaxWidth().padding(horizontal = side), horizontalArrangement = Arrangement.End) { PhoneTray(snap, actions, panels) }
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = side), verticalAlignment = Alignment.CenterVertically) {
                    PhoneTransport(actions, snap)
                    Spacer(Modifier.weight(1f))
                    PhoneTray(snap, actions, panels)
                }
            }
        }
    }
}
