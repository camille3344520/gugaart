package com.gugugaga.app.player

import com.gugugaga.app.net.normalizeProxyMode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull













const val STRM_SETTINGS_SECTION = "accelerator"






const val ACCEL_CONNECTIONS_KEY = "connections"


val ACCEL_CONNECTION_CHOICES: List<Int> = listOf(2, 4, 8, 16)


const val ACCEL_DEFAULT_CONNECTIONS = 4


const val ACCEL_CDN_PICK_KEY = "cdnPick"


const val STRM_PROXY_MODE_KEY = "strmProxyMode"


class StrmSettings(private val a: JsonObject) {

    val preferStrmTarget: Boolean get() = a.bool("preferStrmTarget") != false


    val cdnUserAgent: String get() = a.str("cdnUserAgent") ?: ""


    val cdnReferer: String get() = a.str("cdnReferer") ?: ""





    val multiConnection: Boolean get() = a.bool("enabled") != false





    val cdnPick: Boolean get() = a.bool(ACCEL_CDN_PICK_KEY) != false


    val connections: Int get() = normalizeConnections((a[ACCEL_CONNECTIONS_KEY] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull())


    val strmProxyMode: String get() = normalizeProxyMode(a.str(STRM_PROXY_MODE_KEY))

    companion object {
        fun of(settings: JsonObject): StrmSettings = StrmSettings((settings[STRM_SETTINGS_SECTION] as? JsonObject) ?: JsonObject(emptyMap()))
    }
}


fun normalizeConnections(v: Double?): Int {
    if (v == null || !v.isFinite()) return ACCEL_DEFAULT_CONNECTIONS
    return ACCEL_CONNECTION_CHOICES.minByOrNull { kotlin.math.abs(it - v) } ?: ACCEL_DEFAULT_CONNECTIONS
}

private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
private fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull






fun strmCdnHeaders(required: Map<String, String>?, s: StrmSettings): Map<String, String> {
    val cdn = LinkedHashMap(required ?: emptyMap())
    s.cdnUserAgent.trim().takeIf { it.isNotEmpty() }?.let { cdn["User-Agent"] = it }
    s.cdnReferer.trim().takeIf { it.isNotEmpty() }?.let { cdn["Referer"] = it }
    return cdn
}
