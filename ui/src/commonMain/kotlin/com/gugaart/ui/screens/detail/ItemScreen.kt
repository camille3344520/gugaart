package com.gugaart.ui.screens.detail

import com.gugaart.ui.player.rememberFilmEnd
import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.presswork.unfoldIn
import com.gugaart.ui.presswork.meltingRail
import com.gugaart.ui.mascot.editorNoteShown
import com.gugaart.ui.presswork.paperStock
import com.gugaart.ui.data.Art
import com.gugaart.ui.presswork.rememberIssueSeed
import com.gugaart.ui.presswork.typeset
import com.gugaart.ui.presswork.LocalIssueLayer
import com.gugaart.ui.presswork.IssueBody
import com.gugaart.ui.data.spoilerSafe
import com.gugaart.ui.player.formatBadges
import com.gugaart.ui.player.FormatBadgeRow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.ConfirmSheet
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.EpisodeRow
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.FullBleed
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.components.Skeleton
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.VolumeCell
import com.gugaart.ui.components.bleedSourceOf
import com.gugaart.ui.components.phoneHeroHeight
import com.gugaart.ui.components.BleedSource
import com.gugaart.ui.components.spot
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.data.getItemShared
import com.gugaart.ui.mascot.EditorNote
import com.gugaart.ui.mascot.LineFacts
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.mascot.rememberNoteVoice
import com.gugaart.ui.screens.BackRow
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.screens.togglePlayed
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.ui.LocalGraph


internal val SERIES_BLEED = 420.dp
internal val MOVIE_BLEED = 430.dp
internal val PERSON_BLEED = 540.dp





@Composable
fun ItemScreen(id: String, day: Int) {

    com.gugaart.ui.data.RemoteRef.parse(id)?.let { ref ->
        com.gugaart.ui.data.RemoteBrowseHost(ref) { ItemScreen(ref.itemId, day) }
        return
    }
    val graph = LocalGraph.current
    val item = rememberLoad("item", id) { c -> c.titleOf(c.getItemShared(id)) }

    val preview = LocalIssueLayer.current?.preview?.takeIf { it.id == id && (it.kind == Kind.Movie || it.kind == Kind.Series) }
    val t = item.value ?: preview.takeIf { item.error == null }
    when {
        t == null && item.error != null -> DetailShell("", { graph.nav.backOrHome() }) { ErrorView(item.error!!, item::retry) }
        t == null -> Opening({ graph.nav.backOrHome() }) { if (item.showSkeleton) LoadingView() }
        t.kind == Kind.Series -> SeriesScreen(t.id, day, preview)
        t.kind == Kind.Episode -> EpisodeScreen(if (com.gugaart.ui.data.rememberSpoilerGuard()) t.spoilerSafe() else t, day)
        t.kind == Kind.Person -> PersonScreen(t.id)
        t.kind == Kind.Movie -> Box(Modifier.fillMaxSize()) {
            MoviePhone(t, day, full = item.value != null)

            com.gugaart.ui.components.OfflineWord(item, Modifier.align(Alignment.TopCenter).padding(top = Guga.dimens.statusBar + 14.dp), boxed = true)
        }
        t.kind == Kind.BoxSet -> com.gugaart.ui.screens.sets.SetScreen(t, day)
        else -> DetailShell(t.name, { graph.nav.backOrHome() }) { com.gugaart.ui.components.StateView("state-coming", "摆稿纸", "无法显示", "暂不支持此类型的内容") }
    }
}


@Composable
internal fun DetailShell(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = Guga.dimens.statusBar + 50.dp)) { content() }
        BackRow(title, solid = true, onBack = onBack)
    }
}

@Composable
fun SeriesScreen(id: String, day: Int, preview: Title? = null) {
    val graph = LocalGraph.current
    val head = rememberLoad("series", id) { loadSeriesHead(it, id) }
    com.gugaart.ui.screens.CatchUpWhenMarked(head)
    val h = head.value ?: preview?.takeIf { head.error == null }?.let { remember(it) { SeriesHead(it, emptyList(), null) } }
    when {
        h != null -> Box(Modifier.fillMaxSize()) {
            SeriesPhone(h, day, full = head.value != null)
            com.gugaart.ui.components.OfflineWord(head, Modifier.align(Alignment.TopCenter).padding(top = Guga.dimens.statusBar + 14.dp), boxed = true)
        }
        head.error != null -> DetailShell("", { graph.nav.backOrHome() }) { ErrorView(head.error!!, head::retry) }
        else -> Opening({ graph.nav.backOrHome() }) { if (head.showSkeleton) LoadingView() }
    }
}




