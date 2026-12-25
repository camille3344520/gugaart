package com.gugaart.ui.player

import com.gugaart.ui.data.GugaPrefs
import com.gugugaga.app.platform.LocalStore
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.math.abs










const val SUBTITLE_TIMING_LIMIT_MS = 30_000L


const val SUBTITLE_TIMING_FAST_AFTER_MS = 2_000L


const val SUBTITLE_TIMING_HOLD_START_MS = 400L
const val SUBTITLE_TIMING_HOLD_TICK_MS = 100L


fun subtitleTimingText(ms: Long): String {
    val tenths = (abs(ms) + 50) / 100
    val sign = when {
        tenths == 0L -> ""
        ms > 0 -> "+"
        else -> "-"
    }
    return "$sign${tenths / 10}.${tenths % 10} 秒"
}


fun subtitleTimingStep(heldMs: Long): Long = if (heldMs >= SUBTITLE_TIMING_FAST_AFTER_MS) 500L else 100L


fun subtitleTimingNext(ms: Long, deltaMs: Long): Long = (ms + deltaMs).coerceIn(-SUBTITLE_TIMING_LIMIT_MS, SUBTITLE_TIMING_LIMIT_MS)


fun subtitleTimingKey(key: String?): Int? = when (key) {
    "[" -> -1
    "]" -> 1
    else -> null
}


fun subtitleTimingKeyOf(itemId: String, sourceId: String?, subtitleIndex: Int?): String? =
    subtitleIndex?.let { "$itemId|${sourceId.orEmpty()}|$it" }


class SubtitleTimingMemory(private val local: LocalStore) {
    private val map = LinkedHashMap<String, Long>()

    init {
        GugaPrefs.parseObject(local.get(KEY))?.forEach { (k, v) -> (v as? JsonPrimitive)?.longOrNull?.let { map[k] = it } }
    }

    fun get(key: String): Long = map[key] ?: 0L

    fun put(key: String, ms: Long) {
        map.remove(key)
        if (ms != 0L) map[key] = ms
        while (map.size > MAX) map.remove(map.keys.first())
        local.set(KEY, buildJsonObject { map.forEach { (k, v) -> put(k, v) } }.toString())
    }

    companion object {
        const val KEY = "gugaart.subtitleTiming.v1"
        const val MAX = 500
    }
}





class SubtitleTimingSync(private val memory: SubtitleTimingMemory) {
    private var last: String? = null
    private var seen = false

    fun restore(itemId: String, sourceId: String?, subtitleIndex: Int?, currentMs: Long): Long? {
        val key = subtitleTimingKeyOf(itemId, sourceId, subtitleIndex)
        if (seen && key == last) return null
        seen = true
        last = key
        val want = key?.let(memory::get) ?: 0L
        return want.takeIf { it != currentMs }
    }


    fun remember(itemId: String, sourceId: String?, subtitleIndex: Int?, ms: Long) {
        subtitleTimingKeyOf(itemId, sourceId, subtitleIndex)?.let { memory.put(it, ms) }
    }
}
