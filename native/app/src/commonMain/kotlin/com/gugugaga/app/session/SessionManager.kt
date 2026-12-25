package com.gugugaga.app.session

import com.gugugaga.app.platform.PlatformDeps
import com.gugugaga.app.platform.LocalKeyValueStore
import com.gugugaga.core.ActiveSelection
import com.gugugaga.core.AddressParts
import com.gugugaga.core.ClientInfo
import com.gugugaga.core.ConnectOptions
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.EmbyException
import com.gugugaga.core.KeyValueServerStore
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.LineStore
import com.gugugaga.core.MetaStore
import com.gugugaga.core.ServerAddress
import com.gugugaga.core.ServerProbeError
import com.gugugaga.core.ServerProbeResult
import com.gugugaga.core.ServerStore
import com.gugugaga.core.StoredAccount
import com.gugugaga.core.StoredLine
import com.gugugaga.core.StoredServer
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.assembleUrl
import com.gugugaga.core.clientFromStored
import com.gugugaga.core.describeEmbyError
import com.gugugaga.core.firstReachable
import com.gugugaga.core.linesAfterSignIn
import com.gugugaga.core.parseAddressInput
import com.gugugaga.core.platformHttpClient
import com.gugugaga.core.restoreClient
import com.gugugaga.core.signInAddresses
import com.gugugaga.core.testServer as coreTestServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.gugugaga.core.signIn as coreSignIn
import com.gugugaga.core.signOut as coreSignOut
import kotlin.concurrent.Volatile

enum class SessionStatus { Restoring, SignedOut, SignedIn }


class AppSession(
    val client: EmbyClient,
    val userId: String,
    val userName: String,

    val serverId: String,
    val serverName: String,
    val serverUrl: String,
    val primaryImageTag: String?,
) {

    fun avatarUrl(maxWidth: Int = 160): String? =
        primaryImageTag?.let { client.userImage(userId, it, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Avatar).copy(maxWidth = maxWidth)) }
}

data class SavedServers(val servers: List<StoredServer>, val active: ActiveSelection?)

data class SignInInput(

    val server: String,
    val username: String,
    val password: String,
    val remark: String? = null,
    val userAgent: String? = null,
    val headers: Map<String, String>? = null,

    val lines: List<StoredLine>? = null,

    val resolved: ServerAddress? = null,
) {
    override fun toString(): String = "SignInInput(server=$server, username=$username, password=***)"
}

data class TestExtras(val userAgent: String? = null, val headers: Map<String, String>? = null)

data class ServerPatch(
    val address: ServerAddress? = null,
    val lines: List<StoredLine>? = null,
    val remark: String? = null,
    val userAgent: String? = null,
    val headers: Map<String, String>? = null,
)


sealed interface SessionEvent {

    data object Expired : SessionEvent


    data class FailedOver(val remark: String, val url: String) : SessionEvent
}


fun lineCandidates(saved: ServerAddress, lines: List<StoredLine>, inUse: ServerAddress): List<StoredLine> {
    val now = inUse.baseUrl.trimEnd('/').lowercase()
    val main = StoredLine(com.gugugaga.core.addressFromBaseUrl(saved.baseUrl), "主地址")
    return (listOf(main) + lines)
        .filter { assembleUrl(it.address).isNotEmpty() && assembleUrl(it.address).trimEnd('/').lowercase() != now }
        .distinctBy { assembleUrl(it.address).trimEnd('/').lowercase() }
}


const val LINE_RECHECK_MS = 20_000L


fun isUnreachable(e: Throwable): Boolean =
    if (e is ServerProbeError) e.kind != EmbyException.Kind.Config else e is EmbyException && (e.kind == EmbyException.Kind.Network || e.kind == EmbyException.Kind.Timeout)


fun describeLoginError(e: Throwable): String {
    if (e is EmbyException) {
        if (e.kind == EmbyException.Kind.Unauthorized) return "用户名或密码错误"
        if (e.kind == EmbyException.Kind.Forbidden) return "该账号已被禁用或无权登录"
    }
    return describeEmbyError(e)
}






class SessionManager(private val deps: PlatformDeps, private val scope: CoroutineScope) {
    val identity: ClientInfo = deps.identity
    val store: ServerStore = KeyValueServerStore(deps.secure)
    val lines = LineStore(LocalKeyValueStore(deps.local))
    val meta = MetaStore(LocalKeyValueStore(deps.local))

    private val transport = deps.transport ?: KtorTransport(platformHttpClient())

    private val _status = MutableStateFlow(SessionStatus.Restoring)
    val status: StateFlow<SessionStatus> = _status.asStateFlow()
    private val _session = MutableStateFlow<AppSession?>(null)
    val session: StateFlow<AppSession?> = _session.asStateFlow()


    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    @Volatile
    private var current: EmbyClient? = null
    private var failoverJob: Job? = null

