package com.gugaart.ui.player

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

actual fun personMaskImage(d: PersonMaskData): ImageBitmap {
    val px = IntArray(d.width * d.height) { i -> ((d.alpha[i].toInt() and 0xFF) shl 24) or 0x00FFFFFF }
    return android.graphics.Bitmap.createBitmap(px, d.width, d.height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}
