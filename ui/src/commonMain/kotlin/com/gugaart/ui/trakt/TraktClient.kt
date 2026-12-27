package com.gugaart.ui.trakt

import com.gugaart.ui.data.GugaPrefs
import com.gugugaga.core.KeyValueStore
import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import com.gugugaga.core.TransportResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put










const val TRAKT_API = "https://api.trakt.tv"


const val TRAKT_USER_AGENT = "gugaart (+https://github.com/camille3344520/gugaart)"






data class TraktApp(val clientId: String, val clientSecret: String = "") {
    val configured: Boolean get() = clientId.isNotBlank()
}


private fun kotlinx.serialization.json.JsonObjectBuilder.putSecret(app: TraktApp) {
    if (app.clientSecret.isNotBlank()) put("client_secret", app.clientSecret)
}


data class TraktTokens(val access: String, val refresh: String, val expiresAtMs: Long, val user: String?) {
    fun needsRefresh(nowMs: Long): Boolean = nowMs > expiresAtMs - 7L * 86_400_000L

    fun encode(): String = buildJsonObject {
        put("access", access)
        put("refresh", refresh)
        put("expiresAt", expiresAtMs)
        if (user != null) put("user", user)
    }.toString()

    override fun toString(): String = "TraktTokens(user=$user, expiresAt=$expiresAtMs)"

    companion object {
        const val KEY = "gugaart.trakt.v1"

        fun parse(raw: String?): TraktTokens? {
            val o = GugaPrefs.parseObject(raw) ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
            val access = s("access")?.takeIf { it.isNotEmpty() } ?: return null
            return TraktTokens(access, s("refresh").orEmpty(), (o["expiresAt"] as? JsonPrimitive)?.longOrNull ?: 0L, s("user"))
        }

        suspend fun load(secure: KeyValueStore): TraktTokens? = parse(secure.get(KEY))
        suspend fun save(secure: KeyValueStore, t: TraktTokens?) = if (t == null) secure.remove(KEY) else secure.set(KEY, t.encode())
    }
}


data class TraktDeviceCode(val deviceCode: String, val userCode: String, val verificationUrl: String, val expiresInSec: Int, val intervalSec: Int)


sealed interface TraktPoll {
    data class Done(val tokens: TraktTokens) : TraktPoll
    data object Pending : TraktPoll
    data object SlowDown : TraktPoll

    data class Failed(val reason: String) : TraktPoll
}


fun parseTraktTokens(o: JsonObject, user: String?, nowMs: Long): TraktTokens? {
    fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
    val access = s("access_token") ?: return null
    val created = (o["created_at"] as? JsonPrimitive)?.longOrNull?.times(1000) ?: nowMs
    val expiresIn = (o["expires_in"] as? JsonPrimitive)?.longOrNull ?: 7_776_000L
    return TraktTokens(access, s("refresh_token").orEmpty(), created + expiresIn * 1000, user)
}


fun traktPollOf(status: Int): TraktPoll? = when (status) {
    400 -> TraktPoll.Pending
    429 -> TraktPoll.SlowDown
    404 -> TraktPoll.Failed("验证码无效")
    409 -> TraktPoll.Failed("验证码已使用")
    410 -> TraktPoll.Failed("验证码已过期")
    418 -> TraktPoll.Failed("授权已被拒绝")
    else -> null
}


class TraktClient(private val transport: Transport, private val app: TraktApp) {
    private fun headers(token: String? = null): Map<String, String> = buildMap {
        put("Content-Type", "application/json")
        put("trakt-api-version", "2")
        put("trakt-api-key", app.clientId)

        put("User-Agent", TRAKT_USER_AGENT)
        if (token != null) put("Authorization", "Bearer $token")
    }

    private suspend fun post(path: String, body: JsonObject, token: String? = null): TransportResponse =
        transport.execute(TransportRequest(TRAKT_API + path, "POST", headers(token), body.toString(), 20_000))

    private suspend fun get(path: String, token: String): TransportResponse =
        transport.execute(TransportRequest(TRAKT_API + path, "GET", headers(token), null, 30_000))