    private var inUse: Pair<StoredServer, StoredAccount>? = null
    private var lineJob: Job? = null
    private var lineCheckedAt: kotlin.time.TimeMark? = null






    fun reportUnreachable() {
        val client = current ?: return
        if (lineJob?.isActive == true || failoverJob?.isActive == true) return
        val last = lineCheckedAt
        if (last != null && last.elapsedNow().inWholeMilliseconds < LINE_RECHECK_MS) return
        lineCheckedAt = kotlin.time.TimeSource.Monotonic.markNow()
        lineJob = scope.launch { switchLine(client) }
    }

    private suspend fun switchLine(client: EmbyClient) {
        val (server, account) = inUse ?: return
        val saved = store.getServer(server.id) ?: return
        val candidates = lineCandidates(saved.address, lines.load(saved.id), server.address)
        if (candidates.isEmpty()) return
        if (verifySession(client, 4000) != SessionCheck.Unreachable || current !== client) return
        val c = connection()
        val hit = firstReachable(candidates) { url -> try { coreTestServer(url, ConnectOptions(identity, transport, probeTimeoutMs = 4000)) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
            ?: return
        if (current !== client) return
        val next = server.copy(address = hit.second.address)
        val nc = clientFromStored(next, account, c.opts)
        c.bind(nc)
        adopt(nc, next, account)
        _events.tryEmit(SessionEvent.FailedOver(hit.first.remark, assembleUrl(hit.first.address)))
    }

    private fun bump() = _revision.update { it + 1 }

    private class Connection(val opts: ConnectOptions, val bind: (EmbyClient) -> Unit)


    private fun connection(): Connection {
        var holder: EmbyClient? = null
        val opts = ConnectOptions(
            identity = identity,
            transport = transport,
            onUnauthorized = {
                val c = holder
                if (c != null && current === c) {
                    leave()
                    _events.tryEmit(SessionEvent.Expired)
                }
            },
        )
        return Connection(opts) { holder = it }
    }

    private fun adopt(client: EmbyClient, server: StoredServer, account: StoredAccount) {
        current = client
        inUse = server to account
        _session.value = AppSession(
            client = client,
            userId = account.userId,
            userName = account.userName,
            serverId = server.id,
            serverName = server.name,
            serverUrl = apiBaseOf(server.address),
            primaryImageTag = account.primaryImageTag,
        )
        _status.value = SessionStatus.SignedIn
        bump()
    }

    private fun leave() {
        current = null
        inUse = null
        failoverJob?.cancel()
        lineJob?.cancel()
        _session.value = null
        _status.value = SessionStatus.SignedOut
    }


    suspend fun saved(): SavedServers = SavedServers(store.listServers(), store.getActive())





    suspend fun restore() {
        try {
            val c = connection()
            val client = restoreClient(store, c.opts)
            if (client == null) {
                val mock = deps.debug.mockAccount
                if (mock != null) {
                    try {
                        val res = coreSignIn(mock.server, mock.username, mock.password, c.opts, store)
                        c.bind(res.client)
                        adopt(res.client, res.server, res.account)
                        return
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {

                    }
                }
                _status.value = SessionStatus.SignedOut
                return
            }
            val active = store.getActive()
            val server = active?.let { store.getServer(it.serverId) }
            val account = server?.accounts?.firstOrNull { it.userId == client.session?.userId }
            if (server == null || account == null) {
                _status.value = SessionStatus.SignedOut
                return
            }
            c.bind(client)
            adopt(client, server, account)

            failoverJob = scope.launch { failover(client, server, account) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _status.value = SessionStatus.SignedOut
        }
    }


    private suspend fun failover(client: EmbyClient, server: StoredServer, account: StoredAccount) {
        val backup = lines.load(server.id)
        if (backup.isEmpty()) return
        if (verifySession(client, 5000) != SessionCheck.Unreachable || current !== client) return
        val c = connection()
        val hit = firstReachable(backup) { url -> try { coreTestServer(url, ConnectOptions(identity, transport, probeTimeoutMs = 4000)) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
            ?: return
        if (current !== client) return
        val next = server.copy(address = hit.second.address)
        val nc = clientFromStored(next, account, c.opts)
        c.bind(nc)
        adopt(nc, next, account)
        _events.tryEmit(SessionEvent.FailedOver(hit.first.remark, assembleUrl(hit.first.address)))
    }

    enum class SessionCheck { Ok, Unauthorized, Unreachable }


    suspend fun verifySession(client: EmbyClient, timeoutMs: Long = 8000): SessionCheck {
        val r = withTimeoutOrNull(timeoutMs) {
            try {
                client.getCurrentUser()
                SessionCheck.Ok
            } catch (e: CancellationException) {
                throw e
            } catch (e: EmbyException) {
                if (e.kind == EmbyException.Kind.Unauthorized) SessionCheck.Unauthorized else SessionCheck.Unreachable
            } catch (_: Exception) {
                SessionCheck.Unreachable
            }
        }
        return r ?: SessionCheck.Unreachable
    }


    suspend fun testServer(input: String, extras: TestExtras? = null): ServerProbeResult {
        val c = connection()
        return coreTestServer(input, c.opts, extras?.userAgent, extras?.headers)
    }





    suspend fun signIn(input: SignInInput) {
        val c = connection()
        val mainParts = parseAddressInput(input.server)?.parts
        val plan = if (mainParts != null && !input.lines.isNullOrEmpty()) signInAddresses(mainParts, input.lines) else null
        val attempts: List<Pair<String, ServerAddress?>> = plan?.mapIndexed { i, a -> a.url to (if (i == 0) input.resolved else null) } ?: listOf(input.server to input.resolved)
        var res: com.gugugaga.core.SignInResult? = null
        var used = 0
        for ((i, attempt) in attempts.withIndex()) {
            val (url, addr) = attempt
            try {
                val hdr = input.headers?.takeIf { it.isNotEmpty() }
                res = if (addr != null) coreSignIn(addr, input.username, input.password, c.opts, store, input.remark, input.userAgent, hdr)
                else coreSignIn(url, input.username, input.password, c.opts, store, input.remark, input.userAgent, hdr)
                used = i
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (i == attempts.lastIndex || !isUnreachable(e)) throw e
            }
        }
        val r = res ?: throw EmbyException(EmbyException.Kind.Network, "无法连接到服务器")
        if (input.lines != null) lines.save(r.server.id, if (plan != null) linesAfterSignIn(plan, used) else emptyList())
        c.bind(r.client)
        adopt(r.client, r.server, r.account)
    }


    suspend fun switchAccount(serverId: String, userId: String) {
        val c = connection()
        val client = restoreClient(store, c.opts, serverId, userId) ?: throw EmbyException(EmbyException.Kind.Config, "未找到该账号，请重新登录")
        val server = store.getServer(serverId) ?: throw EmbyException(EmbyException.Kind.Config, "未找到该账号，请重新登录")
        val account = server.accounts.firstOrNull { it.userId == client.session?.userId } ?: throw EmbyException(EmbyException.Kind.Config, "未找到该账号，请重新登录")

        when (verifySession(client)) {
            SessionCheck.Unauthorized -> throw EmbyException(EmbyException.Kind.Unauthorized, "Saved token was rejected")
            SessionCheck.Unreachable -> throw EmbyException(EmbyException.Kind.Network, "无法连接到该服务器")
            SessionCheck.Ok -> Unit
        }
        c.bind(client)
        adopt(client, server, account)
    }


    suspend fun signOut() {
        val cur = _session.value
        leave()
        if (cur == null) return
        try {
            coreSignOut(cur.client, store, cur.serverId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
        bump()
    }


    suspend fun forgetAccount(serverId: String, userId: String) {
        val cur = _session.value
        if (cur?.serverId == serverId && cur.userId == userId) return signOut()
        val server = store.getServer(serverId)
        val account = server?.accounts?.firstOrNull { it.userId == userId }
        if (server != null && account != null) {
            try {
                clientFromStored(server, account, connection().opts).logout()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
        store.removeAccount(serverId, userId)
        bump()
    }


    suspend fun forgetServer(serverId: String) {
        if (_session.value?.serverId == serverId) leave()
        val server = store.getServer(serverId)
        if (server != null) {
            val opts = connection().opts
            server.accounts.map { a ->
                scope.async {
                    try {
                        clientFromStored(server, a, opts).logout()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {

                    }
                }
            }.forEach { it.await() }
        }
        store.removeServer(serverId)
        lines.remove(serverId)
        bump()
    }


    suspend fun updateServer(serverId: String, patch: ServerPatch) {
        val server = store.getServer(serverId) ?: throw EmbyException(EmbyException.Kind.Config, "未找到该服务器")
        var next = server
        patch.remark?.let { next = next.copy(remark = it.trim().ifEmpty { null }) }
        patch.userAgent?.let { next = next.copy(userAgent = it.trim().ifEmpty { null }) }
        patch.address?.let { next = next.copy(address = it) }
        patch.lines?.let { lines.save(serverId, it) }
        patch.headers?.let { next = next.copy(headers = it.takeIf { h -> h.isNotEmpty() }) }
        store.saveServer(next)
        bump()
    }
}
