package com.gugugaga.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime


@OptIn(ExperimentalTime::class)
fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()









data class ClientInfo(

    val client: String = DEFAULT_CLIENT_NAME,

    val device: String,

    val deviceId: String,

    val version: String,

    val userAgent: String? = null,

    val extraHeaders: Map<String, String> = emptyMap(),
) {
    override fun toString(): String =
        "ClientInfo(client=$client, device=$device, deviceId=$deviceId, version=$version, userAgent=$userAgent, extraHeaders=${extraHeaders.keys})"
}

typealias ClientIdentity = ClientInfo

const val DEFAULT_CLIENT_NAME = "GuguGaga"

data class AuthState(val userId: String? = null, val token: String? = null) {
    override fun toString(): String = "AuthState(userId=$userId, token=${if (token.isNullOrEmpty()) "none" else Redact.MASK})"
}





fun sanitizeHeaderValue(v: String): String {
    val sb = StringBuilder(v.length)
    var i = 0
    while (i < v.length) {
        val c = v[i]
        val n = if (c.isHighSurrogate() && i + 1 < v.length && v[i + 1].isLowSurrogate()) 2 else 1
        val cp = if (n == 2) ((c.code - 0xD800) shl 10) + (v[i + 1].code - 0xDC00) + 0x10000 else c.code
        when {
            cp == '"'.code -> sb.append('\'')
            cp < 0x20 || cp == 0x7f -> sb.append(' ')
            cp > 0xff -> sb.append(encodeURIComponent(v.substring(i, i + n)))
            else -> sb.append(v, i, i + n)
        }
        i += n
    }
    return jsTrim(sb.toString())
}






fun buildAuthorizationHeader(identity: ClientInfo, state: AuthState = AuthState()): String {
    val parts = ArrayList<String>()
    if (!state.userId.isNullOrEmpty()) parts.add("UserId=\"${sanitizeHeaderValue(state.userId)}\"")
    parts.add("Client=\"${sanitizeHeaderValue(identity.client)}\"")
    parts.add("Device=\"${sanitizeHeaderValue(identity.device)}\"")
    parts.add("DeviceId=\"${sanitizeHeaderValue(identity.deviceId)}\"")
    parts.add("Version=\"${sanitizeHeaderValue(identity.version)}\"")
    if (!state.token.isNullOrEmpty()) parts.add("Token=\"${sanitizeHeaderValue(state.token)}\"")
    return "Emby ${parts.joinToString(", ")}"
}


fun buildEmbyHeaders(identity: ClientInfo, state: AuthState = AuthState()): Map<String, String> {
    val h = LinkedHashMap<String, String>()
    h["X-Emby-Authorization"] = buildAuthorizationHeader(identity, state)
    if (!state.token.isNullOrEmpty()) h["X-Emby-Token"] = state.token
    if (!identity.userAgent.isNullOrEmpty()) h["User-Agent"] = identity.userAgent
    h.putAll(identity.extraHeaders)
    return h
}


object EmbyAuth {
    const val AUTH_HEADER = "X-Emby-Authorization"
    const val TOKEN_HEADER = "X-Emby-Token"

    fun sanitize(value: String): String = sanitizeHeaderValue(value)

    fun authorizationHeader(info: ClientInfo, userId: String? = null, token: String? = null): String =
        buildAuthorizationHeader(info, AuthState(userId, token))
}





data class EmbySession(
    val userId: String,
    val userName: String? = null,
    val accessToken: String,
    val serverId: String? = null,
    val primaryImageTag: String? = null,
) {
    override fun toString(): String = "EmbySession(userId=$userId, userName=$userName, serverId=$serverId, accessToken=${Redact.MASK})"
}

data class LoginResult(val session: EmbySession, val user: UserDto, val raw: AuthResult)






suspend fun authenticateByName(
    address: ServerAddress,
    identity: ClientInfo,
    username: String,
    password: String,
    transport: Transport,
    timeoutMs: Long? = null,
    logger: EmbyLogger? = null,
): LoginResult {
    val http = EmbyHttp(
        transport = transport,
        apiBase = apiBaseOf(address),
        headers = { buildEmbyHeaders(identity) },
        timeoutMs = timeoutMs ?: EmbyHttp.DEFAULT_TIMEOUT_MS,
        logger = logger,
    )

    val body = buildJsonObject {
        put("Username", username)
        put("Pw", password)
    }
    val res = http.post<AuthResult>("/Users/AuthenticateByName", RequestOptions(jsonBody = body))
    if (res.accessToken.isEmpty() || res.user.id.isEmpty()) {
        throw EmbyException(EmbyException.Kind.Parse, "Login response did not contain an access token")
    }
    val serverId = res.serverId ?: res.user.serverId ?: res.sessionInfo?.serverId
    val session = EmbySession(
        userId = res.user.id,
        userName = res.user.name,
        accessToken = res.accessToken,
        serverId = serverId,
        primaryImageTag = res.user.primaryImageTag,
    )
    return LoginResult(session, res.user, res)
}


