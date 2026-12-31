package com.gugaart.ui.tv.detail

import com.gugaart.ui.player.rememberFilmEnd
import com.gugaart.ui.data.loadSimilar
import com.gugaart.ui.wide.LocalUnderPlayer
import com.gugaart.ui.wide.arrives
import com.gugaart.ui.tv.TvSidePanel
import com.gugaart.ui.tv.TvLongPressMenu
import com.gugaart.ui.player.formatBadges
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.spot
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.TrackName
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.presswork.typeset
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.detail.rememberItemStills
import com.gugaart.ui.screens.detail.showStills
import com.gugaart.ui.screens.detail.SourceDot
import com.gugaart.ui.screens.detail.SourceProgress
import com.gugaart.ui.screens.detail.SourceTags
import com.gugaart.ui.screens.detail.rememberSourcesState
import com.gugaart.ui.screens.detail.streamRows
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.TvScrollColumn
import com.gugaart.ui.tv.TvSpec
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.MediaStream
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.icons.GuguIcon


fun tvGb(bytes: Long?): String? = bytes?.takeIf { it > 0 }?.let { "${kotlin.math.round(it / 1073741824.0 * 10) / 10} GB" }
fun tvMbps(bits: Long?): String? = bits?.takeIf { it > 0 }?.let { "${kotlin.math.round(it / 1_000_000.0 * 10) / 10} Mbps" }


fun tvVersionNotes(title: String, spec: String): List<String> =
    listOf(title.trim(), spec.substringBefore(" · ").trim()).filter { it.isNotEmpty() }.distinct().sortedByDescending { it.length }





fun tvTrackNotes(track: TrackName): List<String> {

    fun wide(s: String) = s.length + s.count { it.code >= 0x2E80 }
    val brief = track.brief
    return listOfNotNull(track.text, brief, track.plain.takeIf { brief == null || wide(it) < wide(brief) }, track.language).distinct()
}




fun tvPickedTracks(audioTouched: Boolean, audio: Int?, subTouched: Boolean, sub: Int?, hasSubtitles: Boolean): Pair<Int?, Int?> =
    (if (audioTouched) audio else null) to (if (subTouched && hasSubtitles) (sub ?: -1) else null)


fun tvSubtitleSummary(subs: List<MediaStream>, selected: Int?): TrackName {
    fun word(s: String) = TrackName(s, emptyList())
    return when {
        subs.isEmpty() -> word("无")
        selected == null || selected < 0 -> word("关 · 共 ${subs.size} 条")
        else -> subs.indexOfFirst { it.index == selected }.takeIf { it >= 0 }?.let { streamRows(subs)[it].track } ?: word("关 · 共 ${subs.size} 条")
    }
}





fun movieEdge(from: String, dir: TvDir, has: (String) -> Boolean): String? = when (from) {
    "cta" -> when (dir) {
        TvDir.Down -> listOf("cast", "similar", "stills", "extras").firstOrNull(has) ?: TvGroups.STAY
        TvDir.Left -> null
        else -> TvGroups.STAY
    }
    "cast" -> when (dir) {
        TvDir.Up -> "cta"
        TvDir.Down -> listOf("similar", "stills", "extras").firstOrNull(has) ?: TvGroups.STAY
        TvDir.Left -> null
        else -> TvGroups.STAY
    }
    "similar" -> when (dir) {
        TvDir.Up -> if (has("cast")) "cast" else "cta"
        TvDir.Down -> listOf("stills", "extras").firstOrNull(has) ?: TvGroups.STAY
        TvDir.Left -> null
        else -> TvGroups.STAY
    }

    "stills" -> when (dir) {
        TvDir.Up -> listOf("similar", "cast").firstOrNull(has) ?: "cta"
        TvDir.Down -> if (has("extras")) "extras" else TvGroups.STAY
        TvDir.Left -> null
        else -> TvGroups.STAY
    }

    "extras" -> when (dir) {
        TvDir.Up -> listOf("stills", "similar", "cast").firstOrNull(has) ?: "cta"
        TvDir.Left -> null
        else -> TvGroups.STAY
    }

    "side-ver", "side-audio", "side-sub" -> when (dir) {
        TvDir.Left -> CLOSE_SIDE
        TvDir.Down -> if (from == "side-audio" && has("side-sub")) "side-sub" else TvGroups.STAY
        TvDir.Up -> if (from == "side-sub" && has("side-audio")) "side-audio" else TvGroups.STAY
        else -> TvGroups.STAY
    }
    else -> null
}

