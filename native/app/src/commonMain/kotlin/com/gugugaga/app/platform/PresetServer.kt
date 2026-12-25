package com.gugugaga.app.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive










data class PresetServer(

    val server: String,

    val username: String = "",
) {

    override fun toString(): String = "PresetServer(server=$server, username=$username)"
}


fun parsePresetServer(raw: String?): PresetServer? {
    if (raw.isNullOrEmpty()) return null
    val o = try {
        Json.parseToJsonElement(raw) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return null
    fun str(k: String): String = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim() ?: ""

    val s = PresetServer(str("server"), str("user").ifEmpty { str("username") })
    return if (s.server.isEmpty()) null else s
}
