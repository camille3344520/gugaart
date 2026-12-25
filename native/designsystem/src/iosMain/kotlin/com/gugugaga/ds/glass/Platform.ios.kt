package com.gugugaga.ds.glass

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import kotlin.time.TimeSource







actual fun platformGlassCaps(): GlassCaps = GlassCaps(
    platform = GlassCaps.Platform.Phone,
    apiLevel = 0,
    runtimeShaders = true,
    gles2 = false,
)


actual fun imageBitmapFromArgb(width: Int, height: Int, argb: IntArray): ImageBitmap {
    val bytes = ByteArray(width * height * 4)
    var j = 0
    for (c in argb) {
        bytes[j++] = (c and 255).toByte()
        bytes[j++] = ((c shr 8) and 255).toByte()
        bytes[j++] = ((c shr 16) and 255).toByte()
        bytes[j++] = ((c ushr 24) and 255).toByte()
    }
    val bmp = Bitmap()
    bmp.allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
    bmp.installPixels(bytes)
    bmp.setImmutable()
    return bmp.asComposeImageBitmap()
}

private val clockOrigin = TimeSource.Monotonic.markNow()


internal actual fun currentTimeMs(): Long = clockOrigin.elapsedNow().inWholeMilliseconds
