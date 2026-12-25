package com.gugugaga.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.data.rememberQuery
import com.gugugaga.app.model.castRoleLabel
import com.gugugaga.app.model.chapterTitle
import com.gugugaga.app.model.KIND_LABEL
import com.gugugaga.app.model.MAX_STILLS
import com.gugugaga.app.model.PlaySelection
import com.gugugaga.app.model.Still
import com.gugugaga.app.model.buildStills
import com.gugugaga.app.model.DeskRow
import com.gugugaga.app.model.deskCardWidth
import com.gugugaga.app.model.cardTexts
import com.gugugaga.app.model.clockLabel
import com.gugugaga.app.model.counterText
import com.gugugaga.app.model.dataLinks
import com.gugugaga.app.model.jsToFixed
import com.gugugaga.app.model.mergeStills
import com.gugugaga.app.model.needsTmdbStills
import com.gugugaga.app.model.orderPeople
import com.gugugaga.app.model.playRoute
import com.gugugaga.app.model.preloadOrder
import com.gugugaga.app.model.stepIndex
import com.gugugaga.app.model.swipeCloses
import com.gugugaga.app.model.swipeStep
import com.gugugaga.app.model.tmdbStills
import com.gugugaga.app.model.tmdbTarget
import com.gugugaga.app.model.yearOf
import com.gugugaga.app.nav.BrowseKind
import com.gugugaga.app.nav.Paths
import com.gugugaga.app.nav.Route
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.BaseItemPerson
import com.gugugaga.core.ImageKind
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.audioCodecLabel
import com.gugugaga.core.audioStreams
import com.gugugaga.core.buildImageUrl
import com.gugugaga.core.channelLabel
import com.gugugaga.core.chapterImageUrl
import com.gugugaga.core.describeAudioTrack
import com.gugugaga.core.describeSubtitleStream
import com.gugugaga.core.extractSkipMarkers
import com.gugugaga.core.formatBitrate
import com.gugugaga.core.formatFileSize
import com.gugugaga.core.hdrLabel
import com.gugugaga.core.resolutionLabel
import com.gugugaga.core.subtitleStreams
import com.gugugaga.core.videoCodecLabel
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.Badge
import com.gugugaga.ds.components.BadgeTone
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.GlassCircleButton
import com.gugugaga.ds.components.OnArtPill
import com.gugugaga.ds.components.Rail
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ThumbCard
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.glass.SceneOverlay
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode
import kotlin.time.TimeSource



private val Pill = RoundedCornerShape(percent = 50)




@Composable
fun CastRail(people: List<BaseItemPerson>) {
    val list = remember(people) { orderPeople(people) }
    if (list.isEmpty()) return
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val client = rememberClient() ?: return
    Rail("演员", Modifier.padding(top = d.space5).testTag("detail-cast")) {
        items(list, key = { "${it.id}|${it.type}|${it.role}" }) { p ->
            CastCard(p, client.personImage(p, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Person)), castRoleLabel(p.role, p.type)) { g.nav.navigate(Route.Item(p.id)) }
        }
    }
}

@Composable
private fun CastCard(person: BaseItemPerson, url: String?, role: String?, onOpen: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val image = rememberImage(url)
    val press = rememberPressState(PressKind.Card)
    val size = d.r(7.5f)
    Column(
        Modifier.width(size).pressable(press, label = if (role != null) "${person.name}，$role" else person.name, onClick = onOpen),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d.r(0.4f)),
    ) {
        Box(Modifier.size(size).focusRing(press, CircleShape, lift = 0.67f).pressGraphics(press).clip(CircleShape).background(c.bg2).pressHighlight(press, CircleShape)) {
            ArtImage(image, person.name, Modifier.fillMaxSize())
        }
        Text(person.name, weight = FontWeight.SemiBold, maxLines = 1, style = GuguTheme.type.caption)
        if (role != null) Text(role, style = GuguTheme.type.caption, color = c.textDim, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}




@Composable
fun ChaptersRail(item: BaseItemDto, selection: PlaySelection) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val ctx = rememberUrlContext() ?: return
    val chapters = remember(item.chapters, item.runTimeTicks) { extractSkipMarkers(item.chapters, item.runTimeTicks).chapters }
    if (chapters.isEmpty()) return
    val art = remember(item, ctx) { com.gugugaga.app.media.landscapeUrls(ctx, item, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Still)) }
    Rail("章节", Modifier.padding(top = d.space5).testTag("detail-chapters")) {
        items(chapters, key = { it.sourceIndex }) { ch ->

            val urls = remember(ch, art) { listOfNotNull(ch.imageTag?.let { chapterImageUrl(ctx, item.id, ch.sourceIndex, it, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Still)) }) + art }
            val image = rememberImage(urls)
            ThumbCard(chapterTitle(ch.name), image, width = d.r(15f), label = clockLabel(ch.startMs), onClick = { g.playback.play(playRoute(item.id, selection, ch.startMs)) })
        }
    }
}


