@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.gugaart.ios

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import com.gugaart.ui.player.PersonMaskData
import com.gugaart.ui.player.PersonSegmenter
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageRelease
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferGetHeight
import platform.CoreVideo.CVPixelBufferGetWidth
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferLock_ReadOnly
import platform.CoreVideo.kCVPixelFormatType_OneComponent8
import platform.Vision.VNGeneratePersonSegmentationRequest
import platform.Vision.VNGeneratePersonSegmentationRequestQualityLevelFast
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNPixelBufferObservation

/**
 * 弹幕避开人物（2.2，iPhone / iPad）：系统 Vision 的人像分割（iOS 15+，快档），一张 256 宽的小帧几毫秒。
 * 还没装上（PersonMasking.segmenter）：iOS 的 mpv 取不到画面帧（上游 CinteropMpvClient.still 是 null），补上那一路会连带
 * 换集截图和毛玻璃，另做。
 */
internal object IosPersonSegmenter : PersonSegmenter {
    override suspend fun segment(frame: ImageBitmap): PersonMaskData? = withContext(Dispatchers.Default) {
        runCatching { run(frame) }.getOrNull()
    }

    private fun run(frame: ImageBitmap): PersonMaskData? {
        val w = frame.width
        val h = frame.height
        if (w <= 0 || h <= 0) return null
        val rgba = frame.asSkiaBitmap().readPixels(ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL), w * 4, 0, 0) ?: return null
        val cs = CGColorSpaceCreateDeviceRGB() ?: return null
        try {
            val image = rgba.usePinned { pin ->
                val ctx = CGBitmapContextCreate(pin.addressOf(0), w.toULong(), h.toULong(), 8u, (w * 4).toULong(), cs, CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value) ?: return null
                try { CGBitmapContextCreateImage(ctx) } finally { CGContextRelease(ctx) }
            } ?: return null
            try {
                val req = VNGeneratePersonSegmentationRequest()
                req.qualityLevel = VNGeneratePersonSegmentationRequestQualityLevelFast
                req.outputPixelFormat = kCVPixelFormatType_OneComponent8
                val handler = VNImageRequestHandler(cGImage = image, options = emptyMap<Any?, Any?>())
                if (!handler.performRequests(listOf(req), null)) return null
                val obs = req.results?.firstOrNull() as? VNPixelBufferObservation ?: return null
                val pb = obs.pixelBuffer ?: return null
                CVPixelBufferLockBaseAddress(pb, kCVPixelBufferLock_ReadOnly)
                try {
                    val base = CVPixelBufferGetBaseAddress(pb) ?: return null
                    val bw = CVPixelBufferGetWidth(pb).toInt()
                    val bh = CVPixelBufferGetHeight(pb).toInt()
                    val stride = CVPixelBufferGetBytesPerRow(pb).toInt()
                    if (bw <= 0 || bh <= 0) return null
                    val all = base.reinterpret<kotlinx.cinterop.ByteVar>().readBytes(stride * bh)
                    val out = ByteArray(bw * bh)
                    for (y in 0 until bh) all.copyInto(out, y * bw, y * stride, y * stride + bw)
                    return PersonMaskData(bw, bh, out)
                } finally {
                    CVPixelBufferUnlockBaseAddress(pb, kCVPixelBufferLock_ReadOnly)
                }
            } finally {
                CGImageRelease(image)
            }
        } finally {
            CGColorSpaceRelease(cs)
        }
    }
}
