package com.gugaart.ui.tv.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import com.gugugaga.ds.focus.LocalBackDispatcher
import kotlinx.coroutines.delay







@Stable
internal class TvRest {

    var dark by mutableStateOf(false)
        internal set


    internal var touches by mutableIntStateOf(0)
        private set


    fun touch() {
        dark = false
        touches++
    }
}


@Composable
internal fun BoxScope.TvRestLayer(rest: TvRest, still: Boolean, picking: Boolean) {
    val after = LocalTvRestAfter.current
    val waits = still && LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(waits, picking, rest.touches, after) {
        rest.dark = false
        if (!waits) return@LaunchedEffect
        delay(after)
        rest.dark = true
    }
    if (!waits || !rest.dark) return
    val back = LocalBackDispatcher.current
    DisposableEffect(back) {

        val off = back.push {
            rest.touch()
            false
        }
        onDispose { off() }
    }
    val dim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { dim.animateTo(TvPlayerSpec.REST_DARK, tween(TvPlayerSpec.REST_FADE_MS, easing = LinearEasing)) }
    Spacer(Modifier.matchParentSize().testTag("tv-player-rest").drawBehind { drawRect(Color.Black, alpha = dim.value) })
}
