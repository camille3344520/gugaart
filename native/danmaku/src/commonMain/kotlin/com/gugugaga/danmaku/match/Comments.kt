package com.gugugaga.danmaku.match

import com.gugugaga.danmaku.DanmakuItem
import com.gugugaga.danmaku.DanmakuMode
import com.gugugaga.danmaku.S
import com.gugugaga.danmaku.jsParseFloat
import com.gugugaga.danmaku.jsParseInt
import com.gugugaga.danmaku.jsParseLong
import com.gugugaga.danmaku.jsRound
import com.gugugaga.danmaku.jsTrim
import com.gugugaga.core.jsNumberToString
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive


class RawComment(

    val cid: String? = null,

    val p: String? = null,
    val m: String? = null,
) {
    companion object {
        fun fromJson(el: JsonElement): RawComment? {
            val o = el as? JsonObject ?: return null
            fun str(k: String): String? = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val cid = (o["cid"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { p ->
                if (p.isString) p.content else p.content.toDoubleOrNull()?.let(::jsNumberToString) ?: p.content
            }
            return RawComment(cid, str("p"), str("m"))
        }
    }
}

class ParseCommentsOptions(

    val idPrefix: String? = null,

    val stripLikeSuffix: Boolean = true,

    val dedupe: Boolean = true,

    val dedupeWindowMs: Long = 3000,

    val dropEmpty: Boolean = true,
)

class ParsedComments(
    val items: List<DanmakuItem>,

    val rawCount: Int,

    val merged: Int,

    val skipped: Int,
)


private val LIKE_SUFFIX = Regex("[$S​]*️?[$S​]*[♡♥❤]️?$S*\\d+$S*\\z")
private val NEWLINES = Regex("\r?\n+")
private val WHITESPACE_RUN = Regex("$S+")
private val BRACKETED = Regex("^\\[.*]\\z")


fun mapMode(mode: Int): DanmakuMode? = when (mode) {
    1, 2, 3, 6 -> DanmakuMode.Scroll
    4 -> DanmakuMode.Bottom
    5 -> DanmakuMode.Top
    else -> null
}

class ParsedP(val timeMs: Long, val mode: Int, val color: Int, val user: String?)


fun parseP(p: String): ParsedP? {
    val parts = p.split(',')
    if (parts.size < 3) return null
    val time = jsParseFloat(parts[0])
    val mode = jsParseInt(parts[1])
    val color = jsParseLong(parts[2])
    if (time == null || !time.isFinite() || mode == null) return null
    val tail = jsTrim(parts.drop(3).joinToString(","))

    val user = if (tail.isNotEmpty() && !BRACKETED.matches(tail)) tail else null
    return ParsedP(
        timeMs = maxOf(0.0, jsRound(time * 1000)).toLong(),
        mode = mode,

        color = if (color != null) (color.toInt() and 0xffffff) else 0xffffff,
        user = user,
    )
}

private fun cleanText(text: String, stripLike: Boolean): String {
    var t = jsTrim(text.replace(NEWLINES, " "))
    if (stripLike) t = jsTrim(LIKE_SUFFIX.replaceFirst(t, ""))
    return t
}


fun parseComments(raw: List<RawComment>, opts: ParseCommentsOptions = ParseCommentsOptions()): ParsedComments {
    val prefix = opts.idPrefix ?: "c"
    val items = ArrayList<DanmakuItem>()
    var skipped = 0
    var merged = 0
    val lastSeen = HashMap<String, Long>()

    class Parsed(val item: DanmakuItem, val key: String)
    val parsed = ArrayList<Parsed>()
    raw.forEachIndexed { idx, c ->
        val cp = c.p
        val cm = c.m
        if (cp == null || cm == null) {
            skipped++
            return@forEachIndexed
        }
        val p = parseP(cp)
        if (p == null) {
            skipped++
            return@forEachIndexed
        }
        val mode = mapMode(p.mode)
        if (mode == null) {
            skipped++
            return@forEachIndexed
        }
        val text = cleanText(cm, opts.stripLikeSuffix)
        if (text.isEmpty() && opts.dropEmpty) {
            skipped++
            return@forEachIndexed
        }
        val item = DanmakuItem(id = "$prefix:${c.cid ?: idx.toString()}", timeMs = p.timeMs, mode = mode, color = p.color, text = text, user = p.user)
        parsed.add(Parsed(item, "${mode.id}|${text.lowercase().replace(WHITESPACE_RUN, " ")}"))
    }


    val sorted = parsed.sortedBy { it.item.timeMs }
    for ((item, key) in sorted.map { it.item to it.key }) {
        if (opts.dedupe) {
            val prev = lastSeen[key]
            if (prev != null && item.timeMs - prev <= opts.dedupeWindowMs) {
                merged++
                continue
            }
            lastSeen[key] = item.timeMs
        }
        items.add(item)
    }
    return ParsedComments(items, raw.size, merged, skipped)
}
