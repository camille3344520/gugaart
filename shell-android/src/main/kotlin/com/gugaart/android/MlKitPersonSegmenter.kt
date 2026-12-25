package com.gugaart.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.gugaart.ui.player.PersonMaskData
import com.gugaart.ui.player.PersonSegmenter
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.ByteOrder
import kotlin.coroutines.resume





internal object MlKitPersonSegmenter : PersonSegmenter {
    private val client: Segmenter by lazy {
        Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.STREAM_MODE).build())
    }

    override suspend fun segment(frame: ImageBitmap): PersonMaskData? {
        val bmp = runCatching { frame.asAndroidBitmap() }.getOrNull() ?: return null
        val soft = if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) ?: return null else bmp
        val mask = runCatching {
            suspendCancellableCoroutine<SegmentationMask?> { cont ->
                client.process(InputImage.fromBitmap(soft, 0))
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                    .addOnCanceledListener { if (cont.isActive) cont.resume(null) }
            }
        }.getOrNull() ?: return null
        val w = mask.width
        val h = mask.height
        if (w <= 0 || h <= 0) return null
        val buf = mask.buffer.order(ByteOrder.nativeOrder())
        buf.rewind()
        val floats = buf.asFloatBuffer()
        val out = ByteArray(w * h)
        for (i in 0 until minOf(w * h, floats.remaining())) out[i] = (floats.get(i).coerceIn(0f, 1f) * 255f).toInt().toByte()
        return PersonMaskData(w, h, out)
    }
}
