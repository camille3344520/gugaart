package com.gugaart.ui.desktop.detail

import com.gugaart.ui.player.rememberFilmEnd
import com.gugaart.ui.wide.arrives
import com.gugaart.ui.player.formatBadges
import com.gugaart.ui.player.FormatBadgeRow
import com.gugaart.ui.desktop.deskFocusRing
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.ProofTick
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SealSlot
import com.gugaart.ui.components.spot
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.desktop.DesktopContextMenu
import com.gugaart.ui.mascot.EditorNote
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.mascot.editorNoteShown
import com.gugaart.ui.mascot.rememberNoteVoice
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.detail.movieNote
import com.gugaart.ui.screens.detail.sizeText
import com.gugaart.ui.screens.detail.SourceDot
import com.gugaart.ui.screens.detail.SourceProgress
import com.gugaart.ui.screens.detail.SourceRowText
import com.gugaart.ui.screens.detail.SourceTags
import com.gugaart.ui.screens.detail.rememberSourcesState
import com.gugaart.ui.screens.detail.rememberTrackPicks
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.screens.togglePlayed
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.MediaStream
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalWindowDp
import com.gugaart.ui.presswork.LocalIssueLayer
import com.gugaart.ui.presswork.typeset
import com.gugaart.ui.wide.landsHere





data class PickOption(val name: String, val note: String, val index: Int = -1, val source: SourceRowText? = null)


fun versionOption(r: SourceRowText): PickOption = PickOption(r.title, r.spec, source = r)


fun trackOptions(streams: List<MediaStream>): List<PickOption> =
    com.gugaart.ui.data.trackNames(streams).mapIndexed { i, n -> PickOption(n.text, n.tags.joinToString(" · "), streams[i].index) }








