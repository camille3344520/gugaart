package com.gugaart.ui.screens.search

import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.roomFor
import com.gugaart.ui.data.peopleListed
import com.gugaart.ui.data.RemoteRef
import com.gugaart.ui.presswork.IssueCover
import com.gugaart.ui.presswork.asCover
import com.gugaart.ui.presswork.issueSlot
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.components.PersonChip
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SearchNoneView
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.Thumb
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.components.highlighted
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Pinyin
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.ReportScroll
import com.gugaart.ui.search.DocMemo
import com.gugaart.ui.search.FieldKind
import com.gugaart.ui.search.SearchHit
import com.gugaart.ui.search.LibraryEngine
import com.gugaart.ui.search.SearchIndexStore
import com.gugaart.ui.search.SearchMatch
import com.gugaart.ui.search.SearchQuery
import com.gugaart.ui.screens.StatusBand
import com.gugaart.ui.screens.open
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.delay






@Immutable
data class SearchIndex(val titles: List<Title>, val total: Int, val engine: LibraryEngine? = null) : com.gugaart.ui.data.HoldsTitles {

    override fun without(hidden: (Title) -> Boolean): SearchIndex = if (titles.none(hidden)) this else titles.filterNot(hidden).let { SearchIndex(it, it.size) }
}


@Immutable
data class RemoteHits(val episodes: List<Title>, val people: List<Person>, val titles: List<Title> = emptyList())






@Immutable
data class TitleHit(
    val title: Title,
    val range: IntRange?,
    val original: String? = null,
    val originalRange: IntRange? = null,
    val direct: Title? = null,
)


fun SearchHit<Title>.toTitleHit(): TitleHit =
    if (field == FieldKind.Original) TitleHit(item, null, fieldText, fieldRange) else TitleHit(item, range)


const val ORIGINAL_HIT_PREFIX = "原名："


fun originalHitText(hit: TitleHit, color: androidx.compose.ui.graphics.Color): androidx.compose.ui.text.AnnotatedString? {
    val o = hit.original ?: return null
    return androidx.compose.ui.text.buildAnnotatedString {
        append(ORIGINAL_HIT_PREFIX)
        append(highlighted(o, hit.originalRange, color))
    }
}


fun directTag(hit: TitleHit): String? {
    val e = hit.direct ?: return null
    val ep = e.episodeNo ?: return null
    return listOfNotNull(e.seasonNo?.takeIf { it != 1 }?.let { "第 $it 季" }, "第 $ep 集").joinToString(" ")
}


fun searchKindLabel(kind: Kind): String = when (kind) {
    Kind.Movie -> "电影"
    Kind.Series -> "剧集"
    Kind.BoxSet -> "合集"
    Kind.Episode -> "单集"
    Kind.Season -> "季"
    Kind.Person -> "人物"
    Kind.Other -> "视频"
}

private val INDEX_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "Overview", "CommunityRating"))


suspend fun loadLibraryIndex(client: EmbyClient): SearchIndex {
    val s = SearchIndexStore.get(client)
    val titles = s.titles.filter { it.kind == Kind.Movie || it.kind == Kind.Series }
    return SearchIndex(titles, titles.size, s.engine)
}


suspend fun loadSearchIndex(client: EmbyClient, pageSize: Int = 5000): SearchIndex {

    val out = ArrayList<Title>()
    var total = 0
    var got = 0
    while (true) {
        val r = client.getItems(
            LibraryQuery(includeItemTypes = listOf("Movie", "Series"), recursive = true, sortBy = listOf("SortName"), sortOrder = "Ascending", limit = pageSize, startIndex = got.takeIf { it > 0 }),
            INDEX_FIELDS,
        )
        total = maxOf(total, r.totalRecordCount)
        if (r.items.isEmpty()) break
        got += r.items.size
        out += client.publicOnly(r.items).map { client.titleOf(it) }
        if (r.items.size < pageSize || got >= total) break
    }
    return SearchIndex(out, maxOf(total - (got - out.size), out.size))
}






