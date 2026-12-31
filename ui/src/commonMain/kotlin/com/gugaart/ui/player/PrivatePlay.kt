package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.gugaart.ui.cast.Cast
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.data.RemoteRef
import com.gugaart.ui.lock.AppLock
import com.gugaart.ui.lock.PrivateGate
import com.gugaart.ui.tvbox.TvBoxHub
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map


const val PRIVATE_VIDEO = "视频"





object PrivatePlay {
    private var play: PlaySession? = null
    private var home: () -> EmbyClient? = { null }

    internal fun bind(p: PlaySession, client: () -> EmbyClient?) {
        play = p
        home = client
    }


    internal fun unbind(p: PlaySession) {
        if (play === p) play = null
    }

    private fun client(): EmbyClient? = play?.remote?.client ?: home()

    fun covers(id: String, seriesId: String? = null): Boolean = Privacy.any &&
        if (TvBoxRef.isTvBox(id)) privateSub() else client()?.let { Privacy.privateServer(it) } == true || Privacy.hides(client(), RemoteRef.plain(id), seriesId) != false


    private fun privateSub(): Boolean = TvBoxHub.active?.let { Privacy.privateSub(it.id) } == true

    fun covers(snap: PlayerSnapshot): Boolean = covers(snap.itemId, snap.item?.takeIf { it.id == snap.itemId }?.seriesId)


    fun playing(): Boolean = play?.let { covers(it.controller.value) } == true


    suspend fun settled(id: String): Boolean = Privacy.any &&
        if (TvBoxRef.isTvBox(id)) privateSub() else client()?.let { Privacy.settledSecret(it, RemoteRef.plain(id)) } ?: true


    internal fun shut(scope: kotlinx.coroutines.CoroutineScope, p: PlaySession) {
        val s = p.controller.value
        if (!covers(s)) return
        if (Cast.active != null) Cast.stop(scope, p, resume = false)
        p.pause()
        AudioOnly.set(false)
        p.platform.pictureInPicture?.takeIf { it.active }?.let { runCatching { it.toggle() } }
    }
}


@Composable
fun RememberPrivatePlay(play: PlaySession) {
    val g = LocalGraph.current
    SideEffect { PrivatePlay.bind(play) { g.session.session.value?.client } }
    DisposableEffect(play) { onDispose { PrivatePlay.unbind(play) } }
    if (!Privacy.any) return
    val snap by play.controller.snapshot.collectAsState()
    val paused by remember(play) { play.controller.clock.map { it.paused }.distinctUntilChanged() }.collectAsState(true)
    val secret = PrivatePlay.covers(snap)
    val outside = AudioOnly.on || Cast.active != null || play.platform.pictureInPicture?.active == true
    val watching = secret && !outside && !paused && snap.phase == PlayPhase.Ready && AppLock.task == null
    SideEffect { PrivateGate.watching = watching }

    DisposableEffect(play) {
        val stop = { PrivatePlay.shut(g.scope, play) }
        PrivateGate.onShut = stop
        onDispose {
            if (PrivateGate.onShut === stop) PrivateGate.onShut = null
            PrivateGate.leftPlayer()
        }
    }

    val shut = !PrivateGate.open && !PrivateGate.lingering && !TvBoxRef.isTvBox(snap.itemId) &&
        Privacy.hides(play.remote?.client ?: g.session.session.value?.client, RemoteRef.plain(snap.itemId), snap.item?.takeIf { it.id == snap.itemId }?.seriesId) == true
    LaunchedEffect(shut, snap.phase) { if (shut && snap.phase == PlayPhase.Ready) play.pause() }
}
