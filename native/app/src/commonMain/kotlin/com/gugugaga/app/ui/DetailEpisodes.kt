package com.gugugaga.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.rememberDelayedFlag
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.model.EpisodePage
import com.gugugaga.app.model.PlaySelection
import com.gugugaga.app.model.episodeCode
import com.gugugaga.app.model.episodeMeta
import com.gugugaga.app.model.episodeTitle
import com.gugugaga.app.model.playRoute
import com.gugugaga.app.model.resourceCards
import com.gugugaga.app.model.resumeMs
import com.gugugaga.app.model.seasonLabel
import com.gugugaga.app.model.watchProgress
import com.gugugaga.app.nav.Route
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ImageKind
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.itemImageUrl
import com.gugugaga.core.pickMediaSource
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.ArtProgress
import com.gugugaga.ds.components.Badge
import com.gugugaga.ds.components.BadgeTone
import com.gugugaga.ds.components.BadgeVariant
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.OnArtPill
import com.gugugaga.ds.components.Option
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
import com.gugugaga.ds.components.Spinner
import com.gugugaga.ds.components.Tabs
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme






@Composable
fun SeasonNav(seasons: List<BaseItemDto>, seasonId: String?, onSeason: (String) -> Unit, pages: List<EpisodePage>, page: Int, onPage: (Int) -> Unit) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    var open by remember { mutableStateOf(false) }
    val anchor = remember { SceneAnchor() }
    val current = seasons.firstOrNull { it.id == seasonId }
    val label = current?.let { seasonLabel(it) } ?: "剧集"
    Column(Modifier.fillMaxWidth().padding(horizontal = d.pagePad + d.safeX).testTag("detail-seasonnav"), verticalArrangement = Arrangement.spacedBy(d.space2)) {
        if (seasons.size > 1) {
            val press = rememberPressState(PressKind.Button)
            Row(
                Modifier.sceneAnchor(anchor).focusRing(press, RoundedCornerShape(d.radiusSm)).pressGraphics(press).pressable(press, label = "选择季：$label") { open = !open }.testTag("detail-season").padding(vertical = d.space1),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.4f)),
            ) {
                Text(label, style = GuguTheme.type.heading, weight = FontWeight.ExtraBold, maxLines = 1)
                Icon(GuguIcon.ChevronDown, c.text, d.r(1.5f))
            }
            Menu(
                open, anchor, { open = false },
                seasons.map { s -> MenuItem(seasonLabel(s), { onSeason(s.id) }, checked = s.id == seasonId, hint = s.userData?.unplayedItemCount?.takeIf { it > 0 }?.let { "$it 集未看" }) },
            )
        } else {
            Text(label, style = GuguTheme.type.heading, weight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.testTag("detail-season"))
        }
        if (pages.size > 1) Tabs(pages.map { Option(it.index, it.label) }, page, onPage, Modifier.testTag("detail-pages"))
    }
}






@Composable
fun EpisodeList(episodes: List<BaseItemDto>?, loading: Boolean, stale: Boolean = false, highlightId: String? = null, emptyText: String = "这一季还没有剧集") {
    val d = GuguTheme.dimens
    val dim = rememberDelayedFlag(stale, 150, 120)
    val w = d.r(17.5f)
    if (loading) {

        Row(Modifier.padding(horizontal = d.pagePad + d.safeX).padding(top = d.space3), horizontalArrangement = Arrangement.spacedBy(d.space4)) {
            repeat(4) {
                Column(Modifier.width(w), verticalArrangement = Arrangement.spacedBy(d.r(0.5f))) {
                    Skeleton(SkeletonVariant.Thumb)
                    Box(Modifier.fillMaxWidth(0.6f)) { Skeleton(SkeletonVariant.Text) }
                    Box(Modifier.fillMaxWidth(0.85f)) { Skeleton(SkeletonVariant.Text) }
                }
            }
        }
        return
    }
    if (episodes.isNullOrEmpty()) {
        EmptyBlock(emptyText, testTag = "detail-no-episodes")
        return
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val at = episodes.indexOfFirst { it.id == highlightId }
    androidx.compose.runtime.LaunchedEffect(highlightId, episodes.firstOrNull()?.id, episodes.size) { if (at > 0) listState.scrollToItem(at) }
    LazyRow(
        Modifier.fillMaxWidth().alpha(if (dim) 0.55f else 1f).testTag("detail-episodes"),
        state = listState,
        contentPadding = PaddingValues(horizontal = d.pagePad + d.safeX, vertical = d.space2),
        horizontalArrangement = Arrangement.spacedBy(d.space4),
    ) {
        items(episodes, key = { it.id }) { ep -> EpisodeCard(ep, ep.id == highlightId, w) }
    }
}

@Composable
private fun EpisodeCard(ep: BaseItemDto, highlighted: Boolean, width: androidx.compose.ui.unit.Dp) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val ctx = rememberUrlContext()
    val startMs = resumeMs(ep)
    val progress = watchProgress(ep)
    val watched = ep.userData?.played == true
    val unavailable = ep.locationType == "Virtual"
    val url = ctx?.let { itemImageUrl(it, ep, if (!ep.imageTags["Primary"].isNullOrEmpty()) ImageKind.Primary else ImageKind.Thumb, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Still)) }
    val image = rememberImage(url)
    val playPress = rememberPressState(PressKind.Card)
    val textPress = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(d.radiusMd)
    val code = episodeCode(ep)
    val meta = episodeMeta(ep)
    Column(
        Modifier.width(width).alpha(if (unavailable) 0.55f else 1f)

            .then(if (d.isTv) Modifier.focusRing(textPress, RoundedCornerShape(d.radiusMd)) else Modifier)
            .testTag("episode-${ep.id}"),
        verticalArrangement = Arrangement.spacedBy(d.r(0.5f))) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).focusRing(playPress, shape, lift = 0.67f).pressGraphics(playPress).clip(shape).background(c.bg2).pressHighlight(playPress, shape)
                .pressable(playPress, enabled = !unavailable, label = "播放 $code ${ep.name}") { g.playback.play(playRoute(ep.id, PlaySelection(), if (startMs > 0) startMs else null)) },
        ) {
            ArtImage(image, ep.name, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center).size(d.r(2.5f)).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Icon(GuguIcon.Play, Color.White, d.r(1.1f), filled = true)
            }
            if (highlighted) OnArtPill(if (startMs > 0) "继续观看" else "下一集", Modifier.align(Alignment.TopStart).padding(d.r(0.5f)), small = true)
            if (watched) Box(Modifier.align(Alignment.TopEnd).padding(d.r(0.45f)).size(d.r(1.45f)).clip(CircleShape).background(c.onArtBg), contentAlignment = Alignment.Center) { Icon(GuguIcon.Check, Color.White, d.r(0.85f), strokeWidth = 3f) }
            if (progress != null) ArtProgress(progress.toFloat(), Modifier.align(Alignment.BottomCenter).padding(d.r(0.5f)))
        }
        Column(
            Modifier.fillMaxWidth().then(if (d.isTv) Modifier else Modifier.focusRing(textPress, RoundedCornerShape(d.radiusSm))).pressGraphics(textPress).pressable(textPress, label = "$code ${ep.name} 详情") { g.nav.navigate(Route.Item(ep.id)) }.padding(horizontal = d.r(0.15f)),
            verticalArrangement = Arrangement.spacedBy(d.r(0.15f)),
        ) {
            Text(episodeTitle(ep), weight = FontWeight.Bold, maxLines = 1)
            if (meta.isNotEmpty()) Text(meta, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
            if (!ep.overview.isNullOrEmpty()) Text(ep.overview!!, style = GuguTheme.type.caption, color = c.textFaint, maxLines = 2)
            if (unavailable) Badge("缺失", tone = BadgeTone.Warning, small = true)
        }
    }
}






