package com.gugugaga.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.ImagePriority
import com.gugugaga.app.data.rememberDelayedFlag
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.data.rememberImageWithSource
import com.gugugaga.app.data.rememberQuery
import com.gugugaga.app.model.DetailKind
import com.gugugaga.app.model.PlaySelection
import com.gugugaga.app.model.ViewMode
import com.gugugaga.app.model.clampPageSize
import com.gugugaga.app.model.detailKindOf
import com.gugugaga.app.model.episodeCode
import com.gugugaga.app.model.episodePages
import com.gugugaga.app.model.pageOfEpisode
import com.gugugaga.app.model.pageSlice
import com.gugugaga.app.model.pickContinueEpisode
import com.gugugaga.app.model.playRoute
import com.gugugaga.app.model.taxonomyTarget
import com.gugugaga.app.nav.Route
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.formatRuntime
import com.gugugaga.core.DurationStyle
import com.gugugaga.core.pickMediaSource
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.theme.GuguTheme







@Composable
fun ItemPage(id: String) {
    val g = LocalGraph.current
    val session = rememberSession() ?: return

    val page = LocalPageGuard.current
    val q = rememberQuery("item|${session.identity}|$id", staleMs = 30_000L) {

        session.client.getItem(id, ItemsRequestOptions(imageTypeLimit = 20)).also { g.queries.noteItems(listOf(it)) }
    }
    val own = if (q.placeholder) null else q.data
    val shown = own ?: g.queries.cachedItem(id) ?: q.data
    val foreign = shown != null && shown.id != id
    val showSkeleton = rememberDelayedFlag(q.loading && shown == null)
    when {
        shown == null && q.error == null -> DetailSkeleton(showSkeleton)
        shown == null -> {
            Box(Modifier.fillMaxSize().testTag("item-error")) {
                EmptyBlock(
                    "无法打开此内容", Modifier.align(Alignment.Center), description = com.gugugaga.core.describeEmbyError(q.error!!), icon = GuguIcon.TriangleAlert,
                    action = {
                        GlassButton("重试", { page.guard { q.refetch() } }, icon = GuguIcon.RefreshCw)
                        GlassButton("返回", { g.nav.backOrHome() }, variant = ButtonVariant.Secondary)
                    },
                )
            }
        }
        else -> Box(Modifier.fillMaxSize().alpha(if (foreign) 0.6f else 1f)) { ItemView(shown!!) }
    }
}


@Composable
fun ItemView(item: BaseItemDto) {
    val g = LocalGraph.current
    val kind = detailKindOf(item)
    when (kind) {
        DetailKind.Movie, DetailKind.Video, DetailKind.Episode -> key(item.id) { PlayableView(item) }
        DetailKind.Series -> key(item.id) { SeriesView(item) }
        DetailKind.Season -> key(item.id) { SeasonView(item) }
        DetailKind.BoxSet -> key(item.id) { BoxSetView(item) }
        DetailKind.Person -> key(item.id) { PersonView(item) }
        DetailKind.Playlist -> key(item.id) { PlaylistView(item) }
        DetailKind.Folder -> LaunchedEffect(item.id) { g.nav.replace(Route.Library(item.id)) }
        DetailKind.Taxonomy -> {
            val to = taxonomyTarget(item)
            if (to != null) LaunchedEffect(item.id) { g.nav.replace(to) } else key(item.id) { GenericView(item) }
        }
        DetailKind.Other -> key(item.id) { GenericView(item) }
    }
}

@Composable
private fun DetailSkeleton(show: Boolean) {
    val d = GuguTheme.dimens
    Box(Modifier.fillMaxSize().testTag("item-skeleton")) {
        Column(Modifier.fillMaxWidth().alpha(if (show) 1f else 0f), verticalArrangement = Arrangement.spacedBy(d.space4)) {
            Box(Modifier.fillMaxWidth().height(d.r(22f))) { Skeleton(SkeletonVariant.Rect, Modifier.fillMaxSize(), immediate = show) }
            Column(Modifier.padding(horizontal = d.pagePad + d.safeX), verticalArrangement = Arrangement.spacedBy(d.space3)) {
                Box(Modifier.fillMaxWidth(0.3f)) { Skeleton(SkeletonVariant.Text, immediate = show) }
                Box(Modifier.fillMaxWidth(0.8f)) { Skeleton(SkeletonVariant.Text, immediate = show) }
                Box(Modifier.fillMaxWidth(0.65f)) { Skeleton(SkeletonVariant.Text, immediate = show) }
            }
        }
        DetailFloat()
    }
}


