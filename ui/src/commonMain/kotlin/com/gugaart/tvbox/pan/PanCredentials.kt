package com.gugaart.tvbox.pan

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 凭据的序列化（对界面不透明）。存的是一段 JSON：
 * - 夸克 / UC：`{"k":"quark"|"uc","cookie":"…"}`；
 * - 阿里：`{"k":"ali","rt":refresh token,"at":access token,"exp":过期毫秒,"uid":…,"nick":…,"drive":默认盘,"res":资源库}`。
 * 也接受手填的原始值：夸克 / UC 一整段 Cookie，阿里一个 refresh token。
 */
internal object PanCredentials {
    fun cookie(kind: PanKind, credentials: String): String? {
        val t = credentials.trim()
        if (t.isEmpty()) return null
        if (t.startsWith("{")) {
            val o = parseJsonObject(t) ?: return null
            if (o.str("k") != kindKey(kind)) return null
            return o.str("cookie")?.takeIf { it.isNotBlank() }
        }
        // 原始 Cookie：至少一个 name=value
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
        // 原始 refresh token（32 位十六进制居多；不限死格式，只拒绝明显不是的）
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
