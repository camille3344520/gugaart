package com.gugaart.ui.lock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.ui.components.AppTip
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.OtherServers
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.data.RemoteRef
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.friendlyError
import com.gugaart.ui.data.getItemShared
import com.gugaart.ui.data.sameKeys
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch


const val PIN_LOST = "无法读取应用锁密码，请在设置中重设"


object PrivateCopy {
    const val HIDE = "设为私密"
    const val SHOW = "取消私密"
    const val ASK = "设为私密的范围"
    const val HERE = "仅此服务器"
    const val EVERYWHERE = "所有服务器上的同一影片"
    const val HIDDEN = "已设为私密"
    const val SHOWN = "已取消私密"


    const val HIDDEN_SOURCE = "已设为私密，锁定后不在列表中显示"
    const val SHOW_HIDDEN = "显示私密内容"
    const val ENTER_PIN = "输入密码"
    const val SOURCE_NOTE = "当前使用的服务器或订阅已设为私密"
    const val OTHERS = "切换到其他"
    const val NEEDS_LOGIN = "该服务器需要重新登录"
    const val OFFLINE = "无法连接服务器"


    const val HIDDEN_SET = "已设为私密，合集中的影片仍会显示"
}





@Stable
class PrivateMenu internal constructor(
    private val g: AppGraph,
    private val client: EmbyClient,

    private val server: String?,
    private val id: String,
    private val name: String,
    private val type: Kind,

    private val lockOn: () -> Boolean,
    val on: Boolean,
) {

    var asking: Set<String>? by mutableStateOf(null)
        private set
    private var busy = false

    val label: String get() = if (on) PrivateCopy.SHOW else PrivateCopy.HIDE


    fun press(close: () -> Unit) {
        if (busy) return

        if (on && !PrivateGate.open) {
            close()
            return
        }
        busy = true
        g.scope.launch {
            try {
                if (on) {
                    Privacy.show(client, id, keys())
                    close()
                    AppTip.show("已取消私密")
                } else if (!lockOn()) {
                    PrivateGate.ask(false) { choose(close) }
                } else if (AppLock.pinSaved(g.deps.secure)) {
                    choose(close)
                } else {
                    close()
                    AppTip.show(PIN_LOST)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                close()
                AppTip.show(friendlyError(e))
            } finally {
                busy = false
            }
        }
    }

    private fun choose(close: () -> Unit) {
        g.scope.launch {

            val same = try {
                keys()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptySet()
            }
            if (same.isEmpty()) hide(false, close) else asking = same
        }
    }

    fun hide(everywhere: Boolean, close: () -> Unit) {
        val same = asking.orEmpty()
        asking = null
        close()

        leave()
        Privacy.hide(client, id, if (everywhere) same else emptySet())
        com.gugaart.ui.screens.search.SearchMemory.forget(g.deps.local, listOf(name))
        AppTip.show(if (type == Kind.BoxSet) PrivateCopy.HIDDEN_SET else PrivateCopy.HIDDEN)
    }


    private fun leave() {
        while (true) {
            val r = g.nav.route as? Route.Item ?: return
            val plain = RemoteRef.plain(r.id)
            if (RemoteRef.parse(r.id)?.serverId != server) return
            if (plain != id && (server != null || g.queries.cachedItem(plain)?.seriesId != id)) return
            if (!g.nav.pop()) {
                g.nav.reset(Route.Home)
                return
            }
        }
    }

    fun back() {
        asking = null
    }

    private suspend fun keys(): Set<String> =
        if (type == Kind.BoxSet) emptySet() else client.getItemShared(id).let { sameKeys(it.type == "Series", it.providerIds) }
}


@Composable
fun rememberPrivateMenu(t: Title): PrivateMenu? {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val store = rememberGugaStore()
    val id = when (t.kind) {
        Kind.Movie, Kind.Series, Kind.BoxSet -> t.id
        Kind.Episode, Kind.Season -> t.seriesId ?: return null
        else -> return null
    }
    if (TvBoxRef.isTvBox(t.id) || Privacy.unreadable) return null
    val ref = RemoteRef.parse(t.id)
    val client = if (ref != null) OtherServers.poolFor(g).clientNow(ref.serverId) else session?.client
    if (client == null) return null
    val plain = RemoteRef.plain(id)
    val on = Privacy.hides(client, plain) == true
    if (on && !Privacy.single(client, plain)) return null
    return remember(t.id, client, on) { PrivateMenu(g, client, ref?.serverId, plain, t.seriesName?.takeIf { t.kind == Kind.Episode || t.kind == Kind.Season } ?: t.name, t.kind, { store.prefs.value.appLock }, on) }
}