const val CLOSE_SIDE = "!close-side"






fun movieScreens(specs: Boolean, people: Boolean, similar: Boolean, stills: Boolean, extras: Boolean): List<String> =
    listOfNotNull("cta", "cast".takeIf { specs || people }, "similar".takeIf { similar && specs == people }, TV_STILLS.takeIf { stills }, TV_EXTRAS.takeIf { extras })

private val MOVIE_ORDER = listOf("cta", "cast", "similar", TV_STILLS, TV_EXTRAS)





fun movieScreensHeld(laid: List<String>, wanted: List<String>, upTo: Int): List<String> {
    val here = laid.getOrNull(upTo) ?: return wanted

    if (here !in wanted && here != "similar") return wanted
    return laid.take(upTo + 1) + wanted.filter { MOVIE_ORDER.indexOf(it) > MOVIE_ORDER.indexOf(here) }
}


fun movieLastUpTo(screens: List<String>, group: String?): Int = screens.indexOfLast { MOVIE_ORDER.indexOf(it) <= MOVIE_ORDER.indexOf(group) }


@Composable
private fun rememberMovieScreens(group: String?, wanted: List<String>): List<String> {
    val laid = remember { arrayOf(wanted) }
    var rested by remember { mutableIntStateOf(0) }
    laid[0] = movieScreensHeld(laid[0], wanted, maxOf(movieScreenOf(group, laid[0]), rested))
    val screen = movieScreenOf(group, laid[0])
    LaunchedEffect(screen) {
        if (rested == screen) return@LaunchedEffect

        animate(0f, 1f, animationSpec = tween(TvDetailSpec.PAGE_MS + 80)) { _, _ -> }
        rested = screen
    }
    return laid[0]
}


fun movieScreenOf(group: String?, screens: List<String>): Int =
    if (group == "similar" && "similar" !in screens) 1 else screens.indexOf(group).coerceAtLeast(0)




fun movieDownHint(screens: List<String>, from: Int, specs: Boolean, people: Int, similar: Int, stills: Int, extras: Int): List<String> =
    screens.drop(from + 1).flatMap { s ->
        when (s) {
            "cast" -> listOfNotNull(
                "媒体信息".takeIf { specs && (people > 0 || similar > 0) },
                "演职人员 $people".takeIf { people > 0 },
                "相似".takeIf { similar > 0 && "similar" !in screens },
            )
            "similar" -> listOf("相似")
            TV_STILLS -> listOf("剧照 $stills")
            TV_EXTRAS -> listOf("预告花絮 $extras")
            else -> emptyList()
        }
    }







