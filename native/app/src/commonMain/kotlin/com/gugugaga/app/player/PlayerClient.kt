package com.gugugaga.app.player

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.core.PlaybackReporter
import com.gugugaga.core.PlaybackState
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.UserItemDataDto
import kotlinx.coroutines.CoroutineScope





interface PlayerClient {

    suspend fun getItem(itemId: String): BaseItemDto


    suspend fun preparePlayback(prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback





    fun resolveUnprobedStrm(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? = null






    fun resolveStrmFromRecord(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? = null


    fun createReporter(scope: CoroutineScope, resolved: ResolvedPlayback, getState: () -> PlaybackState): PlaybackReporting


    suspend fun stopTranscoding(playSessionId: String)


    suspend fun getEpisodes(seriesId: String): List<BaseItemDto>


    suspend fun setFavorite(itemId: String, favorite: Boolean): UserItemDataDto


    fun streamHeaders(): Map<String, String>





    val retriesRemoteTranscode: Boolean get() = false
}


interface PlaybackReporting {
    suspend fun start()
    suspend fun pause()
    suspend fun resume()
    suspend fun stop(failed: Boolean, positionMs: Long?)
}

class EmbyPlayerClient(private val c: EmbyClient) : PlayerClient {
    override suspend fun getItem(itemId: String): BaseItemDto = c.getItem(itemId)

    override suspend fun preparePlayback(prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback = c.preparePlayback(prefs, caps = caps).resolved

    override fun resolveUnprobedStrm(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? = c.resolveUnprobedStrm(item, prefs, caps)

    override fun resolveStrmFromRecord(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? = c.resolveStrmFromRecord(item, prefs, caps)

    override fun createReporter(scope: CoroutineScope, resolved: ResolvedPlayback, getState: () -> PlaybackState): PlaybackReporting {
        val r: PlaybackReporter = c.createReporter(scope, resolved, getState)
        return object : PlaybackReporting {
            override suspend fun start() = r.start()
            override suspend fun pause() = r.pause()
            override suspend fun resume() = r.resume()
            override suspend fun stop(failed: Boolean, positionMs: Long?) = r.stop(failed, positionMs)
        }
    }

    override suspend fun stopTranscoding(playSessionId: String) = c.stopTranscoding(playSessionId)

    override suspend fun getEpisodes(seriesId: String): List<BaseItemDto> = c.getEpisodes(seriesId, isMissing = false, limit = 2000).items

    override suspend fun setFavorite(itemId: String, favorite: Boolean): UserItemDataDto = c.setFavorite(itemId, favorite)

    override fun streamHeaders(): Map<String, String> = c.streamHeaders()


    override val retriesRemoteTranscode: Boolean get() = true
}
