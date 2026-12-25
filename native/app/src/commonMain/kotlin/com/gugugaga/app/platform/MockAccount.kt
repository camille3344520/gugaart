package com.gugugaga.app.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive







data class MockAccount(val server: String, val username: String, val password: String) {
    override fun toString(): String = "MockAccount(server=$server, username=$username, password=***)"
}

fun parseMockAccount(raw: String?): MockAccount? {
    if (raw.isNullOrEmpty()) return null
    val value = try {
        Json.parseToJsonElement(raw)
    } catch (_: Exception) {
        return null
    }
    val o = value as? JsonObject ?: return null
    fun str(k: String): String = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim() ?: ""
    val server = str("server")
    val username = str("username")
    if (server.isEmpty() || username.isEmpty()) return null
    val pw = (o["password"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: ""
    return MockAccount(server, username, pw)
}