@Composable
fun ExtrasRail(item: BaseItemDto) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val session = rememberSession()
    val wanted = (item.specialFeatureCount ?: 0) > 0
    val extras = rememberQuery(if (wanted && session != null) "extras|${session.identity}|${item.id}" else null, staleMs = 5 * 60_000L) { session!!.client.getSpecialFeatures(item.id) }
    val list = extras.data
    if (!wanted || list.isNullOrEmpty()) return
    Rail("特辑", Modifier.padding(top = d.space5).testTag("detail-extras")) {
        items(list, key = { it.id }) { e -> ThumbOf(e, { g.playback.play(playRoute(e.id, PlaySelection())) }, width = d.r(15f)) }
    }
}


@Composable
fun SimilarRail(item: BaseItemDto) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val session = rememberSession() ?: return
    val similar = rememberQuery("similar|${session.identity}|${item.id}", staleMs = 5 * 60_000L) { session.client.getSimilar(item.id, limit = 16).items.also { g.queries.noteItems(it) } }
    val list = similar.data
    if (list.isNullOrEmpty()) return
    Rail("相似推荐", Modifier.padding(top = d.space5).testTag("detail-similar")) {
        items(list, key = { it.id }) { s -> SimilarCard(s) { g.nav.navigate(Route.Item(s.id)) } }
    }
}

@Composable
private fun SimilarCard(item: BaseItemDto, onOpen: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val ctx = rememberUrlContext()
    val image = rememberImage(ctx?.let { com.gugugaga.core.itemImageUrl(it, item, ImageKind.Poster, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.CardPoster)) })
    val (title, subtitle) = cardTexts(item)
    val sub = listOfNotNull(subtitle, item.type?.let { KIND_LABEL[it] }).joinToString(" · ")
    val score = item.communityRating?.takeIf { it > 0 }?.let { jsToFixed(it, 1) }
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(d.radiusSm)
    val w = if (d.isPhone) d.r(5f) else d.r(7.5f)
    Column(Modifier.width(w).pressable(press, label = if (sub.isNotEmpty()) "$title，$sub" else title, onClick = onOpen), verticalArrangement = Arrangement.spacedBy(d.r(0.35f))) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).focusRing(press, shape, lift = 0.67f).pressGraphics(press).clip(shape).background(c.bg2).pressHighlight(press, shape)) {
            ArtImage(image, title, Modifier.fillMaxSize())
            if (score != null) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(4f).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))))
                Text(score, Modifier.align(Alignment.BottomStart).padding(start = d.r(0.4f), bottom = d.r(0.3f)), color = Color.White, weight = FontWeight.Bold, size = remSp(0.75f), style = GuguTheme.type.label)
            }
        }
        Text(title, weight = FontWeight.SemiBold, maxLines = 1, style = GuguTheme.type.caption)
        if (sub.isNotEmpty()) Text(sub, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
    }
}




@Composable
fun rememberStills(item: BaseItemDto, episodes: List<BaseItemDto>? = null): List<Still> {
    val ctx = rememberUrlContext() ?: return emptyList()
    val own = remember(item, episodes, ctx) { buildStills(item, episodes, { id, type, tag, index, w -> buildImageUrl(ctx, id, type, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Still).copy(tag = tag, index = index, maxWidth = w)) }) }


    val g = LocalGraph.current
    val target = remember(item.id, item.providerIds) { tmdbTarget(item) }
    val needs = remember(own) { needsTmdbStills(own) }
    val extra by produceState(emptyList<Still>(), item.id, target, needs) {
        value = emptyList()
        val t = target
        if (t == null || !needs) return@produceState
        value = tmdbStills(g.danmaku.tmdbBackdrops(t.kind, t.id))
    }
    return remember(own, extra) { if (extra.isEmpty()) own else mergeStills(own, extra, MAX_STILLS) }
}


val LocalAutoOpenStill = androidx.compose.runtime.compositionLocalOf<Int?> { null }




