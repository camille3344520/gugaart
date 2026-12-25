package com.gugaart.ui.data

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.OutlineTag
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.NavController
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.CancellationException













@Immutable
data class RemoteRef(val serverId: String, val itemId: String) {

    val routeId: String get() = encode(serverId, itemId)

    companion object {

        const val PREFIX = "srv~"

        fun encode(serverId: String, itemId: String): String = "$PREFIX$serverId~$itemId"


        fun parse(id: String?): RemoteRef? {
            if (id == null || !id.startsWith(PREFIX)) return null
            val rest = id.substring(PREFIX.length)
            val cut = rest.lastIndexOf('~')
            if (cut <= 0 || cut == rest.length - 1) return null
            return RemoteRef(rest.substring(0, cut), rest.substring(cut + 1))
        }


        fun plain(id: String): String = parse(id)?.itemId ?: id
    }
}


@Immutable
data class BrowseServer(val serverId: String, val name: String, val client: EmbyClient?, val failed: Boolean = false)


val LocalBrowseServer = staticCompositionLocalOf<BrowseServer?> { null }

object RemoteBrowse {

    private val names = HashMap<String, String>()

    fun rememberName(serverId: String, name: String) {
        if (name.isNotBlank()) names[serverId] = name
    }

    fun nameOf(serverId: String): String = names[serverId] ?: "别的服务器"


    fun activeOf(nav: NavController): RemoteRef? = when (val r = nav.routes().lastOrNull()) {
        is Route.Item -> RemoteRef.parse(r.id)
        is Route.Play -> RemoteRef.parse(r.id)
        else -> null
    }





    fun wrap(nav: NavController, id: String): String {
        if (RemoteRef.parse(id) != null) return id
        val active = activeOf(nav) ?: return id
        return RemoteRef.encode(active.serverId, id)
    }


    fun contentClient(g: AppGraph): EmbyClient? {
        val active = activeOf(g.nav) ?: return g.session.session.value?.client
        return OtherServers.poolFor(g).clientNow(active.serverId)
    }


    suspend fun resolve(pool: OtherServerPool, serverId: String): EmbyClient? = try {
        if (serverId !in names) pool.participants().forEach { rememberName(it.serverId, it.name) }
        pool.clientNow(serverId) ?: pool.client(serverId)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}




@Composable
fun RemoteBrowseHost(ref: RemoteRef, content: @Composable () -> Unit) {
    val g = LocalGraph.current
    val pool = OtherServers.poolFor(g)
    val server by produceState(BrowseServer(ref.serverId, RemoteBrowse.nameOf(ref.serverId), pool.clientNow(ref.serverId)), ref.serverId) {
        if (value.client == null) {
            val c = RemoteBrowse.resolve(pool, ref.serverId)
            value = BrowseServer(ref.serverId, RemoteBrowse.nameOf(ref.serverId), c, failed = c == null)
        }
    }
    CompositionLocalProvider(LocalBrowseServer provides server) {
        Box(Modifier.fillMaxSize()) {
            content()
            RemoteServerTag(server.name, Modifier.align(if (Guga.uiMode == UiMode.Tv) Alignment.TopCenter else Alignment.TopStart))
        }
    }
}





@Composable
fun RemoteServerTag(name: String, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val (size, line, pad) = when (Guga.uiMode) {
        UiMode.Tv -> Triple(22.sp, 2.dp, Modifier.padding(top = 34.dp))
        UiMode.Phone -> Triple(12.sp, 1.dp, Modifier.padding(start = Guga.dimens.margin + 44.dp, top = Guga.dimens.statusBar + 15.dp))
        else -> Triple(13.sp, 1.dp, Modifier.padding(start = Guga.dimens.margin, top = 116.dp))
    }
    Box(modifier.then(pad).background(colors.inkWell).testTag("remote-server-tag")) {
        OutlineTag(name, size, line, colors.ink)
    }
}





class RemoteOwnSources(private val inner: SourceRepository) : SourceRepository {
    override suspend fun sourcesFor(item: com.gugugaga.core.BaseItemDto): List<PlaySource> =
        inner.sourcesFor(item).map { it.copy(kind = SourceKind.OtherServer) }
}
