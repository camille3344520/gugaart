package com.gugugaga.ds.icons

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder









private val INFO_BGRA_PREMUL_CACHE = HashMap<Long, ImageInfo>()

private fun info(w: Int, h: Int): ImageInfo = INFO_BGRA_PREMUL_CACHE.getOrPut((w.toLong() shl 32) or h.toLong()) {
    ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
}

internal actual fun readPremultiplied(src: ImageBitmap, out: IntArray): Boolean = try {
    val w = src.width
    val h = src.height
    val bytes = src.asSkiaBitmap().readPixels(info(w, h), w * 4)
    if (bytes == null || out.size != w * h) {
        false
    } else {
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(out)
        true
    }
} catch (e: Throwable) {
    false
}






internal actual fun imageBitmapOfArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val bytes = ByteArray(width * height * 4)
    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(pixels)
    val info = info(width, height)
    val bitmap = Bitmap()
    bitmap.allocPixels(info)
    bitmap.installPixels(info, bytes, width * 4)
    bitmap.setImmutable()
    return bitmap.asComposeImageBitmap()
}