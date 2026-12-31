package com.gugaart.ui.download

import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.data.GugaSettingsStore
import com.gugaart.ui.data.Title
import com.gugaart.ui.servers.itemWithSegments
import com.gugaart.ui.servers.jellyfinUrl
import com.gugugaga.app.AppGraph
import com.gugugaga.app.net.STRM_DEFAULT_UA
import com.gugugaga.app.player.StrmSettings
import com.gugugaga.app.player.strmCdnHeaders
import com.gugugaga.app.session.AppSession
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyJson
import com.gugugaga.core.isRemoteSource
import com.gugugaga.core.pickMediaSource
import com.gugugaga.core.platformHttpClient
import com.gugugaga.core.setQueryParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlin.time.Clock
import kotlin.time.ExperimentalTime


const val REPORT_SEND_TIMEOUT_MS = 15_000L


enum class Waiting { None, Wifi, Network }


data class DownloadRow(val entry: DownloadEntry, val running: Boolean, val waiting: Waiting) {
    val key: String get() = entry.key
}


fun gateOf(net: NetState, wifiOnly: Boolean): Waiting = when {
    !net.online -> Waiting.Network
    wifiOnly && !net.unmetered -> Waiting.Wifi
    else -> Waiting.None
}


fun rowsOf(entries: List<DownloadEntry>, running: String?, gate: Waiting): List<DownloadRow> = entries.map { e ->
    val isRunning = e.key == running
    DownloadRow(e, isRunning, if (e.status == DlStatus.Queued && !e.paused && !isRunning) gate else Waiting.None)
}


fun pickNext(entries: List<DownloadEntry>, serverId: String, userId: String): DownloadEntry? =
    entries.firstOrNull { it.status == DlStatus.Queued && !it.paused && it.serverId == serverId && it.userId == userId }


fun notificationText(rows: List<DownloadRow>): Pair<String, String>? {
    val r = rows.firstOrNull { it.running } ?: return null
    val queued = rows.count { !it.running && it.entry.status == DlStatus.Queued && !it.entry.paused }
    val name = if (r.entry.private) r.entry.shownName else r.entry.episodeLine?.let { "${r.entry.displayName} · $it" } ?: r.entry.displayName
    val state = downloadLabel(r)
    return name to (if (queued > 0) "$state · 另有 $queued 项排队中" else state)
}









@OptIn(ExperimentalTime::class)
object Downloads {

    var host: DownloadHost? = null


    var transportOverride: DownloadTransport? = null


    var clock: () -> Long = { Clock.System.now().toEpochMilliseconds() }