@Composable
fun DesktopMovie(movie: Title, today: Today, ready: Boolean = true) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val preset = LocalPreset.current
    val colors = Guga.colors
    val hour = LocalHour.current
    val voice = rememberNoteVoice()
    val m = Guga.dimens.margin
    val gap = Guga.dimens.gutter * 2
    val width = dWidth()
    val state = preset.state
    val poster = rememberImage(movie.art.poster, keepPrevious = true)
    LaunchedEffect(poster) { chrome.spot = poster?.spot() }
    val fav = chrome.isFavorite(movie)
    val played = chrome.isPlayed(movie.id, movie.played)


    val sources = rememberSourcesState(movie)
    val source = sources.selected?.mediaSource ?: movie.sources.firstOrNull()


    val picks = rememberTrackPicks(source)
    val audios = picks.audios
    val subs = picks.subs
    var openPick by remember { mutableStateOf(if (state == "ver") "ver" else null) }

    val playNow = {
        graph.playback.play(
            sources.playRoute(
                resumeMs = movie.positionSec?.takeIf { movie.progress > 0f }?.times(1000),
                audio = picks.audioIndex,
                subtitle = picks.subtitleIndex,
            ),
        )
    }
    val toggleFav = {
        graph.toggleFavorite(chrome, movie.id, fav)
        voice.say(MascotLines.pick(if (fav) "fav.off" else "fav.on", hour = hour, seed = movie.id.hashCode() + today.day))
    }
    DesktopItemActions.Offer(toggleFav.takeIf { ready }, { graph.togglePlayed(chrome, movie.id, played) }.takeIf { ready }, { playNow() }.takeIf { ready })


    val content = LocalWindowDp.current.width - m * 2
    val cols = when (width) {
        DWidth.Sm -> floatArrayOf(3f, 6f)
        DWidth.Md -> floatArrayOf(2.6f, 6f, 3.4f)
        DWidth.Xl -> floatArrayOf(2.2f, 5.6f, 3.2f, 3.4f)
    }

    val stands = movie.art.backdrop == null && movie.art.poster != null
    val posterW = (content - gap * (cols.size - 1)) * (cols[0] / cols.sum())

    val endsAt = rememberFilmEnd(movie.runtimeSec, movie.positionSec, movie.progress)
    val facts: @Composable (Modifier) -> Unit = { mod ->
        DFacts(mod) {
            DPeople("导演", movie.people.filter { it.type == "Director" }.take(3)) { graph.open(it.id) }
            DPeople("编剧", movie.people.filter { it.type == "Writer" }.take(2)) { graph.open(it.id) }
            DPeople("主演", movie.people.filter { it.type == "Actor" || it.type == null }.take(4)) { graph.open(it.id) }
            DFact("片长", movie.runtimeSec?.let { Rules.minutes(it) })
            DFact("现在播放", endsAt)
            DFact("上映", cnDate(movie.premiere) ?: movie.year?.toString())
            DFact("出品", movie.studios.take(2).joinToString(" / "))
            DFact("类型", movie.genres.take(6).joinToString(" / "))
            DFact("分级", movie.officialRating ?: "未分级")
        }
    }

    val anchor = when (state) {
        "streams" -> "streams"
        "cast" -> "cast"
        else -> null
    }
    val body = ready && LocalIssueLayer.current?.landed != false
    DetailScaffold("desktop-movie", anchor) { mark ->
        DHero(
            movie,
            DetailSpec.MOVIE_HERO,
            caption = "剧照 ·《${movie.name}》",
            kicker = (listOf(if (movie.kind == Kind.Episode) "单集" else "电影") + listOfNotNull(movie.genres.take(3).joinToString(" / ").takeIf { it.isNotEmpty() }, movie.year?.toString(), movie.runtimeSec?.let { Rules.minutes(it) })).joinToString(" · "),
            ratingNote = ratingNote(movie).takeIf { ready || movie.rating != null },
            startPad = if (stands) 0.dp else posterW + gap,
            lands = stands,
            under = {
                movie.lead?.takeIf { it.length <= 40 && !movie.overview.startsWith(it) }?.let { lead ->
                    BasicText("「$lead」", Modifier.padding(bottom = Guga.rem(1.6f)).testTag("d-tagline"), style = Guga.song(rsp(1.8f), lineHeight = rsp(3.06f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }

                FormatBadgeRow(formatBadges(source, audios.getOrNull(picks.audio)?.index, null), Guga.rem(6f).value / 44f, Modifier.padding(bottom = Guga.rem(1.6f)), notes = false)
            },
        )
        Row(Modifier.padding(horizontal = m).padding(top = Guga.rem(2.4f)).fillMaxWidth()) {

            if (!stands) {
                TiltPoster(movie, Modifier.width(posterW).offset(y = -Guga.rem(DetailSpec.POSTER_LIFT)).landsHere())
                Spacer(Modifier.width(gap))
            }
            Column(Modifier.weight(cols[1])) {
                if (!body) return@Column
                Row(Modifier.arrives(1), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(2f))) {
                    DButton(
                        if (movie.progress > 0f) "续看" else "播放",
                        { playNow() },
                        Modifier.weight(1f, fill = false),
                        trailing = if (movie.progress > 0f && movie.positionSec != null && movie.runtimeSec != null) "${Rules.clock(movie.positionSec * 1000)} / ${Rules.clock(movie.runtimeSec * 1000)}" else movie.runtimeSec?.let { Rules.minutes(it) },
                        progress = movie.progress.takeIf { it > 0f },
                        tag = "d-cta",
                    )
                    DAction("收藏", toggleFav, tag = "d-fav")
                    SealSlot(fav, size = Guga.rem(3.6f))
                    DAction("已看", { graph.togglePlayed(chrome, movie.id, played) }, tag = "d-seen") { ProofTick(played, size = Guga.rem(1.4f)) }
                    com.gugaart.ui.download.rememberDownloads()?.let { dl ->
                        val row = dl.rowOf(movie.id)
                        if (row != null || dl.allowed) DAction(com.gugaart.ui.download.downloadLabel(row), { com.gugaart.ui.download.downloadFromDesktop(dl, row, movie, source?.id) }, tag = "d-download") { Icon(GuguIcon.Download, colors.ink, Guga.rem(1.6f)) }
                    }
                    var at by remember { mutableStateOf(Offset.Zero) }
                    DAction("更多", { DesktopContextMenu.open(movie, at) }, Modifier.onGloballyPositioned { at = it.positionInWindow() }, tag = "d-more") { Icon(GuguIcon.Ellipsis, colors.ink, Guga.rem(1.8f)) }
                }

                Column(Modifier.typeset(1).padding(top = Guga.rem(2.8f)).zIndex(1f).testTag("d-pickers")) {
                    Rule(strong = true)
                    val rows = sources.sources
                    val versions = rows.map { versionOption(sources.rowText(it)) }.ifEmpty { listOf(PickOption("默认版本", "暂无媒体信息")) }

                    PickRow(
                        sources.sectionTitle, versions, rows.indexOfFirst(sources::isSelected).coerceIn(0, versions.lastIndex), openPick == "ver",
                        { openPick = if (openPick == "ver") null else "ver" }, { i -> rows.getOrNull(i)?.let(sources::pick); openPick = null }, force = state == "ver",
                        footer = { SourceProgress(sources, rsp(1.15f), Guga.rem(0.55f), Modifier.padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(0.8f)), lineGap = Guga.rem(0.4f)) },
                    )
                    if (audios.isNotEmpty()) PickRow("音轨", audios, picks.audio.coerceIn(0, audios.lastIndex), openPick == "audio", { openPick = if (openPick == "audio") null else "audio" }, { picks.audio = it; openPick = null })
                    PickRow("字幕", subs, picks.sub.coerceIn(0, subs.lastIndex), openPick == "sub", { openPick = if (openPick == "sub") null else "sub" }, { picks.sub = it; openPick = null })
                }
                DOverview(movie.overview, Modifier.typeset(2).padding(top = Guga.rem(3.6f)))
                val note = movieNote(movie, hour, today.day)
                if (editorNoteShown(note)) Column(Modifier.padding(top = Guga.rem(3.2f))) {
                    Rule()
                    EditorNote(note, Modifier.padding(vertical = Guga.rem(1.4f)), label = "观看进度", english = "PROGRESS", voice = voice, photo = Guga.rem(5.2f))
                    Rule()
                }
                if (width == DWidth.Sm) facts(Modifier.padding(top = Guga.rem(3.2f)).fillMaxWidth())
            }
            if (width != DWidth.Sm) {
                Spacer(Modifier.width(gap))
                if (body) facts(Modifier.weight(cols[2]).typeset(1)) else Spacer(Modifier.weight(cols[2]))
            }

            if (width == DWidth.Xl) {
                Spacer(Modifier.width(gap))
                Column(Modifier.weight(cols[3])) { if (body) SeeAlso(movie) }
            }
        }

        if (!body) return@DetailScaffold

        if (source != null && source.mediaStreams.isNotEmpty()) {
            Column(mark("streams").padding(horizontal = m).padding(top = Guga.rem(DetailSpec.SECTION)).testTag("d-streams")) {
                DSec("媒体信息", trailing = listOfNotNull(source.container?.uppercase(), sizeText(source.size), "${source.mediaStreams.size} 条流").joinToString(" · "))
                StreamTable(source.mediaStreams)
            }
        }
        if (movie.people.isNotEmpty()) {
            Column(mark("cast").padding(top = Guga.rem(DetailSpec.SECTION))) {
                DSec("演职人员", Modifier.padding(horizontal = m), trailing = "${movie.people.size} 位")
                DCastRow(movie.people, { graph.open(it.id) })
            }
        }

        val extras = com.gugaart.ui.screens.detail.rememberExtras(movie)
        if (extras.isNotEmpty()) {
            Column(mark("extras").padding(top = Guga.rem(DetailSpec.SECTION))) {
                DSec("预告与花絮", Modifier.padding(horizontal = m), trailing = "${extras.size} 个")
                DExtras(extras)
            }
        }

        val stills = com.gugaart.ui.screens.detail.rememberItemStills(movie.id)
        if (com.gugaart.ui.screens.detail.showStills(stills)) {
            Column(mark("stills").padding(top = Guga.rem(DetailSpec.SECTION))) {
                DSec("剧照", Modifier.padding(horizontal = m), trailing = "${stills.size} 张")
                DStills(stills)
            }
        }
        DSimilar(movie)
        DEnd(listOfNotNull(movie.name, movie.year?.toString()).joinToString(" · "), Modifier.padding(horizontal = m))
    }
}


