package com.gugugaga.ds.icons

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap





internal actual fun readPremultiplied(src: ImageBitmap, out: IntArray): Boolean = try {
    val bitmap = src.asAndroidBitmap()
    val w = bitmap.width
    val h = bitmap.height
    if (out.size != w * h) {
        false
    } else {
        bitmap.getPixels(out, 0, w, 0, 0, w, h)
        for (i in out.indices) {
            val p = out[i]
            val a = p ushr 24
            if (a == 255) continue
            if (a == 0) {
                out[i] = 0
                continue
            }
            val r = (((p ushr 16) and 255) * a + 127) / 255
            val g = (((p ushr 8) and 255) * a + 127) / 255
            val b = ((p and 255) * a + 127) / 255
            out[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        true
    }
} catch (e: Throwable) {
    false
}











internal actual fun imageBitmapOfArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val straight = IntArray(pixels.size)
    for (i in pixels.indices) {
        val p = pixels[i]
        val a = p ushr 24
        straight[i] = when (a) {
            255 -> p
            0 -> 0
            else -> {
                fun ch(v: Int) = minOf(255, (v * 255 + a / 2) / a)
                (a shl 24) or (ch((p ushr 16) and 255) shl 16) or (ch((p ushr 8) and 255) shl 8) or ch(p and 255)
            }
        }
    }
    return Bitmap.createBitmap(straight, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}