    private fun obj(r: TransportResponse): JsonObject? = try {
        Json.parseToJsonElement(r.text) as? JsonObject
    } catch (_: Exception) {
        null
    }

    private fun arr(r: TransportResponse): JsonArray = try {
        Json.parseToJsonElement(r.text) as? JsonArray ?: JsonArray(emptyList())
    } catch (_: Exception) {
        JsonArray(emptyList())
    }


    suspend fun deviceCode(): TraktDeviceCode? {
        val r = post("/oauth/device/code", buildJsonObject { put("client_id", app.clientId) })
        if (r.status !in 200..299) return null
        val o = obj(r) ?: return null
        fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
        return TraktDeviceCode(
            deviceCode = s("device_code") ?: return null,
            userCode = s("user_code") ?: return null,
            verificationUrl = s("verification_url") ?: "https://trakt.tv/activate",
            expiresInSec = (o["expires_in"] as? JsonPrimitive)?.intOrNull ?: 600,
            intervalSec = (o["interval"] as? JsonPrimitive)?.intOrNull ?: 5,
        )
    }


    suspend fun poll(code: TraktDeviceCode, nowMs: Long): TraktPoll {
        val r = post("/oauth/device/token", buildJsonObject {
            put("code", code.deviceCode)
            put("client_id", app.clientId)
            putSecret(app)
        })
        if (r.status in 200..299) {
            val t = obj(r)?.let { parseTraktTokens(it, null, nowMs) } ?: return TraktPoll.Failed("无法解析 Trakt 的响应")
            return TraktPoll.Done(t.copy(user = username(t.access)))
        }
        return traktPollOf(r.status) ?: TraktPoll.Failed("Trakt 返回 HTTP ${r.status}")
    }


    suspend fun refresh(t: TraktTokens, nowMs: Long): TraktTokens? {
        if (t.refresh.isEmpty()) return null
        val r = post("/oauth/token", buildJsonObject {
            put("refresh_token", t.refresh)
            put("client_id", app.clientId)
            putSecret(app)
            put("redirect_uri", "urn:ietf:wg:oauth:2.0:oob")
            put("grant_type", "refresh_token")
        })
        if (r.status !in 200..299) return null
        return obj(r)?.let { parseTraktTokens(it, t.user, nowMs) }
    }


    suspend fun revoke(t: TraktTokens) {
        try {
            post("/oauth/revoke", buildJsonObject {
                put("token", t.access)
                put("client_id", app.clientId)
                putSecret(app)
            })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private suspend fun username(token: String): String? = try {
        val r = get("/users/settings", token)
        ((obj(r)?.get("user") as? JsonObject)?.get("username") as? JsonPrimitive)?.contentOrNull
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }


    suspend fun scrobble(token: String, action: String, body: JsonObject): Int = post("/scrobble/$action", body, token).status


    suspend fun watched(token: String, kind: String): JsonArray? = get("/sync/watched/$kind", token).let { if (it.status == UNAUTHORIZED) null else arr(it) }


    suspend fun history(token: String, body: JsonObject, remove: Boolean): Int = post(if (remove) "/sync/history/remove" else "/sync/history", body, token).status


    suspend fun watchlistShows(token: String): JsonArray? = get("/sync/watchlist/shows", token).let { if (it.status == UNAUTHORIZED) null else arr(it) }


    suspend fun watchlist(token: String, body: JsonObject, remove: Boolean): Int = post(if (remove) "/sync/watchlist/remove" else "/sync/watchlist", body, token).status


    suspend fun calendar(token: String, startDate: String, days: Int): JsonArray? = get("/calendars/my/shows/$startDate/$days", token).let { if (it.status == UNAUTHORIZED) null else arr(it) }

    companion object {
        const val UNAUTHORIZED = 401
    }
}


fun traktIds(ids: JsonElement?): Map<String, String> {
    val o = ids as? JsonObject ?: return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (k in listOf("tmdb", "imdb", "tvdb")) {
        val v = (o[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() && it != "null" } ?: continue
        out[k] = v
    }
    return out
}