@Composable
private fun DetailRoot(act: DetailActions?, art: ItemArt?, itemId: String?, more: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {

    UseBackdropCover(rememberImage(art?.cover, keepPrevious = true, priority = ImagePriority.FirstScreen))



    val atmosphereChain = remember(art) { (art?.landscapeChain ?: emptyList()).ifEmpty { listOfNotNull(art?.landscape, art?.cover) } }
    val atmosphere = rememberImageWithSource(atmosphereChain, priority = ImagePriority.FirstScreen)
    UseAtmosphere(
        atmosphere?.second,
        com.gugugaga.app.media.imageUrlItemId(atmosphere?.first) ?: art?.artSourceId ?: itemId,

        pending = atmosphere?.second == null && atmosphereChain.isNotEmpty(),
    )
    Box(Modifier.fillMaxSize().testTag("item")) {
        content()
        DetailFloat(more = more)
    }
}

private val NO_SELECTION = PlaySelection()


@Composable
internal fun senskin(): Boolean = GuguTheme.dimens.mode == com.gugugaga.ds.theme.UiMode.Desktop


@Composable
private fun episodePageSize(): Int {
    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    return clampPageSize(settings.uiSettings.interfacePrefs.episodePageSize.toDouble())
}






private class TargetSelection(val selection: PlaySelection, val set: (PlaySelection) -> Unit, val sources: List<com.gugugaga.core.MediaSourceInfo>, val loading: Boolean)

@Composable
private fun rememberTargetSelection(target: BaseItemDto?): TargetSelection {
    val g = LocalGraph.current
    val session = rememberSession()
    var sel by remember { mutableStateOf<Pair<String?, PlaySelection>>(null to NO_SELECTION) }
    val full = rememberQuery(if (target != null && session != null) "item|${session.identity}|${target.id}" else null, staleMs = 30_000L) {
        session!!.client.getItem(target!!.id, ItemsRequestOptions(imageTypeLimit = 20)).also { g.queries.noteItems(listOf(it)) }
    }
    val detail = full.data?.takeIf { target != null && it.id == target.id }
    val sources = detail?.mediaSources ?: target?.mediaSources ?: emptyList()
    return TargetSelection(
        if (sel.first == target?.id) sel.second else NO_SELECTION, { sel = target?.id to it }, sources,
        loading = target != null && sources.isEmpty() && full.fetching,
    )
}

@Composable
private fun rememberEpisodes(seriesId: String?, seasonId: String?, enabled: Boolean = true): com.gugugaga.app.data.Query<List<BaseItemDto>> {
    val session = rememberSession()
    return rememberQuery(if (enabled && seriesId != null && seasonId != null && session != null) "episodes|${session.identity}|$seriesId|$seasonId" else null, staleMs = 30_000L, keepPrevious = true) {
        session!!.client.getEpisodes(seriesId!!, seasonId = seasonId, isMissing = false, o = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Overview"))).items
    }
}







@Composable
fun PlayableView(item: BaseItemDto) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val art = rememberItemArt(item)
    var selection by remember { mutableStateOf(NO_SELECTION) }
    val sources = item.mediaSources
    val source = pickMediaSource(sources, selection.mediaSourceId)
    val isEpisode = item.type == "Episode"


    val session = rememberSession()
    val seasonsQ = rememberQuery(if (isEpisode && !item.seriesId.isNullOrEmpty() && session != null) "seasons|${session.identity}|${item.seriesId}" else null, staleMs = 30_000L) { session!!.client.getSeasons(item.seriesId!!).items }
    var pickedSeason by remember(item.id) { mutableStateOf<String?>(null) }
    val seasonId = pickedSeason ?: item.seasonId
    val siblings = rememberEpisodes(item.seriesId, seasonId, isEpisode)
    val epPageSize = episodePageSize()
    val epList = siblings.data ?: emptyList()
    val epPages = remember(epList, epPageSize) { episodePages(epList, epPageSize) }
    var epPageSel by remember(item.id) { mutableStateOf<Pair<String?, Int>?>(null) }
    val epPage = epPageSel?.takeIf { it.first == seasonId }?.second ?: pageOfEpisode(epList, item.id, epPageSize)
    val epVisible = remember(epList, epPages, epPage) { pageSlice(epList, epPages, epPage) }
    val stills = rememberStills(item)
    val act = rememberDetailActions(item, item, selection)
    DetailRoot(act, art, item.id, more = { DetailPhoneMore(act, sources, selection, { selection = it }) }) {
        ContentPage {
            val eyebrow = if (isEpisode) listOfNotNull(item.seriesName, episodeCode(item).takeIf { it.isNotEmpty() }).joinToString(" · ") else null
            if (senskin()) {
                SenDetailHero(
                    item, art, act, sources, selection, { selection = it }, eyebrow = eyebrow,
                    episodes = if (isEpisode) siblings.data?.takeIf { it.isNotEmpty() } else null, currentEpisodeId = item.id, seasonId = item.seasonId,
                )
            } else DetailHero(
                item, art, source = source,
                eyebrow = eyebrow,
                actions = { PlayCluster(act, sources, selection, { selection = it }) },
            )
            CastRail(item.people)
            StillsRail(stills)
            ResourcesSection(sources, selection.mediaSourceId, { selection = PlaySelection(mediaSourceId = it) })
            if (isEpisode && epList.isNotEmpty() && !senskin()) {
                Column(Modifier.padding(top = d.space5).testTag("detail-others"), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                    SeasonNav(seasonsQ.data ?: emptyList(), seasonId, { pickedSeason = it; epPageSel = null }, epPages, epPage, { epPageSel = seasonId to it })
                    EpisodeList(epVisible, loading = siblings.loading, stale = siblings.placeholder, highlightId = item.id)
                }
            }
            ChaptersRail(item, selection)
            ExtrasRail(item)
            if (!isEpisode) SimilarRail(item)
            InfoBlock(item)
            MediaInfoPanel(source)
            Spacer(Modifier.height(d.space6))
        }
    }
}







@Composable
fun SeriesView(item: BaseItemDto) {
    val d = GuguTheme.dimens
    val session = rememberSession() ?: return
    val art = rememberItemArt(item)
    val seasons = rememberQuery("seasons|${session.identity}|${item.id}", staleMs = 30_000L) { session.client.getSeasons(item.id).items }
    val nextUp = rememberQuery("nextup|${session.identity}|${item.id}", staleMs = 0L) { session.client.getNextUp(seriesId = item.id, limit = 1).items }
    val seasonList = seasons.data ?: emptyList()
    val ready = !seasons.loading && !nextUp.loading
    val next = nextUp.data?.firstOrNull()
    val fallback = (seasonList.firstOrNull { (it.indexNumber ?: 0) > 0 } ?: seasonList.firstOrNull())?.id
    var picked by remember(item.id) { mutableStateOf<String?>(null) }
    val seasonId = picked?.takeIf { p -> seasonList.any { it.id == p } } ?: next?.seasonId?.takeIf { s -> seasonList.any { it.id == s } } ?: fallback
    val episodes = rememberEpisodes(item.id, seasonId, ready)
    val list = episodes.data ?: emptyList()
    val target = next ?: pickContinueEpisode(list)
    val highlightId = next?.takeIf { it.seasonId == seasonId }?.id
    val stills = rememberStills(item, episodes.data)


    val pageSize = episodePageSize()
    val pages = remember(list, pageSize) { episodePages(list, pageSize) }
    var pageSel by remember { mutableStateOf<Pair<String?, Int>?>(null) }
    val page = pageSel?.takeIf { it.first == seasonId }?.second ?: pageOfEpisode(list, highlightId, pageSize)
    val visible = remember(list, pages, page) { pageSlice(list, pages, page) }

    val ts = rememberTargetSelection(target)
    val act = rememberDetailActions(item, target, ts.selection)
    val source = pickMediaSource(ts.sources, ts.selection.mediaSourceId)
    DetailRoot(act, art, item.id, more = { DetailPhoneMore(act, ts.sources, ts.selection, ts.set) }) {
        ContentPage {
            val sen = senskin()
            if (sen) {
                SenDetailHero(
                    item, art, act, ts.sources, ts.selection, ts.set, loading = !ready || episodes.loading || ts.loading,
                    episodes = list, currentEpisodeId = highlightId ?: target?.id, seasons = seasonList, seasonId = seasonId, onSeason = { picked = it; pageSel = null },
                )
            } else DetailHero(
                item, art, source = source, seasonCount = seasonList.count { (it.indexNumber ?: 0) > 0 }.takeIf { it > 0 } ?: seasonList.size.takeIf { it > 0 },
                actions = { PlayCluster(act, ts.sources, ts.selection, ts.set, loading = !ready || episodes.loading || ts.loading) },
            )
            Column(Modifier.padding(top = d.space5), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                if (!sen) SeasonNav(seasonList, seasonId, { picked = it; pageSel = null }, pages, page, { pageSel = seasonId to it })
                if (seasons.error != null && seasons.data == null) EmptyBlock("季列表加载失败", testTag = "detail-seasons-error")
                else if (!sen) EpisodeList(visible, loading = !ready || episodes.loading, stale = episodes.placeholder, highlightId = highlightId)
                ResourcesSection(
                    ts.sources, ts.selection.mediaSourceId, { ts.set(PlaySelection(mediaSourceId = it)) }, loading = ts.loading,
                    caption = target?.takeIf { it.type == "Episode" }?.let { "${episodeCode(it)} 的播放资源" },
                )
            }
            CastRail(item.people)
            StillsRail(stills)
            SimilarRail(item)
            ExtrasRail(item)
            InfoBlock(item)
            Spacer(Modifier.height(d.space6))
        }
    }
}



@Composable
fun SeasonView(item: BaseItemDto) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val art = rememberItemArt(item)
    val episodes = rememberEpisodes(item.seriesId, item.id)
    val list = episodes.data ?: emptyList()
    val target = pickContinueEpisode(list)
    val highlight = if (target != null && (target.userData?.playbackPositionTicks ?: 0L) > 0) target.id else list.firstOrNull { it.userData?.played != true }?.id
    val stills = rememberStills(item, episodes.data)
    val pageSize = episodePageSize()
    val pages = remember(list, pageSize) { episodePages(list, pageSize) }
    var pageSel by remember { mutableStateOf<Int?>(null) }
    val page = pageSel ?: pageOfEpisode(list, highlight, pageSize)
    val visible = remember(list, pages, page) { pageSlice(list, pages, page) }
    val ts = rememberTargetSelection(target)
    val act = rememberDetailActions(item, target, ts.selection)
    val source = pickMediaSource(ts.sources, ts.selection.mediaSourceId)
    DetailRoot(act, art, item.id, more = { DetailPhoneMore(act, ts.sources, ts.selection, ts.set) }) {
        ContentPage {
            val sen = senskin()
            if (sen) {
                SenDetailHero(item, art, act, ts.sources, ts.selection, ts.set, loading = episodes.loading || ts.loading, eyebrow = item.seriesName, episodes = list, currentEpisodeId = highlight, seasons = listOf(item), seasonId = item.id)
            } else DetailHero(item, art, source = source, eyebrow = item.seriesName, actions = { PlayCluster(act, ts.sources, ts.selection, ts.set, loading = episodes.loading || ts.loading) })
            if (!item.seriesId.isNullOrEmpty()) {
                Row(Modifier.padding(horizontal = d.pagePad + d.safeX).padding(top = d.space3)) {
                    GlassButton("查看整部剧 ${item.seriesName ?: ""}".trim(), { g.nav.navigate(Route.Item(item.seriesId!!)) }, Modifier.testTag("detail-series-link"), variant = ButtonVariant.Secondary, size = ButtonSize.Sm, icon = GuguIcon.ChevronLeft)
                }
            }
            Column(Modifier.padding(top = d.space5), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                if (!sen) {
                    SeasonNav(listOf(item), item.id, {}, pages, page) { pageSel = it }
                    EpisodeList(visible, loading = episodes.loading, highlightId = highlight)
                }
                ResourcesSection(
                    ts.sources, ts.selection.mediaSourceId, { ts.set(PlaySelection(mediaSourceId = it)) }, loading = ts.loading,
                    caption = target?.takeIf { it.type == "Episode" }?.let { "${episodeCode(it)} 的播放资源" },
                )
            }
            CastRail(item.people)
            StillsRail(stills)
            InfoBlock(item)
            Spacer(Modifier.height(d.space6))
        }
    }
}




