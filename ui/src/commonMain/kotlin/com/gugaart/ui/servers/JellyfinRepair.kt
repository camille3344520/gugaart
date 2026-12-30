package com.gugaart.ui.servers

import androidx.compose.runtime.snapshotFlow
import com.gugaart.ui.data.OtherServers
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.session.ServerPatch
import com.gugugaga.core.ServerAddress
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.isAuthError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext


private const val AFTER_PLAY_MS = 1_000L


private const val SWITCH_WAIT_S = 10


internal fun repairedAddress(address: ServerAddress, roots: Set<String>): ServerAddress? =
    if (address.apiPrefix == EMBY_PREFIX && rootKey(apiBaseOf(address)) in roots) address.copy(apiPrefix = "") else null







suspend fun repairJellyfinAddresses(graph: AppGraph, again: List<Long> = listOf(30_000, 120_000)): Unit = withContext(Dispatchers.Default) {
    val hosts = (graph.deps.transport as? JellyfinTransport)?.hosts ?: return@withContext
    val session = graph.session
    val playing = snapshotFlow { graph.nav.routes().any { it is Route.Play } }

    val failed = HashSet<String>()
    combine(hosts.roots, session.revision, session.session, playing) { roots, _, _, open -> if (open) emptySet() else roots.filterTo(HashSet()) { it.endsWith(EMBY_PREFIX) } }
        .collectLatest { roots ->
            if (roots.isEmpty()) return@collectLatest
            delay(AFTER_PLAY_MS)
            try {
                for (s in session.saved().servers) {
                    val fixed = repairedAddress(s.address, roots) ?: continue
                    withContext(NonCancellable) {
                        session.updateServer(s.id, ServerPatch(address = fixed))
                        OtherServers.existing(graph)?.addressChanged(s.id)
                    }
                }
                val now = session.session.value ?: return@collectLatest
                val key = now.serverId + "|" + now.userId
                if (key in failed || repairedAddress(now.client.address, roots) == null) return@collectLatest
                for (pause in again + null) {

                    for (i in 0 until SWITCH_WAIT_S) {
                        val active = session.saved().active ?: break
                        if (active.serverId == now.serverId && (active.userId == null || active.userId == now.userId)) break
                        delay(1_000)
                    }
                    try {
                        session.switchAccount(now.serverId, now.userId)
                        break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (pause == null || isAuthError(e)) {
                            failed += key
                            break
                        }
                        delay(pause)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
}
