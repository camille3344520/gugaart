package com.gugugaga.ds.glass

import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection


internal actual class PagePictureTaker actual constructor(private val graphics: GraphicsContext) {
    actual suspend fun take(width: Int, height: Int, density: Density, direction: LayoutDirection, draw: DrawScope.() -> Unit): ImageBitmap? {
        val layer = graphics.createGraphicsLayer()
        try {
            layer.record(density, direction, IntSize(width, height), draw)
            return layer.toImageBitmap()
        } finally {
            graphics.releaseGraphicsLayer(layer)
        }
    }

    actual fun release() {}
}
