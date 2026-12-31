package com.gugaart.ui.tv.player

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.player.Fading
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tvbox.TvBoxLives
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first






@Stable
class TvLiveZap internal constructor(internal val now: () -> TvBoxLives.Place?) {

    internal var to by mutableStateOf<TvBoxLives.Place?>(null)


    internal var atOnce = false


    internal var digits by mutableStateOf("")
        private set
    val typing: Boolean get() = digits.isNotEmpty()


    internal val onlyZeros: Boolean get() = digits.length in 1 until MAX_DIGITS && digits.all { it == '0' }


    internal val typed: TvBoxLives.Place? get() = digits.toIntOrNull()?.let { no -> now()?.let { TvBoxLives.byNumber(it, no) } }


    internal var hello by mutableStateOf(false)
    internal var greeted by mutableStateOf(false)


    private var held: Key? = null


    fun back() {
        val p = TvBoxLives.previousPlace() ?: return
        clearDigits()
        hello = false
        atOnce = true
        to = p
    }


    fun digit(key: Key, down: Boolean): Boolean {
        val d = DIGITS[key] ?: return false
        val again = held == key
        held = key.takeIf { down }
        if (!down || again) return true
        to = null
        hello = false
        if (digits.length < MAX_DIGITS) digits += d
        return true
    }


    internal fun commit() {
        val p = typed
        clearDigits()
        if (p == null || p.no == now()?.no) return
        atOnce = true
        to = p
    }

    fun clearDigits() {
        digits = ""
    }


    fun key(key: Key, free: Boolean): Boolean {
        val from = to ?: now() ?: return false
        when {
            key == Key.ChannelUp -> to = TvBoxLives.step(from, 1)
            key == Key.ChannelDown -> to = TvBoxLives.step(from, -1)
            !free -> return false

            (key == Key.DirectionLeft || key == Key.DirectionRight) && TvBoxLives.isFilm(from.ref.routeId) -> return false
            key == Key.DirectionDown -> to = TvBoxLives.step(from, 1)
            key == Key.DirectionUp -> to = TvBoxLives.step(from, -1)
            key == Key.DirectionRight -> to = TvBoxLives.otherLine(from, 1)
            key == Key.DirectionLeft -> to = TvBoxLives.otherLine(from, -1)
            else -> return false
        }
        atOnce = false
        hello = false
        clearDigits()
        return true
    }

    companion object {
        const val SETTLE_MS = 550L
        const val DIGITS_MS = 1_500L
        const val MAX_DIGITS = 4


        const val HELLO_MS = 3_000L

        private val DIGITS: Map<Key, Char> = listOf(
            Key.Zero to Key.NumPad0, Key.One to Key.NumPad1, Key.Two to Key.NumPad2, Key.Three to Key.NumPad3, Key.Four to Key.NumPad4,
            Key.Five to Key.NumPad5, Key.Six to Key.NumPad6, Key.Seven to Key.NumPad7, Key.Eight to Key.NumPad8, Key.Nine to Key.NumPad9,
        ).withIndex().flatMap { (i, keys) -> listOf(keys.first to '0' + i, keys.second to '0' + i) }.toMap()
    }
}