@Composable
fun TvMovie(movie: Title, today: Today) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val preset = LocalPreset.current
    val colors = Guga.colors
    val hour = LocalHour.current
    val groups = remember { TvGroups() }
    val back = LocalBackDispatcher.current
    val poster = rememberImage(movie.art.poster, keepPrevious = true)
    val tvSpot = com.gugaart.ui.components.rememberSpotColor(poster, tv = true)
    LaunchedEffect(tvSpot) { chrome.spot = tvSpot }
    LaunchedEffect(movie.id) { com.gugaart.ui.tv.TvPerfTiming.onDetailContent(movie.id) }
    val similar = rememberLoad("tv-similar", movie.id) { loadSimilar(it, movie.id) }
    val stills = rememberItemStills(movie.id)
    val hasStills = showStills(stills)
    val extras = com.gugaart.ui.screens.detail.rememberExtras(movie)
    val hasExtras = extras.isNotEmpty()


    val sources = rememberSourcesState(movie)
    val picked = sources.selected
    val source = picked?.mediaSource ?: movie.sources.firstOrNull()
    val audios = source?.mediaStreams.orEmpty().filter { it.type == "Audio" }
    val subs = com.gugaart.ui.player.chineseSubtitlesFirst(source?.mediaStreams.orEmpty().filter { it.type == "Subtitle" })
    val audioRows = remember(audios) { streamRows(audios) }
    val subRows = remember(subs) { streamRows(subs) }
    var audio by remember(movie.id, picked?.itemId, source?.id) { mutableStateOf((audios.firstOrNull { it.isDefault == true } ?: audios.firstOrNull())?.index) }
    var sub by remember(movie.id, picked?.itemId, source?.id) { mutableStateOf(subs.firstOrNull { it.isDefault == true }?.index) }

    var audioTouched by remember(movie.id, picked?.itemId, source?.id) { mutableStateOf(false) }
    var subTouched by remember(movie.id, picked?.itemId, source?.id) { mutableStateOf(false) }

    var side by remember { mutableStateOf(preset.state?.takeIf { it == "ver" || it == "tracks" }) }
    var prevSide by remember { mutableStateOf(side) }
    LaunchedEffect(side) { if (prevSide != side) { com.gugaart.ui.tv.TvPerfTiming.onPanelToggle(side != null, side ?: prevSide ?: "side"); prevSide = side } }
    var sideFrom by remember { mutableStateOf("cta-audio") }
    val fav = chrome.isFavorite(movie)
    val played = chrome.isPlayed(movie.id, movie.played)
    val alike = similar.value.orEmpty()
    val wanted = movieScreens(source != null, movie.people.isNotEmpty(), alike.isNotEmpty(), hasStills, hasExtras)
    val screens = rememberMovieScreens(groups.currentGroup, wanted)
    val screen = movieScreenOf(groups.currentGroup, screens)

    val ownSimilar = source != null && movie.people.isNotEmpty()

    if (ownSimilar && "similar" !in screens) groups.remove("similar")

    fun hintAt(index: Int) = movieDownHint(wanted, movieLastUpTo(wanted, screens.getOrNull(index)), source != null, movie.people.size, alike.size, stills.size, extras.size)

    fun closeSide() {
        side = null
        graph.focus.request(sideFrom)
    }
    groups.edge = { from, dir ->
        val to = movieEdge(from, dir, groups::has)
        if (to == CLOSE_SIDE) {
            closeSide()
            TvGroups.STAY
        } else to
    }

    val covered = LocalUnderPlayer.current
    DisposableEffect(side, screen, covered) {
        val un = when {
            covered -> null
            side != null -> back.push {
                closeSide()
                true
            }
            screen >= 2 -> back.push { groups.enter(movieEdge(groups.currentGroup ?: TV_STILLS, TvDir.Up, groups::has) ?: "cta", graph.focus) }
            screen == 1 -> back.push { groups.enter("cta", graph.focus) }
            else -> null
        }
        onDispose { un?.invoke() }
    }

    LaunchedEffect(side) {
        when (side) {

            "ver" -> {
                groups.forget("side-ver")
                groups.enterWhenReady("side-ver", graph.focus)
            }
            "tracks" -> {
                kotlinx.coroutines.delay(1)
                groups.enterWhenReady(if (sideFrom == "cta-sub" && groups.has("side-sub")) "side-sub" else if (groups.has("side-audio")) "side-audio" else "side-sub", graph.focus)
            }
            else -> Unit
        }
    }
    val play: () -> Unit = {
        val (a, st) = tvPickedTracks(audioTouched, audio, subTouched, sub, subs.isNotEmpty())
        graph.playback.play(sources.playRoute(movie.positionSec?.times(1000), audio = a, subtitle = st))
    }

    TvGroupsRoot(groups, Modifier.testTag("tv-movie")) {
        TvBackdrop(movie.art, deep = screen > 0)
        TvScreens(screen, screens.size) { index ->
            if (index == 0) Box(Modifier.fillMaxSize()) {
                TvStandPoster(movie.art.poster.takeIf { movie.art.backdrop == null }, movie.name, Modifier.testTag("tv-stand-poster"))
                TvRunHead(badges = formatBadges(source, audio, null), caption = if (movie.art.backdrop != null) "剧照｜主视觉" else "海报｜主视觉", today = today)
                Column(Modifier.align(Alignment.BottomStart).padding(start = TvSpec.LEFT, bottom = TvDetailSpec.HERO_BOTTOM).width(TvDetailSpec.HERO_WIDTH)) {
                    Box(Modifier.arrives(0)) { TvKick(tvKickOf(movie, tvKindName(movie.kind))) }
                    TvTitle(movie, Modifier.arrives(1).padding(top = 14.dp, bottom = 16.dp))
                    val endsAt = rememberFilmEnd(movie.runtimeSec, movie.positionSec, movie.progress)
                    Box(Modifier.typeset(0)) { TvMeta(movie.rating, listOfNotNull(movie.runtimeSec?.let { Rules.minutes(it) }, endsAt, movie.officialRating, movie.studios.firstOrNull()), critic = movie.critic) }
                    val lead = tvFirstSentence(movie.overview)
                    if (lead.isNotEmpty()) BasicText(lead, Modifier.padding(top = 18.dp).typeset(1, TvDetailSpec.LEAD_LINE).width(980.dp), style = Guga.song(28.sp, FontWeight.SemiBold, lineHeight = 43.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)


                    val keys = listOfNotNull("cta-play", "cta-ver".takeIf { sources.sources.size > 1 }, "cta-audio".takeIf { audios.isNotEmpty() }, "cta-sub".takeIf { source != null }, "cta-fav")
                    val menu = { TvLongPressMenu.open(movie) }
                    TvGroup("cta", keys, default = "cta-play")

                    val playText = if (movie.progress > 0f) "续看" else "播放"
                    val (left, verNote, audioNote, subNote) = rememberCtaNotes(
                        listOf(
                            TvCta(playText, listOfNotNull(if (movie.progress > 0f) Rules.remaining(movie.progress, movie.runtimeSec) else null)),
                            TvCta(sources.sectionTitle, picked?.let { sources.rowText(it) }?.let { tvVersionNotes(it.title, it.spec) }.orEmpty()).takeIf { "cta-ver" in keys },
                            TvCta("音轨", audios.indexOfFirst { it.index == audio }.takeIf { it >= 0 }?.let { tvTrackNotes(audioRows[it].track) }.orEmpty()).takeIf { "cta-audio" in keys },
                            TvCta("字幕", tvTrackNotes(remember(subs, sub) { tvSubtitleSummary(subs, sub) })).takeIf { "cta-sub" in keys },
                            TvCta("收藏", slot = true),
                        ),
                    )
                    Row(
                        Modifier.padding(top = 26.dp).arrives(2).wrapContentWidth(Alignment.Start, unbounded = true).widthIn(max = TvDetailSpec.CTA_WIDTH).testTag("tv-movie-cta"),
                        horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TvActionButton(
                            "cta-play", playText, play, icon = GuguIcon.Play, primary = true,
                            sub = left, progress = movie.progress, default = true, onLongClick = menu,
                        )
                        if (sources.sources.size > 1) TvActionButton("cta-ver", sources.sectionTitle, { sideFrom = "cta-ver"; side = "ver" }, icon = GuguIcon.Layers, sub = verNote, onLongClick = menu)
                        if (audios.isNotEmpty()) TvActionButton("cta-audio", "音轨", { sideFrom = "cta-audio"; side = "tracks" }, icon = GuguIcon.AudioLines, sub = audioNote, onLongClick = menu)
                        if (source != null) TvActionButton("cta-sub", "字幕", { if (subs.isNotEmpty()) { sideFrom = "cta-sub"; side = "tracks" } }, icon = GuguIcon.Captions, sub = subNote, onLongClick = menu)
                        TvActionButton("cta-fav", "收藏", {
                            graph.toggleFavorite(chrome, movie.id, fav)
                            MascotLines.pick(if (fav) "fav.off" else "fav.on", hour = hour, seed = movie.id.hashCode() + today.day)
                        }, icon = GuguIcon.Heart, onLongClick = menu) { TvSealSlot(fav, it) }
                    }
                }
                TvDownHint(hintAt(index))
            } else when (screens.getOrNull(index)) {
                "cast" -> TvHintedScreen(hintAt(index)) {
                    val specs: (@Composable () -> Unit)? = if (source != null) ({ TvSpecTable(source, audios, subs) }) else null
                    val note = listOfNotNull("媒体信息".takeIf { source != null }, "演职人员".takeIf { movie.people.isNotEmpty() }, "相似".takeIf { !ownSimilar && alike.isNotEmpty() })
                    TvCastScreen(movie, if (ownSimilar) null else alike, today, note.joinToString(" · "), specs)
                }
                "similar" -> TvHintedScreen(hintAt(index)) { TvSimilarScreen(movie, alike, today) }
                TV_STILLS -> Box(Modifier.fillMaxSize()) {
                    TvStillsScreen(movie, stills, today)
                    TvDownHint(hintAt(index))
                }
                TV_EXTRAS -> TvExtrasScreen(movie, extras, today)
            }
        }

        TvSidePanel(side != null) {
            Column(Modifier.fillMaxSize().padding(start = 48.dp, end = TvSpec.RIGHT, top = 120.dp).testTag("tv-movie-side-$side")) {
                if (side == "ver") {


                    val rows = sources.sources
                    TvSecHead(sources.sectionTitle, modifier = Modifier.padding(bottom = TvDetailSpec.SIDE_HEAD_AIR), trailing = "${rows.size} 个")
                    val keys = rows.indices.map { "ver-$it" }
                    TvGroup("side-ver", keys, horizontal = false, default = "ver-${rows.indexOfFirst(sources::isSelected).coerceAtLeast(0)}")
                    TvScrollColumn(Modifier.weight(1f, fill = false)) {
                        rows.forEachIndexed { i, s ->
                            val r = sources.rowText(s)
                            TvOption(
                                "ver-$i", r.title, r.spec, sources.isSelected(s),
                                tags = { focused -> SourceTags(r, 20.sp, 2.dp, onInk = focused, gap = 12.dp) },
                                lead = if (r.server == null) null else { focused -> SourceDot(r, 12.dp, onInk = focused, gap = 12.dp) },
                            ) {
                                sources.pick(s)
                                closeSide()
                            }
                        }
                        SourceProgress(sources, 21.sp, 10.dp, Modifier.padding(top = 18.dp, start = 20.dp), lineGap = 8.dp)

                        Box(Modifier.height(TvSpec.BOTTOM))
                    }
                } else {

                    val scroll = rememberScrollState()
                    val top = if (audios.isNotEmpty()) "audio-${audios.first().index}" else "sub-off"
                    LaunchedEffect(groups.current) { if (groups.current == top) scroll.animateScrollTo(0) }
                    TvScrollColumn(Modifier.weight(1f, fill = false), scroll) {
                        if (audios.isNotEmpty()) {
                            TvSecHead("音轨", modifier = Modifier.padding(bottom = TvDetailSpec.SIDE_HEAD_AIR), trailing = "${audios.size} 条")
                            TvGroup("side-audio", audios.map { "audio-${it.index}" }, horizontal = false, default = "audio-$audio")
                            for ((s, r) in audios.zip(audioRows)) {
                                TvOption("audio-${s.index}", r.name, r.note, s.index == audio) { audio = s.index; audioTouched = true }
                            }
                            Box(Modifier.height(34.dp))
                        } else groups.remove("side-audio")
                        if (subs.isNotEmpty()) {
                            TvSecHead("字幕", modifier = Modifier.padding(bottom = TvDetailSpec.SIDE_HEAD_AIR), trailing = "${subs.size} 条")
                            TvGroup("side-sub", listOf("sub-off") + subs.map { "sub-${it.index}" }, horizontal = false, default = if (sub == null) "sub-off" else "sub-$sub")
                            TvOption("sub-off", "关", "", sub == null) { sub = null; subTouched = true }
                            for ((s, r) in subs.zip(subRows)) {
                                TvOption("sub-${s.index}", r.name, r.note, s.index == sub) { sub = s.index; subTouched = true }
                            }
                        } else groups.remove("side-sub")
                        Box(Modifier.height(TvSpec.BOTTOM))
                    }
                }
            }
        }
        if (side == null) {
            groups.remove("side-ver"); groups.remove("side-audio"); groups.remove("side-sub")
        }
    }
}


