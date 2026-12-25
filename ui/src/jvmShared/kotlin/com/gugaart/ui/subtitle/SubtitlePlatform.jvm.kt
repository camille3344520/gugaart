package com.gugaart.ui.subtitle

import com.gugaart.ui.danmaku.LoopbackRelayHost
import com.gugaart.ui.danmaku.RelayHost
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.SecureRandom


actual fun decodeGb18030(bytes: ByteArray): String? = try {
    Charset.forName("GB18030").newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes))
        .toString()
} catch (_: CharacterCodingException) {
    null
} catch (_: Exception) {
    null
}


actual fun subtitleLoopbackHost(): RelayHost? = try {
    val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
    LoopbackRelayHost(null, bytes.joinToString("") { "%02x".format(it) })
} catch (_: Exception) {
    null
}


actual fun inflateRaw(data: ByteArray, expectedSize: Int): ByteArray? {
    if (expectedSize < 0 || expectedSize > SubtitleArchive.MAX_ENTRY) return null
    val inf = java.util.zip.Inflater(true)
    return try {
        inf.setInput(data + 0)
        val out = ByteArray(expectedSize)
        var n = 0
        while (n < expectedSize && !inf.finished()) {
            val k = inf.inflate(out, n, expectedSize - n)
            if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break
            n += k
        }
        if (n == expectedSize) out else null
    } catch (_: Exception) {
        null
    } finally {
        inf.end()
    }
}

internal actual fun inflateZlib(data: ByteArray, max: Int): ByteArray? {
    val inf = java.util.zip.Inflater()
    return try {
        inf.setInput(data)
        val out = java.io.ByteArrayOutputStream(data.size * 2)
        val buf = ByteArray(4096)
        while (!inf.finished()) {
            val k = inf.inflate(buf)
            if (k == 0 && (inf.needsInput() || inf.needsDictionary())) return null
            out.write(buf, 0, k)
            if (out.size() > max) return null
        }
        out.toByteArray()
    } catch (_: java.util.zip.DataFormatException) {
        null
    } finally {
        inf.end()
    }
}
