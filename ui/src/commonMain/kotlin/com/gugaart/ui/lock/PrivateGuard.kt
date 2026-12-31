package com.gugaart.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.data.OtherServers
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.data.PrivateUnreadable
import com.gugaart.ui.data.RemoteBrowse
import com.gugaart.ui.data.RemoteRef
import com.gugaart.ui.data.SKELETON_DELAY_MS
import com.gugaart.ui.data.friendlyError
import com.gugaart.ui.desktop.DesktopContextMenu
import com.gugaart.ui.download.DownloadSheet
import com.gugaart.ui.download.Downloads
import com.gugaart.ui.player.PrivatePlay
import com.gugaart.ui.screens.PhoneItemMenu
import com.gugaart.ui.screens.detail.DetailShell
import com.gugaart.ui.screens.detail.StillsOverlay
import com.gugaart.ui.subtitle.SubtitleSearchBoard
import com.gugaart.ui.tv.TvLongPressMenu
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tvbox.TvBoxHub
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugaart.ui.idle.LocalIdleClock
import com.gugugaga.core.EmbyClient
import com.gugugaga.ds.theme.UiMode
import kotlin.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay








@Composable
fun PrivateGuard(id: String, player: Boolean = false, library: Boolean = false, content: @Composable () -> Unit) {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val ref = remember(id) { RemoteRef.parse(id) }

    val whole = if (TvBoxRef.isTvBox(id)) TvBoxHub.active?.let { Privacy.privateSub(it.id) } == true
    else (ref?.serverId ?: session?.serverId)?.let { Privacy.privateServer(it) } == true
    val on = whole || Privacy.any && !TvBoxRef.isTvBox(id)
    val pool = if (ref != null && on) OtherServers.poolFor(g) else null

    val remote by produceState<Pair<EmbyClient?, Boolean>>(pool?.clientNow(ref!!.serverId) to false, ref, pool) {
        if (pool != null && ref != null && value.first == null) value = RemoteBrowse.resolve(pool, ref.serverId) to true
    }
    val client = if (ref != null) remote.first else session?.client
    val plain = ref?.itemId ?: id
    val stamp = Privacy.stamp()
    var tries by remember(id) { mutableIntStateOf(0) }
    var secret by remember(id, client, stamp, whole) {
        mutableStateOf(if (!on) false else if (whole) true else if (library) Privacy.hidesLibrary(client, plain) else Privacy.hides(client, plain, if (ref == null) g.queries.cachedItem(plain)?.seriesId else null))
    }
    var error by remember(id, client, stamp) { mutableStateOf<String?>(null) }
    if (on && secret == null) LaunchedEffect(id, client, remote.second, stamp, tries) {
        if (client == null) {
            if (ref != null && remote.second) error = "无法连接服务器"
            return@LaunchedEffect
        }
        error = null
        try {
            secret = Privacy.settle(client, plain)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {

            val kept = session?.let { Downloads.privateFlag(it.serverId, it.userId, plain) }
            if (kept != null && e !is PrivateUnreadable) secret = kept else error = friendlyError(e)
        }
    }

    val seen = remember(id, client) { intArrayOf(-1) }
    val held = on && secret == null && seen[0] >= 0 && Privacy.lightSince(seen[0])
    if (!on || secret == false) seen[0] = Privacy.turn() else if (secret == true) seen[0] = -1
    val allowed = !on || secret == false || held || secret == true && (PrivateGate.open || player && PrivateGate.lingering)

    val admitted = remember(if (player) Unit else id) { booleanArrayOf(false) }
    if (allowed) admitted[0] = true
    if (allowed || player && admitted[0]) content()
    if (allowed) return
    if (!player || !admitted[0]) Box(Modifier.fillMaxSize().background(Guga.colors.paper).testTag("private-shut"), contentAlignment = Alignment.Center) {

        val asking = secret == null && !player
        var slow by remember { mutableStateOf(false) }
        if (asking) LaunchedEffect(Unit) {
            delay(SKELETON_DELAY_MS)
            slow = true
        }
        val body: @Composable () -> Unit = { error?.let { ErrorView(it, onRetry = { tries++ }) } ?: if (asking && slow) LoadingView() else Unit }
        if (asking && Guga.uiMode == UiMode.Phone) DetailShell("", { g.nav.backOrHome() }, body) else body()
    }
    if (secret == true) AskPin(top = { r -> r is Route.Item && r.id == id || r is Route.Library && r.id == id || r is Route.Play && r.id == id })
}


@Composable
fun PrivateDoor(content: @Composable () -> Unit) {
    if (PrivateGate.open || !Privacy.any) content()
    else {
        Box(Modifier.fillMaxSize().background(Guga.colors.paper).testTag("private-shut"))
        AskPin(top = { r -> r == Route.History(PRIVATE_TAB) })
    }
}


const val PRIVATE_TAB = "private"


@Composable
private fun AskPin(top: (Route) -> Boolean) {
    val g = LocalGraph.current
    val prefs by rememberGugaStore().prefs.collectAsState()
    val here = top(g.nav.route)
    val busy = AppLock.task != null || prefs.appLock && !AppLock.started
    LaunchedEffect(here, busy, PrivateGate.open) {
        if (here && !busy && !PrivateGate.open) PrivateGate.ask(prefs.appLock, otherwise = { g.nav.reset(Route.Home) })
    }
}


internal fun closeOverlays() {
    PhoneItemMenu.close()
    TvLongPressMenu.close()
    DesktopContextMenu.close()
    StillsOverlay.close()
    DownloadSheet.ask = null
    if (SubtitleSearchBoard.play == null) SubtitleSearchBoard.close()
}




@Composable
fun PrivateCover() {
    val g = LocalGraph.current
    val covered = PrivateGate.open && if (g.nav.route is Route.Play) PrivateGate.veiled && PrivatePlay.playing() else PrivateGate.away || PrivateGate.veiled
    if (!covered) return
    Box(Modifier.fillMaxSize().background(Guga.colors.paper).testTag("private-cover"))
}


@Composable
fun PrivateRoot(mode: UiMode) {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()

    PrivateGate.grace = if (mode == UiMode.Desktop) PrivateGate.DESK_GRACE else Duration.ZERO

    val account = session?.let { "${it.serverId}/${it.userId}" }
    val last = remember { arrayOf(account) }
    LaunchedEffect(account) {
        if (last[0] != account && !PrivateSource.inUse(session?.serverId)) PrivateGate.close()
        last[0] = account
    }
    PrivateGate.Watch(LocalIdleClock.current)
    PrivateResetSheet.Host()
    PrivateCover()
}
