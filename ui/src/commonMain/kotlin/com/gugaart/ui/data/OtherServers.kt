package com.gugaart.ui.data

import androidx.compose.runtime.Immutable
import com.gugaart.ui.servers.PingState
import com.gugaart.ui.servers.ServerEntry
import com.gugugaga.app.AppGraph
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.session.SessionManager
import com.gugugaga.core.ConnectOptions
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.NO_RETRY
import com.gugugaga.core.StoredAccount
import com.gugugaga.core.StoredServer
import com.gugugaga.core.Transport
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.clientFromStored
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.platformHttpClient
import kotlinx.coroutines.flow.StateFlow
import kotlin.concurrent.Volatile


















@Immutable
data class OtherServer(val serverId: String, val name: String, val userId: String)


enum class OtherServerHealth {

    Unknown,


    Online,


    Offline,


    NeedsLogin,
}


interface OtherServerPool {




    suspend fun participants(): List<OtherServer>





    suspend fun client(serverId: String): EmbyClient?





    fun clientNow(serverId: String): EmbyClient?


    fun latencyMs(serverId: String): Int?


    fun report(serverId: String, ms: Int?)


    val health: StateFlow<Map<String, OtherServerHealth>>


    fun sweep(): Int
}


const val OTHER_CLIENT_IDLE_MS: Long = 5 * 60_000L









class OtherServerClients(
    private val session: SessionManager,
    private val local: LocalStore,
    private val transport: Transport? = null,
    private val clock: () -> Long = ::currentTimeMillis,
    idleMs: Long = OTHER_CLIENT_IDLE_MS,
    private val latency: (serverId: String) -> Int? = { null },
) : OtherServerPool {
    private val state = OtherPoolState(clock, idleMs)
    private val lazyTransport: Transport by lazy { transport ?: KtorTransport(platformHttpClient()) }


    @Volatile
    private var stored: Map<String, Pair<StoredServer, StoredAccount>> = emptyMap()


    @Volatile
    private var deadTokens: Map<String, String> = emptyMap()


    val built: Int get() = state.built

    override suspend fun participants(): List<OtherServer> {
        val saved = session.saved().servers
        val accounts = saved.mapNotNull { s -> accountOf(s)?.let { s to it } }
        stored = accounts.associate { (s, a) -> s.id to (s to a) }
        for ((s, a) in accounts) {
            val dead = deadTokens[s.id]
            if (dead != null && dead != a.accessToken) {
                deadTokens = deadTokens - s.id
                state.clearNeedsLogin(s.id)
            }
        }
        val entries = accounts.map { (s, a) ->
            ServerEntry(s.id, a.userId, s.name, s.remark, apiBaseOf(s.address), a.userName, isCurrent = false, lastUsedAt = null, ping = PingState.Unknown)
        }
        val prefs = OtherServersPrefs.parse(local.get(OtherServersSettings.KEY))

        return filterOtherServers(entries, session.session.value?.serverId, prefs).filterNot { Privacy.privateServer(it.serverId) }.map { OtherServer(it.serverId, it.name, it.userId) }
    }

    override suspend fun client(serverId: String): EmbyClient? {
        if (stored[serverId] == null) participants()
        return clientNow(serverId)
    }

    override fun clientNow(serverId: String): EmbyClient? {
        val (server, account) = stored[serverId] ?: return null
        return state.getOrBuild(serverId) {
            val opts = ConnectOptions(
                identity = session.identity,
                transport = lazyTransport,
                retry = NO_RETRY,
                onUnauthorized = {
                    deadTokens = deadTokens + (serverId to account.accessToken)
                    state.unauthorized(serverId)
                },
            )
            clientFromStored(server, account, opts)
        }
    }


    suspend fun addressChanged(serverId: String) {
        participants()
        state.drop(serverId)
    }

    override fun latencyMs(serverId: String): Int? = latency(serverId) ?: state.latencyMs(serverId)

    override fun report(serverId: String, ms: Int?) = state.report(serverId, ms)

    override val health: StateFlow<Map<String, OtherServerHealth>> get() = state.health

    override fun sweep(): Int = state.sweep()

    private fun accountOf(s: StoredServer): StoredAccount? =
        s.accounts.firstOrNull { it.userId == s.activeUserId } ?: s.accounts.firstOrNull()
}





object OtherServers {
    @Volatile
    private var graph: AppGraph? = null

    @Volatile
    private var pool: OtherServerPool? = null


    var override: OtherServerPool? = null


    internal fun existing(g: AppGraph): OtherServerClients? = pool?.takeIf { graph === g } as? OtherServerClients

    fun poolFor(g: AppGraph): OtherServerPool {
        override?.let { return it }
        pool?.takeIf { graph === g }?.let { return it }
        val p = OtherServerClients(g.session, g.deps.local, transport = g.deps.transport)
        graph = g
        pool = p
        return p
    }
}
