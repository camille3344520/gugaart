package com.gugugaga.app.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive












data class DefaultSecrets(

    val tmdbToken: String = "",

    val danmakuApiUrl: String = "",

    val tmdbBaseUrl: String = "",
) {

    override fun toString(): String =
        "DefaultSecrets(tmdbToken=${if (tmdbToken.isEmpty()) "" else "***"}, danmakuApiUrl=${if (danmakuApiUrl.isEmpty()) "" else "***"}, tmdbBaseUrl=${if (tmdbBaseUrl.isEmpty()) "" else "***"})"
}


fun parseDefaultSecrets(raw: String?): DefaultSecrets? {
    if (raw.isNullOrEmpty()) return null
    val o = try {
        Json.parseToJsonElement(raw) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return null
    fun str(k: String): String = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim() ?: ""
    val s = DefaultSecrets(str("tmdbToken"), str("danmakuApiUrl"), str("tmdbBaseUrl"))
    return if (s.tmdbToken.isEmpty() && s.danmakuApiUrl.isEmpty()) null else s
}
