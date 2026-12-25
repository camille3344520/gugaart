package com.gugaart.ui.tv.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tvbox.TvBoxLives
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.delay





@Stable
class TvLiveZap internal constructor(internal val now: () -> TvBoxLives.Place?) {

    internal var to by mutableStateOf<TvBoxLives.Place?>(null)


    fun key(key: Key, free: Boolean): Boolean {
        val from = to ?: now() ?: return false
        when {
            key == Key.ChannelUp -> to = TvBoxLives.step(from, 1)
            key == Key.ChannelDown -> to = TvBoxLives.step(from, -1)
            !free -> return false
            key == Key.DirectionDown -> to = TvBoxLives.step(from, 1)
            key == Key.DirectionUp -> to = TvBoxLives.step(from, -1)
            key == Key.DirectionRight -> to = TvBoxLives.otherLine(from, 1)
            key == Key.DirectionLeft -> to = TvBoxLives.otherLine(from, -1)
            else -> return false
        }
        return true
    }

    companion object {
        const val SETTLE_MS = 550L
    }
}






@Composable
internal fun rememberLiveZap(itemId: String, ended: Boolean, again: () -> Unit): TvLiveZap? {
    val g = LocalGraph.current
    val zap = remember(itemId) { if (TvBoxLives.placeOf(itemId) == null) null else TvLiveZap { TvBoxLives.placeOf(itemId) } } ?: return null
    LaunchedEffect(zap, zap.to) {
        val to = zap.to ?: return@LaunchedEffect
        delay(TvLiveZap.SETTLE_MS)
        val here = zap.now()
        val same = here?.name == to.name
        if (same && here?.line != to.line) TvBoxLives.pick(to)

        if (!same || here?.line != to.line) to.ref.routeId.let { id -> if (id != itemId) g.nav.replace(Route.Play(id)) else again() }
        zap.to = null
    }
    LaunchedEffect(zap, ended) {
        if (!ended) return@LaunchedEffect
        val here = zap.now() ?: return@LaunchedEffect
        if (TvBoxLives.cut(here.ref.item.routeId) >= CUTS) return@LaunchedEffect
        delay(1_000)
        val next = TvBoxLives.otherLine(here, 1)
        TvBoxLives.pick(next)
        next.ref.routeId.let { id -> if (id != itemId) g.nav.replace(Route.Play(id)) else again() }
    }
    return zap
}

private const val CUTS = 4


@Composable
internal fun TvLiveBanner(zap: TvLiveZap, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val last = remember(zap) { arrayOfNulls<TvBoxLives.Place>(1) }
    zap.to?.let { last[0] = it }
    AnimatedVisibility(zap.to != null, modifier, enter = fadeIn(tween(120)), exit = fadeOut(tween(200))) {
        val p = last[0] ?: return@AnimatedVisibility
        Row(
            Modifier.background(colors.paper.copy(alpha = 0.86f)).padding(horizontal = 30.dp, vertical = 18.dp).testTag("tv-live-banner"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            BasicText(p.no.toString().padStart(3, '0'), style = Guga.numeral(64.sp, colors.ink), maxLines = 1)
            Column {
                BasicText(p.name, Modifier.widthIn(max = 760.dp), style = Guga.song(38.sp, FontWeight.Black, colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(
                    listOfNotNull(p.group.ifBlank { null }, "线路 ${p.line + 1} / ${p.lines}".takeIf { p.lines > 1 }).joinToString(" · "),
                    Modifier.padding(top = 4.dp), style = Guga.song(24.sp, color = colors.dim), maxLines = 1,
                )
            }
        }
    }
}
