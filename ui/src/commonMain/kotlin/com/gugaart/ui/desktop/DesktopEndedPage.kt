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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.FullBleed
import com.gugaart.ui.components.SealSlot
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.desktop.detail.DButton
import com.gugaart.ui.desktop.detail.rsp
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.MascotPose
import com.gugaart.ui.player.NextPicturePlate
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.SLEEP_ENDED_LINE
import com.gugaart.ui.player.endedHeadline
import com.gugaart.ui.player.endedKicker
import com.gugaart.ui.player.episodeLines
import com.gugaart.ui.player.rememberNextPicture
import com.gugaart.ui.presswork.meltAway
import com.gugaart.ui.presswork.meltStops
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.theme.LocalWindowDp
import kotlinx.coroutines.delay






@Composable
internal fun DesktopEndedPage(play: PlaySession, snap: PlayerSnapshot, art: Art) {
    val colors = Guga.colors
    val win = LocalWindowDp.current
    val next = snap.next

    val face = com.gugaart.ui.tv.player.rememberPlayedArt(snap, art)
    val picture = rememberNextPicture(snap, face, remember(face) { setOfNotNull(face.backdrop) })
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
    val leave = rememberLeave(play)
    Box(Modifier.fillMaxSize().background(colors.paper).testTag("player-ended")) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = up.value }) {
            FullBleed(Art(backdrop = face.backdrop, poster = face.poster), win.height, framing = Framing.of(snap.item?.seriesId ?: snap.itemId), stand = stand)
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = Guga.rem(DesktopEndedSpec.SIDE), end = Guga.rem(DesktopEndedSpec.SIDE), bottom = Guga.rem(DesktopEndedSpec.BOTTOM)),
                horizontalArrangement = Arrangement.spacedBy(Guga.rem(6f)),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f).then(if (face.backdrop != null) Modifier.endedShade(colors.paper, Guga.rem(1f)) else Modifier)) {
                    BasicText(
                        when {
                            asking -> "继续观看？· STILL WATCHING"
                            play.sleepEnded -> SLEEP_ENDED_LINE
                            else -> endedKicker(snap.item?.seriesName)
                        },

                        style = Guga.kicker().copy(color = colors.ink), maxLines = 1,
                    )
                    TitleLogo(snap.item?.seriesName ?: snap.title, face.logo, Guga.rem(46f), Guga.rem(13f), Modifier.padding(top = Guga.rem(1.2f)), baseSize = rsp(6.4f))
                    endedHeadline(snap)?.let { BasicText(it, Modifier.padding(top = Guga.rem(1.4f)), style = Guga.song(rsp(2f), FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Row(Modifier.padding(top = Guga.rem(2.6f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.4f))) {
                        if (next == null) DButton("返回详情", leave, icon = null, small = true, tag = "player-ended-exit")
                        DButton(if (rememberSlowReopen(play)) "正在加载" else "重新播放", play::play, icon = GuguIcon.RotateCcw, small = true, line = true, tag = "player-ended-again")
                        if (next != null && !asking) DButton("返回详情", leave, icon = null, small = true, line = true, tag = "player-ended-exit")
                    }

                    if (LocalGugaPrefs.current.showMascot) MascotPose("G13", Guga.rem(8f), Modifier.padding(top = Guga.rem(2.8f)), label = "鼓掌")
                }
                if (next != null) Column(Modifier.width(Guga.rem(DesktopEndedSpec.NEXT))) {

                    val said = episodeLines(next.indexNumber, next.name)
                    NextPicturePlate(picture, Guga.rem(DesktopEndedSpec.NEXT), Guga.rem(DesktopEndedSpec.NEXT_TALL))
                    BasicText(
                        listOfNotNull("下一集", said.number, Rules.ticksToSec(next.runTimeTicks)?.let { "${(it + 30) / 60} 分钟" }).joinToString(" · "),
                        Modifier.padding(top = Guga.rem(1.4f)), style = Guga.note(rsp(1.4f), colors.spot), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    BasicText(said.title, Modifier.padding(top = Guga.rem(0.4f), bottom = Guga.rem(1.8f)).testTag("player-ended-next-name"), style = Guga.song(rsp(2f), FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (asking) Row(horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.4f))) {
                        DButton("继续播放", { play.controller.answerStillWatching(true) }, small = true, tag = "still-watching-yes")
                        DButton("退出播放", {
                            play.controller.answerStillWatching(false)
                            leave()
                        }, icon = null, small = true, line = true, tag = "still-watching-no")
                    } else DButton("播放下一集", { play.controller.playNext() }, small = true, tag = "player-ended-next")
                }
            }
        }
        DesktopStatusTop(play, favorite = snap.favorite)
    }
}


@Composable
private fun rememberSlowReopen(play: PlaySession): Boolean {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(play.reopening) {
        slow = false
        if (!play.reopening) return@LaunchedEffect
        delay(DesktopEndedSpec.REOPEN_SLOW_MS)
        slow = true
    }
    return slow
}





private fun Modifier.endedShade(paper: Color, rem: Dp): Modifier = drawWithCache {
    val s = DesktopEndedSpec
    val at = Rect(-(rem * s.SIDE).toPx(), -(rem * (s.SHADE_LEAD + s.SHADE_RISE)).toPx(), (rem * s.SHADE_REACH).toPx(), size.height + (rem * s.BOTTOM).toPx())
    val across = Brush.horizontalGradient(colorStops = meltAway(paper, s.SHADE_HOLD / s.SHADE_REACH, 1f, s.SHADE), startX = 0f, endX = at.right)
    val down = Brush.verticalGradient(colorStops = meltStops(Color.Black, 0f, 1f), startY = at.top, endY = at.top + (rem * s.SHADE_RISE).toPx())
    onDrawBehind {
        val canvas = drawContext.canvas
        canvas.saveLayer(at, Paint())
        drawRect(across, at.topLeft, at.size)

        drawRect(down, at.topLeft - Offset(2f, 2f), Size(at.width + 4f, at.height + 4f), blendMode = BlendMode.DstIn)
        canvas.restore()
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
        EdgeButton(GuguIcon.ChevronLeft, "返回", rememberLeave(play), tag = "player-back")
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


    const val NEXT_TALL = 30f
    const val FADE_MS = 320


    const val REOPEN_SLOW_MS = 400L


    const val SIDE = 6.4f
    const val BOTTOM = 5.6f


    const val SHADE = 0.66f
    const val SHADE_HOLD = 24f
    const val SHADE_REACH = 66f
    const val SHADE_LEAD = 1.2f
    const val SHADE_RISE = 24f
}
