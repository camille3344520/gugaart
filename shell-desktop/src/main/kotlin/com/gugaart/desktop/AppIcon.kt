package com.gugaart.desktop

import java.awt.Image
import java.awt.RenderingHints
import java.awt.Window
import java.awt.image.BufferedImage
import javax.imageio.ImageIO







internal object AppIcon {
    private val SIZES = listOf(16, 20, 24, 32, 40, 48, 64, 128, 256)


    val source: BufferedImage? by lazy {
        runCatching { AppIcon::class.java.getResourceAsStream("/gugaart/icon-512.png")?.use { ImageIO.read(it) } }.getOrNull()
    }


    val images: List<Image> by lazy { source?.let { src -> SIZES.map { s -> scaled(src, s) } } ?: emptyList() }

    fun apply(vararg windows: Window) {
        val list = images
        if (list.isEmpty()) return
        for (w in windows) runCatching { w.iconImages = list }
    }

    private fun scaled(src: BufferedImage, size: Int): BufferedImage {
        val out = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.drawImage(src, 0, 0, size, size, null)
        g.dispose()
        return out
    }
}
