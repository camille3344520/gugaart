package com.gugaart.ui.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.FullBleed
import com.gugaart.ui.components.SealSlot
import com.gugaart.ui.components.Thumb
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.artOf
import com.gugaart.ui.desktop.detail.DButton
import com.gugaart.ui.desktop.detail.rsp
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotPose
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.SLEEP_ENDED_LINE
import com.gugaart.ui.player.endedHeadline
import com.gugaart.ui.player.endedKicker
import com.gugaart.ui.player.endedLine
import com.gugaart.ui.player.episodeWord
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.theme.LocalWindowDp






@Composable
internal fun DesktopEndedPage(play: PlaySession, snap: PlayerSnapshot, art: Art) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val win = LocalWindowDp.current
    val client = g.session.session.collectAsState().value?.client
    val next = snap.next
    val asking = snap.stillWatching && next != null
    DisposableEffect(play) { onDispose { play.clearSleepEnded() } }

    val still = LocalMotionPrefs.current.reducedMotion
    val up = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { up.animateTo(1f, tween(DesktopEndedSpec.FADE_MS)) }
    val stand = with(LocalDensity.current) {
        val w = win.width.toPx()
        val h = win.height.toPx()
        Rect(w * 0.58f, h * 0.1f, w * 0.95f, h * 0.9f).takeIf { next == null }
    }
    Box(Modifier.fillMaxSize().background(colors.paper).testTag("player-ended")) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = up.value }) {
            FullBleed(Art(backdrop = art.backdrop, poster = art.poster), win.height, framing = Framing.of(snap.item?.seriesId ?: snap.itemId), stand = stand)
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = Guga.rem(6.4f), end = Guga.rem(6.4f), bottom = Guga.rem(5.6f)),
                horizontalArrangement = Arrangement.spacedBy(Guga.rem(6f)),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    BasicText(
                        when {
                            asking -> "还在看吗？· STILL WATCHING"
                            play.sleepEnded -> SLEEP_ENDED_LINE
                            else -> endedKicker(snap.item?.seriesName)
                        },

                        style = Guga.kicker().copy(color = colors.ink), maxLines = 1,
                    )
                    TitleLogo(snap.item?.seriesName ?: snap.title, art.logo, Guga.rem(46f), Guga.rem(13f), Modifier.padding(top = Guga.rem(1.2f)), baseSize = rsp(6.4f))
                    endedHeadline(snap)?.let { BasicText(it, Modifier.padding(top = Guga.rem(1.4f)), style = Guga.song(rsp(2f), FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Row(Modifier.padding(top = Guga.rem(2.6f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.4f))) {
                        if (next == null) DButton("回到详情", play.exit, icon = null, small = true, tag = "player-ended-exit")
                        DButton("再看一遍", { play.controller.play() }, icon = GuguIcon.RotateCcw, small = true, line = true, tag = "player-ended-again")
                        if (next != null && !asking) DButton("回到详情", play.exit, icon = null, small = true, line = true, tag = "player-ended-exit")
                    }
                    if (LocalGugaPrefs.current.showMascot) Row(Modifier.padding(top = Guga.rem(2.8f)).height(Guga.rem(8f)), verticalAlignment = Alignment.CenterVertically) {
                        MascotPose("G13", Guga.rem(8f), label = "鼓掌")
                        val line = endedLine(snap, LocalHour.current)
                        if (line != null && LocalGugaPrefs.current.mascotSpeaks) {
                            BasicText(line, Modifier.padding(start = Guga.rem(1.4f)), style = Guga.song(rsp(1.5f), color = colors.dim).copy(fontStyle = FontStyle.Italic), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (next != null) Column(Modifier.width(Guga.rem(DesktopEndedSpec.NEXT))) {
                    val word = next.indexNumber?.let { episodeWord(it, next.name) }
                    Thumb(client?.artOf(next)?.thumb, word ?: "下一集", Guga.rem(DesktopEndedSpec.NEXT))
                    BasicText(
                        listOfNotNull("下一集", word, Rules.ticksToSec(next.runTimeTicks)?.let { "${(it + 30) / 60} 分钟" }).joinToString(" · "),
                        Modifier.padding(top = Guga.rem(1.4f)), style = Guga.note(rsp(1.4f), colors.spot), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    BasicText(next.name, Modifier.padding(top = Guga.rem(0.4f), bottom = Guga.rem(1.8f)), style = Guga.song(rsp(2f), FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (asking) Row(horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.4f))) {
                        DButton("继续看", { play.controller.answerStillWatching(true) }, small = true, tag = "still-watching-yes")
                        DButton("不看了", {
                            play.controller.answerStillWatching(false)
                            play.exit()
                        }, icon = null, small = true, line = true, tag = "still-watching-no")
                    } else DButton("播放下一集", { play.controller.playNext() }, small = true, tag = "player-ended-next")
                }
            }
        }
        DesktopStatusTop(play, favorite = snap.favorite)
    }
}





@Composable
internal fun BoxScope.DesktopStatusTop(play: PlaySession, favorite: Boolean? = null) {
    val host = LocalDesktopHost.current
    val window = LocalGraph.current.deps.windowControls
    val full = window?.fullscreen == true
    val inset = host.windowKeys == WindowKeysStyle.SystemLeft && !full
    Row(
        Modifier.align(Alignment.TopStart).padding(top = if (full) host.safeTop else 0.dp).fillMaxWidth().height(Guga.rem(DesktopPlayerSpec.TOP))
            .padding(start = if (inset) maxOf(Guga.rem(2f), host.leadingInsetPx.dp) else Guga.rem(2f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EdgeButton(GuguIcon.ChevronLeft, "返回", play.exit, tag = "player-back")
        Box(Modifier.weight(1f).fillMaxHeight()) { window?.DragArea(Modifier.fillMaxSize()) {} }
        if (favorite != null) {
            SealSlot(favorite, size = Guga.rem(3.6f))
            Spacer(Modifier.width(Guga.rem(1f)))
            EdgeButton(GuguIcon.Heart, if (favorite) "取消收藏" else "收藏", { play.controller.toggleFavorite() }, selected = favorite, tag = "player-fav")
            Spacer(Modifier.width(Guga.rem(2f)))
        }
        if (host.windowKeys != WindowKeysStyle.SystemLeft && !full) Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.TopEnd) { WindowKeys() }
    }
}

internal object DesktopEndedSpec {

    const val NEXT = 32f
    const val FADE_MS = 320
}
