package com.gugaart.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.ProofTick
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.ENDED_SIMILAR_LEAST
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.ImageSizing
import com.gugaart.ui.data.RemoteBrowse
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.endedSimilar
import com.gugaart.ui.data.loadSimilar
import com.gugaart.ui.data.similarSource
import com.gugaart.ui.download.OFFLINE_SESSION_PREFIX
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugugaga.app.AppGraph
import com.gugugaga.app.data.ImagePriority
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first






@Composable
internal fun rememberSlowReopen(play: PlaySession): Boolean {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(play.reopening) {
        slow = false
        if (!play.reopening) return@LaunchedEffect
        delay(EndedMoreSpec.REOPEN_SLOW_MS)
        slow = true
    }
    return slow
}


@Composable
internal fun replayLabel(play: PlaySession): String = if (rememberSlowReopen(play)) "正在加载" else "重新播放"


internal class EndedLook(snap: PlayerSnapshot, art: Art) {
    var snap: PlayerSnapshot = snap
        private set
    var art: Art = art
        private set
    var up: Boolean = false
        private set

    fun follow(done: Boolean, reopening: Boolean, snap: PlayerSnapshot, art: Art) {
        if (done) {
            this.snap = snap
            this.art = art
        }
        up = done || up && reopening && snap.phase != PlayPhase.Error
    }
}





@Composable
internal fun rememberEndedLook(play: PlaySession, done: Boolean, snap: PlayerSnapshot, art: Art): EndedLook {
    val look = remember(play) { EndedLook(snap, art) }
    look.follow(done, play.reopening, snap, art)
    return look
}


@Composable
internal fun rememberSleepEnded(play: PlaySession): Boolean {
    val said = remember(play) { booleanArrayOf(false) }
    if (play.sleepEnded) said[0] = true
    return said[0]
}


@Composable
internal fun BoxScope.ReopeningPicture(play: PlaySession) {
    if (!play.reopening) return
    val engine by play.controller.engineFlow.collectAsState()
    GugaVideoSurface(engine, Modifier.matchParentSize())
}




@Stable
internal class EndedSimilarBoard {
    var titles: List<Title> by mutableStateOf(emptyList())
}

internal val LocalEndedSimilar = staticCompositionLocalOf { EndedSimilarBoard() }


internal fun nearTheEnd(positionMs: Double, durationMs: Double, creditsMs: Long?): Boolean =
    creditsMs != null && creditsMs > 0 && positionMs >= creditsMs || durationMs > 0 && positionMs >= durationMs - EndedMoreSpec.ASK_BEFORE_MS





internal fun endedSimilarSource(snap: PlayerSnapshot, remote: Boolean): String? = when {
    snap.next != null || remote || TvBoxRef.isTvBox(snap.itemId) -> null
    snap.resolved?.playSessionId?.startsWith(OFFLINE_SESSION_PREFIX) == true -> null
    else -> similarSource(snap.item)
}





@Composable
internal fun rememberEndedSimilarBoard(play: PlaySession, snap: PlayerSnapshot): EndedSimilarBoard {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val client = session?.client
    val of = endedSimilarSource(snap, remote = play.remote != null)
    val board = remember(play) { EndedSimilarBoard() }
    val width = with(LocalDensity.current) { EndedMoreSpec.POSTER_ASK.roundToPx() }
    LaunchedEffect(board, of, client) {
        board.titles = emptyList()
        if (of == null || client == null) return@LaunchedEffect
        combine(play.controller.snapshot, play.controller.clock) { s, c ->
            s.switching == null && (s.phase == PlayPhase.Ended || s.phase == PlayPhase.Ready && nearTheEnd(c.positionMs, c.durationMs, s.markers.credits?.startMs))
        }.first { it }
        val titles = loadSimilar(client, of)
        board.titles = titles
        if (titles.size < ENDED_SIMILAR_LEAST) return@LaunchedEffect
        for (t in titles) t.art.poster?.let { g.images.load(ImageSizing.sized(it, width, width * 3 / 2), ImagePriority.Prefetch) }
    }
    return board
}


@Composable
internal fun rememberEndedSimilar(snap: PlayerSnapshot): List<Title> {
    val board = LocalEndedSimilar.current
    val chrome = LocalChrome.current
    return remember(snap.itemId) { if (snap.next != null) emptyList() else endedSimilar(board.titles) { chrome.isPlayed(it.id, it.played) } }
}





internal fun AppGraph.openSimilar(t: Title) {
    if (nav.route !is Route.Play) return
    val page = Route.Item(RemoteBrowse.wrap(nav, t.id))
    if (nav.pop()) nav.navigate(page) else nav.replace(page)
}


@Composable
internal fun EndedPoster(t: Title, width: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val chrome = LocalChrome.current
    val press = rememberPressState()
    Box(modifier.width(width).height(width * 1.5f).pressGraphics(press).pressable(press, label = t.name, onClick = onClick).testTag("ended-similar-poster")) {
        CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
            HatchPlate(Rules.monogram(t.name, person = false), Modifier.fillMaxSize().background(Guga.colors.paper), caption = t.name, textSize = Guga.type.lead, captionLines = EndedMoreSpec.PLATE_LINES, captionColor = Guga.colors.dim)
        }
        if (chrome.isPlayed(t.id, t.played)) ProofTick(true, Modifier.align(Alignment.TopEnd), size = EndedMoreSpec.TICK, box = false)
    }
}


@Composable
internal fun PhoneSimilar(titles: List<Title>, poster: Dp, head: Color, modifier: Modifier = Modifier) {
    val g = LocalGraph.current
    Column(modifier.testTag("ended-similar")) {
        BasicText("相似", style = Guga.note(14.sp, head), maxLines = 1)
        Row(Modifier.padding(top = EndedMoreSpec.HEAD_GAP), horizontalArrangement = Arrangement.spacedBy(EndedMoreSpec.PHONE_GAP)) {
            for (t in titles) EndedPoster(t, poster, { g.openSimilar(t) })
        }
    }
}


@Composable
internal fun WholeOrNothing(onFit: (Boolean) -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.layout { m, c ->
        val p = m.measure(Constraints(minWidth = c.minWidth, maxWidth = c.maxWidth))
        onFit(p.height <= c.maxHeight)
        if (p.height > c.maxHeight) layout(0, 0) {} else layout(p.width, p.height) { p.place(0, 0) }
    }) { content() }
}

internal object EndedMoreSpec {

    const val REOPEN_SLOW_MS = 400L


    const val ASK_BEFORE_MS = 60_000.0


    val POSTER_ASK = 84.dp

    val TICK = 11.dp


    const val PLATE_LINES = 4


    val HEAD_GAP = 8.dp
    val TO_KEYS = 12.dp
    val PHONE_GAP = 7.dp
    val PHONE_POSTER = 72.dp
    const val PHONE_WIDE = 3
    const val PHONE_TALL = 4
}
