package com.gugaart.tvbox.pan

import com.gugugaga.core.encodeURIComponent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.random.Random

/* ------------------------------------------------------------------ */
/* JSON：手工取字段（:ui 不开序列化插件；网盘接口字段多变，宽松取）     */
/* ------------------------------------------------------------------ */

internal fun parseJsonObject(text: String): JsonObject? =
    try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (_: Exception) {
        null
    }

internal fun JsonElement?.obj(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject

internal fun JsonElement?.arr(key: String): JsonArray? = (this as? JsonObject)?.get(key) as? JsonArray

internal fun JsonElement?.str(key: String): String? {
    val p = (this as? JsonObject)?.get(key) as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    return p.content
}

internal fun JsonElement?.long(key: String): Long? {
    val p = (this as? JsonObject)?.get(key) as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    return p.longOrNull ?: p.doubleOrNull?.toLong() ?: p.content.toLongOrNull()
}

internal fun JsonElement?.bool(key: String): Boolean? {
    val p = (this as? JsonObject)?.get(key) as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    return p.booleanOrNull ?: when (p.content) {
        "1" -> true
        "0" -> false
        else -> null
    }
}

internal val JsonArray.objects: List<JsonObject> get() = mapNotNull { it as? JsonObject }

/* ------------------------------------------------------------------ */
/* Cookie                                                              */
/* ------------------------------------------------------------------ */

internal object PanCookies {
    /** `a=1; b=2` → 有序表。 */
    fun parse(header: String): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        for (part in header.split(';')) {
            val t = part.trim()
            val eq = t.indexOf('=')
            if (eq <= 0) continue
            out[t.substring(0, eq).trim()] = t.substring(eq + 1).trim()
        }
        return out
    }

    fun format(jar: Map<String, String>): String = jar.entries.joinToString("; ") { "${it.key}=${it.value}" }

    /** 有的引擎把多条 `Set-Cookie` 用逗号拼成一条；按「逗号 + 下一个 name=」拆开（`Expires=Sun, 06 Dec …` 里的逗号不拆）。 */
    fun splitSetCookie(value: String): List<String> =
        value.split(Regex(""",\s*(?=[A-Za-z0-9_\-.!#$%&'*+^`|~]+=)""")).map { it.trim() }.filter { it.isNotEmpty() }

    /** 把一组 `Set-Cookie` 合进 [jar]：`Max-Age=0` / 空值 / `deleted` = 删除。返回是否有变化。 */
    fun merge(jar: MutableMap<String, String>, setCookies: List<String>): Boolean {
        var changed = false
        for (raw in setCookies) {
            val parts = raw.split(';')
            val first = parts.firstOrNull()?.trim() ?: continue
            val eq = first.indexOf('=')
            if (eq <= 0) continue
            val name = first.substring(0, eq).trim()
            val value = first.substring(eq + 1).trim()
            val maxAgeZero = parts.drop(1).any {
                val a = it.trim()
                a.startsWith("max-age=", ignoreCase = true) && (a.substringAfter('=').trim().toLongOrNull() ?: 1L) <= 0L
            }
            if (maxAgeZero || value.isEmpty() || value == "deleted") {
                if (jar.remove(name) != null) changed = true
            } else if (jar[name] != value) {
                jar[name] = value
                changed = true
            }
        }
        return changed
    }
}

/* ------------------------------------------------------------------ */
/* 编码 / 随机                                                         */
/* ------------------------------------------------------------------ */

internal fun formEncode(pairs: List<Pair<String, String>>): String =
    pairs.joinToString("&") { (k, v) -> "${encodeURIComponent(k)}=${encodeURIComponent(v)}" }

/** 拼查询串（值做 encodeURIComponent，空值也保留：网盘接口要 `uc_param_str=` 这种空参数）。 */
internal fun withQuery(base: String, vararg pairs: Pair<String, String>): String {
    if (pairs.isEmpty()) return base
    val sep = if (base.contains('?')) "&" else "?"
    return base + sep + formEncode(pairs.toList())
}

internal fun randomHex(bytes: Int, random: Random = Random.Default): String {
    val sb = StringBuilder(bytes * 2)
    repeat(bytes) {
        val b = random.nextInt(256)
        sb.append(HEX[b shr 4]).append(HEX[b and 0xf])
    }
    return sb.toString()
}

/** 随机 UUID 文本（8-4-4-4-12，第 4 版的格式位）。 */
internal fun randomUuid(random: Random = Random.Default): String {
    val h = randomHex(16, random).toCharArray()
    h[12] = '4'
    h[16] = HEX[(HEX.indexOf(h[16]) and 0x3) or 0x8]
    val s = h.concatToString()
    return "${s.substring(0, 8)}-${s.substring(8, 12)}-${s.substring(12, 16)}-${s.substring(16, 20)}-${s.substring(20)}"
}

private const val HEX = "0123456789abcdef"

/** 夸克 / UC 的文件名里会有 HTML 实体。 */
internal fun htmlUnescape(s: String): String {
    if (s.indexOf('&') < 0) return s
    return s.replace(Regex("&(#\\d+|#x[0-9a-fA-F]+|amp|lt|gt|quot|apos|#39);")) { m ->
        when (val e = m.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos", "#39" -> "'"
            else -> {
                val code = if (e.startsWith("#x") || e.startsWith("#X")) e.substring(2).toIntOrNull(16) else e.substring(1).toIntOrNull()
                if (code == null || code !in 0..0x10FFFF) m.value
                else if (code < 0x10000) code.toChar().toString()
                else {
                    val c = code - 0x10000
                    charArrayOf((0xD800 + (c shr 10)).toChar(), (0xDC00 + (c and 0x3FF)).toChar()).concatToString()
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* 视频判定 / 清晰度标签                                                */
/* ------------------------------------------------------------------ */

private val VIDEO_EXTS = setOf(
    "mp4", "mkv", "avi", "mov", "wmv", "flv", "f4v", "ts", "m2ts", "mts", "m4v", "webm", "rmvb", "rm", "mpg", "mpeg",
    "3gp", "vob", "iso", "m3u8", "ogv", "divx", "asf", "dat",
)

internal fun isVideoName(name: String): Boolean {
    val dot = name.lastIndexOf('.')
    if (dot < 0 || dot == name.length - 1) return false
    return name.substring(dot + 1).lowercase() in VIDEO_EXTS
}

/** 按画面高度给标签；没有高度用网盘自己的档位名。 */
internal fun resolutionLabel(height: Long?, fallback: String): String = when {
    height == null || height <= 0 -> fallback
    height >= 2000 -> "4K"
    height >= 1400 -> "2K"
    height >= 1000 -> "1080P"
    height >= 700 -> "720P"
    height >= 520 -> "540P"
    height >= 460 -> "480P"
    else -> "${height}P"
}

/** 原画第一，转码的按高度从高到低；同标签只留第一个。 */
internal fun orderStreams(original: PanStream?, transcoded: List<Pair<Long, PanStream>>): List<PanStream> {
    val out = ArrayList<PanStream>()
    if (original != null) out.add(original)
    val seen = HashSet<String>()
    for ((_, s) in transcoded.sortedByDescending { it.first }) if (seen.add(s.label)) out.add(s)
    return out
}