suspend fun logout(
    address: ServerAddress,
    identity: ClientInfo,
    session: EmbySession,
    transport: Transport,
    timeoutMs: Long = 8000,
    strict: Boolean = false,
) {
    val http = EmbyHttp(
        transport = transport,
        apiBase = apiBaseOf(address),
        headers = { buildEmbyHeaders(identity, AuthState(session.userId, session.accessToken)) },
        timeoutMs = timeoutMs,
    )
    try {
        http.send("POST", "/Sessions/Logout")
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: EmbyException) {

        if (strict && e.kind != EmbyException.Kind.Unauthorized) throw e
    }
}






@Serializable
data class StoredAccount(
    val userId: String,
    val userName: String,
    val accessToken: String,
    val primaryImageTag: String? = null,
    val lastLoginAt: Long,
) {
    override fun toString(): String = "StoredAccount(userId=$userId, userName=$userName, accessToken=${Redact.MASK})"
}

@Serializable
data class StoredServer(

    val id: String,

    val serverId: String? = null,
    val name: String,
    val address: ServerAddress,

    val remark: String? = null,

    val userAgent: String? = null,

    val headers: Map<String, String>? = null,
    val accounts: List<StoredAccount> = emptyList(),
    val addedAt: Long = 0,
    val activeUserId: String? = null,
    val lastUsedAt: Long? = null,
) {
    override fun toString(): String =
        "StoredServer(id=$id, name=$name, address=${address.baseUrl}${address.apiPrefix}, accounts=${accounts.map { it.userName }}, headers=${headers?.keys})"
}

@Serializable
data class ActiveSelection(val serverId: String, val userId: String? = null)

data class StoreSnapshot(val servers: List<StoredServer> = emptyList(), val active: ActiveSelection? = null)





interface ServerStore {
    suspend fun listServers(): List<StoredServer>
    suspend fun getServer(id: String): StoredServer?


    suspend fun saveServer(server: StoredServer)
    suspend fun removeServer(id: String)
    suspend fun upsertAccount(serverId: String, account: StoredAccount, makeActive: Boolean = true)
    suspend fun removeAccount(serverId: String, userId: String)
    suspend fun getActive(): ActiveSelection?
    suspend fun setActive(selection: ActiveSelection?)
}


abstract class SnapshotServerStore(private val clock: () -> Long = ::currentTimeMillis) : ServerStore {
    protected abstract suspend fun load(): StoreSnapshot
    protected abstract suspend fun persist(s: StoreSnapshot)
    private val lock = Mutex()

    private suspend fun <T> mutate(fn: (StoreSnapshot) -> Pair<StoreSnapshot, T>): T = lock.withLock {
        val current = load()
        val (next, result) = fn(current)

        if (next != current) persist(next)
        result
    }

    override suspend fun listServers(): List<StoredServer> = lock.withLock { load().servers }
    override suspend fun getServer(id: String): StoredServer? = lock.withLock { load().servers.firstOrNull { it.id == id } }

    override suspend fun saveServer(server: StoredServer) {
        mutate { s ->
            val i = s.servers.indexOfFirst { it.id == server.id }
            val servers = if (i >= 0) s.servers.toMutableList().also { it[i] = server } else s.servers + server
            s.copy(servers = servers) to Unit
        }
    }

    override suspend fun removeServer(id: String) {
        mutate { s ->
            s.copy(servers = s.servers.filter { it.id != id }, active = if (s.active?.serverId == id) null else s.active) to Unit
        }
    }

    override suspend fun upsertAccount(serverId: String, account: StoredAccount, makeActive: Boolean) {
        mutate { s ->
            val i = s.servers.indexOfFirst { it.id == serverId }
            if (i < 0) throw EmbyException(EmbyException.Kind.Config, "Unknown server \"$serverId\"")
            val srv = s.servers[i]
            val ai = srv.accounts.indexOfFirst { it.userId == account.userId }
            val accounts = if (ai >= 0) srv.accounts.toMutableList().also { it[ai] = account } else srv.accounts + account
            var next = srv.copy(accounts = accounts)
            var active = s.active
            if (makeActive) {
                next = next.copy(activeUserId = account.userId, lastUsedAt = account.lastLoginAt)
                active = ActiveSelection(serverId, account.userId)
            }
            s.copy(servers = s.servers.toMutableList().also { it[i] = next }, active = active) to Unit
        }
    }

