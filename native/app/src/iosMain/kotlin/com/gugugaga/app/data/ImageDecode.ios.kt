package com.gugugaga.app.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface
import org.jetbrains.skia.svg.SVGDOM
import kotlin.math.max
import kotlin.math.roundToInt








actual fun decodeImage(bytes: ByteArray): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return try {
        if (looksLikeSvg(bytes)) decodeSvg(bytes) else Image.makeFromEncoded(bytes).toComposeImageBitmap()
    } catch (_: Throwable) {
        null
    }
}

private fun looksLikeSvg(bytes: ByteArray): Boolean {
    val head = bytes.copyOfRange(0, minOf(bytes.size, 512)).decodeToString()
    return head.contains("<svg", ignoreCase = true)
}

private fun decodeSvg(bytes: ByteArray): ImageBitmap? {
    val dom = SVGDOM(Data.makeFromBytes(bytes))
    val root = dom.root ?: return null
    var w = root.width.value
    var h = root.height.value
    if (!(w > 0f) || !(h > 0f)) {
        val vb = root.viewBox
        w = vb?.width ?: 512f
        h = vb?.height ?: 512f
    }
    val pw = max(1, w.roundToInt())
    val ph = max(1, h.roundToInt())
    dom.setContainerSize(pw.toFloat(), ph.toFloat())
    val surface = Surface.makeRasterN32Premul(pw, ph)
    dom.render(surface.canvas)
    return surface.makeImageSnapshot().toComposeImageBitmap()
}
