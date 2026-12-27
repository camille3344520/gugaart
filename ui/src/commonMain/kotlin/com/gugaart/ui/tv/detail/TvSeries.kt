package com.gugaart.ui.tv.detail

import com.gugaart.ui.wide.LocalUnderPlayer
import com.gugaart.ui.wide.arrives
import com.gugaart.ui.data.spoilerSafe
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.Skeleton
import com.gugaart.ui.components.spot
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Season
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.mascot.EditorNote
import com.gugaart.ui.mascot.LineFacts
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.mascot.editorNoteShown
import com.gugaart.ui.mascot.rememberNoteVoice
import com.gugaart.ui.player.episodeLines
import com.gugaart.ui.presswork.typeset
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.detail.SeriesHead
import com.gugaart.ui.screens.detail.initialSeason
import com.gugaart.ui.screens.detail.seasonMarkCopy
import com.gugaart.ui.screens.detail.loadEpisodes
import com.gugaart.ui.screens.detail.loadSeriesHead
import com.gugaart.ui.screens.detail.pagesOf
import com.gugaart.ui.screens.detail.rememberItemStills
import com.gugaart.ui.screens.detail.seriesNote
import com.gugaart.ui.screens.detail.showStills
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.screens.togglePlayed
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.TvLongPressMenu
import com.gugaart.ui.tv.TvPage
import com.gugaart.ui.tv.TvSpec
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.CancellationException


private val SIMILAR_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "Overview", "ProductionYear", "CommunityRating"))


suspend fun loadSimilar(client: EmbyClient, id: String): List<Title> = try {
    client.getSimilar(id, limit = 12, o = SIMILAR_FIELDS).items.map { client.titleOf(it) }.filter { it.id != id }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    emptyList()
}


fun tvDay(iso: String?): String? {
    val s = iso?.take(10) ?: return null
    val p = s.split('-')
    if (p.size != 3) return null
    val y = p[0].toIntOrNull() ?: return null
    val m = p[1].toIntOrNull() ?: return null
    val d = p[2].toIntOrNull() ?: return null
    return "$y 年 $m 月 $d 日"
}


fun tvEpisodeSub(e: Title, played: Boolean, current: Boolean): String =
    listOfNotNull(
        e.runtimeSec?.let { Rules.minutesOnly(it) },
        e.pct?.let { "已看 $it%" } ?: "已看".takeIf { played },
        "上次观看".takeIf { current },
    ).joinToString(" · ")


fun tvEpisodeKick(e: Title): String =
    listOfNotNull(episodeLines(e.episodeNo, e.name).number, e.runtimeSec?.let { "${((it + 30) / 60).coerceAtLeast(1)} 分钟" }, tvDay(e.premiere)).joinToString(" · ")


private object G {
    const val CTA = "cta"
    const val SEASONS = "seasons"
    const val PAGES = "pages"
    const val EPS = "eps"
    const val CAST = "cast"
    const val SIMILAR = "similar"
    const val MORE = "more"
}





fun seriesEdge(from: String, dir: TvDir, has: (String) -> Boolean): String? {
    val order = listOf("cta", "seasons", "pages", "eps", "cast", "similar", "stills", "extras")
    return when (dir) {
        TvDir.Left -> null
        TvDir.Right -> TvGroups.STAY

        TvDir.Down -> if (from == "cta") listOf("eps", "seasons", "cast", "similar", "stills", "extras").firstOrNull(has) ?: TvGroups.STAY
        else order.drop(order.indexOf(from) + 1).firstOrNull(has) ?: TvGroups.STAY
        TvDir.Up -> order.take(order.indexOf(from).coerceAtLeast(0)).lastOrNull(has) ?: TvGroups.STAY
    }
}


fun seriesScreenOf(group: String?, hasStills: Boolean = true): Int = when (group) {
    "seasons", "pages", "eps" -> 1
    "cast", "similar" -> 2
    "stills" -> 3
    "extras" -> if (hasStills) 4 else 3
    else -> 0
}