@Composable
private fun TiltPoster(t: Title, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    var tilt by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier.aspectRatio(2f / 3f).zIndex(2f)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        when (e.type) {
                            PointerEventType.Move, PointerEventType.Enter -> {
                                val p = e.changes.first().position
                                tilt = Offset((p.x / size.width - 0.5f).coerceIn(-0.5f, 0.5f), (p.y / size.height - 0.5f).coerceIn(-0.5f, 0.5f))
                            }
                            PointerEventType.Exit -> tilt = Offset.Zero
                        }
                    }
                }
            }
            .graphicsLayer {
                rotationY = tilt.x * 14f
                rotationX = -tilt.y * 14f
                cameraDistance = 16f * density
            }
            .border(1.dp, colors.ink.copy(alpha = 0.4f))
            .testTag("d-float-poster"),
    ) {
        CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) { HatchPlate(Rules.monogram(t.name, person = false), Modifier.fillMaxSize(), caption = t.name) }
    }
}


@Composable
private fun PickRow(label: String, options: List<PickOption>, selected: Int, open: Boolean, onToggle: () -> Unit, onPick: (Int) -> Unit, force: Boolean = false, footer: (@Composable () -> Unit)? = null) {
    val colors = Guga.colors
    val cur = options[selected]
    val many = options.size > 1
    val press = rememberPressState()
    Row(Modifier.fillMaxWidth().then(if (many || force) Modifier.deskFocusRing(press).pressable(press, label = "$label：${cur.name}", onClick = onToggle) else Modifier).padding(vertical = Guga.rem(1.3f)).testTag("d-pick-$label"), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.width(Guga.rem(7.2f)), style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 1)
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            cur.source?.let { SourceDot(it, Guga.rem(0.7f), gap = Guga.rem(0.7f)) }
            BasicText(cur.name, Modifier.weight(1f, fill = false), style = Guga.song(rsp(1.5f), FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            cur.source?.let { SourceTags(it, rsp(1.05f), 1.dp, gap = Guga.rem(0.6f)) }
            if (cur.note.isNotEmpty()) BasicText(cur.note, Modifier.padding(start = Guga.rem(0.8f)).then(if (cur.source != null) Modifier.weight(1f, fill = false) else Modifier), style = Guga.song(rsp(1.2f), color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (many) Icon(if (open) GuguIcon.ChevronUp else GuguIcon.ChevronDown, colors.ink, Guga.rem(1.4f))
    }
    Rule()
    if (open && (many || force)) {
        Box(Modifier.zIndex(4f).fillMaxWidth().height(0.dp).wrapContentHeight(Alignment.Top, unbounded = true)) {
            DSlip(Modifier.padding(start = Guga.rem(7.2f)).fillMaxWidth().testTag("d-pick-list")) {
                options.forEachIndexed { i, o ->
                    val r = o.source
                    DSlipRow(
                        o.name, null, i == selected, { onPick(i) }, note = o.note,
                        tags = if (r == null) null else { onInk -> SourceTags(r, rsp(1.05f), 1.dp, onInk = onInk, gap = Guga.rem(0.6f)) },
                        lead = if (r?.server == null) null else { onInk -> SourceDot(r, Guga.rem(0.65f), onInk = onInk, gap = Guga.rem(0.65f)) },
                    )
                }
                footer?.invoke()
            }
        }
    }
}


@Composable
private fun StreamTable(streams: List<MediaStream>) {
    val colors = Guga.colors
    val weights = floatArrayOf(1f, 4.4f, 1.4f, 2.6f, 1.4f, 1.6f, 0.8f)
    Row(Modifier.fillMaxWidth().padding(bottom = Guga.rem(1.1f))) {
        listOf("类型", "标题", "编码", "规格", "语言", "来源", "默认").forEachIndexed { i, h ->
            BasicText(h, Modifier.weight(weights[i]), style = Guga.note(rsp(1.1f), colors.spot), maxLines = 1)
        }
    }
    Rule(strong = true)
    for (s in streams) {
        val hover = rememberHover()
        Row(Modifier.fillMaxWidth().hover(hover).padding(vertical = Guga.rem(1.1f)).testTag("d-stream-row"), verticalAlignment = Alignment.CenterVertically) {
            val cells = listOf(
                when (s.type) {
                    "Video" -> "视频"
                    "Audio" -> "音轨"
                    "Subtitle" -> "字幕"
                    else -> s.type
                },
                (s.displayTitle ?: s.title)?.trim()?.takeIf { it.isNotEmpty() } ?: "—",
                s.codec?.uppercase() ?: "—",
                when (s.type) {
                    "Video" -> if (s.width != null && s.height != null) "${s.width} × ${s.height} · ${s.videoRange?.takeIf { it.isNotBlank() } ?: "SDR"}" else "—"
                    "Audio" -> s.channels?.let { "$it 声道" } ?: "—"
                    else -> "—"
                },
                s.language?.takeIf { it.isNotEmpty() && it != "und" } ?: "未标注",
                if (s.isExternal == true) "外挂文件" else "内封",
                if (s.isDefault == true) "✓" else "",
            )
            cells.forEachIndexed { i, c ->
                val style = when (i) {
                    0 -> Guga.note(rsp(1.4f), colors.dim)
                    1 -> Guga.song(rsp(1.4f), FontWeight.Bold, if (hover.value) colors.spot else colors.ink)
                    else -> Guga.song(rsp(1.4f))
                }
                BasicText(c, Modifier.weight(weights[i]).padding(end = Guga.rem(1.2f)), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Rule()
    }
}


@Composable
private fun SeeAlso(of: Title) {
    val graph = LocalGraph.current
    val similar = com.gugaart.ui.data.rememberLoad("see-also", of.id) { com.gugaart.ui.data.loadSimilar(it, of.id) }
    val list = similar.value.orEmpty().sortedByDescending { it.rating?.toDoubleOrNull() ?: 0.0 }.take(4)
    if (list.isEmpty()) return
    DSec("同题材")
    list.forEachIndexed { i, t ->
        DRow(Rules.episodeNo(i + 1), t.name, listOfNotNull(t.year?.toString(), t.genres.firstOrNull()).joinToString(" · "), { graph.open(t.id) }, context = t, middle = { DMiniPoster(t) }, trailing = {
            t.rating?.let { BasicText(it, style = Guga.numeral(rsp(2.4f)), maxLines = 1) }
        })
    }
}
