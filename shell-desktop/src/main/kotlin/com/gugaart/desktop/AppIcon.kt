package com.gugaart.desktop

import java.awt.Image
import java.awt.Window
import java.awt.image.BufferedImage
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO








internal object AppIcon {

    val source: BufferedImage? by lazy {
        runCatching { AppIcon::class.java.getResourceAsStream("/gugaart/icon-512.png")?.use { ImageIO.read(it) } }.getOrNull()
    }


    val images: List<Image> by lazy {
        runCatching { AppIcon::class.java.getResourceAsStream("/gugaart/icon.ico")?.use { entries(it.readBytes()) } }.getOrNull() ?: emptyList()
    }

    fun apply(vararg windows: Window) {
        val list = images
        if (list.isEmpty()) return
        for (w in windows) runCatching { w.iconImages = list }
    }


    private fun entries(ico: ByteArray): List<BufferedImage> {
        val b = ByteBuffer.wrap(ico).order(ByteOrder.LITTLE_ENDIAN)
        return List(b.getShort(4).toInt()) { i -> ImageIO.read(ico.inputStream(b.getInt(6 + 16 * i + 12), b.getInt(6 + 16 * i + 8))) }
    }
}