@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResourcesSection(sources: List<MediaSourceInfo>, selectedId: String?, onSelect: (String) -> Unit, loading: Boolean = false, caption: String? = null) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    var open by remember { mutableStateOf(false) }
    if (sources.isEmpty() && !loading) return
    val cards = remember(sources) { resourceCards(sources) }
    val current = pickMediaSource(sources, selectedId)?.id
    val press = rememberPressState(PressKind.Button)
    Column(Modifier.padding(horizontal = d.pagePad + d.safeX).padding(top = d.space4).testTag("detail-resources"), verticalArrangement = Arrangement.spacedBy(d.space3)) {
        Row(
            Modifier.pressable(press, enabled = sources.isNotEmpty(), label = if (open) "收起播放资源" else "展开播放资源") { open = !open }.testTag("resources-toggle").padding(vertical = d.space1),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.4f)),
        ) {
            if (loading && sources.isEmpty()) Spinner(d.r(0.9f), c.textDim) else Icon(if (open) GuguIcon.ChevronUp else GuguIcon.ChevronDown, c.textDim, d.r(1.2f))
            Text(if (open) "收起播放资源" else "展开播放资源", color = c.textDim, weight = FontWeight.SemiBold)
            if (sources.size > 1) Text("${sources.size} 个", color = c.textFaint, style = GuguTheme.type.caption)
        }
        if (open && sources.isNotEmpty()) {
            if (caption != null) Text(caption, color = c.textDim, style = GuguTheme.type.caption)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space3), verticalArrangement = Arrangement.spacedBy(d.space3)) {
                for (card in cards) androidx.compose.runtime.key(card.id) {
                    val selected = card.id == current
                    val p = rememberPressState(PressKind.Card)
                    val shape = RoundedCornerShape(d.radiusMd)
                    Column(
                        Modifier.width(d.r(16f)).testTag("resource-${card.id}").focusRing(p, shape).pressGraphics(p).clip(shape).background(c.fill1, shape)
                            .border(if (selected) 2.dp else 1.dp, if (selected) c.text.copy(alpha = 0.9f) else c.border, shape).pressHighlight(p, shape)
                            .pressable(p, label = card.title) { onSelect(card.id) }.padding(d.r(0.9f)),
                        verticalArrangement = Arrangement.spacedBy(d.r(0.35f)),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.4f))) {
                            Text(card.title, Modifier.weight(1f), weight = FontWeight.Bold, maxLines = 1)
                            if (card.best) Badge("最佳", tone = BadgeTone.Warning, small = true)
                            if (selected) Icon(GuguIcon.Check, c.text, d.r(1.1f), strokeWidth = 3f)
                        }
                        if (card.hint.isNotEmpty()) Text(card.hint, style = GuguTheme.type.caption, color = c.textFaint, maxLines = 1)
                        Text(listOf(card.size, card.bitrate).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "—" }, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
                        if (card.badges.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space1), verticalArrangement = Arrangement.spacedBy(d.space1)) {
                            for (b in card.badges) androidx.compose.runtime.key(b.key) { Badge(b.text, variant = BadgeVariant.Glass, small = true) }
                        }
                    }
                }
            }
        }
    }
}
