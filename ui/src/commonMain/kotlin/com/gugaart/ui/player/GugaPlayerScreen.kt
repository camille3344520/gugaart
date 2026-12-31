package com.gugaart.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.StateView
import com.gugaart.ui.screens.BackRow
import com.gugaart.ui.screens.detail.specLine
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.AutoNextState
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.PlaybackMode
import com.gugugaga.ds.theme.UiMode





val LocalPlayerStill = staticCompositionLocalOf<ImageBitmap?> { null }


val LocalViewportMode = staticCompositionLocalOf { ViewportMode.Inset }






val LocalPlayerGesturesSink = staticCompositionLocalOf<((GugaGestures) -> Unit)?> { null }


val LocalHeatPreview = staticCompositionLocalOf<FloatArray?> { null }

val LocalPlayerPanelDriver = staticCompositionLocalOf<androidx.compose.runtime.State<String?>?> { null }






@Composable
fun GugaPlayerScreen(route: Route.Play) {

    val ref = com.gugaart.ui.data.RemoteRef.parse(route.id)
    if (ref != null && com.gugaart.ui.data.LocalBrowseServer.current == null) {
        val pool = com.gugaart.ui.data.OtherServers.poolFor(LocalGraph.current)
        val server = remember(ref.serverId) { com.gugaart.ui.data.BrowseServer(ref.serverId, com.gugaart.ui.data.RemoteBrowse.nameOf(ref.serverId), pool.clientNow(ref.serverId)) }
        androidx.compose.runtime.CompositionLocalProvider(com.gugaart.ui.data.LocalBrowseServer provides server) { GugaPlayerScreen(route) }
        return
    }
    val g = LocalGraph.current
    val play = rememberPlaySession(route)
    if (play == null) {
        Box(Modifier.fillMaxSize().background(Guga.colors.paper)) {
            Column(Modifier.fillMaxSize().padding(top = Guga.dimens.statusBar + 50.dp)) {
                StateView("state-no-player", "摆稿纸", "本设备无法播放", "无可用播放内核", action = "返回", onAction = { g.nav.backOrHome() })
            }
            BackRow("", solid = true, onBack = { g.nav.backOrHome() })
        }
        return
    }
    val danmaku = rememberGugaDanmaku(play)
    val slots = remember(danmaku) { danmaku.slots() }


    val back = com.gugugaga.ds.focus.LocalBackDispatcher.current
    androidx.compose.runtime.DisposableEffect(back, play) {
        val un = back.push {

            val homeRoute = play.remote != null && ref == null
            val t = playerBackTarget(g.nav.routes(), if (homeRoute) null else play.controller.value.item, route.id)
                ?.let { Route.Item(com.gugaart.ui.data.RemoteBrowse.wrap(g.nav, it.id)) }
            if (t != null) g.nav.replace(t)
            t != null
        }
        onDispose { un() }
    }
    val snapForEps by androidx.compose.runtime.key(play) { play.controller.snapshot.collectAsState() }
    val episodes = rememberPlayerEpisodes(snapForEps)

    RememberSubtitleStyleApply(play)
    RememberAudioBoostApply(play)
    RememberAudioOnlyApply(play)

    HandCreditsApply(play)

    androidx.compose.runtime.LaunchedEffect(snapForEps.itemId) { com.gugaart.ui.subtitle.SubtitleTranslate.stopUnless(snapForEps.itemId) }
    androidx.compose.runtime.DisposableEffect(play) { onDispose { com.gugaart.ui.subtitle.SubtitleTranslate.stop() } }
    val danmakuFont = rememberDanmakuFontOverride()
    val similar = rememberEndedSimilarBoard(play, snapForEps)
    CompositionLocalProvider(LocalPlayerEpisodes provides episodes, LocalEndedSimilar provides similar, com.gugugaga.danmaku.ui.LocalDanmakuFontOverride provides danmakuFont) {
        when (Guga.uiMode) {
            UiMode.Phone -> PlayerPhone(play, danmaku, slots)
            UiMode.Desktop -> com.gugaart.ui.desktop.DesktopPlayer(play, danmaku, slots)
            UiMode.Tv -> {

                RememberFrameRateMatch(play, danmaku)
                com.gugaart.ui.tv.TvPlayer(play, danmaku, slots)
            }
        }
    }
}


fun effectivePanel(opened: PlayerPanel?, autoNext: AutoNextState, hasNext: Boolean, dismissedNext: Boolean): PlayerPanel? = when {
    opened != null -> opened
    autoNext != AutoNextState.Idle && hasNext && !dismissedNext -> PlayerPanel.Next
    else -> null
}



fun subtitleBadgeOf(play: PlaySession, snap: PlayerSnapshot): String? {
    val why = play.subtitleWhy
    val track = snap.resolved?.mediaSource?.mediaStreams?.firstOrNull { it.type == "Subtitle" && it.index == snap.subtitleIndex }?.let { SubTrack(it.index, it.language, it.title ?: it.displayTitle) }
        ?: quietTrack(snap, snap.subtitleIndex)
    if (why == null && track == null) return null
    return subtitleBadge(track, why)
}


fun specOf(snap: PlayerSnapshot, play: PlaySession): String = listOfNotNull(specOf(snap).takeIf { it.isNotEmpty() }, subtitleBadgeOf(play, snap)).joinToString(" · ")

fun specOf(snap: PlayerSnapshot): String {
    val audio = audioWordValue(snap)
    val mode = when (snap.mode) {
        PlaybackMode.Direct -> "直连"
        null -> null
        else -> "转码"
    }
    return listOfNotNull(specLine(snap.resolved?.mediaSource), audio, mode, snap.engineId?.id).joinToString(" · ")
}






@Composable
fun androidx.compose.foundation.layout.BoxScope.NewItemCover(itemId: String?, phase: PlayPhase, art: com.gugaart.ui.data.Art) {
    var shownFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(itemId, phase) { if (phase == PlayPhase.Ready) shownFor = itemId }
    if (!coverNewItem(itemId, shownFor, phase)) return
    Box(Modifier.matchParentSize().background(Guga.colors.paper).testTag("player-new-item-cover")) {
        com.gugaart.ui.components.CoverImage(art.backdrop ?: art.thumb ?: art.poster, Modifier.matchParentSize(), alpha = 0.55f)
    }
}


fun coverNewItem(itemId: String?, shownFor: String?, phase: PlayPhase): Boolean =
    itemId != null && itemId != shownFor && (phase == PlayPhase.Preparing || phase == PlayPhase.Loading)
