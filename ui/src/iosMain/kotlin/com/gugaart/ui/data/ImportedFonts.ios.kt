package com.gugaart.ui.data

import androidx.compose.ui.text.font.FontFamily
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile


@OptIn(ExperimentalForeignApi::class)
actual fun fileFontFamily(path: String): FontFamily? = try {
    val data = NSData.dataWithContentsOfFile(path)
    val n = data?.length?.toInt() ?: 0
    if (data == null || n == 0) {
        null
    } else {
        val bytes = data.bytes!!.reinterpret<UByteVar>().readBytes(n)
        FontFamily(androidx.compose.ui.text.platform.Font(path, bytes))
    }
} catch (_: Exception) {
    null
}


@OptIn(ExperimentalForeignApi::class)
actual fun readFontFile(path: String): ByteArray? = try {
    val data = NSData.dataWithContentsOfFile(path)
    val n = data?.length?.toInt() ?: 0
    if (data == null || n == 0 || n > ImportedFontStore.MAX_BYTES) null else data.bytes!!.reinterpret<UByteVar>().readBytes(n)
} catch (_: Exception) {
    null
}
