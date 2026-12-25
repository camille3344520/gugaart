package com.gugugaga.ds.glass

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume








internal actual class PagePictureTaker actual constructor(@Suppress("UNUSED_PARAMETER") graphics: androidx.compose.ui.graphics.GraphicsContext) {
    private var reader: ImageReader? = null
    private var surface: Surface? = null
    private var w = 0
    private var h = 0
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private val bitmaps = arrayOfNulls<Bitmap>(3)
    private var next = 0
    private val scope = CanvasDrawScope()

    private fun ensure(width: Int, height: Int) {
        if (reader != null && width == w && height == h) return
        surface?.release()
        reader?.close()
        if (thread == null) {
            thread = HandlerThread("GuguGlassFeed").also { it.start() }
            handler = Handler(thread!!.looper)
        }
        val r = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = r
        surface = r.surface
        w = width
        h = height
        for (i in bitmaps.indices) bitmaps[i] = null
    }

    actual suspend fun take(width: Int, height: Int, density: Density, direction: LayoutDirection, draw: DrawScope.() -> Unit): ImageBitmap? {
        ensure(width, height)
        val r = reader ?: return null
        val s = surface ?: return null
        val hd = handler ?: return null
        val image = suspendCancellableCoroutine<android.media.Image?> { cont ->
            r.setOnImageAvailableListener({ rr ->
                rr.setOnImageAvailableListener(null, null)
                val img = runCatching { rr.acquireLatestImage() }.getOrNull()
                if (cont.isActive) cont.resume(img) else img?.close()
            }, hd)
            val canvas = s.lockHardwareCanvas()
            try {
                canvas.drawColor(0, PorterDuff.Mode.CLEAR)
                scope.draw(density, direction, androidx.compose.ui.graphics.Canvas(canvas), Size(width.toFloat(), height.toFloat()), draw)
            } finally {
                s.unlockCanvasAndPost(canvas)
            }
        } ?: return null
        try {
            val plane = image.planes[0]
            val buf = plane.buffer
            val stride = plane.rowStride / plane.pixelStride
            val bmpW = stride.coerceAtLeast(width)
            val slot = next
            next = (next + 1) % bitmaps.size
            var b = bitmaps[slot]
            if (b == null || b.width != bmpW || b.height != height) {
                b = Bitmap.createBitmap(bmpW, height, Bitmap.Config.ARGB_8888)
                bitmaps[slot] = b
            }
            buf.rewind()
            b!!.copyPixelsFromBuffer(buf)

            return (if (bmpW == width) b else Bitmap.createBitmap(b, 0, 0, width, height)).asImageBitmap()
        } finally {
            image.close()
        }
    }

    actual fun release() {
        surface?.release()
        reader?.close()
        surface = null
        reader = null
        thread?.quitSafely()
        thread = null
        handler = null
    }
}
