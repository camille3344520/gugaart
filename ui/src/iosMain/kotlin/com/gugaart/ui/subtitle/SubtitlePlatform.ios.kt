package com.gugaart.ui.subtitle

import com.gugaart.ui.danmaku.IosLoopbackRelayHost
import com.gugaart.ui.danmaku.RelayHost
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.CoreFoundation.CFStringConvertEncodingToNSStringEncoding
import platform.CoreFoundation.kCFStringEncodingGB_18030_2000
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Security.SecRandomCopyBytes
import platform.Security.kSecRandomDefault


@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun decodeGb18030(bytes: ByteArray): String? {
    if (bytes.isEmpty()) return ""
    val enc = CFStringConvertEncodingToNSStringEncoding(kCFStringEncodingGB_18030_2000.toUInt())
    val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.convert()) }
    @Suppress("CAST_NEVER_SUCCEEDS")
    return NSString.create(data = data, encoding = enc) as String?
}


@OptIn(ExperimentalForeignApi::class)
actual fun subtitleLoopbackHost(): RelayHost? {
    val bytes = ByteArray(16)
    val ok = bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, 16u, it.addressOf(0)) } == 0
    if (!ok) for (i in bytes.indices) bytes[i] = kotlin.random.Random.nextInt(256).toByte()
    return IosLoopbackRelayHost(null, bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') })
}


@OptIn(ExperimentalForeignApi::class)
actual fun inflateRaw(data: ByteArray, expectedSize: Int): ByteArray? {
    if (expectedSize == 0) return ByteArray(0)
    if (expectedSize < 0 || expectedSize > SubtitleArchive.MAX_ENTRY || data.isEmpty()) return null
    val out = ByteArray(expectedSize)
    val ok = kotlinx.cinterop.memScoped {
        val strm = alloc<platform.zlib.z_stream>()
        strm.zalloc = null
        strm.zfree = null
        strm.opaque = null
        data.usePinned { src ->
            out.usePinned { dst ->
                strm.next_in = src.addressOf(0).reinterpret()
                strm.avail_in = data.size.convert()
                strm.next_out = dst.addressOf(0).reinterpret()
                strm.avail_out = expectedSize.convert()
                if (platform.zlib.inflateInit2_(strm.ptr, -15, platform.zlib.ZLIB_VERSION, kotlinx.cinterop.sizeOf<platform.zlib.z_stream>().convert()) != platform.zlib.Z_OK) {
                    false
                } else {
                    val r = platform.zlib.inflate(strm.ptr, platform.zlib.Z_FINISH)
                    platform.zlib.inflateEnd(strm.ptr)
                    r == platform.zlib.Z_STREAM_END && strm.total_out.toLong() == expectedSize.toLong()
                }
            }
        }
    }
    return if (ok) out else null
}


internal actual fun inflateZlib(data: ByteArray, max: Int): ByteArray? = null
