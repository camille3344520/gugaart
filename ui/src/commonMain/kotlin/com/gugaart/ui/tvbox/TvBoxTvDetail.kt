package com.gugaart.ui.tvbox

import com.gugaart.ui.tv.TvSidePanel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvBoxQuality
import com.gugaart.ui.Today
import com.gugaart.ui.components.rememberLogoSwap
import com.gugaart.ui.components.rememberSpotColor
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Rules
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvButton
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvPerfTiming
import com.gugaart.ui.tv.TvScrollColumn
import com.gugaart.ui.tv.TvServerPanel
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.TvStateView
import com.gugaart.ui.tv.detail.TvActionButton
import com.gugaart.ui.tv.detail.TvBackdrop
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.TvGroupsRoot
import com.gugaart.ui.tv.detail.TvScreens
import com.gugaart.ui.tv.detail.TvSealSlot
import com.gugaart.ui.tv.openRail
import com.gugaart.ui.tv.tv
import com.gugaart.ui.wide.LocalUnderPlayer
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay




private object G {
    const val CTA = "cta"
    const val EXTRAS = "extras"
    const val PLAY = "play"
    const val RESTART = "restart"
    const val SEARCH = "search"
    const val FAV = "fav"
    const val LINES = "line-pick"
    const val EPISODE = "ep-"
}


private const val WAIT_MS = 150L


private const val PATIENCE_MS = 6_000L