    override suspend fun removeAccount(serverId: String, userId: String) {
        mutate { s ->
            val i = s.servers.indexOfFirst { it.id == serverId }
            if (i < 0) return@mutate s to Unit
            val srv = s.servers[i]
            var next = srv.copy(accounts = srv.accounts.filter { it.userId != userId })
            if (srv.activeUserId == userId) next = next.copy(activeUserId = null)
            val active = if (s.active?.serverId == serverId && s.active.userId == userId) ActiveSelection(serverId) else s.active
            s.copy(servers = s.servers.toMutableList().also { it[i] = next }, active = active) to Unit
        }
    }

    override suspend fun getActive(): ActiveSelection? = lock.withLock { load().active }

    override suspend fun setActive(selection: ActiveSelection?) {
        mutate { s ->
            var servers = s.servers
            if (selection != null) {
                val i = servers.indexOfFirst { it.id == selection.serverId }
                if (i >= 0) {
                    val srv = servers[i]

                    val unchanged = s.active == selection && (selection.userId == null || srv.activeUserId == selection.userId)
                    if (!unchanged) {
                        var next = srv
                        if (selection.userId != null) next = next.copy(activeUserId = selection.userId)
                        next = next.copy(lastUsedAt = clock())
                        servers = servers.toMutableList().also { it[i] = next }
                    }
                }
            }
            s.copy(servers = servers, active = selection) to Unit
        }
    }
}

class MemoryServerStore(clock: () -> Long = ::currentTimeMillis) : SnapshotServerStore(clock) {
    private var snap = StoreSnapshot()
    override suspend fun load(): StoreSnapshot = snap
    override suspend fun persist(s: StoreSnapshot) {
        snap = s
    }
}






class KeyValueServerStore(
    private val kv: KeyValueStore,
    private val key: String = StorageKeys.SERVERS,
    clock: () -> Long = ::currentTimeMillis,
) : SnapshotServerStore(clock) {
    override suspend fun load(): StoreSnapshot = decodeStoreSnapshot(kv.get(key))
    override suspend fun persist(s: StoreSnapshot) {
        kv.set(key, encodeStoreSnapshot(s))
    }
}


fun decodeStoreSnapshot(raw: String?): StoreSnapshot {
    if (raw.isNullOrEmpty()) return StoreSnapshot()
    val root = try {
        EmbyJson.parseToJsonElement(raw)
    } catch (_: Exception) {
        return StoreSnapshot()
    }
    if (root !is JsonObject) return StoreSnapshot()
    val servers = (root["servers"] as? JsonArray)?.mapNotNull { el ->
        try {
            EmbyJson.decodeFromJsonElement(StoredServer.serializer(), el)
        } catch (_: Exception) {
            null
        }
    } ?: emptyList()
    val active = (root["active"] as? JsonObject)?.let {
        try {
            EmbyJson.decodeFromJsonElement(ActiveSelection.serializer(), it)
        } catch (_: Exception) {
            null
        }
    }
    return StoreSnapshot(servers, active)
}

fun encodeStoreSnapshot(s: StoreSnapshot): String = buildJsonObject {
    put("servers", JsonArray(s.servers.map { EmbyJson.encodeToJsonElement(StoredServer.serializer(), it) }))
    put("active", s.active?.let { EmbyJson.encodeToJsonElement(ActiveSelection.serializer(), it) } ?: JsonNull)
}.toString()


fun newStoredServer(
    address: ServerAddress,
    name: String,
    serverId: String? = null,
    remark: String? = null,
    userAgent: String? = null,
    headers: Map<String, String>? = null,
    now: Long = currentTimeMillis(),
): StoredServer = StoredServer(
    id = serverId ?: "srv-${now.toString(36)}-${randomBase36(6)}",
    serverId = serverId,
    name = name,
    address = address,
    remark = remark?.takeIf { it.isNotEmpty() },
    userAgent = userAgent?.takeIf { it.isNotEmpty() },
    headers = headers,
    accounts = emptyList(),
    addedAt = now,
)

private fun randomBase36(n: Int): String {
    val alphabet = "0123456789abcdefghijklmnopqrstuvwxyz"
    return buildString { repeat(n) { append(alphabet[Random.nextInt(alphabet.length)]) } }
}

fun accountFromSession(session: EmbySession, now: Long = currentTimeMillis()): StoredAccount = StoredAccount(
    userId = session.userId,
    userName = session.userName ?: session.userId,
    accessToken = session.accessToken,
    primaryImageTag = session.primaryImageTag,
    lastLoginAt = now,
)