@Composable
internal fun Opening(onBack: () -> Unit, loading: @Composable () -> Unit) {
    if (rememberIssueSeed() == null) return DetailShell("", onBack, loading)
    Box(Modifier.fillMaxSize()) {
        FullBleed(Art(), phoneHeroHeight(Art(poster = ""), SERIES_BLEED), poster = true)
        BackRow("", solid = false, onBack = onBack)
    }
}





@Composable
fun SeriesPhone(head: SeriesHead, day: Int, full: Boolean = true) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val preset = LocalPreset.current
    val dimens = Guga.dimens
    val type = Guga.type
    val colors = Guga.colors
    val series = head.series
    val hour = LocalHour.current
    val scroll = rememberScrollState(preset.scroll)
    com.gugaart.ui.screens.ScrollsToTop { scroll.animateScrollTo(0) }
    val voice = rememberNoteVoice()

    val stills = rememberItemStills(series.id)
    val autoStill = LocalAutoOpenStill.current
    var openStill by remember { mutableStateOf(autoStill) }


    val poster = rememberImage(series.art.poster, keepPrevious = true)
    LaunchedEffect(poster) { if (poster != null || series.art.poster == null) chrome.spot = poster?.spot() }

    var season by remember(head) { mutableStateOf(initialSeason(head, preset.season)) }
    var page by remember(head) { mutableIntStateOf(preset.episodePage) }
    var volumesOpen by remember { mutableStateOf(preset.volumesOpen) }

    var markSeason by remember { mutableStateOf(preset.state == "markseason") }
    val spoiler = com.gugaart.ui.data.rememberSpoilerGuard()

    val slice = if (full) rememberEpisodes("episodes", series.id, season?.id, page, spoiler) else null
    val pages = pagesOf(slice?.tally)
    val fav = chrome.isFavorite(series)

    val heroH = phoneHeroHeight(series.art, SERIES_BLEED)
    val solidAt = with(LocalDensity.current) { (heroH - dimens.statusBar - 50.dp - 70.dp).toPx() }

    val line = with(LocalDensity.current) { type.leadLine.toDp() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).paperStock().testTag("series-phone")) {
            FullBleed(
                series.art,
                heroH,
                framing = Framing.of(series.id),
                poster = true,
                caption = when (bleedSourceOf(series.art, poster = true)) {
                    BleedSource.Poster -> "海报 · ${series.name}"
                    BleedSource.Backdrop -> "剧照 · ${series.name}"
                    BleedSource.PosterBlur -> "海报 · ${series.name}"
                    BleedSource.None -> null
                },
                scrollPx = { scroll.value.toFloat() },
            ) {
                TitleBlock(
                    series,
                    series.kicker("剧集"),
                    listOfNotNull(series.status, series.officialRating).joinToString(" · ").takeIf { it.isNotEmpty() },
                    Modifier.align(Alignment.BottomStart).padding(horizontal = dimens.margin).padding(bottom = 4.dp),
                    sealed = fav,
                )
            }
            if (full) IssueBody {
            Column(Modifier.padding(horizontal = dimens.margin)) {
                FactsRow("主演", leads(series).joinToString(" ").takeIf { it.isNotEmpty() }, "全", series.count?.let { "$it 集" }, Modifier.padding(top = 12.dp).typeset(0))

                val up = head.upNext
                val (label, time) = resumeLabel(up?.copy(name = ""))
                PrimaryButton(
                    label,
                    { head.upNext?.let { graph.play(it.id, it.positionSec?.times(1000)) } ?: slice?.shown?.episodes?.firstOrNull { !it.unaired }?.let { graph.play(it.id) } },
                    Modifier.padding(top = 18.dp).fillMaxWidth().typeset(2),
                    progress = head.upNext?.progress ?: 0f,
                    trailing = up?.takeIf { it.progress > 0f }?.let { Rules.remaining(it.progress, it.runtimeSec) } ?: time,
                )
                ActionsRow(
                    "整季已看",
                    played = season?.let { chrome.isPlayed(it.id, it.unplayed == 0) } == true,
                    onPlayed = { if (season != null) markSeason = true },
                    modifier = Modifier.padding(top = 14.dp).typeset(3),
                    restart = head.upNext?.takeIf { it.progress > 0f }?.let { u -> { graph.play(u.id, 0L) } },
                    onMore = { com.gugaart.ui.screens.PhoneItemMenu.open(series) },
                )

                com.gugaart.ui.components.rememberTraktFollow(series.id)?.let { f ->
                    com.gugaart.ui.components.TextLink(if (f.following) "✓ 已追更 · Trakt" else "＋ 追更 · Trakt", f.toggle, Modifier.padding(top = 12.dp).testTag("trakt-follow"))
                }
                Overview(Rules.fold(series.overview, PHONE_FOLD_CHARS), Modifier.padding(top = 18.dp).typeset(3, line))
                Rule(Modifier.padding(top = 18.dp).typeset(6))
                val note = seriesNote(head, hour, day)
                if (editorNoteShown(note)) {
                    EditorNote(note, Modifier.padding(vertical = 14.dp).typeset(7), label = "观看进度", english = "PROGRESS", voice = voice, photo = 46.dp)
                    Rule()
                }


                val many = head.seasons.size > 1
                SectionHeader(
                    "分集",
                    "EPISODES",
                    Modifier.padding(top = 26.dp).typeset(8),
                    trailing = seasonTally(season.takeIf { head.seasons.isNotEmpty() }, slice?.tally?.total, slice?.tally?.unaired ?: 0)?.let { if (many) "$it ▾" else it },
                    onTrailing = if (many) ({ volumesOpen = !volumesOpen }) else null,
                )

                AnimatedVisibility(many && volumesOpen, enter = unfoldIn(), exit = unfoldOut()) {
                    Column(Modifier.padding(top = 10.dp).testTag("volumes")) {
                        Rule(strong = true)
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            com.gugaart.ui.components.Kicker(listOf("选季", "${head.seasons.size} 季") + listOfNotNull(series.count?.let { "$it 集" }), Modifier.weight(1f))
                            TextLink("收起", { volumesOpen = false }, color = colors.dim)
                        }
                        for (row in head.seasons.chunked(6)) {
                            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (s in row) {
                                    val (text, latin) = seasonLabel(s)
                                    VolumeCell(text, s.episodes?.let { "$it 集" }, s.id == season?.id, s.number != null && s.number == head.upNext?.seasonNo, {
                                        season = s
                                        page = 0
                                    }, Modifier.weight(1f), latin = latin)
                                }
                                repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        Rule(Modifier.padding(top = 6.dp))
                    }
                }

                if (pages.isNotEmpty()) {
                    Row(Modifier.padding(top = 12.dp).fillMaxWidth().meltingRail().testTag("episode-pager"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (p in pages) Chip(p.label, p.index == page, { page = p.index })
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    com.gugaart.ui.download.SeasonDownloadLink(series.id, season)
                }
                val episodes = slice?.shown?.episodes
                when {
                    slice?.failed != null -> ErrorView(slice.failed!!, slice::retry)
                    episodes == null -> repeat(4) {

                        Skeleton(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(58.dp))
                        Rule()
                    }
                    episodes.isEmpty() -> BasicText(if ((slice?.shown?.total ?: 0) > 0) "分集未加载" else "暂无分集", Modifier.padding(vertical = 24.dp), style = Guga.song(type.caption, color = colors.dim))
                    else -> for (e in episodes) {
                        val n = e.episodeNo ?: 0

                        val played = chrome.isPlayed(e.id, e.played && e.progress <= 0f)
                        EpisodeRow(
                            number = n,
                            name = e.name,
                            subtitle = episodeSubtitle(e, played, series.runtimeSec),

                            thumbUrl = e.art.still,
                            current = e.id == head.upNext?.id,
                            played = played,
                            progress = e.progress,
                            onClick = { graph.play(e.id, e.positionSec?.times(1000)) },
                            unaired = e.unaired,
                            download = { com.gugaart.ui.download.EpisodeDownloadCell(e) },
                            onTick = {
                                graph.togglePlayed(chrome, e.id, played)
                                voice.say(MascotLines.pick(if (played) "played.off" else "played.on", LineFacts(ep = e.episodeNo), hour, e.id.hashCode() + day))
                            },
                        )
                        Rule()
                    }
                }
            }
            CastBand(series.people, { graph.open(it.id) }, Modifier.padding(top = dimens.sectionGap))
            ExtrasBand(rememberExtras(series), { graph.play(it.id) }, Modifier.padding(top = dimens.sectionGap))
            StillsBand(stills, { openStill = it }, Modifier.padding(top = dimens.sectionGap))
            SimilarBand(series, Modifier.padding(top = dimens.sectionGap))
            }
            Spacer(Modifier.height(72.dp))
        }
        BackRow(
            series.name,
            solid = com.gugaart.ui.screens.scrolledPast(scroll, solidAt),
            onBack = { graph.nav.backOrHome() },
            favorite = fav,
            onFavorite = {
                graph.toggleFavorite(chrome, series.id, fav)
                voice.say(MascotLines.pick(if (fav) "fav.off" else "fav.on", hour = hour, seed = series.id.hashCode() + day))
            },
        )
        openStill?.let { StillsViewer(stills, it) { openStill = null } }
        season?.takeIf { markSeason }?.let { s ->
            val seen = chrome.isPlayed(s.id, s.unplayed == 0)
            val copy = seasonMarkCopy(s, toPlayed = !seen)
            ConfirmSheet(
                title = copy.title,
                text = copy.note.orEmpty(),
                confirm = copy.confirm,
                onConfirm = {
                    markSeason = false
                    graph.togglePlayed(chrome, s.id, seen)
                },
                onDismiss = { markSeason = false },
            )
        }
    }
}