fun searchTitles(index: List<Title>, query: String, limit: Int = 30): List<TitleHit> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val byName = SearchMatch.search(DocMemo.titles(index), SearchQuery(q), limit).map { it.toTitleHit() }
    return withTags(index, q, byName, limit)
}





fun searchTitles(index: SearchIndex?, query: String, limit: Int = 30): List<TitleHit> {
    val engine = index?.engine ?: return searchTitles(index?.titles.orEmpty(), query, limit)
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val direct = engine.directWithSeries(q)?.let { (series, eps) -> series?.let { TitleHit(it.item, null, direct = eps.firstOrNull()?.item) } }
    val byName = (listOfNotNull(direct) + engine.titles(q, limit).map { it.toTitleHit() }).distinctBy { it.title.id }
    return withTags(index.titles, q, byName, limit)
}


fun searchEpisodesLocal(index: SearchIndex?, query: String, limit: Int = 30): List<Title> =
    index?.engine?.episodes(query.trim(), limit)?.map { it.item }.orEmpty()


fun mergeEpisodes(local: List<Title>, remote: List<Title>): List<Title> {
    val seen = local.mapTo(HashSet()) { it.id }
    return local + remote.filter { seen.add(it.id) }
}

private fun withTags(index: List<Title>, q: String, byName: List<TitleHit>, limit: Int): List<TitleHit> {
    val year = q.toIntOrNull()?.takeIf { q.length == 4 && it in 1880..2100 }
    val byTag = if (year == null && index.none { t -> t.genres.any { it.equals(q, ignoreCase = true) } }) emptyList() else {
        val named = byName.map { it.title.id }.toSet()
        index.filter { t -> t.id !in named && (if (year != null) t.year == year else t.genres.any { it.equals(q, ignoreCase = true) }) }
            .sortedWith(compareByDescending<Title> { it.rating?.toFloatOrNull() ?: 0f }.thenBy { it.name })
            .map { TitleHit(it, null) }
    }
    return (byName + byTag).take(limit)
}