@Composable
fun TvBoxTvDetail(ref: TvBoxRef, today: Today) {
    if (PanPlace.parse(ref.site) != null) {
        TvBoxTvPanFolder(ref, today)
        return
    }
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val tv = nav.tv
    var detail by remember(ref.item) { mutableStateOf(TvBoxDetails.get(ref)) }
    var error by remember(ref.item) { mutableStateOf<String?>(null) }
    var attempt by remember(ref.item) { mutableIntStateOf(0) }
    var asked by remember(ref.item) { mutableIntStateOf(-1) }
    var moveTo by remember(ref.item) { mutableStateOf<TvBoxRef?>(null) }
    TvBoxMoveWhenOnTop(ref, moveTo)
    LaunchedEffect(ref.item, attempt, TvBoxHub.states[ref.sub]) {
        if (detail != null) return@LaunchedEffect
        if (TvBoxHub.config(ref.sub) == null) {

            if (TvBoxHub.removed(ref.sub)) {
                error = TvBoxHub.REMOVED
                return@LaunchedEffect
            }

            val state = TvBoxHub.states[ref.sub]
            if (state is TvBoxState.Failed && asked == attempt) {
                error = state.reason
                return@LaunchedEffect
            }
            asked = attempt
            TvBoxHub.load(ref.sub)
            return@LaunchedEffect
        }
        error = null
        detail = try {

            val (used, dd, why) = TvBoxDetails.loadFirstWorking(ref)
            when {
                dd == null -> {
                    error = why.orEmpty()
                    null
                }
                used.routeId != ref.item.routeId -> {
                    TvBoxCardArt.note(used, TvBoxCardArt.of(ref))
                    moveTo = used
                    null

                }
                else -> dd
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message.orEmpty()
            null
        }
    }
    val d = detail

    val work = if (d != null) rememberTvBoxWork(ref, d) else null

    var screen by rememberSaveable(ref.item.routeId) { mutableIntStateOf(0) }

    if (LocalUnderPlayer.current) {
        Box(Modifier.fillMaxSize())
        return
    }

    val list = work?.list ?: TvBoxEpisodeList.EMPTY
    val eps = list.episodes
    val series = eps.size > 1
    val watch = TvBoxHistory.of(ref.item)
    val resume = d?.let { tvboxResumeEpisode(list, watch, it) }
    val button = d?.let { tvboxPlayButton(ref, it, list, resume) }
    val finished = watch?.done == true && resume != null && resume.number == TvBoxHistory.episodeNoOf(watch, d)


    var patient by remember(ref.item) { mutableStateOf(true) }
    if (d != null && patient) LaunchedEffect(ref.item) {
        delay(PATIENCE_MS)
        patient = false
    }
    val held = work != null && patient && work.fetching && resume == null && watch != null && !watch.done && watch.episodeName != null && !tvboxShareOnly(work.main)
    val late = rememberTvBoxLateStart(work, resume)
    val ready = button?.canPlay == true && !held && !late
    val failed = d == null && error != null
    val nothing = work != null && button?.canPlay == false && !work.loading



    val groups = remember { TvGroups() }
    var picking by remember { mutableStateOf(false) }
    var here by remember { mutableStateOf(false) }
    val grid = remember { TvBoxEpisodeGridState(cameBackTo(ref, g.focusMemory.recall(tv.entry))?.also { g.focusMemory.remember(tv.entry, TvBoxEpisodeGridState.cellKey(it)) }) }
    fun closeLines() {

        g.focus.request(G.LINES)
        picking = false
    }
    groups.edge = { from, dir ->
        when (dir) {
            TvDir.Left -> null
            TvDir.Right -> TvGroups.STAY
            TvDir.Down -> when {
                from != G.CTA -> TvGroups.STAY
                series -> TvGroups.STAY.also { grid.focus() }
                groups.has(G.EXTRAS) -> G.EXTRAS
                else -> TvGroups.STAY
            }
            TvDir.Up -> when {
                from != G.EXTRAS -> TvGroups.STAY
                series -> TvGroups.STAY.also { grid.focus() }
                else -> G.CTA
            }
        }
    }
    fun leaveGrid(dir: TvDir): Boolean {
        when (dir) {
            TvDir.Up -> groups.enter(G.CTA, g.focus)
            TvDir.Down -> groups.enter(G.EXTRAS, g.focus)

            TvDir.Left -> nav.openRail(g.focus.lastFocusedPress)
            TvDir.Right -> {}
        }
        return true
    }
    TvBack(enabled = screen > 0) { groups.enter(G.CTA, g.focus) }
    TvBack(enabled = picking) { closeLines() }


    LaunchedEffect(d == null, ready) {
        repeat(40) {
            if (here || tv.modals > 0 || nav.railOpen || TvServerPanel.open) return@LaunchedEffect
            val last = g.focusMemory.recall(tv.entry)
            if (last != null && g.focus.request(last)) return@LaunchedEffect

            if ((last == null || screen == 0 || it > 20) && g.focus.request(G.PLAY)) return@LaunchedEffect
            delay(25)
        }
    }




    var early by remember { mutableStateOf<String?>(null) }
    fun play(key: String) {
        val n = resume?.number
        if (!ready) early = key
        else if (key == G.RESTART && n != null) g.nav.navigate(Route.Play(ref.item.episodeNo(n).routeId, startMs = 0))
        else button.onClick(g)
    }

    val broken = resume == null && watch != null && !watch.done && watch.episodeName != null && work != null && !tvboxShareOnly(work.main)

    val midway = resume == null && work != null && tvboxStartsLate(list)

    val away = failed || nothing || ready && (broken || midway) || groups.current != early || nav.railOpen || tv.modals > 0
    LaunchedEffect(early, ready, away) {
        val key = early ?: return@LaunchedEffect
        if (away) early = null
        else if (ready) {
            early = null
            play(key)
        }
    }




    val config = tvboxSettingsSite(TvBoxWorks.siteName(ref))
    val named = if (d != null) TvBoxDetails.displayTitle(ref, d)
    else TvBoxIdentities.of(ref)?.shown ?: TvBoxDetails.titleOf(ref) ?: TvBoxDetails.knownName(ref) ?: watch?.name.orEmpty()
    val title = if (config) named.trim() else tvboxHeroTitle(named)
    val year = d?.let { tvboxYear(it.year) ?: tvboxTitleFacts(it.name).year }
    val seriesLike = series || d != null && tvboxSeriesLike(d)
    val listed = work != null && (list !== TvBoxEpisodeList.EMPTY || !work.loading)
    val waiting = rememberLate(d == null && !failed, WAIT_MS)
    val synopsis = remember(d) { tvboxSynopsis(d?.content) }
    val settings = config && (failed || nothing)
    val page = rememberTvBoxSettingsPage(settings).takeIf { settings }
    val lead = when {
        page != null -> "手机与电视连接同一网络，扫描右侧二维码，在网页中修改后选择「完成」"
        failed -> tvboxPlainError(error)
        d == null || synopsis.isNotEmpty() -> synopsis
        else -> tvboxFacts(d.actor)?.let { "主演　$it" } ?: tvboxFacts(d.director)?.let { "导演　$it" } ?: ""
    }

    val seeking = if (d == null) TvBoxElsewhere.progress(ref) else null
    val facts = when {
        page != null -> "请在手机上修改此项"
        seeking != null -> "站点不可用，正在查找其他站点 · ${seeking.done} / ${seeking.total}"
        failed -> "影片加载失败"
        d == null -> if (waiting) "正在加载" else ""
        nothing -> "站点未提供可播放线路"
        !listed -> ""
        else -> remember(list, d) {

            val best = list.lines.filter { it.source.routeId == ref.item.routeId }.maxOfOrNull { it.tier }?.let(TvBoxQuality::label)
            listOfNotNull(
                tvboxCountText(eps.size, d.remarks, tvEpisodesUnit(eps)), tvboxFacts(d.area),
                listOfNotNull(TvBoxWorks.siteName(ref).ifEmpty { null }, best).joinToString(" ").ifEmpty { null },
            ).joinToString(" · ")
        }
    }
    val text = TvBoxHeroText(title, d?.let { tvboxKick(it.typeName, year) }.orEmpty(), facts, lead, quiet = page == null && (failed || synopsis.isEmpty()))
    val (poster, still, look) = detailPictures(ref, d?.pic, watch?.pic, title.takeIf { d != null || failed || seeking != null }, year, seriesLike || watch?.no != null && tvboxSeenEpisode(watch) != null)

    val posterFirst = remember(ref) { still == null }
    val chrome = LocalChrome.current

    val art = rememberLogoSwap(look?.logo)
    val foreign = look?.chinese == false
    val spot = rememberSpotColor(rememberImage(poster ?: still, keepPrevious = true), tv = true)
    LaunchedEffect(spot) { chrome.spot = spot }
    LaunchedEffect(d != null) { if (d != null) TvPerfTiming.onDetailContent(ref.item.routeId) }




    val lost = failed && error == TvBoxHub.REMOVED && title.isNotEmpty()
    val retry = failed && !lost

    val at = (resume?.number ?: watch?.takeIf { (d == null || held) && !it.done }?.no)?.let { TvBoxHistory.positionMs(ref.item.episodeNo(it)) }
    val label = when {
        page != null -> "完成"
        retry -> "重试"
        lost || nothing -> "搜索此影片"
        finished && series -> "重新播放 " + resume.label
        ready -> button.label
        watch == null || watch.done -> "播放"
        tvboxSeenEpisode(watch) != null -> "续看 " + tvboxSeenEpisode(watch)
        else -> if (at != null) "续看" else "播放"
    }
    val looking = rememberLate(d != null && !ready && !nothing, WAIT_MS)
    val table = work?.let { rememberTvBoxLineTable(it) } ?: TvBoxLineTable.EMPTY
    val locked = list.line(TvBoxHistory.lockOf(ref))

    val choosable = list.lines.count { it.count > 0 || it.share != null } > 1
    val restartable = at != null && !failed && !nothing
    val keepable = d != null && !settings && TvBoxFavorites.canKeep(ref)

    TvGroupsRoot(groups, Modifier.onFocusChanged { here = it.hasFocus }.testTag("tvbox-tv-detail")) {

        TvBackdrop(remember(poster, still, config) { if (config) Art() else Art(poster = poster, backdrop = still) }, deep = screen > 0)
        val second = series || list.extras.isNotEmpty()
        TvScreens(if (second) screen else 0, if (second) 2 else 1) { index ->
            if (index == 0) TvBoxHero(
                text, if (!listed) "" else if (seriesLike) "SERIES" else "FILM", today,
                listOfNotNull("选集 ${eps.size}".takeIf { series }, "预告花絮 ${list.extras.size}".takeIf { list.extras.isNotEmpty() }),
                Modifier.onFocusChanged { if (it.hasFocus) screen = 0 }.testTag(if (failed) "tvbox-tv-detail-error" else if (d == null) "tvbox-tv-detail-loading" else "tvbox-tv-detail-hero"),
                qr = page, poster = poster.takeIf { posterFirst && !config }, posterStays = still == null, art = art, foreign = foreign, bare = listed && !config && poster == null && still == null,
            ) {
                TvGroup(G.CTA, listOfNotNull(G.PLAY, G.SEARCH.takeIf { retry && !settings && title.isNotEmpty() }, G.RESTART.takeIf { restartable }, G.FAV.takeIf { keepable }, G.LINES.takeIf { choosable }), default = G.PLAY)
                TvActionButton(
                    G.PLAY, tvboxShort(label),
                    {
                        when {
                            page != null -> {

                                TvBoxHub.bumpContent()
                                if (!g.nav.pop()) g.nav.reset(Route.Home)
                            }
                            retry -> {
                                error = null
                                attempt++
                            }
                            lost || nothing -> g.nav.navigate(Route.Search(title))
                            else -> play(G.PLAY)
                        }
                    },
                    icon = if (page != null) GuguIcon.Check else if (retry) GuguIcon.RotateCcw else if (lost || nothing) GuguIcon.Search else GuguIcon.Play, primary = true, default = true,
                    sub = when {
                        early == G.PLAY -> "加载后播放"
                        failed || nothing -> null
                        at != null -> Rules.clock(at)
                        looking -> "正在查找来源"
                        else -> null
                    },
                    progress = watch?.durationMs?.takeIf { it > 0 && at != null }?.let { at!!.toFloat() / it } ?: 0f,
                )
                if (retry && !settings && title.isNotEmpty()) TvActionButton(G.SEARCH, "搜索此影片", { g.nav.navigate(Route.Search(title)) }, icon = GuguIcon.Search)
                if (restartable) TvActionButton(G.RESTART, "从头播放", { play(G.RESTART) }, icon = GuguIcon.RotateCcw, sub = "加载后播放".takeIf { early == G.RESTART })
                if (keepable) {
                    val kept = TvBoxFavorites.has(ref)
                    TvActionButton(G.FAV, "收藏", { if (!TvBoxFavorites.set(ref, !kept)) TvBoxActionState.showToast("收藏失败") }, icon = GuguIcon.Heart) { TvSealSlot(kept, it) }
                }
                if (choosable) TvActionButton(
                    G.LINES, "线路", { picking = true }, Modifier.weight(1f, fill = false), icon = GuguIcon.Layers,
                    sub = locked?.let { tvboxLockLabel(list, it.key) } ?: listOf("自动", table.rows.firstOrNull()?.note.orEmpty().removePrefix("当前").trim()).filter { it.isNotEmpty() }.joinToString(" · "),
                )
            } else TvBoxEpisodesScreen(
                title, list, resume, finished, work?.status, grid, today, art, foreign, G.EXTRAS,
                onPlay = { playTvBoxEpisode(g, ref, it) },
                onExtra = { playTvBoxCandidate(g, it) },
                onExit = ::leaveGrid,
                Modifier.onFocusChanged { if (it.hasFocus) screen = 1 },
            )
        }
        TvSidePanel(picking) { TvBoxLinePanel(table, onClose = ::closeLines, onPick = { key ->
            val c = list.line(key)

            if (key == null || c != null) {
                closeLines()
                pickTvBoxLine(g, ref, c)
            }
        }) }
    }
}


private fun cameBackTo(ref: TvBoxRef, last: String?): Int? {
    val from = last?.takeIf { it.startsWith(G.EPISODE) }?.removePrefix(G.EPISODE)?.toIntOrNull() ?: return null
    val left = TvBoxHistory.takeLeftAt()
    return TvBoxRef.parse(TvBoxHistory.beating() ?: left)?.takeIf { it.item == ref.item }?.no ?: from
}






@Composable
private fun detailPictures(ref: TvBoxRef, own: String?, watched: String?, title: String?, year: Int?, series: Boolean): DetailPictures {
    val api = TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == ref.site }?.api
    val card = remember { arrayOfNulls<String>(1) }
    val found = remember(ref.item) { TvBoxCardArt.known(ref) }
    if (found != null) card[0] = found
    val site = rememberTvBoxPic(own, api)
    val past = rememberTvBoxPic(watched, api)
    val pics = listOfNotNull(card[0], site, past).distinct()
    val at = rememberLivePic(pics)
    val look = rememberTvBoxArtwork(TvBoxIdentities.lookOf(ref))
    val live = pics.getOrNull(at)
    val byName = if (live != null || look != null || title.isNullOrEmpty()) null else rememberTvBoxFound(LocalGraph.current, title, year, if (series) "tv" else "movie")

    return DetailPictures(live ?: look?.poster ?: byName?.url?.takeIf { byName.tall } ?: pics.firstOrNull(), look?.wide ?: byName?.wide, look)
}