    fun now(): Long = clock()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)


    internal val background: CoroutineScope get() = scope
    private val entries = MutableStateFlow<List<DownloadEntry>>(emptyList())
    private val runningKey = MutableStateFlow<String?>(null)
    private val net = MutableStateFlow(NetState.UNKNOWN_ONLINE)
    private val wifiOnly = MutableStateFlow(true)
    private val session = MutableStateFlow<AppSession?>(null)
    private val reports = MutableStateFlow<List<PendingReport>>(emptyList())


    val rows: StateFlow<List<DownloadRow>> = combine(entries, runningKey, net, wifiOnly) { e, r, n, w -> rowsOf(e, r, gateOf(n, w)) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())


    val network: StateFlow<NetState> = net

    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val saves = Channel<Unit>(Channel.CONFLATED)
    private val reportCmds = Channel<ReportCmd>(Channel.UNLIMITED)
    private var started = false
    private var current: Job? = null
    private var graph: AppGraph? = null
    private var alive = false
    private val transport: DownloadTransport by lazy { KtorDownloadTransport(platformHttpClient()) }

    private sealed interface ReportCmd {
        data class Add(val r: PendingReport) : ReportCmd
        data object Flush : ReportCmd
    }


    val available: Boolean get() = host != null


    fun bind(g: AppGraph) {
        val h = host ?: return
        graph = g
        wifiOnly.value = GugaPrefs.parse(g.deps.local.get(GugaSettingsStore.KEY)).downloadWifiOnly
        if (!started) {
            started = true

            net.value = h.network.value
            entries.value = loadIndex(h.storage)

            reports.value = ReportLog.closeOpen(ReportLog.parse(h.storage.readText(REPORTS_FILE)), except = null)
            scope.launch {
                h.network.collect { n ->
                    val back = n.online && !net.value.online
                    net.value = n
                    wake.trySend(Unit)
                    if (back) reportCmds.trySend(ReportCmd.Flush)
                }
            }
            scope.launch { workLoop(h) }
            scope.launch { reportLoop(h) }
            scope.launch {
                for (u in saves) {
                    runCatching { h.storage.writeText(INDEX_FILE, DownloadIndex.encode(entries.value)) }
                    delay(1_000)
                }
            }
        }
        g.scope.launch {
            g.session.session.collect { s ->
                session.value = s
                if (s != null) settlePrivate(s)
                wake.trySend(Unit)
                if (s != null) reportCmds.trySend(ReportCmd.Flush)
            }
        }
    }


    fun setWifiOnly(on: Boolean) {
        wifiOnly.value = on
        wake.trySend(Unit)
    }



    fun rowFor(serverId: String, userId: String, itemId: String): DownloadRow? =
        rows.value.firstOrNull { it.entry.serverId == serverId && it.entry.userId == userId && it.entry.itemId == itemId }


    fun privateFlag(serverId: String, userId: String, itemId: String): Boolean? =
        entries.value.firstOrNull { it.serverId == serverId && it.userId == userId && it.itemId == itemId }?.private


    fun privacyChanged() {
        if (entries.value.isEmpty()) return
        entries.update { list -> list.map { e -> e.copy(private = Privacy.storedVerdict("${e.serverId}/${e.userId}", e.itemId, e.seriesId) ?: true) } }
        save()
        session.value?.let(::settlePrivate)
    }


    private fun settlePrivate(s: AppSession) {
        if (!Privacy.any) return
        scope.launch {
            val mine = entries.value.filter { it.serverId == s.serverId && it.userId == s.userId }
            if (mine.isEmpty()) return@launch
            fun owner(e: DownloadEntry) = if (e.kind == "Episode") e.seriesId else e.itemId
            val serial = Privacy.serial

            val open = try {
                Privacy.filter(s.client)?.settle(s.client, mine.mapNotNull(::owner))
            } catch (x: kotlinx.coroutines.CancellationException) {
                throw x
            } catch (_: Exception) {
                return@launch
            }
            if (serial != Privacy.serial) return@launch
            val keys = mine.mapTo(HashSet()) { it.key }
            entries.update { list -> list.map { e -> if (e.key in keys) e.copy(private = Privacy.privateServer(s.serverId) || open != null && owner(e) !in open) else e } }
            save()
        }
    }


    fun playable(serverId: String, userId: String, itemId: String): DownloadEntry? {
        val h = host ?: return null
        val e = entries.value.firstOrNull { it.serverId == serverId && it.userId == userId && it.itemId == itemId && it.status == DlStatus.Done } ?: return null
        return e.takeIf { h.storage.length(it.fileName) > 0 }
    }

    fun fileUrlOf(e: DownloadEntry): String? = host?.storage?.fileUrl(e.fileName)


    fun storedItem(e: DownloadEntry): BaseItemDto? {
        if (e.itemJson.isEmpty()) return null
        return try {
            EmbyJson.decodeFromString(BaseItemDto.serializer(), e.itemJson)
        } catch (_: Exception) {
            null
        }
    }


    fun downloadedEpisodes(serverId: String, userId: String, seriesId: String): List<BaseItemDto> =
        entries.value.filter { it.serverId == serverId && it.userId == userId && it.seriesId == seriesId && it.status == DlStatus.Done }
            .sortedWith(compareBy({ it.seasonNo ?: Int.MAX_VALUE }, { it.episodeNo ?: Int.MAX_VALUE }))
            .mapNotNull { e -> storedItem(e)?.let { storedItemWithPosition(it, e) } }


    fun hasPending(itemId: String): Boolean = reports.value.any { it.itemId == itemId }







    fun enqueue(s: AppSession, titles: List<Title>, mediaSourceId: String? = null) {
        val h = host ?: return
        if (titles.isEmpty()) return
        h.onUserStart()
        val at = now()
        entries.update { list ->
            val out = list.toMutableList()
            for ((i, t) in titles.withIndex()) {
                val key = DownloadEntry.keyOf(s.serverId, s.userId, t.id)
                val at0 = out.indexOfFirst { it.key == key }
                if (at0 >= 0) {
                    if (out[at0].status == DlStatus.Failed) out[at0] = out[at0].copy(status = DlStatus.Queued, error = null, paused = false)
                    else if (out[at0].paused) out[at0] = out[at0].copy(paused = false)
                    continue
                }
                val src = t.sources.firstOrNull { it.id == mediaSourceId } ?: t.sources.firstOrNull()
                out += DownloadEntry(
                    key = key,
                    serverId = s.serverId,
                    userId = s.userId,
                    itemId = t.id,
                    kind = if (t.kind == com.gugaart.ui.data.Kind.Episode) "Episode" else "Movie",
                    name = t.name,
                    seriesId = t.seriesId,
                    seriesName = t.seriesName,
                    seasonNo = t.seasonNo,
                    episodeNo = t.episodeNo,
                    mediaSourceId = mediaSourceId ?: src?.id,
                    fileName = fileNameFor(key, src?.container),
                    total = src?.size?.coerceAtLeast(0) ?: 0,
                    addedAt = at + i,
                    private = Privacy.privateServer(s.serverId) || Privacy.hides(s.client, t.id, t.seriesId) != false,
                )
            }
            out
        }
        save()
        settlePrivate(s)
        wake.trySend(Unit)
    }


    fun retry(key: String) {
        entries.update { list -> list.map { if (it.key == key && it.status == DlStatus.Failed) it.copy(status = DlStatus.Queued, error = null, paused = false) else it } }
        save()
        wake.trySend(Unit)
    }


    fun pause(key: String) = setPaused(true) { it.key == key }

    fun resume(key: String) = setPaused(false) { it.key == key }


    fun pauseAll(serverId: String, userId: String) = setPaused(true) { it.serverId == serverId && it.userId == userId }

    fun resumeAll(serverId: String, userId: String) = setPaused(false) { it.serverId == serverId && it.userId == userId }

    private fun setPaused(on: Boolean, which: (DownloadEntry) -> Boolean) {
        val h = host ?: return
        var changed = false
        entries.update { list ->
            list.map { e ->
                if (e.status == DlStatus.Queued && e.paused != on && which(e)) {
                    changed = true
                    e.copy(paused = on)
                } else {
                    e
                }
            }
        }
        if (!changed) return
        if (!on) h.onUserStart()
        save()
        if (on && entries.value.any { it.key == runningKey.value && it.paused }) current?.cancel()
        wake.trySend(Unit)
    }

    private val fetchingSubs = MutableStateFlow<Set<String>>(emptySet())


    fun retrySubs(key: String) {
        val h = host ?: return
        val s = session.value ?: return
        val e = entries.value.firstOrNull { it.key == key && it.serverId == s.serverId && it.userId == s.userId } ?: return
        if (!e.subsMissing || key in fetchingSubs.value) return
        fetchingSubs.update { it + key }
        scope.launch {
            try {
                fetchSubs(h, s, e)
            } finally {
                fetchingSubs.update { it - key }
            }
        }
    }


    private suspend fun fetchSubs(h: DownloadHost, s: AppSession, e: DownloadEntry) {
        val src = storedItem(e)?.let { pickMediaSource(it.mediaSources, e.mediaSourceId) }
        val msid = e.mediaSourceId ?: src?.id ?: return
        for (sub in e.subs.filter { !it.ok }) {
            if (entries.value.none { it.key == e.key }) return
            val url = s.client.jellyfinUrl(s.client.subtitleUrl(e.itemId, msid, sub.index, sub.format))
            val ok = fetchSubtitle(transportOverride ?: transport, h.storage, url, sub.file)
            if (!ok) {
                log("字幕未能下载：" + e.itemId + " #" + sub.index)
                continue
            }

            if (entries.value.none { it.key == e.key }) {
                h.storage.delete(sub.file)
                return
            }
            entries.update { list -> list.map { x -> if (x.key == e.key) x.copy(subs = x.subs.map { if (it.index == sub.index) it.copy(ok = true) else it }) else x } }
            save()
        }
    }


    fun delete(key: String) {
        val h = host ?: return
        val e = entries.value.firstOrNull { it.key == key } ?: return
        entries.update { list -> list.filterNot { it.key == key } }
        save()
        scope.launch {
            if (runningKey.value == key) current?.cancelAndJoin()
            h.storage.delete(e.fileName)
            h.storage.delete(partNameOf(e.fileName))
            for (sub in e.subs) {
                h.storage.delete(sub.file)
                h.storage.delete(partNameOf(sub.file))
            }
            wake.trySend(Unit)
        }
    }


    internal fun recordPosition(r: PendingReport) {
        val ok = reportCmds.trySend(ReportCmd.Add(r)).isSuccess
        if (r.stopped || !ok) log("离线进度：" + (if (r.stopped) "停下" else "进度") + " " + r.positionTicks / 10_000 + " ms" + (if (ok) "" else "（没记上）"))
    }


    internal fun log(message: String) {
        runCatching { graph?.log?.add("perf", "[download] " + message) }
    }



    private suspend fun workLoop(h: DownloadHost) {
        while (true) {
            val s = session.value
            val next = s?.let { pickNext(entries.value, it.serverId, it.userId) }
            if (s == null || next == null || gateOf(net.value, wifiOnly.value) != Waiting.None) {
                setAlive(h, false)
                wake.receive()
                continue
            }
            setAlive(h, true)
            runningKey.value = next.key
            val job = scope.launch { runOne(h, s, next) }
            current = job

            val watcher = scope.launch {
                combine(net, wifiOnly, session) { n, w, ss -> gateOf(n, w) != Waiting.None || ss == null || ss.serverId != s.serverId || ss.userId != s.userId }.first { it }
                job.cancel()
            }
            job.join()
            watcher.cancel()
            current = null
            runningKey.value = null
        }
    }

    private fun setAlive(h: DownloadHost, on: Boolean) {
        if (alive == on) return
        alive = on
        runCatching { h.keepAlive(on) }
    }

    private suspend fun runOne(h: DownloadHost, s: AppSession, first: DownloadEntry) {
        var e = first

        if (e.itemJson.isEmpty()) {
            val item = try {
                s.client.itemWithSegments(e.itemId, waitMs = 5_000, withinMs = Long.MAX_VALUE) { s.client.getItem(e.itemId) }
            } catch (x: CancellationException) {
                throw x
            } catch (_: Exception) {
                fail(e.key, "网络中断")
                return
            }
            val src = pickMediaSource(item.mediaSources, e.mediaSourceId)
            val fresh = h.storage.length(partNameOf(e.fileName)) <= 0
            e = e.copy(
                itemJson = EmbyJson.encodeToString(BaseItemDto.serializer(), item),
                mediaSourceId = e.mediaSourceId ?: src?.id,
                fileName = if (fresh) fileNameFor(e.key, src?.container ?: item.container) else e.fileName,
                total = if (e.total > 0) e.total else src?.size?.coerceAtLeast(0) ?: 0,
                seriesName = e.seriesName ?: item.seriesName,
                seasonNo = e.seasonNo ?: item.parentIndexNumber,
                episodeNo = e.episodeNo ?: item.indexNumber,
            )
            replace(e)
        }
        val entry = e

        val there = h.storage.length(entry.fileName)
        var lastEmit = 0L
        val result = if (there > 0) TransferResult.Done(there) else runTransfer(
            transportOverride ?: transport,
            h.storage,
            partNameOf(entry.fileName),
            entry.fileName,
            entry.total,
            request = { requestFor(entry, s) },
            onProgress = { done, total ->
                val t = now()
                if (t - lastEmit >= 300) {
                    lastEmit = t
                    progress(entry.key, done, total)
                }
            },
            onRestart = { entries.update { list -> list.map { if (it.key == entry.key) it.copy(restarted = true) else it } } },
        )
        when (result) {
            is TransferResult.Done -> {
                val src = storedItem(entry)?.let { pickMediaSource(it.mediaSources, entry.mediaSourceId) }
                val subs = externalTextSubs(src, entry.fileName)
                if (subs.isNotEmpty()) {
                    entries.update { list -> list.map { if (it.key == entry.key) it.copy(done = result.total, total = result.total, subs = subs) else it } }
                    save()
                    fetchSubs(h, s, entry.copy(subs = subs))
                }
                entries.update { list -> list.map { if (it.key == entry.key) it.copy(status = DlStatus.Done, total = result.total, done = result.total, error = null, restarted = false, paused = false) else it } }
                save()
            }
            is TransferResult.Failed -> fail(entry.key, result.reason)
        }
    }

    private fun replace(e: DownloadEntry) {
        entries.update { list -> list.map { if (it.key == e.key) e else it } }
        save()
    }

    private fun progress(key: String, done: Long, total: Long) {
        entries.update { list -> list.map { if (it.key == key) it.copy(done = done, total = if (total > 0) total else it.total) else it } }
        save()
    }

    private fun fail(key: String, reason: String) {
        entries.update { list -> list.map { if (it.key == key) it.copy(status = DlStatus.Failed, error = reason) else it } }
        save()
    }

    private fun save() {
        saves.trySend(Unit)
    }






    private fun requestFor(e: DownloadEntry, s: AppSession): DownloadRequest {
        val item = storedItem(e)
        val src = item?.let { pickMediaSource(it.mediaSources, e.mediaSourceId) }
        val path = src?.path
        if (src != null && isRemoteSource(src) && path != null && Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(path)) {
            val strm = StrmSettings.of(graph?.settings?.value ?: JsonObject(emptyMap()))
            return DownloadRequest(path, strmDownloadHeaders(src.requiredHttpHeaders, strm))
        }
        val base = s.client.jellyfinUrl(s.client.getDownloadUrl(e.itemId))
        return DownloadRequest(e.mediaSourceId?.let { setQueryParams(base, mapOf("MediaSourceId" to it)) } ?: base, emptyMap())
    }

    private suspend fun reportLoop(h: DownloadHost) {
        for (cmd in reportCmds) {
            when (cmd) {
                is ReportCmd.Add -> {
                    val r = cmd.r

                    val base = if (!r.stopped && reports.value.none { it.session == r.session }) ReportLog.closeOpen(reports.value, except = r.session) else reports.value
                    reports.value = if (r.stopped) ReportLog.stop(base, r) else ReportLog.progress(base, r)
                    entries.update { list ->
                        list.map { if (it.serverId == r.serverId && it.userId == r.userId && it.itemId == r.itemId) it.copy(positionTicks = r.positionTicks, playedAt = r.at) else it }
                    }
                    save()
                    runCatching { h.storage.writeText(REPORTS_FILE, ReportLog.encode(reports.value)) }
                    flush(h)
                }
                ReportCmd.Flush -> flush(h)
            }
        }
    }





    private suspend fun flush(h: DownloadHost) {
        if (!net.value.online) return
        val s = session.value ?: return
        if (reports.value.none { it.serverId == s.serverId && it.userId == s.userId }) return
        val left = ReportLog.flush(reports.value, s.serverId, s.userId) { r ->
            withTimeoutOrNull(REPORT_SEND_TIMEOUT_MS) { s.client.sendPending(r) } ?: error("report timed out")
        }
        val sent = reports.value.size - left.size
        if (sent > 0 || left.isNotEmpty()) log("离线进度回报：送出 " + sent + " 条，还剩 " + left.size + " 条")
        if (left != reports.value) {
            reports.value = left
            runCatching { h.storage.writeText(REPORTS_FILE, ReportLog.encode(left)) }
        }
    }


    private fun loadIndex(storage: DownloadStorage): List<DownloadEntry> = DownloadIndex.parse(storage.readText(INDEX_FILE)).map { e ->
        when (e.status) {
            DlStatus.Done -> if (storage.length(e.fileName) > 0) e else e.copy(status = DlStatus.Failed, error = "文件不存在", done = 0)
            else -> {
                val there = storage.length(e.fileName)

                if (there > 0 && e.subs.isNotEmpty()) e.copy(status = DlStatus.Done, done = there, total = there, paused = false, restarted = false)
                else e.copy(done = storage.length(partNameOf(e.fileName)).coerceAtLeast(0))
            }
        }
    }


    internal fun seedForTest(list: List<DownloadEntry>) {
        entries.value = list
        save()
        wake.trySend(Unit)
    }


    internal fun resetForTest() {
        current?.cancel()
        entries.value = emptyList()
        reports.value = emptyList()
        runningKey.value = null
        session.value = null
        fetchingSubs.value = emptySet()
        net.value = NetState.UNKNOWN_ONLINE
    }
}


fun strmDownloadHeaders(required: Map<String, String>?, strm: StrmSettings): Map<String, String> {
    val h = strmCdnHeaders(required, strm)
    return if (h.keys.any { it.equals("User-Agent", ignoreCase = true) }) h else h + ("User-Agent" to STRM_DEFAULT_UA)
}