@Composable
fun StillsRail(stills: List<Still>, title: String = "剧照") {
    if (stills.isEmpty()) return
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val auto = LocalAutoOpenStill.current
    var open by remember { mutableStateOf<Int?>(auto) }
    Rail(title, Modifier.padding(top = d.space5).testTag("detail-stills"), subtitle = "${stills.size} 张") {
        items(stills, key = { it.key }) { s -> StillThumb(s) { open = stills.indexOf(s) } }
    }
    val o = open
    if (o != null) {

        val page = LocalPageGuard.current
        Lightbox(stills, o.coerceIn(0, stills.size - 1), { open = it }, { open = null }, { id -> page.guard { open = null; g.nav.navigate(Route.Item(id)) } })
    }
}

@Composable
private fun StillThumb(still: Still, onOpen: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val image = rememberImage(still.thumb)
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(d.radiusMd)

    val width = if (d.mode == UiMode.Desktop) deskCardWidth(DeskRow.Wide, windowDp().width.value.toDouble()).dp else d.r(21f)
    Box(
        Modifier.width(width).aspectRatio(16f / 9f).testTag("still-${still.key}")
            .pressable(press, label = if (still.caption != null) "查看剧照：${still.caption}" else "查看剧照", onClick = onOpen)
            .focusRing(press, shape, lift = 0.67f).pressGraphics(press).clip(shape).background(c.bg2).pressHighlight(press, shape),
    ) {
        ArtImage(image, still.caption ?: "", Modifier.fillMaxSize())
        if (still.caption != null) OnArtPill(still.caption, Modifier.align(Alignment.BottomStart).padding(d.r(0.5f)), small = true)
    }
}






@Composable
fun Lightbox(stills: List<Still>, index: Int, onIndexChange: (Int) -> Unit, onClose: () -> Unit, onOpenEpisode: (String) -> Unit) {
    val d = GuguTheme.dimens
    val still = stills[index]
    val big = rememberImage(still.src)
    val small = rememberImage(still.thumb)

    val loader = LocalGraph.current.images
    LaunchedEffect(index, stills.size) { for (i in preloadOrder(index, stills.size)) runCatching { loader.load(stills[i].src) } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    var width by remember { mutableStateOf(1) }
    SceneOverlay {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.94f)).testTag("lightbox").onSizeChanged { width = it.width }
                .focusRequester(focus).focusable()
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyUp) return@onKeyEvent false
                    when (e.key) {
                        Key.Escape, Key.Back -> { onClose(); true }
                        Key.DirectionLeft -> { onIndexChange(stepIndex(index, -1, stills.size)); true }
                        Key.DirectionRight -> { onIndexChange(stepIndex(index, 1, stills.size)); true }

                        Key.MoveHome -> { onIndexChange(0); true }
                        Key.MoveEnd -> { onIndexChange(stills.size - 1); true }
                        else -> false
                    }
                }
                .pointerInput(index) {
                    var dx = 0f
                    var dy = 0f
                    var t0 = TimeSource.Monotonic.markNow()
                    detectDragGestures(
                        onDragStart = { dx = 0f; dy = 0f; t0 = TimeSource.Monotonic.markNow() },
                        onDrag = { change, amount -> change.consume(); dx += amount.x; dy += amount.y },
                        onDragEnd = {
                            val dt = t0.elapsedNow().inWholeMilliseconds.toDouble()
                            if (swipeCloses(dx.toDouble(), dy.toDouble(), dt)) onClose()
                            else {
                                val step = swipeStep(dx.toDouble(), dy.toDouble(), dt, width.toDouble())
                                if (step != 0) onIndexChange(stepIndex(index, step, stills.size))
                            }
                        },
                    )
                },
        ) {
            val shown = big ?: small
            if (shown != null) Image(shown, still.caption, Modifier.fillMaxSize().padding(horizontal = if (d.isPhone) 0.dp else d.r(5f), vertical = d.r(4f)), contentScale = ContentScale.Fit)
            val closeTop = if (d.isPhone || d.isTv) d.safeY + d.space3 else DESKTOP_BAR_H + d.space3
            GlassCircleButton(GuguIcon.X, "关闭", onClose, Modifier.align(Alignment.TopStart).padding(start = d.pagePad + d.safeX, top = closeTop).testTag("lightbox-close"), size = if (d.isTv) 64.dp else 40.dp)
            Text(counterText(index, stills.size), Modifier.align(Alignment.TopEnd).padding(end = d.pagePad + d.safeX, top = closeTop + (if (d.isPhone || d.isTv) d.space2 else 8.dp)).testTag("lightbox-counter"), color = Color.White, weight = FontWeight.Bold, maxLines = 1)
            if (stills.size > 1 && !d.isPhone) {
                GlassCircleButton(GuguIcon.ChevronLeft, "上一张", { onIndexChange(stepIndex(index, -1, stills.size)) }, Modifier.align(Alignment.CenterStart).padding(start = d.pagePad + d.safeX).testTag("lightbox-prev"), size = if (d.isTv) 64.dp else 44.dp)
                GlassCircleButton(GuguIcon.ChevronRight, "下一张", { onIndexChange(stepIndex(index, 1, stills.size)) }, Modifier.align(Alignment.CenterEnd).padding(end = d.pagePad + d.safeX).testTag("lightbox-next"), size = if (d.isTv) 64.dp else 44.dp)
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = d.space5), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d.space2)) {
                if (still.caption != null) Text(still.caption, color = Color.White.copy(alpha = 0.9f), maxLines = 1)
                val ep = still.episodeId
                if (ep != null) com.gugugaga.ds.components.GlassButton("打开这一集", { onOpenEpisode(ep) }, size = ButtonSize.Sm)
            }
        }
    }
}




