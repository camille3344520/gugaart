package com.gugugaga.accelerator

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

internal actual fun createAcceleratorHandle(settings: AcceleratorSettings, log: AcceleratorLog?, proxy: () -> AccelProxy?): AcceleratorHandle =
    JvmAccelerator(settings, log, proxy = proxy)





internal fun defaultMaxWindowBytes(): Long = maxOf(16L * MIB, Runtime.getRuntime().maxMemory() / 4)





internal class JvmAccelerator(
    initial: AcceleratorSettings,
    log: AcceleratorLog?,
    maxWindowBytes: Long = defaultMaxWindowBytes(),
    private val sampleMs: Long = 500,
    maxSessions: Int = 16,

    onBlockingStep: ((String) -> Unit)? = null,

    proxy: () -> AccelProxy? = { null },
) : AcceleratorHandle {
    private val service = AcceleratorService(maxSessions = maxSessions, log = log, maxWindowBytes = maxWindowBytes, onBlockingStep = onBlockingStep).also {
        it.proxyDetector = proxy
    }
    private val _settings = MutableStateFlow(initial)
    private val _stats = MutableStateFlow(AcceleratorStats())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private var sampler: Job? = null
    private var closed = false


    private val live = ConcurrentHashMap<String, AccelStats>()
    private var retired = AccelStatsTotals()
    private var peak = 0

    override val settings: StateFlow<AcceleratorSettings> = _settings.asStateFlow()
    override val stats: StateFlow<AcceleratorStats> = _stats.asStateFlow()
    override val origin: String? get() = service.origin

    override fun update(settings: AcceleratorSettings) {
        _settings.value = settings
    }

    override suspend fun open(url: String, headers: Map<String, String>, cdnHeaders: Map<String, String>, hints: OpenHints): AcceleratedSource {
        if (synchronized(lock) { closed }) throw AccelException(AccelErrorCode.Closed, "accelerator closed")
        val s = _settings.value
        if (!s.enabled) return AcceleratedSource(url = url, accelerated = false, sessionId = "")
        val base = acceleratorOptionsFrom(s, cdnHeaders).copy(headers = headers)
        val info = if (System.getProperty("gugu.accel.probeFirst") == "true") {

            service.open(hints.firstUrl ?: url, base)
        } else {


            service.openLazy(
                url,
                base.copy(
                    passthroughFirst = true, maxConnections = s.threads.toDouble(), bitrateBps = hints.bitrateBps?.toDouble(),
                    nodePick = s.cdnPick,
                ),
                hints.firstUrl,
            )
        }
        live[info.id] = service.stats(info.id) ?: emptyStats(info)
        ensureSampler()
        return AcceleratedSource(
            url = info.playUrl, accelerated = true, sessionId = info.id, totalBytes = info.totalBytes, contentType = info.contentType,
            mode = info.mode.wire, redirects = info.redirects, resolveMs = info.resolveMs, viaProxy = info.viaProxy, route = info.route,
        )
    }

    override fun sessionStats(sessionId: String): AcceleratorSessionStats? = service.stats(sessionId)?.toPublic()

    override fun release(sessionId: String) {
        service.stats(sessionId)?.let { if (live.containsKey(sessionId)) live[sessionId] = it }
        service.close(sessionId)
        sampleNow()
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
        }
        sampleNow()
        service.dispose()
        scope.cancel()
        synchronized(lock) {
            for ((_, st) in live) retired = retired.plus(st)
            live.clear()
            publish(emptyList())
        }
    }



    private fun ensureSampler() {
        synchronized(lock) {
            if (closed || sampler != null) return
            sampler = scope.launch {
                while (isActive) {
                    val any = sampleNow()
                    if (!any) {

                        synchronized(lock) {
                            if (live.isEmpty()) {
                                sampler = null
                                return@launch
                            }
                        }
                    }
                    delay(sampleMs)
                }
            }
        }
    }


    private fun sampleNow(): Boolean = synchronized(lock) {
        val alive = ArrayList<AccelStats>()
        for (id in live.keys.toList()) {
            val st = service.stats(id)
            if (st == null) {
                live.remove(id)?.let { retired = retired.plus(it) }
            } else {
                live[id] = st
                alive.add(st)
            }
        }
        publish(alive)
        alive.isNotEmpty()
    }

    private fun publish(alive: List<AccelStats>) {
        val now = alive.fold(AccelStatsTotals()) { acc, st -> acc.plus(st) }
        val total = retired.plusTotals(now)
        peak = maxOf(peak, alive.maxOfOrNull { it.peakConnections } ?: 0)
        _stats.value = AcceleratorStats(
            sessions = alive.size,
            activeConnections = alive.sumOf { it.activeConnections },
            speedBps = alive.sumOf { it.speedBps },
            downloadedBytes = total.downloaded,
            retries = total.retries,
            reresolves = total.reresolves,
            peakConnections = peak,
            bufferedAheadBytes = alive.sumOf { it.bufferedAheadBytes },
        )
    }

    private fun emptyStats(i: AccelSession) = AccelStats(
        sessionId = i.id, activeConnections = 0, speedBps = 0, downloadedBytes = 0, bufferedAheadBytes = 0, retries = 0, reresolves = 0,
        state = SessionState.Ready, mode = i.mode, chunkBytes = i.chunkBytes, windowBlocks = 0, heldBytes = 0, peakConnections = 0,
        cancelledRequests = 0, readers = 0, lastError = null,
    )
}


private data class AccelStatsTotals(val downloaded: Long = 0, val retries: Int = 0, val reresolves: Int = 0) {
    fun plus(s: AccelStats) = AccelStatsTotals(downloaded + s.downloadedBytes, retries + s.retries, reresolves + s.reresolves)
    fun plusTotals(o: AccelStatsTotals) = AccelStatsTotals(downloaded + o.downloaded, retries + o.retries, reresolves + o.reresolves)
}

private fun AccelStats.toPublic() = AcceleratorSessionStats(
    sessionId = sessionId, state = state.wire, mode = mode.wire, activeConnections = activeConnections, speedBps = speedBps,
    downloadedBytes = downloadedBytes, bufferedAheadBytes = bufferedAheadBytes, retries = retries, reresolves = reresolves,
    chunkBytes = chunkBytes, windowBlocks = windowBlocks, heldBytes = heldBytes, peakConnections = peakConnections,
    cancelledRequests = cancelledRequests, readers = readers, lastError = lastError,
    firstUpstreamByteMs = firstUpstreamByteMs, firstPlayerByteMs = firstPlayerByteMs, requestLog = requestLog,
    hostConnectionLimit = hostConnectionLimit, throttled = throttled, hotStalls = hotStalls, viaProxy = viaProxy, tailIndex = tailIndex,
    multiConnection = engaged && mode == SessionMode.Parallel, connectionTarget = connectionTarget, singleBps = singleBps, pending = pending,
    node = node,
)