@Composable
fun MoviePhone(movie: Title, day: Int, full: Boolean = true) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val preset = LocalPreset.current
    val dimens = Guga.dimens
    val type = Guga.type
    val colors = Guga.colors
    val hour = LocalHour.current
    val scroll = rememberScrollState(preset.scroll)
    com.gugaart.ui.screens.ScrollsToTop { scroll.animateScrollTo(0) }
    val voice = rememberNoteVoice()

    val stills = rememberItemStills(movie.id)
    val autoStill = LocalAutoOpenStill.current
    var openStill by remember { mutableStateOf(autoStill) }
    val poster = rememberImage(movie.art.poster, keepPrevious = true)
    LaunchedEffect(poster) { if (poster != null || movie.art.poster == null) chrome.spot = poster?.spot() }
    val fav = chrome.isFavorite(movie)
    val played = chrome.isPlayed(movie.id, movie.played)

    val heroH = phoneHeroHeight(movie.art, MOVIE_BLEED)
    val solidAt = with(LocalDensity.current) { (heroH - dimens.statusBar - 50.dp - 70.dp).toPx() }


    val sources = if (full) rememberSourcesState(movie) else null
    val source = sources?.selected?.mediaSource ?: movie.sources.firstOrNull()

    val picks = rememberTrackPicks(source)
    var sheet by remember(movie.id) { mutableStateOf(preset.state?.takeIf { it == "ver" || it == "audio" || it == "sub" }) }

    LocalDetailPickerSink.current?.let { sink -> androidx.compose.runtime.LaunchedEffect(picks) { sink(DetailPickerDriver(picks) { sheet = it }) } }

    val line = with(LocalDensity.current) { type.leadLine.toDp() }

    val endsAt = rememberFilmEnd(movie.runtimeSec, movie.positionSec, movie.progress)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).paperStock().testTag("movie-phone")) {
            FullBleed(
                movie.art,
                heroH,
                framing = Framing.of(movie.id),
                poster = true,
                caption = when (bleedSourceOf(movie.art, poster = true)) {
                    BleedSource.Poster -> "海报 · ${movie.name}"
                    BleedSource.Backdrop -> "剧照 · ${movie.name}" + (movie.year?.let { " · $it" } ?: "")
                    BleedSource.PosterBlur -> "海报 · ${movie.name}"
                    BleedSource.None -> null
                },
                scrollPx = { scroll.value.toFloat() },
            ) {
                TitleBlock(
                    movie,
                    movie.kicker(if (movie.kind == Kind.Episode) "单集" else "电影"),
                    listOfNotNull(movie.runtimeSec?.let { Rules.minutes(it) }, movie.officialRating).joinToString(" · ").takeIf { it.isNotEmpty() },
                    Modifier.align(Alignment.BottomStart).padding(horizontal = dimens.margin).padding(bottom = 4.dp),
                    sealed = fav,
                )
            }
            if (sources != null) IssueBody {
            Column(Modifier.padding(horizontal = dimens.margin)) {

                movie.lead?.takeIf { it.length <= 40 && !movie.overview.startsWith(it) }?.let {
                    BasicText(it, Modifier.padding(top = 10.dp).typeset(0), style = Guga.song(type.row, androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 2)
                }
                val cast = leads(movie)
                FactsRow("主演", cast.getOrNull(0), if (cast.size > 1) "联合主演" else null, cast.getOrNull(1), Modifier.padding(top = 14.dp).typeset(0), stack = true)

                FormatBadgeRow(formatBadges(source, null, null), 1.15f, Modifier.padding(top = 16.dp).typeset(1), notes = false)
                PrimaryButton(
                    if (movie.progress > 0f) "续看" else "播放",
                    { graph.playback.play(sources.playRoute(movie.positionSec?.times(1000), picks.audioIndex, picks.subtitleIndex)) },
                    Modifier.padding(top = 18.dp).fillMaxWidth().typeset(2),
                    progress = movie.progress,
                    trailing = if (movie.progress > 0f) Rules.remaining(movie.progress, movie.runtimeSec) ?: Rules.progressLabel(movie.progress, movie.runtimeSec, true) else specLine(source),
                )
                endsAt?.let { BasicText("现在播放，$it", Modifier.padding(top = 8.dp).typeset(2), style = Guga.song(type.caption, color = colors.dim), maxLines = 1) }
                ActionsRow(
                    "标记已看",
                    played,
                    { graph.togglePlayed(chrome, movie.id, played) },
                    Modifier.padding(top = 14.dp).typeset(3),
                    restart = if (movie.progress > 0f) ({ graph.playback.play(sources.playRoute(0L, picks.audioIndex, picks.subtitleIndex)) }) else null,
                    onMore = { com.gugaart.ui.screens.PhoneItemMenu.open(movie) },

                    extra = { com.gugaart.ui.download.DownloadLink(movie, source?.id) },
                )


                TrackPickerGroup(sources, picks, { sheet = it }, Modifier.padding(top = 18.dp).typeset(4))

                if (movie.overview.isNotEmpty()) {
                    Overview(Rules.fold(movie.overview, PHONE_FOLD_CHARS), Modifier.padding(top = 18.dp).typeset(5, line))
                    Rule(Modifier.padding(top = 18.dp).typeset(8))
                }
                val note = movieNote(movie, hour, day)
                if (editorNoteShown(note)) {
                    EditorNote(note, Modifier.padding(vertical = 14.dp).typeset(9), label = "观看进度", english = "PROGRESS", voice = voice, photo = 46.dp)
                    Rule()
                }

                Rules.studios(movie.studios)?.let {
                    BasicText("出品  $it", Modifier.padding(top = 14.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 2)
                }
            }
            CastBand(movie.people, { graph.open(it.id) }, Modifier.padding(top = dimens.sectionGap))
            ExtrasBand(rememberExtras(movie), { graph.play(it.id) }, Modifier.padding(top = dimens.sectionGap))
            StillsBand(stills, { openStill = it }, Modifier.padding(top = dimens.sectionGap))

            if (movie.kind == Kind.Movie) SimilarBand(movie, Modifier.padding(top = dimens.sectionGap))
            }
            Spacer(Modifier.height(72.dp))
        }
        BackRow(movie.name, solid = com.gugaart.ui.screens.scrolledPast(scroll, solidAt), onBack = { graph.nav.backOrHome() }, favorite = fav, onFavorite = {
            graph.toggleFavorite(chrome, movie.id, fav)
            voice.say(MascotLines.pick(if (fav) "fav.off" else "fav.on", hour = hour, seed = movie.id.hashCode() + day))
        })
        openStill?.let { StillsViewer(stills, it) { openStill = null } }
        if (sources != null) TrackPickerSheets(sheet, sources, picks) { sheet = null }
    }
}
