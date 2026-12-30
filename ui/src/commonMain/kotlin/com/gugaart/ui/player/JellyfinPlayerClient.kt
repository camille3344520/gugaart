package com.gugaart.ui.player

import com.gugaart.ui.servers.isJellyfin
import com.gugaart.ui.servers.itemWithSegments
import com.gugaart.ui.servers.jellyfinAddress
import com.gugaart.ui.servers.jellyfinStreamHeaders
import com.gugaart.ui.servers.withoutEmbyToken
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.core.ResolvedPlayback





class JellyfinPlayerClient(private val inner: PlayerClient, private val emby: EmbyClient) : PlayerClient by inner {
    override suspend fun getItem(itemId: String): BaseItemDto = emby.itemWithSegments(itemId) { inner.getItem(itemId) }

    override suspend fun preparePlayback(prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback = emby.jellyfinPlayable(inner.preparePlayback(prefs, caps))

    override fun resolveUnprobedStrm(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? =
        inner.resolveUnprobedStrm(item, prefs, caps)?.let(emby::jellyfinPlayable)

    override fun resolveStrmFromRecord(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? =
        inner.resolveStrmFromRecord(item, prefs, caps)?.let(emby::jellyfinPlayable)

    override fun streamHeaders(): Map<String, String> = if (emby.isJellyfin) emby.jellyfinStreamHeaders() else inner.streamHeaders()
}


fun EmbyClient.jellyfinPlayable(r: ResolvedPlayback): ResolvedPlayback = if (isJellyfin) jellyfinPlayable(r, address.baseUrl, accessToken) else r




internal fun jellyfinPlayable(r: ResolvedPlayback, base: String, token: String?): ResolvedPlayback {
    fun at(url: String) = jellyfinAddress(url, base, token)
    return r.copy(
        url = at(r.url),
        headers = r.headers.withoutEmbyToken(),
        candidates = r.candidates.map { if (it.kind == "emby") it.copy(url = at(it.url), headers = it.headers.withoutEmbyToken()) else it },
        externalSubtitles = r.externalSubtitles.map { it.copy(url = at(it.url)) },
        subtitleDelivery = r.subtitleDelivery.url?.let { r.subtitleDelivery.copy(url = at(it)) } ?: r.subtitleDelivery,
    )
}
