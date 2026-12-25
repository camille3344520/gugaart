package com.gugaart.ui.subtitle

/*
 * 规则移植自 MeiamSubtitles（https://github.com/91270/MeiamSubtitles ，提交 b0427939，Apache License 2.0，Copyright Meiam）
 * 的 `Shared/SubtitleContentValidator.cs`。改动：GB18030 由各平台自己解码；结果是 Kotlin 字符串。
 */






enum class SubFormat(val ext: String) {
    Srt("srt"),
    Ass("ass"),
    Ssa("ssa");

    companion object {

        fun of(s: String?): SubFormat? = when (s?.trim()?.trimStart('.')?.lowercase()) {
            "srt" -> Srt
            "ass" -> Ass
            "ssa" -> Ssa
            else -> null
        }
    }
}


sealed interface DecodedSubtitle {
    data class Ok(val text: String, val encoding: String) : DecodedSubtitle


    data class Bad(val why: String) : DecodedSubtitle
}


expect fun decodeGb18030(bytes: ByteArray): String?

object SubtitleText {
    private const val BOM = '﻿'


    fun looksLike(text: String, format: SubFormat): Boolean = if (format == SubFormat.Srt) "-->" in text
    else text.contains("[Script Info]", ignoreCase = true) || text.contains("Dialogue:", ignoreCase = true)


    fun decode(data: ByteArray, format: SubFormat, contentType: String? = null): DecodedSubtitle {
        if (data.size < 8) return DecodedSubtitle.Bad("下载到的字幕是空的")
        if ((data[0] == 'P'.code.toByte() && data[1] == 'K'.code.toByte()) || data.startsWith("Rar!\u001a\u0007")) {
            return DecodedSubtitle.Bad("下载到的是压缩包，不是字幕")
        }
        val ct = contentType?.lowercase().orEmpty()
        if ("html" in ct || "json" in ct) return DecodedSubtitle.Bad("字幕站回的是一张错误页")
        var errorDoc = false
        for ((name, text) in candidates(data)) {
            val t = text.trimStart(BOM, ' ', '\r', '\n', '\t')
            if (t.startsWith("<") || t.startsWith("{")) {
                errorDoc = true
                continue
            }
            if (looksLike(t, format)) return DecodedSubtitle.Ok(t, name)
            if (t.startsWith("[")) errorDoc = true
        }
        return if (errorDoc) DecodedSubtitle.Bad("字幕站回的是一张错误页") else DecodedSubtitle.Bad("下载到的不是 ${format.ext.uppercase()} 字幕")
    }


    private fun candidates(data: ByteArray): Sequence<Pair<String, String>> = sequence {
        val b0 = data[0].toInt() and 0xff
        val b1 = data[1].toInt() and 0xff
        if (b0 == 0xFF && b1 == 0xFE) {
            utf16(data, 2, littleEndian = true)?.let { yield("UTF-16LE" to it) }
            return@sequence
        }
        if (b0 == 0xFE && b1 == 0xFF) {
            utf16(data, 2, littleEndian = false)?.let { yield("UTF-16BE" to it) }
            return@sequence
        }
        if (b0 == 0xEF && b1 == 0xBB && (data[2].toInt() and 0xff) == 0xBF) {
            utf8(data, 3)?.let { yield("UTF-8" to it) }
            return@sequence
        }
        utf8(data, 0)?.let { yield("UTF-8" to it) }
        utf16(data, 0, littleEndian = true)?.let { yield("UTF-16LE" to it) }
        utf16(data, 0, littleEndian = false)?.let { yield("UTF-16BE" to it) }
        decodeGb18030(data)?.let { yield("GB18030" to it) }
    }

    private fun utf8(data: ByteArray, from: Int): String? = try {
        data.decodeToString(from, data.size, throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }


    internal fun utf16(data: ByteArray, from: Int, littleEndian: Boolean): String? {
        val n = data.size - from
        if (n <= 0 || n % 2 != 0) return null
        val chars = CharArray(n / 2)
        for (i in chars.indices) {
            val a = data[from + i * 2].toInt() and 0xff
            val b = data[from + i * 2 + 1].toInt() and 0xff
            chars[i] = (if (littleEndian) (b shl 8) or a else (a shl 8) or b).toChar()
        }
        var i = 0
        while (i < chars.size) {
            val c = chars[i]
            if (c.isHighSurrogate()) {
                if (i + 1 >= chars.size || !chars[i + 1].isLowSurrogate()) return null
                i += 2
                continue
            }
            if (c.isLowSurrogate()) return null
            i++
        }
        return chars.concatToString()
    }

    private fun ByteArray.startsWith(ascii: String): Boolean {
        if (size < ascii.length) return false
        for (i in ascii.indices) if (this[i] != ascii[i].code.toByte()) return false
        return true
    }
}
