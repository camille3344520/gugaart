package com.gugaart.ui.player

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.gugugaga.app.player.PlayerEngine
import com.gugugaga.app.player.VideoSurface





val LocalHostDensity = staticCompositionLocalOf<Density?> { null }









@Composable
fun GugaVideoSurface(engine: PlayerEngine?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    val host = LocalHostDensity.current
    val ui = LocalDensity.current
    if (host == null || host == ui) {
        VideoSurface(engine, modifier, content)
        return
    }
    CompositionLocalProvider(LocalDensity provides host) {
        VideoSurface(engine, modifier) {
            val scope = this
            CompositionLocalProvider(LocalDensity provides ui) { scope.content() }
        }
    }
}