@Composable
fun BoxSetView(item: BaseItemDto) {
    val d = GuguTheme.dimens
    val art = rememberItemArt(item)
    val base = remember(item.id) { LibraryQuery(parentId = item.id) }
    var search by remember(item.id) { mutableStateOf("") }
    DetailRoot(null, art, item.id) {
        ContentPage {
            DetailHero(item, art, eyebrow = "合集")
            InfoBlock(item)
            Box(Modifier.padding(horizontal = d.pagePad + d.safeX).padding(top = d.space5)) {
                MediaBrowser(
                    title = "合集内容", base = base, kinds = emptyList(), prefsKey = "boxset:${item.id}", defaults = BrowserDefaults("PremiereDate", "Ascending", ViewMode.Wall),
                    search = search, onSearchChange = { search = it }, embedded = true, emptyTitle = "这个合集还没有内容",
                )
            }
            Spacer(Modifier.height(d.space6))
        }
    }
}

private val PERSON_KINDS = listOf("Movie", "Series")


@Composable
fun PersonView(item: BaseItemDto) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val client = rememberClient()
    val base = remember(item.id) { LibraryQuery(personIds = listOf(item.id), includeItemTypes = PERSON_KINDS, recursive = true) }
    var search by remember(item.id) { mutableStateOf("") }
    val portrait = rememberImage(item.imageTags["Primary"]?.let { tag -> client?.imageUrl(item.id, com.gugugaga.core.ImageType.Primary, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Person).copy(tag = tag)) })
    val meta = listOfNotNull(item.premiereDate?.takeIf { it.length >= 10 }?.let { "出生 ${it.take(10)}" }, item.productionLocations.firstOrNull()).joinToString(" · ")
    DetailRoot(null, null, item.id) {
        ContentPage {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = d.pagePad + d.safeX).padding(top = d.r(6f)), horizontalArrangement = Arrangement.spacedBy(d.space5), verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.size(d.r(7.5f)).clip(CircleShape)) { ArtImage(portrait, item.name, Modifier.fillMaxSize()) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                    Text(item.name, style = GuguTheme.type.display, maxLines = 2, modifier = Modifier.testTag("person-name"))
                    if (meta.isNotEmpty()) Text(meta, color = c.textDim)
                    if (!item.overview.isNullOrEmpty()) Text(item.overview!!, color = c.textDim, maxLines = 6)
                }
            }
            Box(Modifier.padding(horizontal = d.pagePad + d.safeX).padding(top = d.space6)) {
                MediaBrowser(
                    title = "参与作品", base = base, kinds = PERSON_KINDS, prefsKey = "person", defaults = BrowserDefaults("ProductionYear", "Descending", ViewMode.Wall),
                    search = search, onSearchChange = { search = it }, hideGroups = listOf(com.gugugaga.app.model.FilterGroupId.Person), embedded = true, emptyTitle = "暂无相关作品",
                )
            }
            Spacer(Modifier.height(d.space6))
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaylistView(item: BaseItemDto) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val session = rememberSession() ?: return
    val art = rememberItemArt(item)
    val list = rememberQuery("playlist|${session.identity}|${item.id}", staleMs = 30_000L) { session.client.getPlaylistItems(item.id, o = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Overview"))).items }
    val items = list.data ?: emptyList()
    val first = items.firstOrNull()
    val total = items.sumOf { it.runTimeTicks ?: 0L }
    DetailRoot(null, art, item.id) {
        ContentPage {
            DetailHero(
                item, art, eyebrow = "播放列表 · ${items.size} 项${if (total > 0) " · ${formatRuntime(total, DurationStyle.Zh)}" else ""}",
                actions = {
                    Row(horizontalArrangement = Arrangement.spacedBy(d.space3)) {
                        GlassButton("播放全部", { first?.let { g.playback.play(playRoute(it.id, PlaySelection())) } }, Modifier.testTag("playlist-play"), variant = ButtonVariant.Prominent, size = ButtonSize.Lg, icon = GuguIcon.Play, enabled = first != null)
                        GlassButton("随机播放", { items.randomOrNull()?.let { g.playback.play(playRoute(it.id, PlaySelection())) } }, size = ButtonSize.Lg, icon = GuguIcon.Shuffle, enabled = first != null)
                    }
                },
            )
            Column(Modifier.padding(horizontal = d.pagePad + d.safeX).padding(top = d.space5), verticalArrangement = Arrangement.spacedBy(d.space3)) {
                Text("播放列表内容", style = GuguTheme.type.title, weight = FontWeight.Bold)
                when {
                    list.loading -> Skeleton(SkeletonVariant.Rect)
                    items.isEmpty() -> EmptyBlock("播放列表是空的")
                    else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space4), verticalArrangement = Arrangement.spacedBy(d.space4)) {
                        for (i in items) key("${i.id}-${i.playlistItemId ?: ""}") { ThumbOf(i, { g.nav.navigate(Route.Item(i.id)) }, width = d.r(15f)) }
                    }
                }
            }
            Spacer(Modifier.height(d.space6))
        }
    }
}


@Composable
fun GenericView(item: BaseItemDto) {
    val d = GuguTheme.dimens
    val art = rememberItemArt(item)
    val video = item.mediaType == "Video"
    var selection by remember { mutableStateOf(NO_SELECTION) }
    val sources = item.mediaSources
    val act = rememberDetailActions(item, if (video) item else null, selection)
    DetailRoot(if (video) act else null, art, item.id) {
        ContentPage {
            DetailHero(item, art, source = pickMediaSource(sources, selection.mediaSourceId), actions = if (video) ({ PlayCluster(act, sources, selection, { selection = it }) }) else null)
            InfoBlock(item)
            Spacer(Modifier.height(d.space6))
        }
    }
}