@Composable
fun LinkPill(text: String, onClick: () -> Unit, icon: GuguIcon? = null, tag: String? = null) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    Row(
        Modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier).focusRing(press, Pill).pressGraphics(press).clip(Pill).background(c.fill1, Pill).border(1.dp, c.border, Pill)
            .pressHighlight(press, Pill).pressable(press, label = text, onClick = onClick).padding(horizontal = d.r(0.85f), vertical = d.r(0.4f)),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.35f)),
    ) {
        Text(text, style = GuguTheme.type.caption, weight = FontWeight.SemiBold, maxLines = 1)
        if (icon != null) Icon(icon, c.textDim, d.r(0.9f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PillRow(label: String, content: @Composable () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(d.space4)) {
        Text(label, Modifier.width(d.r(5.5f)).padding(top = d.r(0.4f)), color = c.textDim, style = GuguTheme.type.caption, weight = FontWeight.SemiBold)
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) { content() }
    }
}





@Composable
fun InfoBlock(item: BaseItemDto) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val episodic = item.type == "Episode" || item.type == "Season"
    val year = if (episodic) null else yearOf(item)
    val directors = item.people.filter { it.type == "Director" }
    val writers = item.people.filter { it.type == "Writer" }
    val links = remember(item) { dataLinks(item) }
    val genres = item.genres
    val has = genres.size + links.size + item.tags.size + item.studios.size + directors.size + writers.size > 0 || year != null
    if (!has) return
    Column(Modifier.padding(horizontal = d.pagePad + d.safeX).padding(top = d.space6).testTag("detail-info"), verticalArrangement = Arrangement.spacedBy(d.space3)) {
        Text("其他信息", style = GuguTheme.type.title, weight = FontWeight.Bold)
        if (genres.isNotEmpty()) PillRow("类型") { for (n in genres) LinkPill(n, { g.nav.navigate(Route.Browse(BrowseKind.Genre, n)) }) }
        if (links.isNotEmpty()) PillRow("数据链接") {
            for (l in links) LinkPill(l.label, {

                g.deps.copyText?.invoke(l.url)
                g.toasts.show("链接已复制", l.url, ToastTone.Info)
            }, icon = GuguIcon.ExternalLink)
        }
        if (directors.isNotEmpty()) PillRow("导演") { for (p in directors) LinkPill(p.name, { g.nav.navigate(Route.Browse(BrowseKind.Person, p.id)) }) }
        if (writers.isNotEmpty()) PillRow("编剧") { for (p in writers) LinkPill(p.name, { g.nav.navigate(Route.Browse(BrowseKind.Person, p.id)) }) }
        if (year != null) PillRow("年份") { LinkPill(year.toString(), { g.nav.navigate(Route.Browse(BrowseKind.Year, year.toString())) }) }
        if (item.studios.isNotEmpty()) PillRow("工作室") { for (s in item.studios) LinkPill(s.name, { g.nav.navigate(Route.Browse(BrowseKind.Studio, s.id)) }) }
        if (item.tags.isNotEmpty()) PillRow("标签") { for (t in item.tags) LinkPill("#$t", { g.nav.navigate(Route.Browse(BrowseKind.Tag, t)) }) }
    }
}

