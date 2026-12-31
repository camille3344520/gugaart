package com.gugaart.ui.servers

import com.gugugaga.app.session.SessionManager
import com.gugugaga.core.AuthState
import com.gugugaga.core.ClientInfo
import com.gugugaga.core.EmbyException
import com.gugugaga.core.ServerAddress
import com.gugugaga.core.StoredAccount
import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import com.gugugaga.core.TransportResponse
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.buildEmbyHeaders
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.newStoredServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put






class QuickCode(val code: String, val secret: String) {
    override fun toString(): String = "QuickCode(***)"
}


class QuickLogin(val userId: String, val userName: String, val token: String, val serverId: String?) {
    override fun toString(): String = "QuickLogin(user=$userName, token=***)"
}


const val QUICK_POLL_MS = 3_000L


const val QUICK_WAIT_MS = 5 * 60_000L

enum class QuickWait { Approved, Gone, TimedOut }





suspend fun awaitQuickApproval(everyMs: Long = QUICK_POLL_MS, timeoutMs: Long = QUICK_WAIT_MS, ask: suspend () -> Boolean?): QuickWait {
    var waited = 0L
    while (waited < timeoutMs) {
        delay(everyMs)
        waited += everyMs
        val r = try {
            ask()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (r == null) return QuickWait.Gone
        if (r) return QuickWait.Approved
    }
    return QuickWait.TimedOut
}

class QuickConnectClient(private val transport: Transport, private val identity: ClientInfo, address: ServerAddress) {
    private val base = apiBaseOf(address).trimEnd('/')

    private suspend fun send(method: String, path: String, body: String? = null): TransportResponse {
        val headers = buildEmbyHeaders(identity, AuthState()) + ("Accept" to "application/json") +
            if (body != null) mapOf("Content-Type" to "application/json") else emptyMap()
        return transport.execute(TransportRequest(base + path, method, headers, body, 10_000))
    }

    private fun obj(text: String): JsonObject? = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }


    suspend fun enabled(): Boolean = try {
        val r = send("GET", "/QuickConnect/Enabled")
        r.status == 200 && r.text.trim() == "true"
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }


    suspend fun initiate(): QuickCode? {
        var r = send("POST", "/QuickConnect/Initiate", "")
        if (r.status == 404 || r.status == 405) r = send("GET", "/QuickConnect/Initiate")
        if (r.status != 200) return null
        val o = obj(r.text) ?: return null
        return QuickCode(o.text("Code") ?: return null, o.text("Secret") ?: return null)
    }


    suspend fun approved(secret: String): Boolean? {
        val r = send("GET", "/QuickConnect/Connect?secret=" + percentEncode(secret))
        if (r.status == 404) return null
        if (r.status != 200) return false
        return (obj(r.text)?.get("Authenticated") as? JsonPrimitive)?.booleanOrNull == true
    }

    suspend fun authenticate(secret: String): QuickLogin {
        val r = send("POST", "/Users/AuthenticateWithQuickConnect", buildJsonObject { put("Secret", secret) }.toString())
        val o = if (r.status == 200) obj(r.text) else null
        val user = o?.get("User") as? JsonObject
        val token = o?.text("AccessToken")
        val id = user?.text("Id")
        if (token == null || id == null) throw EmbyException(EmbyException.Kind.Client, "快速连接登录失败（HTTP ${r.status}）")
        return QuickLogin(id, user.text("Name") ?: id, token, o.text("ServerId"))
    }
}





suspend fun enterWithQuickLogin(session: SessionManager, address: ServerAddress, name: String, login: QuickLogin) {
    val saved = session.store.listServers()
    val existing = saved.firstOrNull { login.serverId != null && (it.serverId == login.serverId || it.id == login.serverId) }
    val active = session.store.getActive()
    val server = existing?.copy(address = address) ?: newStoredServer(address, name, login.serverId)
    session.store.saveServer(server)
    session.store.upsertAccount(server.id, StoredAccount(login.userId, login.userName, login.token, null, currentTimeMillis()), makeActive = true)
    try {
        session.switchAccount(server.id, login.userId)
    } catch (e: Exception) {
        withContext(NonCancellable) {
            if (existing == null) session.forgetServer(server.id) else session.store.saveServer(existing)
            session.store.setActive(active)
        }
        throw e
    }
    com.gugaart.ui.screens.login.keepFormerAddress(session, saved)
}
