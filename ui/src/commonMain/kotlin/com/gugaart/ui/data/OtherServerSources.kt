package com.gugaart.ui.data

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
















enum class ServerSearchState {

    Searching,


    Found,


    NotFound,


    Offline,


    TimedOut,


    NeedsLogin,
}


@Immutable
data class OtherServerProgress(
    val server: OtherServer,
    val state: ServerSearchState,
    val latencyMs: Int? = null,
    val found: Int = 0,
)





@Immutable
data class SourceSearch(
    val sources: List<PlaySource>,
    val servers: List<OtherServerProgress> = emptyList(),
    val done: Boolean = true,
)


sealed interface SourceTarget {

    data class Movie(
        val providerIds: Map<String, String?>,
        val name: String,
        val originalTitle: String? = null,
        val year: Int? = null,
    ) : SourceTarget


    data class Episode(
        val seriesProviderIds: Map<String, String?>,
        val seriesName: String,
        val seriesYear: Int? = null,
        val season: Int,
        val episode: Int,
    ) : SourceTarget
}


const val OTHER_SEARCH_TIMEOUT_MS: Long = 3_000L


data class ServerOutcome(val state: ServerSearchState, val sources: List<PlaySource> = emptyList(), val latencyMs: Int? = null)








fun streamSourceSearch(
    local: suspend () -> List<PlaySource>,
    servers: List<OtherServer>,
    precheck: (OtherServer) -> ServerOutcome? = { null },
    find: suspend (OtherServer) -> ServerOutcome,
): Flow<SourceSearch> = channelFlow {
    val progress = servers.map { s ->
        precheck(s)?.let { OtherServerProgress(s, it.state, it.latencyMs, 0) } ?: OtherServerProgress(s, ServerSearchState.Searching)
    }.toMutableList()
    val pending = servers.indices.filter { progress[it].state == ServerSearchState.Searching }
    val results = Channel<Pair<Int, ServerOutcome>>(Channel.UNLIMITED)
    for (i in pending) launch {
        val out = try {
            find(servers[i])
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ServerOutcome(ServerSearchState.Offline)
        }
        results.send(i to out)
    }
    val acc = try {
        local()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }.toMutableList()
    var left = pending.size
    send(SourceSearch(acc.toList(), progress.toList(), done = left == 0))
    while (left > 0) {
        val (i, out) = results.receive()
        left--
        progress[i] = OtherServerProgress(servers[i], out.state, out.latencyMs, out.sources.size)
        acc += out.sources
        send(SourceSearch(acc.toList(), progress.toList(), done = left == 0))
    }
}
