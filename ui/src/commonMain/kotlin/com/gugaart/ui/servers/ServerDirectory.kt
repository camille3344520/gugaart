package com.gugaart.ui.servers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.session.SavedServers
import com.gugugaga.app.session.ServerPatch
import com.gugugaga.app.session.SessionManager
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyException
import com.gugugaga.core.EmbyHttp
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.NO_RETRY
import com.gugugaga.core.PublicSystemInfo
import com.gugugaga.core.PublicInfoCache
import com.gugugaga.core.StoredServer
import com.gugugaga.core.Transport
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.buildEmbyHeaders
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.identityForServer
import com.gugugaga.core.joinUrl
import com.gugugaga.core.platformHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.concurrent.Volatile
import kotlin.time.TimeSource












class ServerDirectory(
    private val session: SessionManager,
    private val local: LocalStore,
    private val scope: CoroutineScope,
    private val transport: Transport? = null,
    private val clock: () -> Long = ::currentTimeMillis,
    private val pingTimeoutMs: Long = 2000,
) : ServerSwitcher {
    private val recent = ServerRecentStore(local)
    private var recentMap: Map<String, Long> = recent.load()
    private val pings = MutableStateFlow<Map<String, PingState>>(emptyMap())

    @Volatile
    private var snapshot: SavedServers? = null

    @Volatile
    private var pinging = false

    private val _entries = MutableStateFlow<List<ServerEntry>>(emptyList())
    override val entries: StateFlow<List<ServerEntry>> = _entries.asStateFlow()
    private val lazyTransport: Transport by lazy { transport ?: KtorTransport(platformHttpClient()) }

    init {

        scope.launch { session.revision.collect { reload() } }
        scope.launch { session.session.collect { publish() } }
    }

    override fun refreshPings() {

        if (pinging) return
        pinging = true
        scope.launch {
            try {
                val saved = readSaved() ?: return@launch
                snapshot = saved
                if (saved.servers.isEmpty()) return@launch
                pings.update { m -> m + saved.servers.associate { it.id to PingState.Checking } }
                publish()
                coroutineScope {
                    saved.servers.map { s ->
                        async {
                            val r = pingOne(s)
                            pings.update { it + (s.id to r) }
                            publish()
                        }
                    }.awaitAll()
                }
            } finally {
                pinging = false
            }
        }
    }

    override fun search(query: String): List<ServerEntry> = ServerSearch.match(entries.value, query)

    override suspend fun switchTo(serverId: String, userId: String): SwitchResult {
        val e = entries.value.firstOrNull { it.serverId == serverId && it.userId == userId }

        val backups = session.lines.load(serverId).isNotEmpty()
        if (e != null && e.ping == PingState.Offline && !backups) return SwitchResult.Offline
        return try {
            if (backups) moveToReachableLine(session, lazyTransport, serverId)
            session.switchAccount(serverId, userId)
            recent.record(serverId, userId, clock())
            recentMap = recent.load()
            reload()
            SwitchResult.Ok
        } catch (e: CancellationException) {
            throw e
        } catch (e: EmbyException) {
            when (e.kind) {
                EmbyException.Kind.Unauthorized -> SwitchResult.NeedsLogin
                EmbyException.Kind.Network, EmbyException.Kind.Timeout -> SwitchResult.Offline
                else -> SwitchResult.Failed(com.gugaart.ui.data.serverProblem(e))
            }
        } catch (e: Exception) {
            SwitchResult.Failed(e.message ?: "切换失败")
        }
    }

    override suspend fun rename(serverId: String, note: String?) {

        session.updateServer(serverId, ServerPatch(remark = note ?: ""))
        reload()
    }

    override suspend fun remove(serverId: String) {
        session.forgetServer(serverId)
        recent.forgetServer(serverId)
        recentMap = recent.load()
        pings.update { it - serverId }
        reload()
    }

    private suspend fun reload() {
        snapshot = readSaved() ?: return
        publish()
    }


    private suspend fun readSaved(): SavedServers? = try {
        session.saved()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }


    private fun publish() {
        val s = snapshot ?: return
        val cur = session.session.value
        val list = s.servers.flatMap { srv ->
            srv.accounts.map { acc ->
                val isCurrent = if (cur != null) {
                    cur.serverId == srv.id && cur.userId == acc.userId
                } else {
                    val active = s.active
                    active != null && active.serverId == srv.id &&
                        (active.userId == acc.userId || (active.userId == null && srv.activeUserId == acc.userId))
                }
                val last = maxOf(acc.lastLoginAt, srv.lastUsedAt ?: 0L, recentMap[ServerRecentStore.key(srv.id, acc.userId)] ?: 0L)
                    .takeIf { it > 0 }
                ServerEntry(
                    serverId = srv.id,
                    userId = acc.userId,
                    name = srv.name,
                    note = srv.remark,
                    address = apiBaseOf(srv.address),
                    userName = acc.userName,
                    isCurrent = isCurrent,
                    lastUsedAt = last,
                    ping = pings.value[srv.id] ?: PingState.Unknown,
                )
            }
        }
        _entries.value = sortServerEntries(list)
    }


    private suspend fun pingOne(server: StoredServer): PingState {
        val apiBase = apiBaseOf(server.address)
        val url = joinUrl(apiBase, "/System/Info/Public")

        PublicInfoCache.get(url)?.let { return PingState.Online(PublicInfoCache.latencyOf(url) ?: 0) }
        val http = EmbyHttp(
            transport = lazyTransport,
            apiBase = apiBase,
            headers = { buildEmbyHeaders(identityForServer(session.identity, server)) },
            timeoutMs = pingTimeoutMs,
            retry = NO_RETRY,
        )
        val mark = TimeSource.Monotonic.markNow()
        return try {
            val info = http.get<PublicSystemInfo>("/System/Info/Public")
            val ms = mark.elapsedNow().inWholeMilliseconds.toInt().coerceAtLeast(0)
            PublicInfoCache.put(url, info, ms)
            PingState.Online(ms)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            PingState.Offline
        }
    }
}





internal class ServerRecentStore(private val local: LocalStore) {
    fun load(): Map<String, Long> {
        val raw = local.get(KEY) ?: return emptyMap()
        return try {
            Json.parseToJsonElement(raw).jsonObject.entries.mapNotNull { (k, v) ->
                v.jsonPrimitive.longOrNull?.let { k to it }
            }.toMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun record(serverId: String, userId: String, at: Long) {
        val next = load().toMutableMap()
        next[key(serverId, userId)] = at
        save(next)
    }

    fun forgetServer(serverId: String) {
        save(load().filterKeys { !it.startsWith("$serverId/") })
    }

    private fun save(map: Map<String, Long>) {
        local.set(KEY, buildJsonObject { map.forEach { (k, v) -> put(k, v) } }.toString())
    }

    companion object {
        const val KEY = "gugaart.serverRecent.v1"
        fun key(serverId: String, userId: String): String = "$serverId/$userId"
    }
}





@Composable
fun rememberServerSwitcher(): ServerSwitcher {
    val graph = LocalGraph.current
    return remember(graph) {
        ServerDirectory(graph.session, graph.deps.local, graph.scope, transport = graph.deps.transport)
    }
}
