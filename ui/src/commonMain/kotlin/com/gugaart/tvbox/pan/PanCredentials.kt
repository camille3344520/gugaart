package com.gugaart.tvbox.pan

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put







internal object PanCredentials {
    fun cookie(kind: PanKind, credentials: String): String? {
        val t = credentials.trim()
        if (t.isEmpty()) return null
        if (t.startsWith("{")) {
            val o = parseJsonObject(t) ?: return null
            if (o.str("k") != kindKey(kind)) return null
            return o.str("cookie")?.takeIf { it.isNotBlank() }
        }

        return t.takeIf { PanCookies.parse(it).isNotEmpty() }
    }

    fun encodeCookie(kind: PanKind, cookie: String): String = buildJsonObject {
        put("k", kindKey(kind))
        put("cookie", cookie)
    }.toString()

    fun ali(credentials: String): AliCredentials? {
        val t = credentials.trim()
        if (t.isEmpty()) return null
        if (t.startsWith("{")) {
            val o = parseJsonObject(t) ?: return null
            if (o.str("k") != "ali") return null
            val rt = o.str("rt")?.takeIf { it.isNotBlank() } ?: return null
            return AliCredentials(
                refreshToken = rt,
                accessToken = o.str("at").orEmpty(),
                expiresAtMs = o.long("exp") ?: 0L,
                userId = o.str("uid").orEmpty(),
                nickname = o.str("nick").orEmpty(),
                defaultDriveId = o.str("drive").orEmpty(),
                resourceDriveId = o.str("res").orEmpty(),
            )
        }

        if (t.any { it.isWhitespace() || it == '=' || it == ';' }) return null
        return AliCredentials(refreshToken = t)
    }

    fun encodeAli(c: AliCredentials): String = buildJsonObject {
        put("k", "ali")
        put("rt", c.refreshToken)
        if (c.accessToken.isNotEmpty()) {
            put("at", c.accessToken)
            put("exp", c.expiresAtMs)
        }
        if (c.userId.isNotEmpty()) put("uid", c.userId)
        if (c.nickname.isNotEmpty()) put("nick", c.nickname)
        if (c.defaultDriveId.isNotEmpty()) put("drive", c.defaultDriveId)
        if (c.resourceDriveId.isNotEmpty()) put("res", c.resourceDriveId)
    }.toString()

    private fun kindKey(kind: PanKind): String = when (kind) {
        PanKind.Quark -> "quark"
        PanKind.UC -> "uc"
        PanKind.Ali -> "ali"
    }
}

internal data class AliCredentials(
    val refreshToken: String,
    val accessToken: String = "",
    val expiresAtMs: Long = 0L,
    val userId: String = "",
    val nickname: String = "",
    val defaultDriveId: String = "",
    val resourceDriveId: String = "",
) {
    override fun toString(): String = "AliCredentials(uid=$userId, nick=$nickname, drive=$defaultDriveId, res=$resourceDriveId, tokens=<redacted>)"
}