@Composable
internal fun rememberLiveZap(itemId: String, ended: Boolean, started: Boolean, opening: Boolean, bare: Boolean, leaving: () -> Unit, again: () -> Unit): TvLiveZap? {
    val g = LocalGraph.current
    val zap = remember(itemId) { if (TvBoxLives.placeOf(itemId) == null) null else TvLiveZap { TvBoxLives.placeOf(itemId) } } ?: return null
    LaunchedEffect(zap, zap.digits) {
        if (!zap.typing) return@LaunchedEffect
        delay(TvLiveZap.DIGITS_MS)
        zap.commit()
    }

    val busy = zap.typing || zap.to != null
    val clear = openingFadeMs() + AFTER_FADE_MS
    LaunchedEffect(zap, started || zap.greeted, opening, bare, busy) {
        if (!started || opening || zap.greeted) return@LaunchedEffect
        if (bare && !busy) {

            animate(0f, 1f, animationSpec = tween(clear)) { _, _ -> }
            zap.hello = true
        }
        zap.greeted = true
    }
    LaunchedEffect(zap, zap.hello, bare) {
        if (zap.hello && bare) delay(TvLiveZap.HELLO_MS)
        zap.hello = false
    }
    LaunchedEffect(zap, zap.to) {
        val to = zap.to ?: return@LaunchedEffect
        if (!zap.atOnce) delay(TvLiveZap.SETTLE_MS)
        val here = zap.now()
        val same = here?.name == to.name
        if (!same) leaving()
        if (same && here?.line != to.line) TvBoxLives.pick(to)

        if (!same || here?.line != to.line) to.ref.routeId.let { id -> if (id != itemId) g.nav.replace(Route.Play(id)) else again() }
        zap.to = null
    }
    LaunchedEffect(zap, ended) {
        if (!ended || TvBoxLives.isFilm(itemId)) return@LaunchedEffect
        val here = zap.now() ?: return@LaunchedEffect
        if (!TvBoxLives.retryAfterCut(here.ref.item.routeId)) return@LaunchedEffect
        val route = g.nav.route
        delay(1_000)

        snapshotFlow { zap.typing || zap.to != null }.first { !it }
        if (g.nav.route != route) return@LaunchedEffect
        val next = TvBoxLives.otherLine(here, 1)
        TvBoxLives.pick(next)
        next.ref.routeId.let { id -> if (id != itemId) g.nav.replace(Route.Play(id)) else again() }
    }
    return zap
}

private object TvLiveBannerSpec {

    val NO_W = 98.dp
    val NAME_W = 760.dp
}






@Composable
internal fun TvLiveBanner(zap: TvLiveZap, bare: Boolean, left: Dp, top: Dp, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val typing = zap.typing
    val to = zap.to
    val shown = typing || to != null || zap.hello && bare
    val was = remember { booleanArrayOf(false) }
    val at = remember { arrayOf(left, top) }
    if (shown && (!was[0] || left > at[0] || top > at[1])) {
        at[0] = left
        at[1] = top
    }
    was[0] = shown
    Fading(shown, modifier.padding(start = at[0], top = at[1], end = TvOsdSpec.EDGE)) {
        val p = if (typing) zap.typed else to ?: zap.now()
        Row(
            Modifier.background(colors.paper.copy(alpha = 0.86f)).padding(horizontal = 30.dp, vertical = 18.dp).testTag("tv-live-banner"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            BasicText(if (typing) zap.digits else p?.no?.toString()?.padStart(3, '0').orEmpty(), Modifier.widthIn(min = TvLiveBannerSpec.NO_W), style = Guga.numeral(64.sp, colors.ink), maxLines = 1)
            Box(contentAlignment = Alignment.CenterStart) {
                Column {
                    BasicText(p?.name.orEmpty(), Modifier.widthIn(max = TvLiveBannerSpec.NAME_W), style = Guga.song(38.sp, FontWeight.Black, colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(
                        listOfNotNull(p?.group?.ifBlank { null }, p?.takeIf { it.lines > 1 }?.let { "线路 ${it.line + 1} / ${it.lines}" }).joinToString(" · "),
                        Modifier.padding(top = 4.dp), style = Guga.song(24.sp, color = colors.dim), maxLines = 1,
                    )
                    p?.let { com.gugaart.ui.tvbox.TvBoxGuideText(it, Guga.song(24.sp, color = colors.dim), Modifier.widthIn(max = TvLiveBannerSpec.NAME_W).padding(top = 4.dp)) }
                }

                if (p == null && !zap.onlyZeros) BasicText("无此频道", style = Guga.song(38.sp, FontWeight.Black, colors.dim), maxLines = 1)
            }
        }
    }
}
