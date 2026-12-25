package com.gugugaga.accelerator

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException


internal const val MAX_WRITE_BYTES = 512 * 1024


internal const val SECONDARY_BLOCKS = 2


internal const val MAX_READERS = 8





internal const val SEEK_SPLIT_BYTES = 512 * 1024


internal const val MAX_REFRESH_STREAK = 3


internal const val TAIL_DETECT_BYTES = 64 * 1024


internal const val TAIL_WAIT_MS = 10_000L


private const val TAIL_MAX_BLOCKS = 4





internal const val TAIL_WARM_MOOV_MAX = 8L * 1024 * 1024


private const val TAIL_POLL_MS = 50L





private const val HOT_STALL_POLL_MS = 200L





internal const val HOT_STALLS_PER_LINK = 2






internal const val ENGAGE_SETTLE_MS = 500L


internal const val ENGAGE_MEASURE_MS = 1_000L





internal const val ENGAGE_SLOW_WINDOWS = 2


internal const val ENGAGE_FLOOR_BPS = 8_000_000L


internal const val MAX_CONNECTIONS = 32


internal const val RAMP_SETTLE_MS = 500L


internal const val RAMP_MEASURE_MS = 1_500L


internal const val RAMP_GAIN_FRACTION = 0.5


internal const val LEAD_PARK_MS = 15_000L


private const val MONITOR_MS = 100L

internal typealias AccelLogger = (level: String, message: String) -> Unit

internal enum class SessionState(val wire: String) { Ready("ready"), Failed("failed"), Closed("closed") }


internal enum class SessionMode(val wire: String) { Parallel("parallel"), Passthrough("passthrough"), Pending("pending") }


internal interface PlayerResponse {

    val isClosed: Boolean
    val headSent: Boolean


    fun onClose(cb: () -> Unit): AutoCloseable

    fun writeHead(status: Int, headers: Map<String, String>)


    fun write(buf: ByteArray, off: Int, len: Int): Boolean
    fun end()


    fun abort()


    fun sendError(status: Int, code: String, message: String)
}

internal data class AccelSession(
    val id: String,
    val playUrl: String,
    val sourceUrl: String,
    val resolvedUrl: String?,
    val contentType: String?,
    val totalBytes: Long?,
    val acceptsRanges: Boolean,
    val redirects: List<String>,
    val mode: SessionMode,
    val etag: String?,
    val lastModified: String?,
    val chunkBytes: Int,
    val threads: Int,
    val windowBytes: Long,

    val resolveMs: Long = 0,
    val viaProxy: Boolean = false,

    val route: String = "直连",
    val hostConnectionLimit: Int? = null,
)

internal data class AccelStats(
    val sessionId: String,
    val activeConnections: Int,
    val speedBps: Long,
    val downloadedBytes: Long,
    val bufferedAheadBytes: Long,
    val retries: Int,
    val reresolves: Int,
    val state: SessionState,
    val mode: SessionMode,
    val chunkBytes: Int,
    val windowBlocks: Int,
    val heldBytes: Long,
    val peakConnections: Int,
    val cancelledRequests: Int,
    val readers: Int,
    val lastError: String?,
    val firstUpstreamByteMs: Long? = null,
    val firstPlayerByteMs: Long? = null,
    val requestLog: List<String> = emptyList(),




    val hotStalls: Int = 0,
    val hostConnectionLimit: Int? = null,
    val throttled: Int = 0,
    val viaProxy: Boolean = false,





    val tailIndex: String? = null,

    val engaged: Boolean = true,

    val connectionTarget: Int = 0,

    val singleBps: Long = 0,

    val pending: Boolean = false,

    val node: String? = null,

    val rampLevels: List<Pair<Int, Long>> = emptyList(),
)


internal const val REQUEST_LOG_MAX = 8

internal class SessionInit(
    val id: String,
    val sourceUrl: String,

    val link: ResolvedSource?,
    val opts: NormalizedOptions,
    val upstream: Upstream,
    val tracker: ConnectionTracker,
    val dispatcher: CoroutineDispatcher,
    val scheduler: ScheduledExecutorService,
    val log: AccelLogger,

    val onIdle: (Session) -> Unit,
    val rand: () -> Double = Math::random,

    val hostLimits: HostLimits = HostLimits(),

    val viaProxy: Boolean = false,

    val tailIndex: () -> Boolean = { true },




    val firstUrl: String? = null,

    val nodes: NodePicker? = null,
)

private class Run {
    @Volatile
    var cancelled = false

    @Volatile
    var call: Call? = null
    var job: Job? = null
    var bytes = 0L
    var firstAtMs = 0L

    fun attach(c: Call) {
        call = c
        if (cancelled) c.cancel()
    }

    fun cancel() {
        cancelled = true
        call?.cancel()
        job?.cancel()
    }
}

private class Block(
    val index: Int,
    val start: Long,
    val length: Int,
    val buf: ByteArray,

    val base: Int,
) {

    var received = 0
    var run: Run? = null
    var pins = 0
    var lastUse = 0L





    var kept = false
    val isDone: Boolean get() = base + received >= length
}

private class Reader(val id: Int, val seq: Int, @Volatile var cursor: Long, val end: Long, val res: PlayerResponse) {
    @Volatile
    var closed = false
    val wakeup = Channel<Unit>(Channel.CONFLATED)
}

private fun nowMs(): Long = System.nanoTime() / 1_000_000


internal fun mbps(bytesPerSecond: Double): String {
    val tenths = Math.round(bytesPerSecond / 100_000.0)
    return "${tenths / 10}.${tenths % 10} MB/s"
}





internal class Session(init: SessionInit) {
    val id: String = init.id
    val sourceUrl: String = init.sourceUrl


    var mode: SessionMode
        private set

