package com.gugaart.ui.player

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

actual fun personMaskImage(d: PersonMaskData): ImageBitmap {
    val bytes = ByteArray(d.width * d.height * 4)
    for (i in 0 until d.width * d.height) {
        bytes[i * 4] = -1
        bytes[i * 4 + 1] = -1
        bytes[i * 4 + 2] = -1
        bytes[i * 4 + 3] = d.alpha[i]
    }
    return Image.makeRaster(ImageInfo(d.width, d.height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL), bytes, d.width * 4).toComposeImageBitmap()
}
