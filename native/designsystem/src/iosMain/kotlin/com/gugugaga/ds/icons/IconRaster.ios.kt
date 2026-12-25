package com.gugugaga.ds.icons

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo





private fun info(w: Int, h: Int): ImageInfo = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL)

internal actual fun readPremultiplied(src: ImageBitmap, out: IntArray): Boolean = try {
    val w = src.width
    val h = src.height
    val bytes = src.asSkiaBitmap().readPixels(info(w, h), w * 4)
    if (bytes == null || out.size != w * h || bytes.size < w * h * 4) {
        false
    } else {
        var j = 0
        for (i in out.indices) {
            out[i] = (bytes[j].toInt() and 255) or
                ((bytes[j + 1].toInt() and 255) shl 8) or
                ((bytes[j + 2].toInt() and 255) shl 16) or
                ((bytes[j + 3].toInt() and 255) shl 24)
            j += 4
        }
        true
    }
} catch (e: Throwable) {
    false
}

internal actual fun imageBitmapOfArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val bytes = ByteArray(width * height * 4)
    var j = 0
    for (c in pixels) {
        bytes[j++] = (c and 255).toByte()
        bytes[j++] = ((c shr 8) and 255).toByte()
        bytes[j++] = ((c shr 16) and 255).toByte()
        bytes[j++] = ((c ushr 24) and 255).toByte()
    }
    val info = info(width, height)
    val bitmap = Bitmap()
    bitmap.allocPixels(info)
    bitmap.installPixels(info, bytes, width * 4)
    bitmap.setImmutable()
    return bitmap.asComposeImageBitmap()
}
