package com.gugaart.ui.player

import com.gugaart.ui.data.OtherServers
import com.gugaart.ui.data.PlaySource
import com.gugaart.ui.data.SourceKind
import com.gugaart.ui.subtitle.SubtitleAwareClient
import com.gugugaga.app.AppGraph
import com.gugugaga.app.player.EmbyPlayerClient
import com.gugugaga.app.player.Notice
import com.gugugaga.app.player.NoticeTone
import com.gugugaga.app.player.PlayRequest
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.core.EmbyClient












data class RemoteSource(
    val serverId: String,
    val serverName: String,
    val itemId: String,
    val homeItemId: String,
    val client: EmbyClient,
)


data class RemoteHandoff(
    val homeItemId: String,
    val serverId: String,
    val serverName: String,
    val itemId: String,
    val mediaSourceId: String?,
    val startMs: Long? = null,
)

object RemotePlay {
    private var pending: RemoteHandoff? = null


    internal var lastTried: String? = null


    fun handOff(h: RemoteHandoff) {
        pending = h
    }


    internal fun take(homeItemId: String): RemoteHandoff? = pending?.takeIf { it.homeItemId == homeItemId }.also { if (it != null) pending = null }


    internal fun playerClientOf(c: EmbyClient, serverId: String): PlayerClient = SubtitleAwareClient(HandMarksClient(JellyfinPlayerClient(EmbyPlayerClient(c), c), serverId))





    fun choose(play: PlaySession, graph: AppGraph, s: PlaySource): Boolean {
        val at = play.controller.clock.value.positionMs.toLong().coerceAtLeast(0L)
        if (s.kind == SourceKind.OtherServer) {
            lastTried = s.serverId
            val c = OtherServers.poolFor(graph).clientNow(s.serverId)
            if (c == null) {
                play.post(Notice(NoticeTone.Warning, "切换到「${s.serverName}」失败", "需重新登录，或无法连接"))
                return true
            }
            val pc = playerClientOf(c, s.serverId)
            play.register(pc, RemoteSource(s.serverId, s.serverName, s.itemId, play.homeItemId, c))
            play.controller.switchServer(pc, PlayRequest(s.itemId, s.mediaSource.id.takeIf { it.isNotEmpty() }, startMs = at), why = "切换到「${s.serverName}」")
            return true
        }
        if (play.remote != null) {
            play.controller.switchServer(play.homeClient, PlayRequest(s.itemId, s.mediaSource.id.takeIf { it.isNotEmpty() }, startMs = at), why = "切回原服务器")
            return true
        }
        return false
    }
}
