package com.gugugaga.app.player

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EngineId
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.buildDeviceProfile
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.deviceProfileFingerprint
import com.gugugaga.core.pickMediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlin.concurrent.Volatile










fun primaryEngineStep(
    pref: EnginePref,
    platform: PlayerPlatform,
    item: BaseItemDto? = null,
    mediaSourceId: String? = null,
    audioIndex: Int? = null,
    audioLangs: List<String> = emptyList(),
): EngineStep.Engine? {
    val ctx = EngineSelect.selectContext(platform.platformFacts())
    val source = item?.let { pickMediaSource(it.mediaSources, mediaSourceId) }

    val plan = EngineSelect.planForSource(pref, ctx, source)

    val exoCaps = platform.caps(EngineId.Exoplayer)
    val index = EngineSelect.startIndex(plan, pref, source, audioIndex, audioLangs, exoCaps, ctx.kind)
    return plan.getOrNull(index) as? EngineStep.Engine
}







fun detailPrefetchPrefs(itemId: String, mediaSourceId: String?, engine: EngineId, playback: PlaybackSettings, strm: StrmSettings): PlaybackPrefs =
    PlaybackPrefs(
        itemId = itemId,
        engine = engine,
        mediaSourceId = mediaSourceId?.takeIf { it.isNotEmpty() },
        preferredAudioLanguages = playback.audioLangs,
        preferredSubtitleLanguages = playback.subtitleLangs,
        subtitleMode = playback.subtitleMode,
        maxBitrate = EngineSelect.requestBitrateBps(playback.maxBitrateMbps),
        preferStrmTarget = strm.preferStrmTarget,
        remoteDirectWithoutReason = playback.maxBitrateMbps <= 0.0,

        switchesAudioTracks = engine != EngineId.Web,
    )






const val PLAYBACK_PREFETCH_TTL_MS: Long = 3 * 60_000L





























class PlaybackInfoPrefetchCache(
    private val scope: CoroutineScope,
    private val ttlMs: Long = PLAYBACK_PREFETCH_TTL_MS,
    private val clock: () -> Long = ::currentTimeMillis,
) {
    private data class Key(val itemId: String, val mediaSourceId: String, val fingerprint: String, val userId: String, val decision: String)

    private class Entry(val deferred: Deferred<Result<ResolvedPlayback>>, val startedAtMs: Long) {
        var holders = 0
    }


    class Lease internal constructor(private val onRelease: () -> Unit) {
        private var released = false

        fun release() {
            if (released) return
            released = true
            onRelease()
        }
    }

    private val entries = LinkedHashMap<Key, Entry>()
    private val lock = Mutex()


    private inline fun <T> locked(block: () -> T): T {
        while (!lock.tryLock()) {

        }
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }


    @Volatile
    var sent = 0
        private set

    @Volatile
    var hits = 0
        private set

    @Volatile
    var misses = 0
        private set

    private fun keyOf(prefs: PlaybackPrefs, caps: PlaybackCapsPatch?, userId: String): Key = Key(
        itemId = prefs.itemId,
        mediaSourceId = prefs.mediaSourceId ?: "",
        fingerprint = deviceProfileFingerprint(buildDeviceProfile(prefs.engine, caps, null, prefs.maxBitrate, switchesAudioTracks = prefs.switchesAudioTracks)),
        userId = userId,
        decision = decisionKey(prefs),
    )

    private fun decisionKey(p: PlaybackPrefs): String =
        listOf(p.preferredAudioLanguages.orEmpty().joinToString(","), p.preferredSubtitleLanguages.orEmpty().joinToString(","), p.subtitleMode.name, p.preferStrmTarget.toString()).joinToString("|")


    private fun isGeneric(p: PlaybackPrefs): Boolean =
        p.audioStreamIndex == null && p.subtitleStreamIndex == null && !p.forceTranscode && !p.directOnly && p.deviceProfile == null && p.subtitleFormat == null

    private fun isExpired(e: Entry): Boolean = clock() - e.startedAtMs > ttlMs


    @OptIn(ExperimentalCoroutinesApi::class)
    private fun failed(d: Deferred<Result<ResolvedPlayback>>): Boolean =
        d.isCompleted && runCatching { d.getCompleted() }.fold({ it.isFailure }, { true })


    private fun purgeExpired() {
        val gone = entries.filterValues { isExpired(it) }.keys
        for (k in gone) entries.remove(k)?.deferred?.cancel()
    }

    private fun release(key: Key, entry: Entry) = locked {
        if (entry.holders > 0) entry.holders--
        if (entry.holders == 0 && entries[key] === entry) {
            entries.remove(key)
            entry.deferred.cancel()
        }
    }







    fun prefetch(userId: String, client: PlayerClient, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): Lease? {
        if (!isGeneric(prefs)) return null
        val key = keyOf(prefs, caps, userId)
        val entry: Entry = locked {
            purgeExpired()




            for (k in entries.keys.filter { it.itemId != key.itemId }.toList()) entries.remove(k)?.deferred?.cancel()
            val existing = entries[key]
            val e: Entry = if (existing != null && !failed(existing.deferred)) {
                existing
            } else {
                existing?.deferred?.cancel()
                val ask = prefs.copy(startTimeTicks = null)
                val deferred = scope.async {
                    try {
                        Result.success(client.preparePlayback(ask, caps))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                sent++
                Entry(deferred, clock()).also { entries[key] = it }
            }
            e.holders++
            e
        }
        return Lease { release(key, entry) }
    }






    suspend fun consume(userId: String, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? {
        if (!isGeneric(prefs)) return null
        val key = keyOf(prefs, caps, userId)
        val entry = locked { entries.remove(key) } ?: return miss()
        if (isExpired(entry)) {
            entry.deferred.cancel()
            return miss()
        }
        val resolved = try {
            entry.deferred.await().getOrNull()
        } catch (e: CancellationException) {


            entry.deferred.cancel()
            currentCoroutineContext().ensureActive()
            null
        }
        val usable = resolved?.takeIf {
            when (it.mode) {
                PlaybackMode.Direct -> true
                PlaybackMode.Remux -> prefs.startTimeTicks == null
                PlaybackMode.Transcode -> false
            }
        }
        if (usable != null) hits++ else misses++
        return usable
    }

    private fun miss(): ResolvedPlayback? {
        misses++
        return null
    }






    suspend fun peek(userId: String, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? {
        if (!isGeneric(prefs)) return null
        val key = keyOf(prefs, caps, userId)
        val entry = locked { entries[key]?.takeIf { !isExpired(it) } } ?: return null
        return try {
            entry.deferred.await().getOrNull()
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            null
        }
    }


    fun cancel(itemId: String) = locked {
        val keys = entries.keys.filter { it.itemId == itemId }
        for (k in keys) entries.remove(k)?.deferred?.cancel()
    }


    fun cancelAll() = locked {
        val keys = entries.keys.toList()
        for (k in keys) entries.remove(k)?.deferred?.cancel()
    }


    fun size(): Int = locked { entries.size }
}
