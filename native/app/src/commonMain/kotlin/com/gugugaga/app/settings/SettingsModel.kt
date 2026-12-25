package com.gugugaga.app.settings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min















object SettingsKeys {

    const val SETTINGS = "gugu.settings.v1"
}

private fun jstr(s: String) = JsonPrimitive(s)


private val DEFAULT_DANMAKU_RENDER: JsonObject = buildJsonObject {
    put("enabled", true)
    put("opacity", 0.85)
    put("fontScale", 1)
    put("speed", 1)
    put("area", 0.6)
    put("maxOnScreen", 0)
    put("modes", buildJsonObject { put("scroll", true); put("top", true); put("bottom", true) })
    put("blockWords", buildJsonArray { })
    put("offsetMs", 0)
    put("perfTier", "auto")
    put("fpsCap", "auto")
}

private fun strings(vararg s: String): JsonArray = JsonArray(s.map(::jstr))


val DEFAULT_SETTINGS: JsonObject = buildJsonObject {
    put("playback", buildJsonObject {
        put("engine", "auto")
        put("externalPlayerId", JsonNull)
        put("maxBitrateMbps", 0)
        put("audioLangs", strings("zh", "chi", "zho", "ja", "jpn"))
        put("subtitleLangs", strings("zh-Hans", "zh", "chi", "zho", "zh-Hant"))
        put("subtitleMode", "smart")
        put("autoPlayNext", true)
        put("skipMarkers", "button")
        put("seekStepSec", 10)
        put("defaultRate", 1)
    })
    put("accelerator", buildJsonObject {
        put("enabled", true)
        put("preferStrmTarget", true)
        put("threads", 8)
        put("chunkKiB", 4096)
        put("readAheadMiB", 128)
        put("cdnUserAgent", "")
        put("cdnReferer", "")
    })
    put("danmaku", buildJsonObject {
        put("autoMatch", true)
        put("sourcePriority", strings("bilibili", "tencent", "iqiyi", "youku", "mgtv"))
        put("render", DEFAULT_DANMAKU_RENDER)
    })

    put("ui", buildJsonObject { put("backdrop", "wash") })
    put("home", buildJsonObject {
        put("sections", strings("resume", "libraries", "nextup", "latestMovies", "latestSeries", "latest", "random", "favorites"))
        put("hidden", buildJsonArray { })
    })
}


private val MIXED_KEYS = setOf("fpsCap")

private fun JsonElement.isNumber(): Boolean = this is JsonPrimitive && this !is JsonNull && !isString && content != "true" && content != "false"
private fun JsonElement.isBoolean(): Boolean = this is JsonPrimitive && this !is JsonNull && !isString && (content == "true" || content == "false")
private fun JsonElement.isStringValue(): Boolean = this is JsonPrimitive && this !is JsonNull && isString
private fun JsonElement.finiteNumber(): Boolean = isNumber() && (this as JsonPrimitive).content.toDoubleOrNull()?.isFinite() == true






fun mergeSettings(base: JsonElement, saved: JsonElement?, key: String? = null): JsonElement {
    if (base is JsonArray) {
        if (saved !is JsonArray) return base

        return JsonArray(saved.filter { it.isStringValue() })
    }
    if (base is JsonObject) {
        if (saved !is JsonObject) return base
        val out = LinkedHashMap<String, JsonElement>(base)
        for ((k, v) in saved) out[k] = if (k in out) mergeSettings(out.getValue(k), v, k) else v
        return JsonObject(out)
    }

    if (key != null && key in MIXED_KEYS) return if (saved != null && (saved.isStringValue() || saved.finiteNumber())) saved else base
    if (base is JsonNull) return if (saved != null && (saved is JsonNull || saved.isStringValue() || saved.isNumber() || saved.isBoolean())) saved else base
    if (base.isNumber()) return if (saved != null && saved.finiteNumber()) saved else base
    if (base.isBoolean()) return if (saved != null && saved.isBoolean()) saved else base
    return if (saved != null && saved.isStringValue()) saved else base
}

private fun clamp(v: Double, lo: Double, hi: Double): Double = min(hi, max(lo, v))


private fun jsRound(v: Double): Double = floor(v + 0.5)


internal fun jsNumber(d: Double): JsonPrimitive = if (d == floor(d) && abs(d) < 1e15) JsonPrimitive(d.toLong()) else JsonPrimitive(d)

private fun JsonObject.number(key: String): Double = (this[key] as JsonPrimitive).content.toDouble()
private fun JsonObject.obj(key: String): JsonObject = this[key] as JsonObject
private fun JsonObject.with(vararg kv: Pair<String, JsonElement>): JsonObject = JsonObject(LinkedHashMap(this).also { m -> kv.forEach { (k, v) -> m[k] = v } })


fun sanitizeSettings(s: JsonObject): JsonObject {
    val a = s.obj("accelerator")
    val p = s.obj("playback")
    val danmaku = s.obj("danmaku")
    val d = danmaku.obj("render")
    return s.with(
        "accelerator" to a.with(
            "threads" to jsNumber(jsRound(clamp(a.number("threads"), 1.0, 32.0))),
            "chunkKiB" to jsNumber(jsRound(clamp(a.number("chunkKiB"), 256.0, 65536.0))),
            "readAheadMiB" to jsNumber(jsRound(clamp(a.number("readAheadMiB"), 8.0, 2048.0))),
        ),
        "playback" to p.with(
            "maxBitrateMbps" to jsNumber(max(0.0, p.number("maxBitrateMbps"))),
            "seekStepSec" to jsNumber(clamp(p.number("seekStepSec"), 1.0, 600.0)),
            "defaultRate" to jsNumber(clamp(p.number("defaultRate"), 0.25, 4.0)),
        ),
        "danmaku" to danmaku.with(
            "render" to d.with(
                "opacity" to jsNumber(clamp(d.number("opacity"), 0.0, 1.0)),
                "fontScale" to jsNumber(clamp(d.number("fontScale"), 0.3, 4.0)),
                "speed" to jsNumber(clamp(d.number("speed"), 0.2, 4.0)),

                "area" to jsNumber(clamp(d.number("area"), 0.05, 1.0)),
            ),
        ),
    )
}






private fun pinUiMode(s: JsonObject): JsonObject {
    val ui = s["ui"] as? JsonObject ?: return s
    val m = ui["uiMode"]
    if (m is JsonPrimitive && m.isString && m.content == "auto") return s
    return s.with("ui" to ui.with("uiMode" to jstr("auto")))
}


fun loadSettings(raw: String?): JsonObject {
    return try {
        if (raw.isNullOrEmpty()) return pinUiMode(DEFAULT_SETTINGS)
        val parsed = Json.parseToJsonElement(raw)
        pinUiMode(sanitizeSettings(mergeSettings(DEFAULT_SETTINGS, parsed) as JsonObject))
    } catch (_: Exception) {
        pinUiMode(DEFAULT_SETTINGS)
    }
}


fun patchSettings(state: JsonObject, section: String, value: JsonObject): JsonObject {
    val cur = state[section]
    val next = if (cur is JsonObject) JsonObject(LinkedHashMap(cur).also { it.putAll(value) }) else value
    return state.with(section to next)
}


internal fun JsonElement?.asBoolean(): Boolean? = if (this != null && isBoolean()) (this as JsonPrimitive).content == "true" else null


internal fun JsonElement?.asNumber(): Double? = if (this != null && isNumber()) (this as JsonPrimitive).content.toDoubleOrNull() else null


internal fun JsonElement?.asString(): String? = if (this != null && isStringValue()) (this as JsonPrimitive).content else null