suspend fun searchRemote(client: EmbyClient, query: String): RemoteHits {
    val q = query.trim()
    if (q.isEmpty()) return RemoteHits(emptyList(), emptyList())

    SearchIndexStore.peek(client)?.let { snap ->
        val people = if (snap.people.isNotEmpty() || Pinyin.isInitialsQuery(q) || !client.peopleListed()) emptyList()
        else client.searchPeople(q, limit = 12).map { Person(it.id, it.name, photo = client.personImage(it.id, it.imageTag, ImageUrlOptions(maxWidth = 360))) }
        return RemoteHits(emptyList(), people)
    }



    val titles = client.publicOnly(client.searchItems(q, LibraryQuery(includeItemTypes = listOf("Movie", "Series"), limit = client.roomFor(30, 90)), INDEX_FIELDS).items).take(30).map { client.titleOf(it) }

    if (Pinyin.isInitialsQuery(q) && q.length <= 6 && q.all { it.isLetter() }) return RemoteHits(emptyList(), emptyList(), titles)
    val episodes = client.publicOnly(client.searchItems(q, LibraryQuery(includeItemTypes = listOf("Episode"), limit = client.roomFor(30, 90)), ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio"))).items).take(30).map { client.titleOf(it) }
    val people = if (!client.peopleListed()) emptyList() else client.searchPeople(q, limit = 12).map { Person(it.id, it.name, photo = client.personImage(it.id, it.imageTag, ImageUrlOptions(maxWidth = 360))) }
    return RemoteHits(episodes, people, titles)
}


fun searchTally(titles: Int, episodes: Int, people: Int): String {
    val parts = listOfNotNull("影片 $titles".takeIf { titles > 0 }, "单集 $episodes".takeIf { episodes > 0 }, "演员 $people".takeIf { people > 0 })
    return "${titles + episodes + people} 条结果：" + parts.joinToString(" · ")
}




fun remoteResultsReady(settled: String, query: String, valueKeys: List<Any?>?): Boolean =
    settled == query && valueKeys?.lastOrNull() == settled





@Composable
fun SearchScreen(initial: String?) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val preset = LocalPreset.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val type = Guga.type
    LaunchedEffect(Unit) { chrome.spot = null }

    var query by rememberSaveable { mutableStateOf(preset.query ?: initial.orEmpty()) }
    var remoteSettled by rememberSaveable { mutableStateOf(query) }
    val index = rememberLoad("search-index") { loadLibraryIndex(it) }
    val peopleIndex = rememberLoad("search-people") { loadPeopleIndex(it) }
    val remote = rememberLoad("search-remote", remoteSettled) { searchRemote(it, remoteSettled) }

    var searchRef: AsyncSearchState? = null
    val remoteReady = remoteResultsReady(remoteSettled, searchRef?.settled ?: query, remote.valueKeys)
    val effectiveRemote = remote.value?.takeIf {
        remoteReady && (it.titles.isNotEmpty() || it.episodes.isNotEmpty() || it.people.isNotEmpty())
    }
    val search = rememberAsyncSearch(query, index.value, peopleIndex.value, effectiveRemote)
    searchRef = search
    LaunchedEffect(query, search.flushSeq) {
        if (query.isBlank()) {
            remoteSettled = ""
        } else if (remoteSettled != query) {
            delay(REMOTE_DEBOUNCE_MS)
            remoteSettled = query
        }
    }
    val snap = search.snapshot
    val hits = snap.hits
    val people = snap.people
    val first = snap.peopleFirst
    val star = people.firstOrNull()?.person?.takeIf { first }
    val worksLoad = rememberLoad("search-works", star?.id) { c -> star?.let { loadPersonWorks(c, it.id) }.orEmpty() }
    val works = worksLoad.value.orEmpty().takeIf { star != null }.orEmpty()
    val scroll = rememberScrollState(preset.scroll)
    ReportScroll(scroll)
    val q = query.trim()

    val homeSettled = q.isNotEmpty() && !search.isSearching(query, index.value != null || peopleIndex.value != null || effectiveRemote != null) && !index.pending
    val reachedEnd = rememberReachedEnd(scroll)
    val other = rememberOtherServerSearch(query, homeSettled && OtherSearchRules.shouldAsk(hits.size, reachedEnd), hits.map { it.title })

    val recents = rememberSearchRecents()
    val ideas = rememberSearchIdeas()
    val cloud = remember(index.value, recents.items, ideas) {
        if (!ideas) return@remember emptyList()
        val day = ((SearchMemory.nowMs() + SearchMemory.offsetMs()) / SearchMemory.DAY_MS).toInt()
        searchCloud(index.value?.titles.orEmpty(), seed = day, skip = recents.items.take(3).map { it.term }.toSet())
    }
    fun openHit(id: String) {
        recents.add(q)
        graph.open(id)
    }
    fun pick(term: String) {
        query = term
        search.flush(term)
        remoteSettled = term
        recents.add(term)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = dimens.margin).testTag("search")) {
            Spacer(Modifier.height(dimens.statusBar + 8.dp))
            Masthead(volume = "", date = index.value?.let { "共 ${it.total} 部" }.orEmpty(), title = "搜索", leading = "SEARCH")
            Row(Modifier.padding(top = 26.dp).fillMaxWidth().heightIn(min = 76.dp), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f).padding(bottom = 6.dp)) {
                    if (query.isEmpty()) BasicText("片名、演员、拼音首字母", style = Guga.song(type.section, color = colors.faint), maxLines = 1, modifier = Modifier.padding(bottom = 10.dp))
                    BasicTextField(
                        query,
                        { query = it },
                        Modifier.fillMaxWidth().testTag("search-field").typingTarget(),
                        textStyle = Guga.song(if (Rules.titleUnits(query) > 6) type.title else type.display * 0.86f, FontWeight.Black),
                        singleLine = true,
                        cursorBrush = SolidColor(colors.spot),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            search.flush(query)
                            remoteSettled = query
                            recents.add(query)
                        }),
                    )
                }
                if (query.isNotEmpty()) TextLink("清空", { query = ""; search.clear(); remoteSettled = "" }, Modifier.padding(start = 12.dp), color = colors.dim)
            }
            Rule(strong = true)
            val episodes = snap.episodes
            val waitingRemote = (index.value?.engine == null || peopleIndex.value.isNullOrEmpty()) && (remoteSettled != query || remote.refreshing)
            val searching = search.isSearching(query, index.value != null || peopleIndex.value != null || effectiveRemote != null)
            when {
                q.isEmpty() -> PhoneSearchIdle(recents.items, cloud, ::pick, recents::clear, recents::remove)
                hits.isEmpty() && episodes.isEmpty() && people.isEmpty() ->
                    when {
                        other.hits.isNotEmpty() -> PhoneOtherServers(other, 1, Modifier.padding(top = 26.dp)) { openHit(it) }
                        index.pending || waitingRemote || searching || other.searching ->
                            BasicText("搜索中…", Modifier.padding(top = 16.dp), style = Guga.note(type.caption, colors.faint))
                        index.error != null || remote.error != null -> Column(Modifier.padding(top = 16.dp)) {
                            BasicText(index.error ?: remote.error!!, style = Guga.note(type.caption, colors.dim), maxLines = 2)
                            TextLink("重试", { index.retry(); remote.retry() }, Modifier.padding(top = 8.dp))
                        }
                        else -> SearchNoneView(q, { query = ""; search.clear(); remoteSettled = "" })
                    }
                else -> {
                    BasicText(searchTally((hits.map { it.title.id } + works.map { it.id }).toSet().size, episodes.size, people.size), Modifier.padding(top = 12.dp).testTag("search-tally"), style = Guga.note(type.caption, colors.faint), maxLines = 1)
                    @Composable
                    fun PeopleSection(top: androidx.compose.ui.unit.Dp) {
                        SectionHeader("演员", "PEOPLE", Modifier.padding(top = top), trailing = "${people.size}")
                        Row(Modifier.padding(top = 14.dp).testTag("search-people"), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            for (p in people.take(3)) PersonChip(p.person, 92.dp, { openHit(p.person.id) })
                        }
                    }
                    if (star != null) {

                        PeopleSection(26.dp)
                        if (works.isNotEmpty()) {
                            SectionHeader("${star.name}的作品", "WORKS", Modifier.padding(top = dimens.sectionGap).testTag("search-works"), trailing = "${works.size}")
                            for ((i, w) in works.withIndex()) {
                                TitleRow(i + 1, TitleHit(w, null)) { openHit(w.id) }
                                Rule()
                            }
                        }
                        val rest = hits.filter { h -> works.none { it.id == h.title.id } }
                        if (rest.isNotEmpty()) {
                            SectionHeader("影片", "TITLES", Modifier.padding(top = dimens.sectionGap), trailing = "${rest.size}")
                            for ((i, h) in rest.withIndex()) {
                                TitleRow(i + 1, h, { e -> openHit(e.id) }) { openHit(h.title.id) }
                                Rule()
                            }
                        }
                    } else if (hits.isNotEmpty()) {
                        SectionHeader("影片", "TITLES", Modifier.padding(top = 26.dp), trailing = "${hits.size}")
                        BestMatch(hits.first(), { openHit(hits.first().title.id) }, { e -> openHit(e.id) })
                        Rule()
                        for ((i, h) in hits.drop(1).withIndex()) {
                            TitleRow(i + 2, h, { e -> openHit(e.id) }) { openHit(h.title.id) }
                            Rule()
                        }
                    }
                    if (episodes.isNotEmpty()) {
                        SectionHeader("单集", "EPISODES", Modifier.padding(top = dimens.sectionGap), trailing = "${episodes.size}")
                        for (e in episodes) {
                            val press = rememberPressState()
                            Row(Modifier.fillMaxWidth().heightIn(min = 86.dp).pressGraphics(press).pressable(press, label = e.name) { openHit(e.seriesId ?: e.id) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                BasicText("E${e.episodeNo ?: ""}", Modifier.width(66.dp), style = Guga.numeral(if ((e.episodeNo ?: 0) >= 1000) 15.sp else type.row * 1.1f, colors.spot), maxLines = 1)
                                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                    BasicText(highlighted(e.name, snap.episodeRanges[e.id], colors.spot), style = Guga.song(type.row, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    BasicText(
                                        listOfNotNull(e.seriesName, e.seasonNo?.let { "第 $it 季" }, "已看".takeIf { e.played }).joinToString(" · "),
                                        Modifier.padding(top = 4.dp),
                                        style = Guga.song(type.caption, color = colors.dim),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Thumb(e.art.thumb, Rules.episodeNo(e.episodeNo ?: 0), 92.dp, Modifier.issueSlot(remember(e) { e.asCover() }))
                            }
                            Rule()
                        }
                    }

                    if (star == null && people.isNotEmpty()) PeopleSection(dimens.sectionGap)
                    if (other.hits.isNotEmpty()) PhoneOtherServers(other, hits.size + 1, Modifier.padding(top = dimens.sectionGap)) { openHit(it) }
                }
            }
            Spacer(Modifier.height(150.dp + dimens.tabLift))
        }
        StatusBand(solid = scroll.value > with(LocalDensity.current) { 2.dp.toPx() })
    }
}





@Composable
private fun PhoneOtherServers(other: OtherSearchView, startNo: Int, modifier: Modifier = Modifier, onOpen: (String) -> Unit) {
    val colors = Guga.colors
    val type = Guga.type
    Column(modifier.testTag("search-other")) {
        SectionHeader("其他服务器", "OTHER SERVERS", trailing = "${other.hits.size}")
        for ((i, h) in other.hits.withIndex()) {
            val t = h.title
            val press = rememberPressState()
            Row(Modifier.fillMaxWidth().heightIn(min = 86.dp).pressGraphics(press).pressable(press, label = t.name) { onOpen(h.routeId) }.padding(vertical = 12.dp).testTag("search-other-row"), verticalAlignment = Alignment.CenterVertically) {
                BasicText(Rules.episodeNo(startNo + i), Modifier.width(54.dp), style = Guga.numeral(26.sp, colors.spot), maxLines = 1)
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    BasicText(highlighted(t.name, h.range, colors.spot), style = Guga.song(type.row, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText(listOfNotNull(searchKindLabel(t.kind), t.year?.toString()).joinToString(" · "), Modifier.padding(top = 4.dp), style = Guga.song(type.caption, color = colors.dim).copy(fontStyle = FontStyle.Normal), maxLines = 1)
                }
                BasicText(h.label, Modifier.padding(end = 12.dp).widthIn(max = 110.dp).testTag("search-other-server"), style = Guga.song(type.caption, FontWeight.Bold, colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.width(46.dp).aspectRatio(2f / 3f).issueSlot(remember(h) { IssueCover(h.routeId, t.copy(id = RemoteRef.plain(h.routeId))) })) {
                    CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) { HatchPlate(Rules.monogram(t.name, false), Modifier.fillMaxSize()) }
                }
            }
            Rule()
        }
    }
}


@Composable
private fun BestMatch(hit: TitleHit, onOpen: () -> Unit, onDirect: (Title) -> Unit) {
    val colors = Guga.colors
    val type = Guga.type
    val t = hit.title
    val press = rememberPressState()
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp).pressGraphics(press).pressable(press, label = t.name, onClick = onOpen).testTag("search-best")) {
        Box(Modifier.width(112.dp).aspectRatio(2f / 3f).issueSlot(remember(t) { t.asCover() })) {
            CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) { HatchPlate(Rules.monogram(t.name, false), Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            if (t.art.logo != null) {
                TitleLogo(t.name, t.art.logo, 200.dp, 62.dp, baseSize = type.title * 0.8f)
            } else {

                BasicText(highlighted(t.name, hit.range, colors.spot), style = Guga.song(if (Rules.titleUnits(t.name) > 9) type.row * 1.15f else type.title * 0.8f, FontWeight.Black, lineHeight = type.title * 0.95f), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            originalHitText(hit, colors.spot)?.let { BasicText(it, Modifier.padding(top = 6.dp).testTag("search-original"), style = Guga.song(type.caption, color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis) }
            directTag(hit)?.let { tag -> DirectTag(tag, Modifier.padding(top = 8.dp)) { onDirect(hit.direct!!) } }
            BasicText(
                listOfNotNull(searchKindLabel(t.kind).takeIf { t.kind != Kind.Movie && t.kind != Kind.Series }, t.year?.toString(), t.genres.take(2).joinToString(" · ").takeIf { it.isNotEmpty() }, t.count?.takeIf { t.kind == Kind.Series }?.let { "全 $it 集" }).joinToString(" · "),
                Modifier.padding(top = 8.dp),
                style = Guga.song(type.caption * 1.08f, FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (t.overview.isNotEmpty()) BasicText(t.overview, Modifier.padding(top = 4.dp), style = Guga.song(type.caption * 1.05f, color = colors.dim, lineHeight = type.caption * 1.75f), maxLines = 3, overflow = TextOverflow.Ellipsis)
            BasicText("打开  →", Modifier.padding(top = 8.dp), style = Guga.song(type.caption * 1.08f, FontWeight.Bold, colors.spot))
        }
    }
}


@Composable
private fun TitleRow(number: Int, hit: TitleHit, onDirect: (Title) -> Unit = {}, onOpen: () -> Unit) {
    val colors = Guga.colors
    val type = Guga.type
    val t = hit.title
    val press = rememberPressState()
    Row(Modifier.fillMaxWidth().heightIn(min = 86.dp).pressGraphics(press).pressable(press, label = t.name, onClick = onOpen).padding(vertical = 12.dp).testTag("search-row"), verticalAlignment = Alignment.CenterVertically) {
        BasicText(Rules.episodeNo(number), Modifier.width(54.dp), style = Guga.numeral(26.sp, colors.spot), maxLines = 1)
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            BasicText(highlighted(t.name, hit.range, colors.spot), style = Guga.song(type.row, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            originalHitText(hit, colors.spot)?.let { BasicText(it, Modifier.padding(top = 4.dp).testTag("search-original"), style = Guga.song(type.caption, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            directTag(hit)?.let { tag -> DirectTag(tag, Modifier.padding(top = 6.dp)) { onDirect(hit.direct!!) } }
            BasicText(
                listOfNotNull(searchKindLabel(t.kind), t.year?.toString(), t.rating?.let { "$it 分" }).joinToString(" · "),
                Modifier.padding(top = 4.dp),
                style = Guga.song(type.caption, color = colors.dim).copy(fontStyle = FontStyle.Normal),
                maxLines = 1,
            )
        }
        Box(Modifier.width(46.dp).aspectRatio(2f / 3f).issueSlot(remember(t) { t.asCover() })) {
            CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) { HatchPlate(Rules.monogram(t.name, false), Modifier.fillMaxSize()) }
        }
    }
}





@Composable
fun DirectTag(tag: String, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified, onOpen: () -> Unit) {
    val colors = Guga.colors
    val s = if (size == androidx.compose.ui.unit.TextUnit.Unspecified) Guga.type.caption else size
    val press = rememberPressState()
    BasicText(
        "$tag　→",
        modifier.pressGraphics(press).pressable(press, label = tag, onClick = onOpen).border(1.dp, colors.ink).padding(horizontal = 8.dp, vertical = 3.dp).testTag("search-direct"),
        style = Guga.song(s, FontWeight.Bold, colors.ink, letterSpacing = 0.06.em),
        maxLines = 1,
    )
}


@Immutable
data class Suggestion(val id: String, val name: String, val range: IntRange?, val note: String, val title: TitleHit? = null)





fun suggestionsOf(titles: List<TitleHit>, people: List<PersonHit>): List<Suggestion> =
    titles.take(7).map { h ->
        Suggestion(h.title.id, h.title.name, h.range, listOfNotNull(searchKindLabel(h.title.kind), h.title.year?.toString(), directTag(h)).joinToString(" · "), h)
    } + people.take(2).map { Suggestion(it.person.id, it.person.name, it.range, "人物") }