    private val opts = init.opts
    private val upstream = init.upstream
    private val tracker = init.tracker
    private val scheduler = init.scheduler
    private val log = init.log
    private val onIdle = init.onIdle
    private val rand = init.rand
    private val hostLimits = init.hostLimits
    private val nodes = init.nodes
    private val viaProxy = init.viaProxy
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + init.dispatcher)


    private var link: ResolvedSource? = init.link?.copy(head = null)
    private var linkGen = 0
    private var total: Long? = init.link?.totalBytes
    private var contentType: String = init.link?.let { pickContentType(it.contentType, it.url, init.sourceUrl) } ?: ""


    private val firstUrl: String = init.firstUrl ?: init.sourceUrl


    private var chunk: Int = opts.chunkBytes
    private var grid: BlockGrid = BlockGrid(opts.chunkBytes.toLong(), init.link?.totalBytes ?: 0L, opts.headChunkBytes.toLong(), opts.headBytes)
    private var windowBlocks: Int
    private val pool: BufferPool
    private val blocks = HashMap<Int, Block>()
    private val readers = LinkedHashMap<Int, Reader>()
    private var readerSeq = 0
    private var tick = 0L
    private var advisor: ChunkAdvisor? = null



    private var engaged: Boolean = !opts.passthroughFirst

    private var connTarget: Int = opts.threads

    private var ramping = false

    private var rampBest: Pair<Int, Double>? = null

    private val rampLevels = ArrayList<Pair<Int, Long>>()
    private var rampFrom = -1L
    private var rampT0 = 0L
    private var rampBytes0 = -1L

    private var noMulti = false

    private var singleBps = 0L

    private var slowWindows = 0
    private var measureFrom = -1L
    private var measureT0 = 0L
    private var measureBytes0 = -1L

    private var leadParked = false

    private var blockBytes = 0L

    private var leading: CompletableDeferred<Unit>? = null
    private var monitor: Job? = null


    private val threadsEff: Int get() = maxOf(1, minOf(connTarget, windowBlocks))


    private var state = SessionState.Ready
    private var fatal: AccelException? = null
    private var lastError: String? = null
    private var closed = false
    private var refreshing: Deferred<Unit>? = null
    private var refreshStreak = 0
    private var pumping = false
    private var pumpAgain = false
    private var activeServes = 0
    private var lastCursor = 0L
    private val passthroughs = HashSet<Run>()
    private var idleTimer: ScheduledFuture<*>? = null
    private var trimTimer: ScheduledFuture<*>? = null


    private val meter = SpeedMeter()
    private var downloaded = 0L
    private var retries = 0
    private var reresolves = 0
    private var cancelledCount = 0
    private var throttled = 0

    private var hotStalls = 0

    private var hotStallsOnLink = 0

    private var hotRefreshedGen = -1


    private val bornAt = nowMs()
    private var firstUpstreamAt = -1L
    private var firstServedAt = -1L
    private val requestLog = ArrayList<String>()



    private var tailChecked = false
    private var tailProgressLogged = false

    private var tailRun: Run? = null

    private var tailNote: String? = null

    private var tailStreaming = false

    private var tailDeferred: TailDeferred? = null




    private var gridGen = 0


    private val tailEnabled = init.tailIndex

    init {
        val l = init.link
        mode = when {
            l == null -> SessionMode.Pending
            l.acceptsRanges && (l.totalBytes ?: 0L) > 0L -> SessionMode.Parallel
            else -> SessionMode.Passthrough
        }
        windowBlocks = windowBlocksFor(chunk)
        pool = BufferPool(chunk, windowBlocks)
        if (mode == SessionMode.Parallel) onParallel()
        synchronized(lock) { armTimers() }
        if (opts.passthroughFirst) monitor = scope.launch {
            while (true) {
                delay(MONITOR_MS)
                synchronized(lock) { monitorTick() }
            }
        }
        l?.head?.let(::adoptHead)
    }





    private fun onParallel() {
        advisor = if (opts.adaptiveChunk) ChunkAdvisor(chunk.toLong(), chunkUpperBound(opts.windowBytes, opts.maxConnections)) else null
        val host = link?.url?.let(::hostOf)

        noMulti = host == null || isLanHost(host)
        if (!engaged && !noMulti && opts.passthroughFirst) {
            val mem = hostLimits.peek(host!!)
            if (mem != null && mem.throttled) {
                singleBps = mem.singleBps.toLong()
                engage("主机记得单连接限速（${mbps(mem.singleBps)}）")
            }
        }
    }





    private fun adoptHead(h: ProbeHead) {
        synchronized(lock) {
            val t = total
            if (mode == SessionMode.Parallel && t != null && !closed && blocks[0] == null) {
                val buf = pool.acquire()
                if (buf != null) {
                    val b = Block(0, 0L, grid.lengthOf(0), buf, 0)
                    b.lastUse = ++tick
                    blocks[0] = b
                    val run = Run()
                    b.run = run
                    h.call?.let(run::attach)
                    run.job = scope.launch { loadBlock(b, run, h.response) }
                    return
                }
            }
        }
        h.response.close()
    }





    fun info(playUrl: String): AccelSession = synchronized(lock) {
        val l = link
        AccelSession(
            id = id, playUrl = playUrl, sourceUrl = sourceUrl, resolvedUrl = l?.url, contentType = contentType.ifEmpty { null },
            totalBytes = total, acceptsRanges = mode == SessionMode.Parallel, redirects = l?.redirects?.toList() ?: emptyList(), mode = mode,
            etag = l?.etag, lastModified = l?.lastModified, chunkBytes = chunk, threads = threadsEff, windowBytes = windowBlocks.toLong() * chunk,
        )
    }

    fun stats(): AccelStats = synchronized(lock) {
        AccelStats(
            sessionId = id, activeConnections = tracker.current, speedBps = Math.round(meter.bps()), downloadedBytes = downloaded,
            bufferedAheadBytes = bufferedAhead(), retries = retries, reresolves = reresolves, state = state, mode = mode,
            chunkBytes = chunk, windowBlocks = windowBlocks, heldBytes = pool.allocatedBytes, peakConnections = tracker.peak,
            cancelledRequests = cancelledCount, readers = readers.size + passthroughs.size, lastError = lastError,
            firstUpstreamByteMs = firstUpstreamAt.takeIf { it >= 0 }, firstPlayerByteMs = firstServedAt.takeIf { it >= 0 },
            requestLog = requestLog.toList(), hostConnectionLimit = limiter()?.limit, throttled = throttled, hotStalls = hotStalls,
            viaProxy = link?.url?.let(::hostOf)?.let(upstream::routesViaProxy) ?: viaProxy,
            tailIndex = tailNote,
            engaged = engaged && mode == SessionMode.Parallel, connectionTarget = threadsEff, singleBps = singleBps,
            pending = mode == SessionMode.Pending, rampLevels = rampLevels.toList(),
            node = link?.url?.let(::hostOf)?.let { h -> nodes?.pinned(h) }?.let { "${ipText(it.ip)} · ${mbps(it.bps)}" },
        )
    }


    private fun noteServed(start: Long, arrivedAt: Long) {
        val at = nowMs() - bornAt
        if (firstServedAt < 0) firstServedAt = at
        if (requestLog.size < REQUEST_LOG_MAX) requestLog += "$start@+$arrivedAt/+$at"
    }


    val busy: Boolean get() = synchronized(lock) { activeServes > 0 }


    fun close() {
        val toAbort = ArrayList<PlayerResponse>()
        synchronized(lock) {
            if (closed) return
            closed = true
            state = SessionState.Closed
            if (fatal == null) fatal = AccelException(AccelErrorCode.Closed, "session closed")
            clearTimers()
            tailRun?.cancel()
            tailRun = null
            for (b in blocks.values) {
                b.run?.cancel()
                b.run = null
            }
            for (r in passthroughs) r.cancel()
            for (r in readers.values) {
                r.closed = true
                toAbort.add(r.res)
            }
            blocks.clear()
            pool.reset(chunk, 0)
            gridGen++
            tailDeferred = null
            wake()
        }
        scope.cancel()
        for (res in toAbort) res.abort()
        upstream.shutdown()
        log("debug", "session ${id.take(6)}.. closed")
    }


    suspend fun serve(method: String, rangeHeader: String?, ifRangeHeader: String?, res: PlayerResponse) {
        if (synchronized(lock) { closed }) return res.sendError(404, "closed", "session closed")
        val arrivedAt = nowMs() - bornAt
        synchronized(lock) {
            activeServes++
            clearTimers()

            maybeStartDeferredTail()
        }
        try {
            if (synchronized(lock) { fatal != null }) revive()
            val isHead = method.equals("HEAD", ignoreCase = true)

            if (synchronized(lock) { mode == SessionMode.Pending } && startLazily(isHead, rangeHeader, ifRangeHeader, res, arrivedAt)) return
            val meta = synchronized(lock) {
                EntityMeta(total ?: 0L, contentType, link?.etag, link?.lastModified, mode == SessionMode.Parallel)
            }
            if (mode == SessionMode.Passthrough) {
                val head = buildResponseHead(RangeDecision.Full, meta)
                if (total == null) head.headers.remove("Content-Length")
                if (isHead) {
                    res.writeHead(head.status, head.headers)
                    res.end()
                    return
                }
                servePassthrough(res, head, arrivedAt)
                return
            }
            val size = synchronized(lock) { total } ?: throw AccelException(AccelErrorCode.Internal, "size unknown")
            val decision = decideRange(rangeHeader, ifRangeHeader, size, Validators(meta.etag, meta.lastModified))
            val head = buildResponseHead(decision, meta)
            if (isHead || decision is RangeDecision.Unsatisfiable) {
                res.writeHead(head.status, head.headers)
                res.end()
                return
            }
            val start = (decision as? RangeDecision.Partial)?.start ?: 0L
            val end = (decision as? RangeDecision.Partial)?.end ?: (size - 1)
            streamRange(res, head, start, end, arrivedAt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val err = e.toAccelException()
            synchronized(lock) { lastError = err.code.wire }
            log("warn", "serve failed: ${redactText(err.message ?: "")} (${err.code.wire})")
            res.sendError(502, err.code.wire, err.message ?: err.code.wire)
        } finally {
            synchronized(lock) {
                activeServes--
                if (activeServes == 0 && !closed) armTimers()
            }
        }
    }











    private suspend fun startLazily(isHead: Boolean, rangeHeader: String?, ifRangeHeader: String?, res: PlayerResponse, arrivedAt: Long): Boolean {
        while (true) {
            val d: CompletableDeferred<Unit>
            val owner: Boolean
            synchronized(lock) {
                if (mode != SessionMode.Pending || closed) return false
                val cur = leading
                if (cur != null) {
                    d = cur
                    owner = false
                } else {
                    d = CompletableDeferred()
                    leading = d
                    owner = true
                }
            }
            if (!owner) {
                d.await()
                continue
            }
            try {
                return openLead(isHead, rangeHeader, ifRangeHeader, res, arrivedAt)
            } finally {
                synchronized(lock) { if (leading === d) leading = null }
                d.complete(Unit)
            }
        }
    }

    private suspend fun openLead(isHead: Boolean, rangeHeader: String?, ifRangeHeader: String?, res: PlayerResponse, arrivedAt: Long): Boolean {

        val want = if (isHead || !ifRangeHeader.isNullOrBlank()) null else leadRangeOf(rangeHeader)
        if (want == null) {
            resolveByProbe()
            return false
        }
        val (start, end) = want
        val range = if (end != null) "bytes=$start-$end" else "bytes=$start-"
        val params = ResolveParams(sourceUrl, opts.headers, opts.cdnHeaders, opts.userAgent, opts.maxRedirects, upstream)
        val t0 = nowMs()
        var viaHint = firstUrl != sourceUrl
        var f = try {
            openFollowing(params, firstUrl, range)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (!viaHint) throw e
            viaHint = false
            openFollowing(params, sourceUrl, range)
        }
        if (viaHint && classifyChunkStatus(f.response.status) == ChunkStatusClass.Expired) {

            f.response.drainAndClose()
            viaHint = false
            f = openFollowing(params, sourceUrl, range)
        }
        val r = f.response
        val redirects = if (viaHint) listOf(firstUrl) + f.redirects else f.redirects
        val status = r.status
        val ct = r.header("content-type")
        val etag = r.header("etag")
        val lastModified = r.header("last-modified")
        if (ct != null && ct.contains("mpegurl", ignoreCase = true)) {

            r.close()
            throw AccelException(AccelErrorCode.BadStatus, "a playlist (HLS) is not proxied", status = status)
        }
        val ms = nowMs() - t0
        when {
            status == 206 -> {
                val cr = parseContentRange(r.header("content-range"))
                if (cr == null || cr.start != start || cr.total == null || cr.total <= 0L) {

                    r.close()
                    resolveByProbe()
                    return false
                }
                synchronized(lock) {
                    if (closed) {
                        r.close()
                        return false
                    }
                    link = ResolvedSource(f.url, redirects, true, cr.total, ct, etag, lastModified)
                    setParallel(cr.total, ct, f.url)
                    adoptLead(start, r, f.call)
                }
                log("info", "session ${id.take(6)}.. first answer 206 after ${redirects.size} hops in $ms ms (total ${cr.total}, from $start)")
                return false
            }
            status == 200 -> {

                val cl = r.header("content-length")?.toLongOrNull()?.takeIf { it >= 0 }
                val head = synchronized(lock) {
                    link = ResolvedSource(f.url, redirects, false, cl, ct, etag, lastModified)
                    total = cl
                    contentType = pickContentType(ct, f.url, sourceUrl)
                    mode = SessionMode.Passthrough
                    buildResponseHead(RangeDecision.Full, EntityMeta(cl ?: 0L, contentType, etag, lastModified, false)).also { h ->
                        if (cl == null) h.headers.remove("Content-Length")
                    }
                }
                log("info", "session ${id.take(6)}.. first answer 200 (no Range) after ${redirects.size} hops in $ms ms: passthrough")
                servePassthrough(res, head, arrivedAt, initial = r)
                return true
            }
            status == 416 -> {
                val t = parseUnsatisfiedRange(r.header("content-range"))
                r.drainAndClose()
                if (t == null || t <= 0L) throw AccelException(AccelErrorCode.BadStatus, "upstream answered HTTP 416", status = status)
                synchronized(lock) {
                    link = ResolvedSource(f.url, redirects, true, t, ct, etag, lastModified)
                    setParallel(t, ct, f.url)
                }
                return false
            }
            else -> {
                r.drainAndClose()
                val cls = classifyChunkStatus(status)
                throw AccelException(
                    if (cls == ChunkStatusClass.Expired) AccelErrorCode.LinkExpired else AccelErrorCode.BadStatus,
                    "upstream answered HTTP $status", status = status, retryable = cls == ChunkStatusClass.Retry,
                )
            }
        }
    }


    private suspend fun resolveByProbe() {
        val r = resolveWithRetry(ResolveParams(sourceUrl, opts.headers, opts.cdnHeaders, opts.userAgent, opts.maxRedirects, upstream), 3, rand)
        synchronized(lock) {
            if (closed || mode != SessionMode.Pending) return
            link = r.copy(head = null)
            val t = r.totalBytes
            if (r.acceptsRanges && t != null && t > 0L) {
                setParallel(t, r.contentType, r.url)
            } else {
                total = t
                contentType = pickContentType(r.contentType, r.url, sourceUrl)
                mode = SessionMode.Passthrough
            }
        }
    }


    private fun setParallel(t: Long, ct: String?, url: String) {
        total = t
        contentType = pickContentType(ct, url, sourceUrl)
        grid = BlockGrid(chunk.toLong(), t, opts.headChunkBytes.toLong(), opts.headBytes)
        mode = SessionMode.Parallel
        onParallel()
    }


    private fun adoptLead(start: Long, response: UpstreamResponse, call: okhttp3.Call?) {
        val bi = grid.indexOf(start)
        val bs = grid.startOf(bi)
        val buf = pool.acquire()
        if (buf == null) {
            response.close()
            return
        }
        val b = Block(bi, bs, grid.lengthOf(bi), buf, (start - bs).toInt())
        b.lastUse = ++tick
        blocks[bi] = b
        val run = Run()
        b.run = run
        call?.let(run::attach)
        run.job = scope.launch { loadBlock(b, run, response) }
    }





    private class Step(val kind: Int, val block: Block? = null, val rel: Int = 0, val n: Int = 0, val blockIndex: Int = 0) {
        companion object {
            const val DONE = 0
            const val EXIT = 1
            const val WAIT = 2
            const val WRITE = 3
        }
    }

    private suspend fun streamRange(res: PlayerResponse, head: ResponseHead, start: Long, end: Long, arrivedAt: Long = 0) {
        if (res.isClosed) return
        val reader: Reader
        synchronized(lock) {

            if (readers.isEmpty()) maybeRegrid(start)

            if (readers.size >= MAX_READERS) readers.values.minByOrNull { it.seq }?.res?.abort()
            val seqNo = ++readerSeq
            reader = Reader(seqNo, seqNo, start, end, res)
            readers[reader.id] = reader
            pump()
        }
        val reg = res.onClose {
            reader.closed = true
            synchronized(lock) { wake() }
        }
        var headSent = false
        var stallAt = nowMs() + opts.readerStallMs
        try {
            while (true) {
                val step: Step = synchronized(lock) {
                    when {
                        reader.cursor > end -> Step(Step.DONE)
                        reader.closed || closed -> Step(Step.EXIT)
                        else -> {
                            fatal?.let { throw it }
                            val bi = grid.indexOf(reader.cursor)
                            var b = blocks[bi]
                            var avail = 0
                            var rel = 0
                            if (b != null) {
                                rel = (reader.cursor - b.start).toInt()
                                if (rel >= b.base) {
                                    avail = b.base + b.received - rel
                                } else if (b.pins == 0) {

                                    cancelLoad(b)
                                    releaseBlock(b)
                                    b = null
                                }
                            }
                            if (b != null && avail <= 0 && b.run != null && b.pins == 0 && rel - (b.base + b.received) > SEEK_SPLIT_BYTES && !neededBefore(b, reader)) {


                                cancelLoad(b)
                                releaseBlock(b)
                                b = null
                            }
                            if (b == null || avail <= 0) {
                                if (b == null || b.run == null) pump()
                                Step(Step.WAIT)
                            } else {
                                val n = minOf(avail.toLong(), end - reader.cursor + 1, MAX_WRITE_BYTES.toLong()).toInt()
                                b.pins++
                                b.lastUse = ++tick
                                Step(Step.WRITE, b, rel, n, bi)
                            }
                        }
                    }
                }
                when (step.kind) {
                    Step.DONE -> {
                        res.end()
                        return
                    }
                    Step.EXIT -> return
                    Step.WAIT -> {
                        waitProgress(reader, stallAt)
                        continue
                    }
                }
                val b = step.block!!
                if (!headSent) {
                    res.writeHead(head.status, head.headers)
                    headSent = true
                }
                val ok = try {
                    res.write(b.buf, step.rel, step.n)
                } finally {
                    synchronized(lock) { b.pins-- }
                }
                if (!ok) return
                synchronized(lock) {
                    if (reader.cursor == start) noteServed(start, arrivedAt)
                    reader.cursor += step.n
                    lastCursor = reader.cursor
                    if (grid.indexOf(reader.cursor) != step.blockIndex) pump()
                    wake()
                }
                stallAt = nowMs() + opts.readerStallMs
            }
        } catch (e: CancellationException) {
            res.abort()
            throw e
        } catch (e: Throwable) {
            val err = e.toAccelException()
            synchronized(lock) { lastError = err.code.wire }
            if (!headSent && !res.headSent) res.sendError(502, err.code.wire, err.message ?: err.code.wire) else res.abort()
        } finally {
            reader.closed = true
            synchronized(lock) {
                readers.remove(reader.id)
                if (!closed) pump()
            }
            reg.close()
        }
    }


    private fun neededBefore(b: Block, reader: Reader): Boolean {
        val from = b.start + b.base + b.received
        return readers.values.any { it !== reader && !it.closed && it.cursor >= from && it.cursor < reader.cursor && it.cursor <= it.end }
    }

    private suspend fun waitProgress(reader: Reader, stallAt: Long) {
        if (reader.closed || synchronized(lock) { fatal != null || closed }) return
        val remaining = stallAt - nowMs()
        if (remaining > 0) withTimeoutOrNull(remaining) { reader.wakeup.receive() }
        if (nowMs() >= stallAt) fail(AccelException(AccelErrorCode.Stalled, "no data for ${opts.readerStallMs}ms"))
    }


    private fun wake() {
        for (r in readers.values) r.wakeup.trySend(Unit)
    }





    private fun windowBlocksFor(chunk: Int): Int = maxOf(2, (opts.windowBytes / chunk).toInt())

    private fun schedParams(): SchedParams {


        val used = blocks.values.count { it.kept || (it.run != null && it.run === tailRun) }
        val window = maxOf(2, windowBlocks - used)
        return SchedParams(
            chunk.toLong(), total ?: 0L, window, allowedConnections(), minOf(SECONDARY_BLOCKS, window),
            grid.headChunk, grid.headEnd,
        )
    }


    private var limiterHost: String? = null
    private var limiterRef: HostLimiter? = null


    private fun limiter(): HostLimiter? {
        if (!opts.adaptiveConcurrency || mode != SessionMode.Parallel) return null
        val host = link?.url?.let(::hostOf) ?: return null
        if (host != limiterHost || limiterRef == null) {
            limiterHost = host
            limiterRef = hostLimits.of(host)
        }
        return limiterRef
    }

    private fun schedReaders(): List<SchedReader> = readers.values.filter { !it.closed }.map { SchedReader(it.id, it.cursor, it.end, it.seq) }

    private fun schedBlocks(): List<SchedBlock> =
        blocks.values


            .filter { !it.kept && (it.run == null || it.run !== tailRun) }
            .map { SchedBlock(it.index, it.isDone, it.run != null, it.pins > 0, it.lastUse, it.received) }


    private fun pump() {
        if (closed || mode != SessionMode.Parallel || fatal != null) return
        if (pumping) {
            pumpAgain = true
            return
        }
        pumping = true
        try {
            var guard = 0
            do {
                pumpAgain = false
                val plan = planSchedule(schedParams(), schedReaders(), schedBlocks())
                apply(plan)
            } while (pumpAgain && ++guard < 8)
        } finally {
            pumping = false
        }
    }

    private fun apply(plan: SchedPlan) {
        for (idx in plan.cancel) blocks[idx]?.let { cancelLoad(it) }
        for (idx in plan.evict) {
            val b = blocks[idx] ?: continue
            if (b.pins > 0) continue
            cancelLoad(b)
            releaseBlock(b)
        }
        for (s in plan.start) {
            var b = blocks[s.index]
            if (b == null) {
                val buf = pool.acquire() ?: continue
                val start = grid.startOf(s.index)
                val from = s.from ?: start
                b = Block(s.index, start, grid.lengthOf(s.index), buf, (from - start).toInt())
                b.lastUse = ++tick
                blocks[s.index] = b
            }
            if (b.run != null || b.isDone) continue
            startLoad(b)
        }
    }

    private fun cancelLoad(b: Block) {
        val run = b.run ?: return
        b.run = null
        cancelledCount++
        run.cancel()
    }

    private fun releaseBlock(b: Block) {
        blocks.remove(b.index)
        pool.release(b.buf)
    }






    private fun dropAllBlocks(keepTail: Boolean = false) {
        gridGen++
        for (b in blocks.values.toList()) {
            if (keepTail && b.kept) continue
            cancelLoad(b)
            releaseBlock(b)
        }
    }

    private fun maybeRegrid(start: Long) {
        val advisor = this.advisor ?: return
        val want = advisor.pending()?.toInt() ?: return
        if (want == chunk) return


        if (tailRun != null) return
        val held = blocks[grid.indexOf(start)]
        if (held != null && start - held.start >= held.base && start - held.start < held.base + held.received) return
        if (blocks.values.any { it.pins > 0 }) return
        dropAllBlocks()
        val old = chunk
        chunk = want
        grid = BlockGrid(want.toLong(), total ?: 0L, grid.headChunk, grid.headEnd)
        windowBlocks = windowBlocksFor(want)
        pool.reset(want, windowBlocks)
        advisor.applied(want.toLong())
        log("info", "chunk size $old -> $want (per-connection ${Math.round(advisor.perConnectionBps)} B/s)")
    }






    private fun monitorTick() {
        if (closed || fatal != null || mode != SessionMode.Parallel) return
        val now = nowMs()
        if (!engaged) {
            if (noMulti) return

            val streaming = blocks.values.any { it.run != null && it.run !== tailRun }
            if (!streaming || leadParked || readers.isEmpty()) {
                measureFrom = -1
                slowWindows = 0
                return
            }
            if (measureFrom < 0) {
                measureFrom = now
                measureBytes0 = -1
                return
            }
            if (measureBytes0 < 0) {
                if (now - measureFrom >= ENGAGE_SETTLE_MS) {
                    measureBytes0 = blockBytes
                    measureT0 = now
                }
                return
            }
            if (now - measureT0 < ENGAGE_MEASURE_MS) return
            val bps = (blockBytes - measureBytes0) * 1000.0 / (now - measureT0)
            singleBps = bps.toLong()
            val host = link?.url?.let(::hostOf)
            val mem = host?.let(hostLimits::of)
            mem?.singleBps = bps
            if (bps < opts.engageTargetBps) {
                slowWindows++
                if (slowWindows < ENGAGE_SLOW_WINDOWS) {

                    measureBytes0 = blockBytes
                    measureT0 = now
                    return
                }
                measureFrom = -1
                mem?.throttled = true
                engage("单连接 ${mbps(bps)}，连着 $slowWindows 段低于 ${mbps(opts.engageTargetBps.toDouble())}")
            } else {
                slowWindows = 0
                measureFrom = -1
                mem?.throttled = false
            }
            return
        }
        if (!ramping) return

        val saturated = loadingBlocksExceptTail() >= allowedConnections() && wantsMoreBlocks()
        if (!saturated) {
            rampFrom = -1
            return
        }
        if (rampFrom < 0) {
            rampFrom = now
            rampBytes0 = -1
            return
        }
        if (rampBytes0 < 0) {
            if (now - rampFrom >= RAMP_SETTLE_MS) {
                rampBytes0 = blockBytes
                rampT0 = now
            }
            return
        }
        if (now - rampT0 < RAMP_MEASURE_MS) return
        val bps = (blockBytes - rampBytes0) * 1000.0 / (now - rampT0)
        val n = connTarget
        val best = rampBest
        val cap = minOf(opts.maxConnections, windowBlocks)
        val improving = best == null || bps >= best.second * (1 + RAMP_GAIN_FRACTION * (n - best.first) / best.first.toDouble())
        rampFrom = -1
        if (rampLevels.size < 16) rampLevels += n to bps.toLong()
        if (improving) {
            rampBest = n to bps
            if (n >= cap) {
                stopRamp(n, "到上限 $n 条，${mbps(bps)}")
            } else {
                connTarget = minOf(cap, n + maxOf(4, n / 2))
                log("info", "多连接：$n 条 ${mbps(bps)}，加到 $connTarget 条")
                pump()
            }
        } else {

            stopRamp(best.first, "$n 条 ${mbps(bps)} 不比 ${best.first} 条 ${mbps(best.second)} 快多少")
        }
    }


    private fun wantsMoreBlocks(): Boolean {
        if (readers.isEmpty()) return false
        val p = schedParams()
        val wide = planSchedule(p.copy(threads = maxOf(p.threads, MAX_CONNECTIONS)), schedReaders(), schedBlocks())
        return wide.start.isNotEmpty()
    }

    private fun stopRamp(level: Int, why: String) {
        ramping = false
        connTarget = maxOf(1, level)
        link?.url?.let(::hostOf)?.let { hostLimits.of(it).bestConnections = connTarget }
        log("info", "多连接：停在 $connTarget 条（$why）")
        pump()
    }


    private fun engage(why: String) {
        if (engaged || noMulti) return
        engaged = true
        val host = link?.url?.let(::hostOf)
        val learned = host?.let(hostLimits::peek)?.bestConnections
        connTarget = learned ?: opts.threads
        ramping = learned == null && opts.maxConnections > connTarget
        rampBest = null
        rampFrom = -1
        log("info", "多连接：开 $connTarget 条（$why）")

        if (readers.isNotEmpty()) pump()
        maybePickNode()
    }






    private fun maybePickNode() {
        val picker = nodes ?: return
        if (!opts.nodePick || closed) return
        val l = link ?: return
        val host = hostOf(l.url) ?: return
        if (upstream.routesViaProxy(host)) return
        val t = total ?: return
        val headers = buildUpstreamHeaders(
            UpstreamHeaderInput(url = l.url, sourceUrl = sourceUrl, headers = opts.headers, cdnHeaders = opts.cdnHeaders, userAgent = opts.userAgent),
        )
        val from = minOf(lastCursor, maxOf(0L, t - PROBE_BYTES)).coerceAtLeast(0L)
        picker.requestPick(host, l.url, headers, from, singleBps.toDouble(), opts.engageTargetBps.toDouble()) { upstream.useFreshConnections() }
    }





    private fun startLoad(b: Block) {
        val run = Run()
        b.run = run
        run.job = scope.launch { loadBlock(b, run) }
    }


    private class BlockRef(var block: Block)






    private suspend fun loadBlock(start: Block, run: Run, initial: UpstreamResponse? = null) {
        val cur = BlockRef(start)
        var failures = 0
        var totalFailures = 0
        var expiredFailures = 0
        var pre = initial
        try {
            while (!run.cancelled && !isClosed()) {
                val before: Int
                val gen: Int
                val atBlock: Block
                synchronized(lock) {
                    atBlock = cur.block
                    before = atBlock.received
                    gen = linkGen
                }
                try {
                    val given = pre
                    pre = null
                    fetchInto(cur, run, gen, given)
                    if (run.cancelled) return
                    if (cur.block !== atBlock) {

                        failures = 0
                        totalFailures = 0
                        expiredFailures = 0
                    }
                    if (synchronized(lock) { cur.block.isDone }) {
                        synchronized(lock) { limiter() }?.onBlockDone(nowMs(), synchronized(lock) { threadsEff })
                        break
                    }
                    continue
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (run.cancelled || isClosed()) return
                    val err = e.toAccelException()
                    if (err.code == AccelErrorCode.Aborted) return
                    val b = synchronized(lock) { cur.block }
                    if (b !== atBlock || synchronized(lock) { b.received > before }) {
                        failures = 0
                        expiredFailures = 0
                    }
                    log("debug", "block ${b.index} failed: ${err.code.wire}${err.status?.let { " HTTP $it" } ?: ""}: ${redactText(err.message ?: "")}")

                    if (err.code == AccelErrorCode.Stalled) {




                        val onLink = synchronized(lock) { ++hotStallsOnLink }
                        val refresh = onLink >= HOT_STALLS_PER_LINK && opts.reresolveOnExpire &&
                            synchronized(lock) { linkGen } == gen && synchronized(lock) { hotRefreshedGen != gen }
                        if (refresh) {
                            synchronized(lock) {
                                hotRefreshedGen = gen
                                hotStallsOnLink = 0
                            }
                            log("info", "block ${b.index}: $onLink connections in a row without a byte on this link - re-resolving")
                            refreshLink(gen)
                        }
                        continue
                    }

                    if (err.code == AccelErrorCode.LinkExpired) {

                        if (++expiredFailures > MAX_REFRESH_STREAK) throw err
                        refreshLink(gen)
                        continue
                    }
                    if (!err.retryable) throw err
                    val lim = synchronized(lock) { limiter() }
                    if (lim != null && isOverloadSignal(err) && lim.onOverload(nowMs())) {


                        val cap = lim.limit
                        synchronized(lock) {
                            throttled++

                            if (ramping) {
                                ramping = false
                                connTarget = maxOf(1, minOf(connTarget, cap ?: connTarget))
                            }
                        }
                        log("debug", "block ${b.index}: host refused a connection (${err.status?.let { "HTTP $it" } ?: "refused / reset"}), host cap now $cap")
                        delay(OVERLOAD_REQUEUE_MS)
                        return
                    }
                    failures++
                    totalFailures++
                    synchronized(lock) { retries++ }
                    if (failures >= opts.maxAttemptsPerBlock || totalFailures > opts.maxAttemptsPerBlock * 4) {

                        if (opts.reresolveOnExpire && synchronized(lock) { linkGen } == gen) {
                            refreshLink(gen)
                            failures = 0
                            continue
                        }
                        throw err
                    }
                    delay(err.retryAfterMs ?: backoffDelay(failures, opts.retryBaseMs, opts.retryMaxMs, rand()))
                }
            }
        } catch (e: CancellationException) {
            if (!run.cancelled && !isClosed()) throw e
        } catch (e: Throwable) {
            if (!run.cancelled && !isClosed()) fail(e.toAccelException())
        } finally {
            pre?.close()
            synchronized(lock) {
                val b = cur.block
                if (b.run === run) b.run = null
                leadParked = false
                if (!run.cancelled && !closed) {
                    wake()
                    pump()
                }
            }
        }
    }

    private fun isClosed(): Boolean = synchronized(lock) { closed }








    private suspend fun fetchInto(cur: BlockRef, run: Run, gen: Int, preopened: UpstreamResponse? = null) {
        val curLink: ResolvedSource
        val first: Long
        val last: Long
        val openEnded: Boolean
        synchronized(lock) {
            val b = cur.block
            curLink = link ?: throw AccelException(AccelErrorCode.Internal, "no link")
            first = b.start + b.base + b.received
            last = b.start + b.length - 1
            openEnded = opts.passthroughFirst && !engaged
        }
        var streamingOn: HostLimiter? = null
        val res = preopened ?: run {
            val headers = buildUpstreamHeaders(
                UpstreamHeaderInput(
                    url = curLink.url, sourceUrl = sourceUrl, headers = opts.headers, cdnHeaders = opts.cdnHeaders,
                    userAgent = opts.userAgent, range = if (openEnded) "bytes=$first-" else "bytes=$first-$last",
                ),
            )
            upstream.get(curLink.url, headers) { run.attach(it) }
        }
        try {
            if (run.cancelled) return
            val status = res.status
            val cls = classifyChunkStatus(status)
            if (cls != ChunkStatusClass.Ok) {
                val ra = res.header("retry-after")?.toDoubleOrNull()
                if (cls == ChunkStatusClass.RangeIgnored) res.close() else res.drainAndClose()
                when (cls) {
                    ChunkStatusClass.Expired, ChunkStatusClass.Changed ->
                        throw AccelException(AccelErrorCode.LinkExpired, "chunk answered HTTP $status", status = status)
                    ChunkStatusClass.RangeIgnored ->
                        throw AccelException(AccelErrorCode.RangeIgnored, "server ignored Range on a chunk request", status = status, retryable = true)
                    ChunkStatusClass.Retry ->
                        throw AccelException(
                            AccelErrorCode.BadStatus, "chunk answered HTTP $status", status = status, retryable = true,
                            retryAfterMs = if (ra != null && ra > 0) minOf((ra * 1000).toLong(), opts.retryMaxMs) else null,
                        )
                    else -> throw AccelException(AccelErrorCode.BadStatus, "chunk answered HTTP $status", status = status)
                }
            }
            val lim = synchronized(lock) { limiter() }
            lim?.opened()
            streamingOn = lim
            val crRaw = res.header("content-range")
            val cr = parseContentRange(crRaw)
            if (cr == null || cr.start != first || cr.end < first || (cr.total != null && cr.total != total)) {
                res.close()
                throw AccelException(
                    AccelErrorCode.LinkExpired,
                    "Content-Range \"${crRaw ?: ""}\" does not match the request bytes=$first-$last/$total", status = status,
                )
            }

            val responseEnd = cr.end

            val input = res.body
            val buf = ByteArray(64 * 1024)





            val hotStalled = AtomicBoolean(false)
            val watch = watchHotStall(cur, run, res, hotStalled)
            try {
                var off = 0
                var len = 0
                while (true) {
                    if (off >= len) {
                        val n = try {
                            input.read(buf)
                        } catch (e: Throwable) {



                            if (hotStalled.get()) {
                                throw AccelException(
                                    AccelErrorCode.Stalled,
                                    "block ${cur.block.index}: no data for ${opts.hotStallMs} ms while the player waits for it",
                                    retryable = true, cause = e,
                                )
                            }
                            throw e
                        }
                        if (n < 0) break
                        off = 0
                        len = n
                    }
                    val b = cur.block
                    val used = onBlockData(b, run, gen, buf, off, len - off)
                    if (used < 0) return
                    off += used
                    if (!synchronized(lock) { b.isDone }) continue

                    if (responseEnd <= b.start + b.length - 1) {
                        sampleAdvisor(run)
                        if (off < len) res.close()
                        return
                    }
                    val next = continueLead(b, run)
                    if (next == null) {
                        sampleAdvisor(run)
                        res.close()
                        return
                    }
                    synchronized(lock) { limiter() }?.onBlockDone(nowMs(), synchronized(lock) { threadsEff })
                    cur.block = next
                }
            } finally {
                watch?.cancel()
            }
            sampleAdvisor(run)
        } finally {
            streamingOn?.closed()
            res.close()
        }
    }






    private suspend fun continueLead(b: Block, run: Run): Block? {
        val deadline = nowMs() + LEAD_PARK_MS
        try {
            while (true) {
                val step = synchronized(lock) { nextLeadBlock(b, run) }
                if (step is Block) return step
                if (step == LEAD_STOP || run.cancelled || isClosed() || nowMs() > deadline) return null
                synchronized(lock) { leadParked = true }
                delay(LEAD_POLL_MS)
            }
        } finally {
            synchronized(lock) { leadParked = false }
        }
    }


    private fun nextLeadBlock(b: Block, run: Run): Any {
        if (closed || fatal != null || run.cancelled || b.run !== run) return LEAD_STOP
        val n = b.index + 1
        if (n >= grid.count) return LEAD_STOP
        if (readers.values.none { !it.closed && it.cursor <= it.end }) return LEAD_STOP
        val existing = blocks[n]
        if (existing != null) {

            if (existing.run != null || existing.received > 0 || existing.pins > 0 || existing.kept) return LEAD_STOP
            releaseBlock(existing)
        }


        val wait = if (engaged) LEAD_STOP else LEAD_WAIT
        if (!inWindow(n)) return wait
        val buf = pool.acquire() ?: evictForLead()?.let { pool.acquire() } ?: return wait
        val nb = Block(n, grid.startOf(n), grid.lengthOf(n), buf, 0)
        nb.lastUse = ++tick
        blocks[n] = nb
        nb.run = run
        b.run = null
        wake()
        return nb
    }


    private fun inWindow(idx: Int): Boolean {
        val k = schedParams().windowBlocks
        var primary: Reader? = null
        for (r in readers.values) if (!r.closed && r.cursor <= r.end && (primary == null || r.seq > primary.seq)) primary = r
        val t = total ?: return false
        for (r in readers.values) {
            if (r.closed || r.cursor > r.end) continue
            val b0 = grid.indexOf(r.cursor)
            val bEnd = grid.indexOf(minOf(r.end, t - 1))
            val span = if (r === primary) k else minOf(SECONDARY_BLOCKS, k)
            if (idx >= b0 && idx <= minOf(bEnd, b0 + span - 1)) return true
        }
        return false
    }


    private fun evictForLead(): Block? {
        val victim = blocks.values
            .filter { it.pins == 0 && it.run == null && !it.kept && !inWindow(it.index) }
            .minByOrNull { it.lastUse } ?: return null
        releaseBlock(victim)
        return victim
    }

    private fun sampleAdvisor(run: Run) {
        val a = synchronized(lock) { advisor }
        if (run.bytes > 0 && a != null) a.sample(run.bytes, maxOf(0L, nowMs() - run.firstAtMs))
    }











    private fun watchHotStall(cur: BlockRef, run: Run, res: UpstreamResponse, hotStalled: AtomicBoolean): Job? {
        val limit = opts.hotStallMs
        if (limit <= 0) return null
        return scope.launch {
            var seenBlock = synchronized(lock) { cur.block }
            var seen = synchronized(lock) { seenBlock.received }
            var since = nowMs()
            while (true) {
                delay(HOT_STALL_POLL_MS)
                if (run.cancelled || isClosed()) return@launch
                val at = nowMs()
                val (b, received) = synchronized(lock) { cur.block to cur.block.received }
                if (b !== seenBlock || received != seen) {
                    seenBlock = b
                    seen = received
                    since = at
                    continue
                }
                if (!synchronized(lock) { gatesAReader(b) }) {

                    since = at
                    continue
                }
                if (at - since < limit) continue
                if (!hotStalled.compareAndSet(false, true)) return@launch
                synchronized(lock) { hotStalls++ }
                log("info", "block ${b.index}: no data for ${at - since} ms while the player waits - new connection")

                val call = run.call
                if (call != null) call.cancel() else res.close()
                return@launch
            }
        }
    }


    private fun gatesAReader(b: Block): Boolean = readers.values.any {
        !it.closed && it.cursor >= b.start && it.cursor < b.start + b.length && it.cursor <= it.end &&
            it.cursor - b.start >= b.base + b.received
    }


    private fun onBlockData(b: Block, run: Run, gen: Int, data: ByteArray, off: Int, len: Int): Int = synchronized(lock) {
        if (run.cancelled || closed || b.run !== run) return -1
        val rel = b.base + b.received
        val room = b.length - rel
        val n = minOf(len, room)
        if (n > 0) {
            System.arraycopy(data, off, b.buf, rel, n)
            if (firstUpstreamAt < 0) firstUpstreamAt = nowMs() - bornAt
            b.received += n
            downloaded += n
            blockBytes += n
            meter.add(n.toLong())
            if (run.bytes == 0L) {
                run.firstAtMs = nowMs()
                if (gen == linkGen) refreshStreak = 0
            }
            run.bytes += n
            if (gen == linkGen) hotStallsOnLink = 0
            wake()
            if (!tailChecked && b.index == 0) maybeStartTail(b)
        }
        n
    }









    private class TailSlot(val index: Int, val block: Block, val gen: Int)


    private class TailDeferred(val kind: String, val from: Long, val to: Long)






    private fun maybeStartTail(b: Block) {
        if (mode != SessionMode.Parallel || total == null) {
            tailChecked = true
            return
        }
        if (!tailEnabled()) {

            tailChecked = true
            noteTail("关")
            return
        }
        if (b.base != 0) {

            tailChecked = true
            noteTail("无")
            return
        }
        val avail = b.received
        if (avail < minOf(b.length, TAIL_DETECT_BYTES)) {
            if (!tailProgressLogged && avail >= 8 * 1024) {
                tailProgressLogged = true
                log("debug", "tail index: block 0 has $avail/${minOf(b.length, TAIL_DETECT_BYTES)} bytes")
            }
            return
        }
        tailChecked = true
        val head = ByteArray(avail).also { System.arraycopy(b.buf, 0, it, 0, avail) }

        val block0End = minOf(b.start + b.length, total!!)
        log("debug", "tail index: detect with $avail bytes (block0End=$block0End)")
        startTailJob(Run()) { run -> tailDetect(head, block0End, run) }
    }


    private fun startTailJob(run: Run, body: suspend (Run) -> Unit) {
        tailRun = run
        run.job = scope.launch {
            try {
                body(run)
            } catch (e: CancellationException) {

            } catch (e: Throwable) {
                log("debug", "tail index: failed (${e.toAccelException().code.wire})")
                noteTail("无")
            } finally {
                synchronized(lock) {
                    tailStreaming = false
                    if (tailRun === run) tailRun = null


                    wake()
                }
            }
        }
    }

    private fun noteTail(note: String) {
        synchronized(lock) { if (tailNote == null) tailNote = note }
    }





    private fun maybeStartDeferredTail() {
        if (closed || tailRun != null || !tailEnabled()) return
        val d = tailDeferred ?: return
        tailDeferred = null
        startTailJob(Run()) { run -> prefetchTail(TailPlan.Prefetch(d.kind, d.from, d.to), run, allowWarmCap = false, retry = d) }
    }


    private suspend fun tailDetect(head: ByteArray, block0End: Long, run: Run) {
        var plan: TailPlan = tailIndexPlan(head, total ?: 0L, block0End, contentType)
        log("debug", "tail index: plan $plan (block0End=$block0End)")
        var probes = 0
        while (plan is TailPlan.Probe && probes < 3 && !run.cancelled) {
            probes++
            val bytes = readRange(plan.offset, plan.length, run) ?: return noteTail("无")
            plan = mp4PlanAfterProbe(bytes, plan.offset, total ?: 0L, block0End)
        }
        when (plan) {
            is TailPlan.Prefetch -> prefetchTail(plan, run, allowWarmCap = true)
            is TailPlan.None -> {
                log("debug", "tail index: none (${plan.why})")
                noteTail("无")
            }
            is TailPlan.Probe -> noteTail("无")
        }
    }




    private fun loadingBlocksExceptTail(): Int = blocks.values.count { it.run != null && it.run !== tailRun }





    private fun allowedConnections(): Int {

        if (!engaged) return 1
        val lim = limiter()
        val allowed = lim?.allowed(threadsEff) ?: threadsEff
        return maxOf(1, allowed - if (tailStreaming) 1 else 0)
    }


    private suspend fun waitTailSlot(run: Run): Boolean {
        val deadline = nowMs() + TAIL_WAIT_MS
        while (!run.cancelled && !isClosed()) {

            if (synchronized(lock) { loadingBlocksExceptTail() < allowedConnections() + if (engaged) 0 else 1 }) return true
            if (nowMs() > deadline) {
                log("debug", "tail index: no free connection after ${TAIL_WAIT_MS}ms, skipped")
                return false
            }
            delay(TAIL_POLL_MS)
        }
        return false
    }

    private suspend fun <T> withTailConnection(run: Run, block: suspend () -> T): T? {
        if (!waitTailSlot(run)) return null
        synchronized(lock) { tailStreaming = true }
        try {
            return block()
        } finally {
            synchronized(lock) { tailStreaming = false }
        }
    }




    private suspend fun readRange(offset: Long, len: Int, run: Run): ByteArray? =
        withTailConnection(run) { readRangeOnce(offset, len, run) }

    private suspend fun readRangeOnce(offset: Long, len: Int, run: Run): ByteArray? {
        val curLink: ResolvedSource = synchronized(lock) { link } ?: return null
        return try {
            val headers = buildUpstreamHeaders(
                UpstreamHeaderInput(
                    url = curLink.url, sourceUrl = sourceUrl, headers = opts.headers, cdnHeaders = opts.cdnHeaders,
                    userAgent = opts.userAgent, range = "bytes=$offset-${offset + len - 1}",
                ),
            )
            val res = upstream.get(curLink.url, headers) { run.attach(it) }
            try {
                if (classifyChunkStatus(res.status) != ChunkStatusClass.Ok) {
                    res.drainAndClose()
                    log("debug", "tail index: probe answered HTTP ${res.status}")
                    return null
                }
                val cr = parseContentRange(res.header("content-range"))
                if (cr == null || cr.start != offset) {
                    res.close()
                    log("debug", "tail index: probe Content-Range mismatch")
                    return null
                }
                val input = res.body
                val out = ByteArray(len)
                var got = 0
                while (got < len) {
                    val n = input.read(out, got, len - got)
                    if (n < 0) break
                    got += n
                }
                if (got == 0) null else out.copyOf(got)
            } finally {
                res.close()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log("debug", "tail index: probe failed (${e.toAccelException().code.wire})")
            null
        }
    }











    private suspend fun prefetchTail(plan: TailPlan.Prefetch, run: Run, allowWarmCap: Boolean, retry: TailDeferred? = null) {
        val warmPhase = allowWarmCap && synchronized(lock) { firstServedAt < 0 && readers.isEmpty() }
        val to = if (warmPhase && plan.kind.startsWith("MP4")) minOf(plan.end, plan.start + TAIL_WARM_MOOV_MAX) else plan.end
        log("debug", "tail index: fetching ${plan.kind} [${plan.start}, $to) warm=$warmPhase")
        if (!waitTailSlot(run)) {

            if (retry != null) synchronized(lock) { tailDeferred = retry }
            return noteTail("无")
        }

        var slots: List<TailSlot>? = null
        val bufDeadline = nowMs() + TAIL_WAIT_MS
        while (!run.cancelled && !isClosed()) {
            slots = synchronized(lock) { takeTailSlots(plan.start, to, run) }
            if (slots != null || nowMs() > bufDeadline) break
            delay(TAIL_POLL_MS)
        }
        if (slots == null) {
            val cur = synchronized(lock) {
                blocks[grid.indexOf(plan.start)]?.let { "idx=${it.index} start=${it.start} base=${it.base} len=${it.length} got=${it.received} kept=${it.kept} pins=${it.pins} loading=${it.run != null}" }
            }
            log("debug", "tail index: no block to fill at ${plan.start} (block=$cur, held=${synchronized(lock) { pool.allocatedBytes }})")
            if (retry != null) synchronized(lock) { tailDeferred = retry }
            return noteTail("无")
        }
        var stored = 0L
        try {
            synchronized(lock) { tailStreaming = true }
            stored = fetchTailRange(plan.start, to, slots, run)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log("debug", "tail index: fetch failed (${e.toAccelException().code.wire})")
        } finally {
            synchronized(lock) { tailStreaming = false }
            finishTailSlots(slots, run)
        }
        if (stored <= 0L) return noteTail("无")
        if (to < plan.end) {
            synchronized(lock) { tailDeferred = TailDeferred(plan.kind, to, plan.end) }
            log("debug", "tail index: ${plan.kind} capped at ${(to - plan.start) / 1024} KiB until the first player request")
        }
        val at = synchronized(lock) { nowMs() - bornAt }
        val size = if (stored >= 1024) "${stored / 1024} KiB" else "$stored B"
        log("debug", "tail index: ${plan.kind} $size cached @+$at ms")
        noteTail("${plan.kind} $size @+$at ms")
    }





    private fun takeTailSlots(from: Long, to: Long, run: Run): List<TailSlot>? {
        if (closed) return null
        val maxSlots = maxOf(1, minOf(TAIL_MAX_BLOCKS, windowBlocks / 2))
        val gen = gridGen
        val slots = ArrayList<TailSlot>()


        fun acquireBuffer(): ByteArray? {
            pool.acquire()?.let { return it }
            val victim = blocks.values
                .filter { !it.kept && it.pins == 0 && it.run == null }
                .minByOrNull { it.lastUse } ?: return null
            releaseBlock(victim)
            return pool.acquire()
        }
        var pos = from
        while (pos < to && slots.size < maxSlots) {
            val idx = grid.indexOf(pos)
            val start = grid.startOf(idx)
            val length = grid.lengthOf(idx)
            val cur = blocks[idx]
            if (cur != null) {
                val frontier = cur.start + cur.base + cur.received

                val resumeOurs = cur.kept && cur.run == null && !cur.isDone && frontier == pos
                if (resumeOurs) {
                    cur.run = run
                    slots += TailSlot(idx, cur, gen)
                } else if (cur.isDone) {

                } else if (!cur.kept && cur.run == null && cur.pins == 0 && cur.received == 0) {

                    val b = Block(idx, start, length, cur.buf, (pos - start).toInt())
                    b.lastUse = ++tick
                    b.run = run
                    blocks[idx] = b
                    slots += TailSlot(idx, b, gen)
                } else if (!cur.kept && slots.none { it.index == idx }) {
                    break
                }
                pos = start + length
                continue
            }
            val buf = acquireBuffer() ?: break
            val b = Block(idx, start, length, buf, (pos - start).toInt())
            b.lastUse = ++tick
            b.run = run
            blocks[idx] = b
            slots += TailSlot(idx, b, gen)
            pos = start + length
        }
        if (slots.isEmpty()) return null
        wake()
        return slots
    }





    private fun finishTailSlots(slots: List<TailSlot>, run: Run) {
        var stale = false
        synchronized(lock) {
            for (s in slots) {
                val b = s.block
                if (s.gen != gridGen || blocks[s.index] !== b) {
                    stale = true
                    continue
                }
                if (b.run !== run) continue
                b.run = null
                if (b.received <= 0 && b.pins == 0) {
                    releaseBlock(b)
                } else {
                    b.kept = true
                    b.lastUse = ++tick
                }
            }
            if (stale) log("info", "tail index: the block grid changed while it was fetching, that part was dropped")
            wake()
        }
    }





    private suspend fun fetchTailRange(from: Long, to: Long, slots: List<TailSlot>, run: Run): Long {
        val curLink: ResolvedSource = synchronized(lock) { link } ?: return 0L
        var stored = 0L
        var streamingOn: HostLimiter? = null
        val headers = buildUpstreamHeaders(
            UpstreamHeaderInput(
                url = curLink.url, sourceUrl = sourceUrl, headers = opts.headers, cdnHeaders = opts.cdnHeaders,
                userAgent = opts.userAgent, range = "bytes=$from-${to - 1}",
            ),
        )
        val res = upstream.get(curLink.url, headers) { run.attach(it) }
        try {
            if (classifyChunkStatus(res.status) != ChunkStatusClass.Ok) {
                res.drainAndClose()
                log("debug", "tail index: answered HTTP ${res.status}")
                return 0L
            }
            val lim = synchronized(lock) { limiter() }
            lim?.opened()
            streamingOn = lim
            val cr = parseContentRange(res.header("content-range"))
            if (cr == null || cr.start != from) {
                res.close()
                log("debug", "tail index: Content-Range mismatch")
                return 0L
            }
            val input = res.body
            val buf = ByteArray(64 * 1024)
            var pos = from
            var si = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                var off = 0
                while (off < n) {
                    val slot = slots.getOrNull(si) ?: break
                    val b = slot.block

                    if (pos < b.start) {
                        val skip = minOf(n - off, (b.start - pos).toInt())
                        pos += skip
                        off += skip
                        continue
                    }
                    val limit = minOf(b.start + b.length, to)
                    if (pos >= limit) {
                        si++
                        continue
                    }
                    val take = minOf(n - off, (limit - pos).toInt())
                    synchronized(lock) {
                        if (closed || run.cancelled) return stored
                        if (slot.gen != gridGen || blocks[slot.index] !== b) return stored
                        val rel = (pos - b.start).toInt()
                        System.arraycopy(buf, off, b.buf, rel, take)
                        b.received = rel + take - b.base
                        if (firstUpstreamAt < 0) firstUpstreamAt = nowMs() - bornAt
                        downloaded += take
                        meter.add(take.toLong())
                        wake()
                    }
                    stored += take
                    pos += take
                    off += take
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log("debug", "tail index: fetch failed (${e.toAccelException().code.wire})")
        } finally {
            streamingOn?.closed()
            res.close()
        }
        return stored
    }










    private suspend fun refreshLink(failedGen: Int) {
        val d: Deferred<Unit>
        synchronized(lock) {
            if (linkGen != failedGen) return
            val inFlight = refreshing
            if (inFlight != null) {
                d = inFlight
            } else {
                if (!opts.reresolveOnExpire) throw AccelException(AccelErrorCode.LinkExpired, "link expired and reresolveOnExpire is off")
                if (refreshStreak >= MAX_REFRESH_STREAK) throw AccelException(AccelErrorCode.LinkExpired, "link keeps failing after re-resolve")
                refreshStreak++
                val created = scope.async { doRefresh() }
                refreshing = created
                created.invokeOnCompletion { synchronized(lock) { if (refreshing === created) refreshing = null } }
                d = created
            }
        }
        d.await()
    }

    private suspend fun doRefresh() {
        val r = resolveWithRetry(
            ResolveParams(sourceUrl, opts.headers, opts.cdnHeaders, opts.userAgent, opts.maxRedirects, upstream),
            3, rand,
        )
        synchronized(lock) {
            if (mode == SessionMode.Parallel && (!r.acceptsRanges || r.totalBytes != total)) {
                throw AccelException(AccelErrorCode.SourceChanged, "re-resolved source differs (size ${r.totalBytes ?: "?"} vs $total, ranges ${r.acceptsRanges})")
            }
            if (mode == SessionMode.Passthrough && total != null && r.totalBytes != null && r.totalBytes != total) {
                throw AccelException(AccelErrorCode.SourceChanged, "re-resolved source has a different size")
            }
            link = r
            linkGen++
            reresolves++
            log("info", "re-resolved ${redactUrl(sourceUrl)} -> ${redactUrl(r.url)} (hops=${r.redirects.size}, gen=$linkGen)")
        }
    }





    private fun fail(err: AccelException) {
        synchronized(lock) {
            if (fatal != null || closed) return
            fatal = err
            state = SessionState.Failed
            lastError = err.code.wire
            log("warn", "session failed: ${err.code.wire} ${redactText(err.message ?: "")}")
            for (b in blocks.values.toList()) {
                cancelLoad(b)
                if (b.received == 0 && b.pins == 0) releaseBlock(b)
            }
            wake()
        }
    }


    private suspend fun revive() {
        val gen: Int
        synchronized(lock) {
            fatal = null
            state = SessionState.Ready
            refreshStreak = 0
            gen = linkGen
            if (mode == SessionMode.Pending) return
        }
        if (!opts.reresolveOnExpire) return
        try {
            refreshLink(gen)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val err = e.toAccelException()
            synchronized(lock) {
                fatal = err
                state = SessionState.Failed
            }
            throw err
        }
    }

    private fun clearTimers() {
        idleTimer?.cancel(false)
        trimTimer?.cancel(false)
        idleTimer = null
        trimTimer = null
    }

    private fun armTimers() {
        clearTimers()
        if (closed) return
        idleTimer = scheduler.schedule({
            val fire = synchronized(lock) { activeServes == 0 && !closed }
            if (fire) onIdle(this)
        }, opts.idleTimeoutMs, TimeUnit.MILLISECONDS)
        trimTimer = scheduler.schedule({ trim() }, opts.trimIdleMs, TimeUnit.MILLISECONDS)
    }


    private fun trim() {
        synchronized(lock) {
            if (closed || activeServes > 0) return
            if (blocks.values.any { it.pins > 0 }) return
            log("debug", "trim: dropping the block table (gen=$gridGen, kept=${blocks.values.count { it.kept }})")
            dropAllBlocks(keepTail = true)
            pool.trim()
        }
    }

    private fun bufferedAhead(): Long {
        val t = total
        if (mode != SessionMode.Parallel || t == null) return 0
        var pos = lastCursor
        var primary: Reader? = null
        for (r in readers.values) if (!r.closed && (primary == null || r.seq > primary.seq)) primary = r
        if (primary != null) pos = primary.cursor
        var ahead = 0L
        while (pos < t) {
            val b = blocks[grid.indexOf(pos)] ?: break
            val rel = (pos - b.start).toInt()
            if (rel < b.base) break
            val avail = b.base + b.received - rel
            if (avail <= 0) break
            ahead += avail
            pos += avail
            if (!b.isDone) break
        }
        return ahead
    }






    private suspend fun servePassthrough(res: PlayerResponse, head: ResponseHead, arrivedAt: Long = 0, initial: UpstreamResponse? = null) {
        val run = Run()
        synchronized(lock) { passthroughs.add(run) }
        val reg = res.onClose { run.cancel() }
        try {
            var up: UpstreamResponse? = initial
            var attempt = 0
            while (attempt < 3 && up == null) {
                val gen: Int
                val curLink: ResolvedSource
                synchronized(lock) {
                    gen = linkGen
                    curLink = link ?: throw AccelException(AccelErrorCode.Internal, "no link")
                }
                val headers = buildUpstreamHeaders(
                    UpstreamHeaderInput(url = curLink.url, sourceUrl = sourceUrl, headers = opts.headers, cdnHeaders = opts.cdnHeaders, userAgent = opts.userAgent),
                )
                val r = upstream.get(curLink.url, headers) { run.attach(it) }
                val status = r.status
                if (status == 200) {
                    up = r
                    break
                }
                r.drainAndClose()
                val cls = classifyChunkStatus(status)
                if (cls == ChunkStatusClass.Expired && opts.reresolveOnExpire && attempt < 2) {
                    refreshLink(gen)
                    attempt++
                    continue
                }
                throw AccelException(if (cls == ChunkStatusClass.Expired) AccelErrorCode.LinkExpired else AccelErrorCode.BadStatus, "upstream answered HTTP $status", status = status)
            }
            val body = up ?: throw AccelException(AccelErrorCode.BadStatus, "upstream did not answer 200")
            try {
                res.writeHead(head.status, head.headers)
                val input = body.body
                val buf = ByteArray(64 * 1024)
                var first = true
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    synchronized(lock) {
                        if (firstUpstreamAt < 0) firstUpstreamAt = nowMs() - bornAt
                        downloaded += n
                        meter.add(n.toLong())
                    }
                    if (!res.write(buf, 0, n)) {
                        run.cancel()
                        return
                    }
                    if (first) {
                        first = false
                        synchronized(lock) { noteServed(0, arrivedAt) }
                    }
                }
                res.end()
            } finally {
                body.close()
            }
        } catch (e: CancellationException) {
            res.abort()
            throw e
        } catch (e: Throwable) {
            val err = e.toAccelException()
            if (err.code != AccelErrorCode.Aborted) {
                synchronized(lock) { lastError = err.code.wire }
                log("warn", "passthrough failed: ${redactText(err.message ?: "")} (${err.code.wire})")
            }
            if (!res.headSent && !res.isClosed) res.sendError(502, err.code.wire, err.message ?: err.code.wire) else res.abort()
        } finally {
            reg.close()
            synchronized(lock) { passthroughs.remove(run) }
            run.cancel()
        }
    }

    private companion object {

        const val OVERLOAD_REQUEUE_MS = 150L


        val LEAD_WAIT = Any()


        val LEAD_STOP = Any()


        const val LEAD_POLL_MS = 50L
    }
}

