package com.gugugaga.nativeapp.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.gugugaga.app.player.Screenshots
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException










class AndroidScreenshots(
    private val context: Context,
    private val host: AndroidEngineHost,
    private val now: () -> Long = System::currentTimeMillis,
) : Screenshots {

    override suspend fun save(): String {
        val bmp = suspendCancellableCoroutine<Bitmap> { cont ->
            host.snapshot(CAPTURE_MAX_WIDTH) { b ->
                if (b == null) cont.resumeWithException(IllegalStateException("没有可截取的画面")) else cont.resume(b)
            }
        }
        return try {
            withContext(Dispatchers.IO) { write(bmp) }
        } finally {
            bmp.recycle()
        }
    }

    private fun write(bmp: Bitmap): String {
        val name = "${stamp(now())}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法写入相册")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)) throw IllegalStateException("无法写入截图")
                } ?: throw IllegalStateException("无法写入相册")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
            return "$FOLDER/$name"
        }

        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), FOLDER).also { it.mkdirs() }
        val file = File(dir, name)
        file.outputStream().use { out -> if (!bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)) throw IllegalStateException("无法写入截图") }
        return "应用图片/$FOLDER/$name"
    }

    companion object {

        const val FOLDER = "咕咕嘎嘎播放器"


        const val CAPTURE_MAX_WIDTH = 4096


        fun stamp(epochMs: Long): String {
            val d = java.time.Instant.ofEpochMilli(epochMs).atZone(java.time.ZoneId.systemDefault())
            fun p(n: Int) = n.toString().padStart(2, '0')
            return "${p(d.year)}-${p(d.monthValue)}-${p(d.dayOfMonth)} ${p(d.hour)}-${p(d.minute)}-${p(d.second)}"
        }
    }
}