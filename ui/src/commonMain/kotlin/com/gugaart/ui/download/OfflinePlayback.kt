package com.gugaart.ui.download

import com.gugaart.ui.subtitle.LocalSubtitles
import com.gugaart.ui.subtitle.SubFormat
import com.gugaart.ui.subtitle.withLocalSubtitles
import com.gugugaga.app.player.PlaybackReporting
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.PlayMethod
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.PlaybackInfoResponse
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.core.PlaybackState
import com.gugugaga.core.ResolveContext
import com.gugugaga.core.ResolvedCandidate
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.UrlContext
import com.gugugaga.core.UserItemDataDto
import com.gugugaga.core.pickMediaSource
import com.gugugaga.core.resolvePlayback
import com.gugugaga.core.selectAudioStream
import com.gugugaga.core.selectSubtitleStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull









const val OFFLINE_SESSION_PREFIX = "gugaart-offline-"


private const val ONLINE_PROBE_MS = 4_000L


const val OFFLINE_HEARTBEAT_MS = 10_000L





fun offlineResolve(item: BaseItemDto, prefs: PlaybackPrefs, fileUrl: String, mediaSourceId: String?, sessionId: String): ResolvedPlayback {
    val src0 = pickMediaSource(item.mediaSources, mediaSourceId ?: prefs.mediaSourceId)
        ?: MediaSourceInfo(id = mediaSourceId ?: item.id, runTimeTicks = item.runTimeTicks, container = item.container)
    val source = src0.copy(
        protocol = "File",
        isRemote = false,
        supportsDirectPlay = true,
        supportsDirectStream = false,
        supportsTranscoding = false,
        transcodingUrl = null,
        directStreamUrl = null,
        requiredHttpHeaders = emptyMap(),
        mediaStreams = src0.mediaStreams
            .filter { !(it.type == "Subtitle" && it.isExternal == true) }
            .map { if (it.type == "Subtitle") it.copy(deliveryMethod = "Embed", deliveryUrl = null) else it },
    )
    val p = prefs.copy(mediaSourceId = source.id, forceTranscode = false, directOnly = false, preferStrmTarget = false)
    val r = resolvePlayback(
        PlaybackInfoResponse(mediaSources = listOf(source), playSessionId = sessionId),
        p,
        ResolveContext(UrlContext("http://offline.invalid")),
    )
    return r.copy(
        mode = PlaybackMode.Direct,
        playMethod = PlayMethod.DirectPlay,
        url = fileUrl,
        headers = emptyMap(),
        isRemote = false,
        remoteUrl = null,
        remoteHeaders = null,
        strmTarget = null,
        candidates = listOf(ResolvedCandidate("emby", fileUrl, emptyMap())),
        accelerate = false,
        isHls = false,
        externalSubtitles = emptyList(),
        transcodeReasons = emptyList(),
        synthesizedUrl = false,
    )
}




fun pickDownloadedSub(item: BaseItemDto, prefs: PlaybackPrefs, mediaSourceId: String?, subs: List<DownloadSub>): DownloadSub? {
    val src = pickMediaSource(item.mediaSources, mediaSourceId ?: prefs.mediaSourceId) ?: return null
    val audio = selectAudioStream(src, prefs.audioStreamIndex, prefs.preferredAudioLanguages)
    val chosen = selectSubtitleStream(src, prefs.subtitleStreamIndex, prefs.preferredSubtitleLanguages, prefs.subtitleMode, audio) ?: return null
    return subs.firstOrNull { it.index == chosen.index && it.ok }
}


private fun withDownloadedSubs(r: ResolvedPlayback, e: DownloadEntry, item: BaseItemDto, prefs: PlaybackPrefs): ResolvedPlayback {
    val pick = pickDownloadedSub(item, prefs, e.mediaSourceId, e.subs)
    var wanted: Int? = null
    val locals = e.subs.filter { it.ok }.mapNotNull { sub ->
        val text = Downloads.host?.storage?.readText(sub.file)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val have = LocalSubtitles.of(e.itemId).firstOrNull { it.label == sub.label && it.text == text }
        val local = have ?: LocalSubtitles.add(e.itemId, text, SubFormat.of(sub.format) ?: SubFormat.Srt, sub.label, sub.lang)
        if (sub.index == pick?.index) wanted = local.index
        local
    }
    return if (locals.isEmpty()) r else withLocalSubtitles(r, locals, LocalSubtitles::urlOf, wanted)
}