@Composable
fun TvSeriesScreen(id: String, today: Today, preview: Title? = null) {
    val head = rememberLoad("tv-series", id) { loadSeriesHead(it, id) }
    com.gugaart.ui.screens.CatchUpWhenMarked(head)
    val h = head.value ?: preview?.let { SeriesHead(series = it, seasons = emptyList(), upNext = null) }
    when {
        h != null -> TvSeries(h, today)
        head.error != null -> TvPage("", "FEATURE", today) { ErrorView(head.error!!, head::retry) }
        else -> TvPage("", "FEATURE", today) { if (head.showSkeleton) Skeleton(Modifier.padding(top = 60.dp).width(620.dp).height(120.dp)) }
    }
}






@Composable
fun TvSeries(head: SeriesHead, today: Today) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val preset = LocalPreset.current
    val colors = Guga.colors
    val hour = LocalHour.current
    val series = head.series
    val voice = rememberNoteVoice()
    val groups = remember { TvGroups() }
    val back = LocalBackDispatcher.current

    val poster = rememberImage(series.art.poster, keepPrevious = true)
    val tvSpot = com.gugaart.ui.components.rememberSpotColor(poster, tv = true)
    LaunchedEffect(tvSpot) { chrome.spot = tvSpot }
    LaunchedEffect(series.id) { com.gugaart.ui.tv.TvPerfTiming.onDetailContent(series.id) }
    var season by remember(head) { mutableStateOf(initialSeason(head, preset.season)) }
    var page by remember(head) { mutableIntStateOf(preset.episodePage) }
    var more by remember { mutableStateOf(preset.state == "more") }

    var markSeason by remember { mutableStateOf(preset.state == "markseason") }
    val spoiler = com.gugaart.ui.data.rememberSpoilerGuard()
    val slice = rememberLoad("tv-episodes", series.id, season?.id, page, spoiler) { loadEpisodes(it, series.id, season?.id, page).spoilerSafe(spoiler) }
    val pages = pagesOf(slice.value)
    val similar = rememberLoad("tv-similar", series.id) { loadSimilar(it, series.id) }
    val stills = rememberItemStills(series.id)
    val hasStills = showStills(stills)
    val extras = com.gugaart.ui.screens.detail.rememberExtras(series)
    val hasExtras = extras.isNotEmpty()
    val fav = chrome.isFavorite(series)
    val up = head.upNext
    val episodes = slice.value?.episodes.orEmpty()

    val total = seriesTotal(series, head.seasons.size, slice.value?.total)


    val cur = groups.current
    LaunchedEffect(cur) {
        if (cur == null) return@LaunchedEffect
        if (cur.startsWith("season-")) {
            head.seasons.firstOrNull { "season-${it.id}" == cur }?.let {
                if (it.id != season?.id) {
                    season = it
                    page = 0
                    groups.forget(G.EPS)
                    groups.forget(G.PAGES)
                }
            }
        } else if (cur.startsWith("page-")) {
            cur.removePrefix("page-").toIntOrNull()?.let {
                if (it != page) {
                    page = it
                    groups.forget(G.EPS)
                }
            }
        }
    }

    val screen = if (more) 0 else seriesScreenOf(groups.currentGroup, hasStills)
    groups.edge = { from, dir -> if (from == G.MORE) TvGroups.STAY else seriesEdge(from, dir, groups::has) }


    val covered = LocalUnderPlayer.current
    DisposableEffect(more, screen, markSeason, covered) {
        val un = when {
            covered -> null
            markSeason -> back.push {
                markSeason = false
                true
            }
            more -> back.push {
                more = false
                true
            }
            screen >= 3 -> back.push { groups.enter(seriesEdge(groups.currentGroup ?: "stills", TvDir.Up, groups::has).takeIf { it != TvGroups.STAY } ?: G.CTA, graph.focus) }
            screen == 2 -> back.push { groups.enter(if (groups.has(G.EPS)) G.EPS else G.CTA, graph.focus) }
            screen == 1 -> back.push { groups.enter(G.CTA, graph.focus) }
            else -> null
        }
        onDispose { un?.invoke() }
    }

    var markSeen by remember { mutableStateOf(false) }
    LaunchedEffect(markSeason) {
        if (markSeason) {
            markSeen = true
            groups.forget(G.CTA)
            groups.enterWhenReady(G.CTA, graph.focus)
        } else if (markSeen) {
            repeat(40) {
                if (graph.focus.request("cta-played")) return@LaunchedEffect
                kotlinx.coroutines.delay(25)
            }
        }
    }

    var moreSeen by remember { mutableStateOf(false) }
    LaunchedEffect(more) {
        if (more) {
            moreSeen = true
            groups.enterWhenReady(G.MORE, graph.focus)
        } else if (moreSeen) {
            groups.enterWhenReady(G.CTA, graph.focus)
        }
    }

    val play: () -> Unit = {
        val t = up ?: episodes.firstOrNull { !it.unaired }
        if (t != null) graph.play(t.id, t.positionSec?.times(1000))
    }
    val primaryText = when {
        up == null -> "从第 1 集播放"
        up.progress > 0f -> "续看" + (up.episodeNo?.let { " 第 $it 集" } ?: "")
        else -> "播放" + (up.episodeNo?.let { " 第 $it 集" } ?: "")
    }
    val primarySub = up?.let { if (it.progress > 0f) Rules.remaining(it.progress, it.runtimeSec) else it.runtimeSec?.let(Rules::minutesOnly) }

    TvGroupsRoot(groups, Modifier.testTag("tv-series")) {
        TvBackdrop(series.art, deep = screen > 0 || more)
        if (more) {
            TvSynopsisPage(series, today, primaryText, { more = false }, play)
        } else TvScreens(screen, 3 + (if (hasStills) 1 else 0) + (if (hasExtras) 1 else 0)) { index ->
            when (index) {
                0 -> Box(Modifier.fillMaxSize()) {
                    TvStandPoster(series.art.poster.takeIf { series.art.backdrop == null }, series.name, Modifier.testTag("tv-stand-poster"))
                    TvRunHead(caption = if (series.art.backdrop != null) "剧照｜${series.name}" else "海报｜${series.name}", today = today)
                    Column(Modifier.align(Alignment.BottomStart).padding(start = TvSpec.LEFT, bottom = TvDetailSpec.HERO_BOTTOM).width(TvDetailSpec.HERO_WIDTH)) {
                        Box(Modifier.arrives(0)) { TvKick(tvKickOf(series, "剧集")) }
                        TvTitle(series, Modifier.arrives(1).padding(top = 14.dp, bottom = 16.dp))
                        TvMeta(
                            series.rating,
                            listOfNotNull(
                                listOfNotNull(total?.let { "全 $it 集" }, series.runtimeSec?.let { "每集约 ${Rules.minutesOnly(it)}" }).joinToString(" · ").takeIf { it.isNotEmpty() },
                                series.officialRating,
                                series.studios.firstOrNull(),
                            ),
                            Modifier.typeset(0),
                        )
                        val lead = tvFirstSentence(series.overview)
                        if (lead.isNotEmpty()) {
                            BasicText(lead, Modifier.padding(top = 18.dp).typeset(1, TvDetailSpec.LEAD_LINE).width(980.dp), style = Guga.song(28.sp, FontWeight.SemiBold, lineHeight = 43.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }

                        val follow = com.gugaart.ui.components.rememberTraktFollow(series.id)
                        val seasonPlayed = season?.let { chrome.isPlayed(it.id, it.unplayed == 0) } == true
                        val confirming = season?.takeIf { markSeason }
                        if (confirming != null) {
                            val copy = seasonMarkCopy(confirming, toPlayed = !seasonPlayed)
                            TvGroup(G.CTA, listOf("cta-mark-ok", "cta-mark-cancel"), default = "cta-mark-cancel")
                            BasicText(copy.title, Modifier.padding(top = 26.dp).testTag("tv-mark-season"), style = Guga.song(34.sp, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            copy.note?.let { BasicText(it, Modifier.padding(top = 8.dp), style = Guga.song(25.sp, color = colors.dim), maxLines = 1) }
                            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                                TvActionButton("cta-mark-ok", copy.confirm, {
                                    markSeason = false
                                    graph.togglePlayed(chrome, confirming.id, seasonPlayed)
                                }, icon = GuguIcon.Check)
                                TvActionButton("cta-mark-cancel", "取消", { markSeason = false }, icon = GuguIcon.X)
                            }
                        } else {
                        val keys = listOfNotNull("cta-play", "cta-restart".takeIf { up != null }, "cta-fav", "cta-played", "cta-follow".takeIf { follow != null }, "cta-more".takeIf { series.overview.isNotEmpty() })
                        TvGroup(G.CTA, keys, default = "cta-play")
                        Row(Modifier.padding(top = 26.dp).arrives(2).wrapContentWidth(Alignment.Start, unbounded = true), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {

                            TvActionButton("cta-play", primaryText, play, icon = GuguIcon.Play, primary = true, sub = primarySub.takeIf { follow == null }, progress = up?.progress ?: 0f, default = true)
                            if (up != null) TvActionButton("cta-restart", "从第 1 集播放", { (episodes.firstOrNull { !it.unaired } ?: up).let { graph.play(it.id, 0) } }, icon = GuguIcon.RotateCcw)
                            TvActionButton("cta-fav", "收藏", {
                                graph.toggleFavorite(chrome, series.id, fav)
                                voice.say(MascotLines.pick(if (fav) "fav.off" else "fav.on", hour = hour, seed = series.id.hashCode() + today.day))
                            }, icon = GuguIcon.Heart) { TvSealSlot(fav, it) }
                            TvActionButton("cta-played", if (seasonPlayed) "整季已看 ✓" else "整季已看", { if (season != null) markSeason = true }, icon = GuguIcon.Check)
                            if (follow != null) TvActionButton("cta-follow", if (follow.following) "已追更 ✓" else "追更", follow.toggle, icon = if (follow.following) GuguIcon.Check else GuguIcon.Plus)
                            if (series.overview.isNotEmpty()) TvActionButton("cta-more", "简介全文", { more = true }, icon = GuguIcon.List)
                        }
                        }
                    }
                    TvDownHint(listOfNotNull(total?.let { "分集 $it" } ?: "分集", "演职人员 ${series.people.size}".takeIf { series.people.isNotEmpty() }, "相似".takeIf { similar.value?.isNotEmpty() == true }, "剧照 ${stills.size}".takeIf { hasStills }, "预告花絮 ${extras.size}".takeIf { hasExtras }))
                }

                1 -> Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        TvSectionTop(
                            series,
                            listOfNotNull(
                                "${head.seasons.size} 季".takeIf { head.seasons.size > 1 },
                                total?.let { "共 ${grouped(it)} 集" },
                                up?.episodeNo?.let { "当前第 $it 集" },
                            ).joinToString(" · "),
                            today,
                        )

                        Spacer(Modifier.height(42.dp))
                        val seasonKeys = head.seasons.map { "season-${it.id}" }
                        TvChipRow(G.SEASONS, seasonKeys, default = season?.let { "season-${it.id}" }) { i, key ->
                            val s = head.seasons[i]
                            TvChip(key, seasonName(s), s.id == season?.id, { groups.enter(G.EPS, graph.focus) }, count = s.episodes?.toString())
                        }

                        if (pages.isNotEmpty()) {
                            Spacer(Modifier.height(20.dp))
                            TvChipRow(G.PAGES, pages.map { "page-${it.index}" }, default = "page-$page", trailing = {
                                BasicText("每页 50 集 · 共 ${slice.value?.total ?: 0} 集", Modifier.padding(start = 16.dp), style = Guga.song(22.sp, color = colors.dim), maxLines = 1)
                            }) { i, key ->
                                TvChip(key, pages[i].label.replace("–", " – "), pages[i].index == page, { groups.enter(G.EPS, graph.focus) }, numeral = true)
                            }
                            Spacer(Modifier.height(30.dp))
                        } else {
                            groups.remove(G.PAGES)
                            Spacer(Modifier.height(48.dp))
                        }

                        val currentKey = up?.let { "ep-${it.id}" }
                        when {
                            slice.value == null && slice.error != null -> ErrorView(slice.error!!, slice::retry, Modifier.padding(start = TvSpec.LEFT).height(320.dp))
                            slice.value == null -> Row(Modifier.padding(start = TvSpec.LEFT).height(320.dp), horizontalArrangement = Arrangement.spacedBy(TvDetailSpec.CARD_GAP)) {
                                repeat(5) { Skeleton(Modifier.width(TvSpec.EPISODE_W).height(TvDetailSpec.EP_H)) }
                            }
                            episodes.isEmpty() -> {
                                groups.remove(G.EPS)
                                BasicText(
                                    if ((slice.value?.total ?: 0) > 0) "分集未加载" else "暂无分集",
                                    Modifier.padding(start = TvSpec.LEFT).height(320.dp),
                                    style = Guga.song(26.sp, color = colors.dim),
                                )
                            }
                            else -> TvLeadRow(G.EPS, episodes, { "ep-${it.id}" }, TvSpec.EPISODE_W, 320.dp, default = currentKey, visible = 5) { e, key, _ ->
                                val played = chrome.isPlayed(e.id, e.played && e.progress <= 0f)
                                TvEpisodeCard(
                                    e, key, played, current = key == currentKey,
                                    fallback = com.gugaart.ui.screens.detail.episodeStillFallback(e.episodeNo, stills, series.art.backdrop),
                                    subtitle = tvEpisodeSub(e, played, key == currentKey),
                                    onClick = { graph.play(e.id, e.positionSec?.times(1000)) },

                                    onLongClick = { TvLongPressMenu.open(e) },
                                )
                            }
                        }

                        val focusedEp = (groups.lastOf(G.EPS) ?: currentKey)?.let { k -> episodes.firstOrNull { "ep-${it.id}" == k } } ?: episodes.firstOrNull()
                        Row(
                            Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 14.dp).fillMaxWidth().testTag("tv-episode-detail"),
                            horizontalArrangement = Arrangement.spacedBy(70.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
                                if (focusedEp != null) {
                                    BasicText(tvEpisodeKick(focusedEp), Modifier.padding(top = 26.dp), style = Guga.song(22.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.14.em), maxLines = 1)
                                    BasicText(episodeLines(focusedEp.episodeNo, focusedEp.name).title.ifEmpty { "第 ? 集" }, Modifier.padding(top = 8.dp, bottom = 12.dp), style = Guga.song(40.sp, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    BasicText(
                                        focusedEp.overview.ifEmpty { "暂无简介" },
                                        style = Guga.song(26.sp, FontWeight.Medium, colors.dim, lineHeight = 42.sp),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            val note = episodeNote(head, focusedEp, hour, today.day)
                            Column(Modifier.width(560.dp)) {
                                if (editorNoteShown(note)) {
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
                                    EditorNote(note, Modifier.padding(top = 36.dp), label = "观看进度", english = "PROGRESS", voice = voice, photo = 68.dp)
                                }
                            }
                        }
                    }
                    TvDownHint(listOfNotNull("演职人员 ${series.people.size}".takeIf { series.people.isNotEmpty() }, "相似".takeIf { similar.value?.isNotEmpty() == true }, "剧照 ${stills.size}".takeIf { hasStills }, "预告花絮 ${extras.size}".takeIf { hasExtras }))
                }

                2 -> TvHintedScreen(listOfNotNull("剧照 ${stills.size}".takeIf { hasStills }, "预告花絮 ${extras.size}".takeIf { hasExtras })) {
                    TvCastScreen(series, similar.value.orEmpty(), today, if (series.people.isEmpty()) "相似" else "演职人员 ${series.people.size} 位")
                }

                3 -> if (hasStills) Box(Modifier.fillMaxSize()) {
                    TvStillsScreen(series, stills, today)
                    if (hasExtras) TvDownHint(listOf("预告花絮 ${extras.size}"))
                } else {
                    groups.remove(TV_STILLS)
                    if (hasExtras) TvExtrasScreen(series, extras, today)
                }

                else -> if (hasExtras) TvExtrasScreen(series, extras, today) else groups.remove(TV_EXTRAS)
            }
        }
    }
}





fun seriesTotal(series: Title, seasons: Int, sliceTotal: Int?): Int? = series.count ?: sliceTotal?.takeIf { seasons <= 1 && it > 0 }


private fun seasonName(s: Season): String = if (s.number != null && s.number > 0) "第 ${s.number} 季" else s.name

private fun grouped(n: Int): String = if (n < 1000) n.toString() else "${n / 1000},${(n % 1000).toString().padStart(3, '0')}"


private fun episodeNote(head: SeriesHead, e: Title?, hour: Int, day: Int): String? {
    if (e != null && e.progress > 0f && e.positionSec != null) {
        return MascotLines.pick(
            "detail.resume",
            LineFacts(ep = e.episodeNo, time = Rules.clock(e.positionSec * 1000), remain = e.runtimeSec?.let { Rules.minutesOnly((it * (1f - e.progress)).toLong()) }, pct = e.pct),
            hour,
            e.id.hashCode() + day,
        )
    }
    return seriesNote(head, hour, day)
}


object TvCastSpec {

    val CAST_H = 370.dp

    val CAST_H_TIGHT = 336.dp

    val SIMILAR_H = 434.dp

    val HINT_ZONE = TvDetailSpec.DOWN_BOTTOM + 40.dp
}




@Composable
fun TvHintedScreen(hint: List<String>, content: @Composable () -> Unit) {
    Layout(
        content = {
            Box { content() }
            Box(Modifier.testTag("tv-down-hint")) { TvDownHint(hint) }
        },
        modifier = Modifier.fillMaxSize(),
    ) { (body, line), constraints ->
        val b = body.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val l = line.measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            b.place(0, 0)
            if (b.height <= constraints.maxHeight - TvCastSpec.HINT_ZONE.roundToPx()) l.place(0, 0)
        }
    }
}





@Composable
fun TvCastScreen(title: Title, similar: List<Title>?, today: Today, note: String, top: (@Composable () -> Unit)? = null) {
    val graph = LocalGraph.current
    val groups = LocalTvGroups.current
    val people = title.people.isNotEmpty()
    Column(Modifier.fillMaxWidth().testTag("tv-cast-screen")) {
        TvSectionTop(title, note, today)
        top?.invoke()
        if (people) {
            TvSecHead("演职人员", modifier = Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = if (similar != null) 12.dp else 28.dp), trailing = "${title.people.size} 位")
            Spacer(Modifier.height(24.dp))
            TvLeadRow("cast", title.people.distinctBy { it.id }, { "person-${it.id}" }, TvSpec.PERSON_W, if (similar.isNullOrEmpty()) TvCastSpec.CAST_H else TvCastSpec.CAST_H_TIGHT, visible = 10) { p, key, _ ->
                TvPersonCard(p, key, { graph.open(p.id) })
            }
        } else {
            groups.remove("cast")
        }
        if (similar == null) return@Column
        if (similar.isNotEmpty()) {
            TvSecHead("相似", modifier = Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = if (people) 0.dp else 12.dp))
            Spacer(Modifier.height(24.dp))
            TvSimilarRow(similar)
        } else {
            groups.remove("similar")
        }
    }
}

@Composable
private fun TvSimilarRow(similar: List<Title>) {
    val graph = LocalGraph.current
    TvLeadRow("similar", similar, { "similar-${it.id}" }, TvSpec.POSTER, TvCastSpec.SIMILAR_H, visible = 8) { t, key, _ ->
        TvPosterCard(t, key, { graph.open(t.id) }, onLongClick = { TvLongPressMenu.open(t) })
    }
}


fun tvSimilarFacts(t: Title): String =
    listOfNotNull(tvKickOf(t, tvKindName(t.kind)), if (t.kind == Kind.Series) t.count?.let { "全 $it 集" } else t.runtimeSec?.let(Rules::minutes), t.rating?.let { "★ $it" }).joinToString(" · ")





@Composable
fun TvSimilarScreen(title: Title, similar: List<Title>, today: Today) {
    val groups = LocalTvGroups.current
    val colors = Guga.colors
    Column(Modifier.fillMaxWidth().testTag("tv-similar-screen")) {
        TvSectionTop(title, "相似 ${similar.size} 部", today)
        TvSecHead("相似", modifier = Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 72.dp), trailing = "${similar.size} 部")
        Spacer(Modifier.height(36.dp))
        TvSimilarRow(similar)
        val at = groups.lastOf("similar")?.let { k -> similar.firstOrNull { "similar-${it.id}" == k } } ?: similar.firstOrNull() ?: return@Column
        Column(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 14.dp).testTag("tv-similar-detail")) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
            BasicText(tvSimilarFacts(at), Modifier.padding(top = 26.dp), style = Guga.song(22.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.14.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(at.name, Modifier.padding(top = 8.dp, bottom = 12.dp), style = Guga.song(40.sp, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val lead = tvFirstSentence(at.overview)
            if (lead.isNotEmpty()) BasicText(lead, Modifier.width(1200.dp), style = Guga.song(26.sp, FontWeight.Medium, colors.dim, lineHeight = 42.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}





@Composable
fun TvSynopsisPage(title: Title, today: Today, playText: String, onClose: () -> Unit, onPlay: () -> Unit) {
    val colors = Guga.colors
    Box(Modifier.fillMaxSize().testTag("tv-synopsis")) {
        TvSectionTop(title, "简介全文", today)
        Column(Modifier.padding(start = TvSpec.LEFT, top = 170.dp).width(380.dp)) {
            Box(Modifier.width(280.dp).height(420.dp).border(1.dp, colors.line)) { CoverImage(title.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) }
            TvMeta(title.rating, emptyList(), Modifier.padding(top = 26.dp))
            val facts = listOfNotNull(
                title.genres.take(6).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { "题材" to it },
                tvDay(title.premiere)?.let { "首播" to it },
                Rules.studios(title.studios)?.let { "出品 · ${title.studios.size} 家" to it },
            )
            for ((k, v) in facts) {
                BasicText(k, Modifier.padding(top = 14.dp), style = Guga.song(20.sp, color = colors.spot, letterSpacing = 0.16.em), maxLines = 1)
                BasicText(v, Modifier.padding(top = 4.dp), style = Guga.song(23.sp, FontWeight.SemiBold, lineHeight = 34.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(Modifier.padding(start = 600.dp, end = TvSpec.RIGHT, top = 166.dp).fillMaxSize()) {
            TvSecHead("简介", trailing = "${title.overview.length} 字")
            TvTwoColumns(title.overview, Modifier.padding(top = 18.dp).fillMaxWidth().height(690.dp))
            TvGroup("more", listOf("more-close", "more-play"), default = "more-close")
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                TvActionButton("more-close", "收起", onClose, icon = GuguIcon.ChevronLeft)
                TvActionButton("more-play", playText, onPlay, icon = GuguIcon.Play, primary = true)
            }
        }
    }
}


@Composable
fun TvTwoColumns(text: String, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val style: TextStyle = Guga.song(26.sp, FontWeight.Medium, lineHeight = 44.sp).copy(textAlign = TextAlign.Justify)
    val capStyle = Guga.song(104.sp, FontWeight.Black, colors.spot, lineHeight = 96.sp)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val gap = 56.dp
        val colW = (maxWidth - gap) / 2
        val lines = (maxHeight.value / 44f).toInt().coerceAtLeast(3)
        val capW = 118.dp
        val body = text.trim()
        if (body.isEmpty()) return@BoxWithConstraints
        val cap = body.take(1)
        val rest = body.drop(1)
        val parts = remember(body, colW, lines) {
            with(density) {
                val a = measurer.measure(rest, style, constraints = Constraints(maxWidth = (colW - capW).roundToPx()), maxLines = 2)
                val endA = if (a.lineCount < 2) rest.length else a.getLineEnd(1, visibleEnd = false)
                val afterA = rest.substring(endA)
                val b = measurer.measure(afterA, style, constraints = Constraints(maxWidth = colW.roundToPx()), maxLines = lines - 2)
                val endB = if (b.lineCount < lines - 2) afterA.length else b.getLineEnd(b.lineCount - 1, visibleEnd = false)
                Triple(rest.substring(0, endA), afterA.substring(0, endB), afterA.substring(endB))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Column(Modifier.width(colW)) {
                Row {
                    BasicText(cap, Modifier.width(capW).height(88.dp), style = capStyle, maxLines = 1)
                    BasicText(parts.first, style = style, maxLines = 2)
                }
                BasicText(parts.second, style = style, maxLines = lines - 2)
            }
            BasicText(parts.third, Modifier.width(colW), style = style, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
    }
}