@Composable
fun TvOption(key: String, name: String, note: String, selected: Boolean, modifier: Modifier = Modifier, tags: (@Composable (focused: Boolean) -> Unit)? = null, dim: Boolean = false, lead: (@Composable (focused: Boolean) -> Unit)? = null, onClick: () -> Unit) {
    val colors = Guga.colors
    TvBlockFocus(key, onClick, modifier.fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }, label = name) { focused ->

        val ink = (if (focused) colors.onInk else colors.ink).let { if (dim) it.copy(alpha = 0.45f) else it }
        Row(Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(horizontal = 20.dp, vertical = 8.dp).testTag(if (selected) "tv-option-on" else "tv-option"), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(18.dp).then(if (dim) Modifier.alpha(0.45f) else Modifier).then(
                    if (selected) Modifier.background(if (focused) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.spot) else Modifier.border(2.dp, ink.copy(alpha = 0.6f)),
                ),
            )
            Column(Modifier.padding(start = 22.dp)) {
                if (tags == null && lead == null) BasicText(name, style = Guga.song(27.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    lead?.invoke(focused)
                    BasicText(name, Modifier.weight(1f, fill = false), style = Guga.song(27.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    tags?.invoke(focused)
                }
                if (note.isNotEmpty()) BasicText(note, style = Guga.song(21.sp, color = if (focused) colors.onInk.copy(alpha = 0.7f) else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}


@Composable
fun TvSpecTable(source: MediaSourceInfo, audios: List<MediaStream>, subs: List<MediaStream>) {
    val colors = Guga.colors
    val v = source.mediaStreams.firstOrNull { it.type == "Video" }
    val strm = source.container.equals("strm", ignoreCase = true) || source.isRemote == true
    val rows = listOfNotNull(
        source.name?.takeIf { it.isNotBlank() }?.let { "文件" to it + if (strm) "　· strm 直链" else "" },
        listOfNotNull(source.container?.uppercase(), tvGb(source.size), tvMbps(source.bitrateOrNull())).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { "容器 · 大小" to it },
        v?.let { "视频" to listOfNotNull(if (it.width != null && it.height != null) "${it.width} × ${it.height}" else null, it.codec?.uppercase(), it.videoRange?.takeIf { r -> r.isNotBlank() }).joinToString(" · ") },
        audios.takeIf { it.isNotEmpty() }?.let { a -> "音轨" to streamRows(a).joinToString("　/　") { r -> listOf(r.name, r.note).filter(String::isNotEmpty).joinToString(" · ") } },
        "字幕" to if (subs.isEmpty()) "无" else streamRows(subs).joinToString("　/　") { it.name },
    )
    Column(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 20.dp).testTag("tv-spec")) {
        TvSecHead("媒体信息")
        for ((k, value) in rows) {
            Row(Modifier.fillMaxWidth().height(52.dp).drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }, verticalAlignment = Alignment.CenterVertically) {
                BasicText(k, Modifier.width(220.dp), style = Guga.song(25.sp, color = colors.dim), maxLines = 1)
                BasicText(value, style = Guga.song(25.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun MediaSourceInfo.bitrateOrNull(): Long? = mediaStreams.mapNotNull { it.bitRate }.takeIf { it.isNotEmpty() }?.sum()

@Suppress("unused")
private val keepKind = TvFocusKind.Block