fun storedItemWithPosition(item: BaseItemDto, e: DownloadEntry): BaseItemDto {
    val pos = e.positionTicks ?: return item
    return item.copy(userData = (item.userData ?: UserItemDataDto()).copy(playbackPositionTicks = pos))
}





private class LocalReporter(
    private val scope: CoroutineScope,
    private val resolved: ResolvedPlayback,
    private val getState: () -> PlaybackState,
    private val serverId: String,
    private val userId: String,
) : PlaybackReporting {
    private val session = resolved.playSessionId ?: (OFFLINE_SESSION_PREFIX + resolved.itemId)
    private var heartbeat: Job? = null

    private fun record(stopped: Boolean, positionMs: Long?) {
        val s = runCatching { getState() }.getOrNull()
        val ms = positionMs ?: s?.positionMs ?: 0L
        Downloads.recordPosition(
            PendingReport(serverId, userId, resolved.itemId, resolved.mediaSource.id, ms.coerceAtLeast(0) * 10_000, s?.paused == true, stopped, session, Downloads.now()),
        )
    }

    override suspend fun start() {
        Downloads.log("本地播放开始：" + resolved.itemId)
        record(stopped = false, positionMs = null)
        heartbeat?.cancel()

        heartbeat = Downloads.background.launch {
            while (isActive) {
                delay(OFFLINE_HEARTBEAT_MS)
                record(stopped = false, positionMs = null)
            }
        }
    }

    override suspend fun pause() = record(stopped = false, positionMs = null)

    override suspend fun resume() = record(stopped = false, positionMs = null)

    override suspend fun stop(failed: Boolean, positionMs: Long?) {
        heartbeat?.cancel()
        heartbeat = null
        record(stopped = true, positionMs = positionMs)
    }
}




class DownloadedPlayerClient(
    private val inner: PlayerClient,
    private val serverId: String,
    private val userId: String,
) : PlayerClient by inner {
    private fun local(itemId: String): DownloadEntry? = Downloads.playable(serverId, userId, itemId)

    override suspend fun getItem(itemId: String): BaseItemDto {
        val e = local(itemId) ?: return inner.getItem(itemId)
        val stored = Downloads.storedItem(e)
        val online = try {
            withTimeoutOrNull(ONLINE_PROBE_MS) { inner.getItem(itemId) }
        } catch (x: CancellationException) {
            throw x
        } catch (_: Exception) {
            null
        }

        return when {
            online == null -> stored?.let { storedItemWithPosition(it, e) } ?: inner.getItem(itemId)
            Downloads.hasPending(itemId) -> storedItemWithPosition(online, e)
            else -> online
        }
    }

    override suspend fun preparePlayback(prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback {
        val e = local(prefs.itemId) ?: return inner.preparePlayback(prefs, caps)
        val item = Downloads.storedItem(e) ?: BaseItemDto(id = e.itemId, name = e.name)
        val resolved = offlineResolve(item, prefs, Downloads.fileUrlOf(e) ?: return inner.preparePlayback(prefs, caps), e.mediaSourceId, OFFLINE_SESSION_PREFIX + Downloads.now())
        return withDownloadedSubs(resolved, e, item, prefs)
    }

    override fun resolveUnprobedStrm(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? =
        if (local(item.id) != null) null else inner.resolveUnprobedStrm(item, prefs, caps)


    override fun resolveStrmFromRecord(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? =
        if (local(item.id) != null) null else inner.resolveStrmFromRecord(item, prefs, caps)

    override fun createReporter(scope: CoroutineScope, resolved: ResolvedPlayback, getState: () -> PlaybackState): PlaybackReporting =

        if (resolved.playSessionId?.startsWith(OFFLINE_SESSION_PREFIX) == true) LocalReporter(scope, resolved, getState, serverId, userId) else inner.createReporter(scope, resolved, getState)

    override suspend fun stopTranscoding(playSessionId: String) {
        if (!playSessionId.startsWith(OFFLINE_SESSION_PREFIX)) inner.stopTranscoding(playSessionId)
    }

    override suspend fun getEpisodes(seriesId: String): List<BaseItemDto> {
        val mine = Downloads.downloadedEpisodes(serverId, userId, seriesId)
        if (mine.isEmpty()) return inner.getEpisodes(seriesId)
        return try {
            withTimeoutOrNull(ONLINE_PROBE_MS) { inner.getEpisodes(seriesId) } ?: mine
        } catch (x: CancellationException) {
            throw x
        } catch (_: Exception) {
            mine
        }
    }
}