@Composable
private fun KvRow(k: String, v: String?) {
    if (v.isNullOrEmpty()) return
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(d.space4)) {
        Text(k, Modifier.width(d.r(5.5f)), color = c.textDim, style = GuguTheme.type.caption)
        Text(v, Modifier.weight(1f), style = GuguTheme.type.caption)
    }
}


@Composable
fun MediaInfoPanel(source: MediaSourceInfo?) {
    if (source == null) return
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    var open by remember { mutableStateOf(false) }
    val streams = source.mediaStreams
    val video = streams.filter { it.type == "Video" }
    val audio = audioStreams(streams)
    val subs = subtitleStreams(streams)
    val strm = com.gugugaga.app.model.isStrmSource(source)
    val press = rememberPressState(PressKind.Button)
    Column(Modifier.padding(horizontal = d.pagePad + d.safeX).padding(top = d.space6).testTag("detail-mediainfo"), verticalArrangement = Arrangement.spacedBy(d.space3)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("媒体信息", style = GuguTheme.type.title, weight = FontWeight.Bold)
            Row(
                Modifier.pressable(press, label = if (open) "收起媒体信息" else "展开媒体信息") { open = !open }.padding(d.space1), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(d.r(0.25f)),
            ) {
                Text(if (open) "收起" else "展开", color = c.textDim, weight = FontWeight.SemiBold)
                Icon(if (open) GuguIcon.ChevronUp else GuguIcon.ChevronDown, c.textDim, d.r(1f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(d.space3), verticalAlignment = Alignment.CenterVertically) {
            Text(listOf(source.container?.uppercase(), formatFileSize(source.size), formatBitrate(source.bitrate)).filter { !it.isNullOrEmpty() }.joinToString(" · ").ifEmpty { "—" }, color = c.textDim)
            if (strm) Badge("STRM / 远程源", tone = BadgeTone.Brand, small = true)
        }
        if (open) {
            Column(verticalArrangement = Arrangement.spacedBy(d.space4)) {
                SubHead("文件")
                KvRow("名称", source.name)
                KvRow("容器", source.container)
                KvRow("协议", source.protocol)
                KvRow("大小", formatFileSize(source.size))
                KvRow("总码率", formatBitrate(source.bitrate))
                KvRow("路径", source.path)
                if (strm) KvRow("类型", "STRM 流（可启用加速器）")
                for (s in video) {
                    SubHead("视频${if (video.size > 1) " #${s.index}" else ""}")
                    KvRow("编码", listOf(videoCodecLabel(s.codec), s.profile ?: "", s.level?.let { "L${com.gugugaga.core.jsNumberToString(it)}" } ?: "").filter { it.isNotEmpty() }.joinToString(" · "))
                    KvRow("分辨率", if (s.width != null && s.height != null) "${s.width}×${s.height} (${resolutionLabel(s.width, s.height)})" else null)
                    (s.averageFrameRate ?: s.realFrameRate)?.takeIf { it > 0 }?.let { KvRow("帧率", "${com.gugugaga.core.jsNumberToString(kotlin.math.round(it * 1000) / 1000)} fps") }
                    KvRow("码率", formatBitrate(s.bitRate))
                    KvRow("位深", s.bitDepth?.let { "$it bit" })
                    KvRow("动态范围", hdrLabel(s) ?: if (s.videoRange == "SDR") "SDR" else null)
                    KvRow("扫描", if (s.isInterlaced == true) "隔行" else null)
                }
                for (s in audio) {
                    SubHead("音频 · ${describeAudioTrack(s)}")
                    KvRow("编码", listOf(audioCodecLabel(s), s.profile ?: "").filter { it.isNotEmpty() }.joinToString(" · "))
                    KvRow("声道", channelLabel(s))
                    KvRow("采样率", s.sampleRate?.let { "$it Hz" })
                    KvRow("码率", formatBitrate(s.bitRate))
                }
                if (subs.isNotEmpty()) {
                    SubHead("字幕")
                    for (s in subs) Text(describeSubtitleStream(s), style = GuguTheme.type.caption)
                }
                if (video.isEmpty()) Text("服务器没有提供流信息。", color = c.textDim)
            }
        }
    }
}

@Composable
private fun SubHead(text: String) = Text(text, weight = FontWeight.Bold, color = GuguTheme.colors.textDim, style = GuguTheme.type.caption)