private data class DetailPictures(val poster: String?, val still: String?, val look: TvBoxArtwork?)



@Composable
private fun TvBoxTvPanFolder(ref: TvBoxRef, today: Today) {
    val g = LocalGraph.current
    remember(g) { PanAccounts.bind(g) }
    val place = PanPlace.parse(ref.site) ?: return
    val turn = PanAccounts.turn(place)
    var files by remember(ref.site, ref.vod, turn) { mutableStateOf(PanFolders.cached(ref.site, ref.vod)) }
    var error by remember(ref.site, ref.vod) { mutableStateOf<String?>(null) }
    var attempt by remember(ref.site, ref.vod) { mutableIntStateOf(0) }
    var confirm by remember(ref.site, ref.vod) { mutableStateOf<Int?>(null) }
    LaunchedEffect(ref.site, ref.vod, attempt, turn) {
        if (files != null) return@LaunchedEffect
        error = null
        files = try {
            PanFolders.load(place, ref.vod)
        } catch (e: CancellationException) {
            throw e
        } catch (e: com.gugaart.tvbox.pan.PanException) {
            error = panProblem(e)
            null
        } catch (_: Exception) {
            error = "目录加载失败"
            null
        }
    }
    val title = PanFolders.titles[ref.site + "|" + ref.vod] ?: if (place.share != null) "分享" else panName(place.kind)
    fun play(i: Int) = g.nav.navigate(Route.Play(ref.play(0, i).routeId, startMs = TvBoxHistory.positionMs(ref.play(0, i))))
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-pan-folder")) {
        TvPageHeader(title, if (place.share != null) "SHARE" else "CLOUD", today, trailing = files?.let { "${it.size} 项" })
        val list = files
        when {
            list == null && error != null -> TvStateView("tvbox-tv-pan-error", "摊手", "目录加载失败", error, action = "重试", onAction = { attempt++ })
            list == null -> TvStateView("tvbox-tv-pan-loading", "摆稿纸", "正在加载", null)
            list.isEmpty() -> TvStateView("tvbox-tv-pan-empty", "摊手", "目录为空", null)
            else -> TvScrollColumn(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 18.dp)) {
                val vids = list.filter { it.isVideo }
                for ((i, f) in list.withIndex()) {
                    val vi = vids.indexOf(f)
                    TvLineRow("f-$i", Rules.episodeNo(i + 1), f.name, if (f.isFolder) "目录" else f.size?.let(::sizeText), default = i == 0, dim = !f.isFolder && !f.isVideo) {
                        when {
                            f.isFolder -> {
                                PanFolders.titles[ref.site + "|" + f.id] = f.name
                                g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, ref.site, f.id).routeId))
                            }
                            f.isVideo -> {
                                PanFolders.titles[ref.site + "|" + ref.vod] = title
                                PanLoginPrompt.ask(place.kind) {
                                    val needsSave = place.share != null && !PanAccounts.drive(place.kind).shareStreamsWithoutSave && !PanAccounts.saveOk(place.kind)
                                    if (needsSave) confirm = vi else play(vi)
                                }
                            }
                        }
                    }
                    if (confirm != null && confirm == vi && f.isVideo) {
                        Column(Modifier.padding(start = 106.dp, top = 12.dp, bottom = 24.dp)) {
                            BasicText("需先转存到网盘根目录的「gugaart-temp」，播放下一部影片时自动删除", style = Guga.song(24.sp, lineHeight = 38.sp), maxLines = 3)
                            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                                TvButton("转存并播放", { PanAccounts.allowSave(place.kind); confirm = null; play(vi) }, key = "save-yes", default = true)
                                TvButton("取消", { confirm = null }, key = "save-no")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(120.dp))
            }
        }
    }
}
