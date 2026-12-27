package com.gugaart.ui.player

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.gugugaga.app.player.PlayerEngine
import com.gugugaga.app.player.VideoSurface





val LocalHostDensity = staticCompositionLocalOf<Density?> { null }


internal object PictureBox {
    private val sizes = mutableStateMapOf<PlayerEngine, IntSize>()

    fun of(engine: PlayerEngine?): IntSize = engine?.let { sizes[it] } ?: IntSize.Zero

    fun set(engine: PlayerEngine, size: IntSize) {
        sizes[engine] = size
    }

    fun forget(engine: PlayerEngine) {
        sizes.remove(engine)
    }
}









@Composable
fun GugaVideoSurface(engine: PlayerEngine?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    val host = LocalHostDensity.current
    val ui = LocalDensity.current
    if (engine != null) DisposableEffect(engine) { onDispose { PictureBox.forget(engine) } }
    val measured = if (engine == null) modifier else modifier.onSizeChanged { PictureBox.set(engine, it) }
    if (host == null || host == ui) {
        VideoSurface(engine, measured, content)
        return
    }
    CompositionLocalProvider(LocalDensity provides host) {
        VideoSurface(engine, measured) {
            val scope = this
            CompositionLocalProvider(LocalDensity provides ui) { scope.content() }
        }
    }
}
