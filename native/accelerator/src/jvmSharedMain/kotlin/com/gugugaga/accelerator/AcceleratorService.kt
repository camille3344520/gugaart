package com.gugugaga.accelerator

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.security.SecureRandom
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicInteger


private const val OPEN_TIMEOUT_MS = 30_000L








internal class AcceleratorService(
    defaults: AccelOptions = AccelOptions(),
    private val maxSessions: Int = 16,
    private val log: AccelLogger? = null,
    private val maxWindowBytes: Long = Long.MAX_VALUE,
    private val fixedPort: Int = 0,




    private val probeHead: () -> Boolean = { System.getProperty("gugu.accel.probeHead") != "false" },





    private val onBlockingStep: ((String) -> Unit)? = null,




    private val tailIndex: () -> Boolean = { System.getProperty("gugu.accel.tailIndex") != "false" },
) {
    private val lock = Any()
    private var defaults: AccelOptions = defaults
    private val sessions = LinkedHashMap<String, Session>()
    private val lastActive = HashMap<String, Long>()
    private var server: LoopbackServer? = null
    private var disposed = false
    private val random = SecureRandom()


    private val hostLimits = HostLimits()


    internal fun hostLimitsForTest(): HostLimits = hostLimits


    internal var proxyDetector: () -> AccelProxy? = { null }


    internal var dns: okhttp3.Dns? = null


    internal var socketFactory: javax.net.SocketFactory? = null


    internal var nodeSources: List<NodeSource> = defaultNodeSources()
    internal var nodeProber: NodeProber = defaultNodeProber()
    private val nodeScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob())


    private val nodes: NodePicker by lazy {
        NodePicker(kotlinx.coroutines.CoroutineScope(nodeScope.coroutineContext + dispatcher), nodeSources, nodeProber, redactingLog)
    }


    internal fun nodesForTest(): NodePicker = nodes


    private fun upstreamDns(): okhttp3.Dns = nodes.pinnedDns(dns ?: okhttp3.Dns.SYSTEM)

    private val threadCounter = AtomicInteger()

    private val onIoThreadFlag = ThreadLocal<Boolean>()
    private val threadFactory = ThreadFactory { r ->
        Thread(
            {
                onIoThreadFlag.set(true)
                r.run()
            },
            "gugu-accel-${threadCounter.incrementAndGet()}",
        ).apply { isDaemon = true }
    }
    private val ioExecutor = Executors.newCachedThreadPool(threadFactory)
    private val dispatcher = ioExecutor.asCoroutineDispatcher()
    private val scheduler = ScheduledThreadPoolExecutor(1, ThreadFactory { r -> Thread(r, "gugu-accel-timer").apply { isDaemon = true } }).apply {
        removeOnCancelPolicy = true
    }

    private val redactingLog: AccelLogger = { level, message -> log?.invoke(level, redactText(message)) }


    val origin: String? get() = synchronized(lock) { server?.origin }

    val sessionCount: Int get() = synchronized(lock) { sessions.size }


    val playerConnections: Int get() = synchronized(lock) { server?.connections() ?: 0 }

    suspend fun open(sourceUrl: String, opts: AccelOptions? = null): AccelSession {
        if (synchronized(lock) { disposed }) throw AccelException(AccelErrorCode.Closed, "accelerator disposed")
        val merged = synchronized(lock) { defaults }.overlay(opts)
        var options = merged.normalize()
        if (options.windowBytes > maxWindowBytes) options = options.copy(windowBytes = maxOf(maxWindowBytes, 2L * options.chunkBytes))




        return withContext(dispatcher) { openOnIo(sourceUrl, options) }
    }

    private suspend fun openOnIo(sourceUrl: String, options: NormalizedOptions): AccelSession {
        blockingStep("open")
        val srv = ensureServer()

        val tracker = ConnectionTracker()
        val proxy = if (options.proxyMode == PROXY_MODE_DIRECT) null else proxyDetector()
        val upstream = Upstream(maxOf(options.threads, options.maxConnections) + 4, options.stallTimeoutMs, tracker, options.tlsCa, proxy, options.proxyMode == PROXY_MODE_AUTO, redactingLog, upstreamDns(), socketFactory)
        val resolveStart = System.nanoTime()
        val link = try {
            withTimeout(OPEN_TIMEOUT_MS) {


                val headBytes = if (probeHead()) (if (options.headBytes > 0) options.headChunkBytes else options.chunkBytes).toLong() else 1L
                resolveWithRetry(ResolveParams(sourceUrl, options.headers, options.cdnHeaders, options.userAgent, options.maxRedirects, upstream, headBytes))
            }
        } catch (e: TimeoutCancellationException) {
            upstream.shutdown()
            throw AccelException(AccelErrorCode.Timeout, "open timed out after ${OPEN_TIMEOUT_MS}ms")
        } catch (e: Throwable) {
            upstream.shutdown()
            val err = e.toAccelException()
            redactingLog("warn", "open failed for ${redactUrl(sourceUrl)}: ${err.code.wire} ${err.message}")
            throw err
        }
        if (synchronized(lock) { disposed }) {
            link.head?.response?.close()
            upstream.shutdown()
            throw AccelException(AccelErrorCode.Closed, "accelerator disposed")
        }
        blockingStep("resolved")

        val id = ByteArray(16).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val session = Session(
            SessionInit(
                id = id, sourceUrl = sourceUrl, link = link, opts = options, upstream = upstream, tracker = tracker,
                dispatcher = dispatcher, scheduler = scheduler, log = redactingLog, onIdle = { dropSession(it.id, "idle timeout") },
                hostLimits = hostLimits, viaProxy = hostOf(link.url)?.let(upstream::routesViaProxy) ?: false,
                tailIndex = tailIndex, nodes = nodes,
            ),
        )

        register(session)
        val cdnHost = hostOf(link.url)
        val route = cdnHost?.let(upstream::routeLabel) ?: "直连"
        val info = session.info("${srv.origin}/s/$id").copy(
            resolveMs = (System.nanoTime() - resolveStart) / 1_000_000,
            viaProxy = cdnHost?.let(upstream::routesViaProxy) ?: false, route = route,
            hostConnectionLimit = cdnHost?.let { hostLimits.peek(it)?.limit },
        )
        redactingLog("info", "session ${id.take(6)}.. opened for ${redactUrl(sourceUrl)} (mode=${info.mode.wire}, hops=${info.redirects.size}, total=${info.totalBytes}, threads=${info.threads}, resolve=${info.resolveMs}ms, 线路=$route${if (proxy != null) " · ${proxy.type}代理(${proxy.source})" else ""}${info.hostConnectionLimit?.let { ", host cap $it" } ?: ""})")
        return info
    }






    suspend fun openLazy(sourceUrl: String, opts: AccelOptions? = null, firstUrl: String? = null): AccelSession {
        if (synchronized(lock) { disposed }) throw AccelException(AccelErrorCode.Closed, "accelerator disposed")
        for (u in listOfNotNull(sourceUrl, firstUrl)) {
            if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(u) || hostOf(u).isNullOrEmpty()) {
                throw AccelException(AccelErrorCode.InvalidUrl, "source url must be an absolute http(s) URL")
            }
        }
        val merged = synchronized(lock) { defaults }.overlay(opts)
        var options = merged.normalize()
        if (options.windowBytes > maxWindowBytes) options = options.copy(windowBytes = maxOf(maxWindowBytes, 2L * options.chunkBytes))
        return withContext(dispatcher) {
            blockingStep("open")
            val srv = ensureServer()
            val tracker = ConnectionTracker()
            val proxy = if (options.proxyMode == PROXY_MODE_DIRECT) null else proxyDetector()
            val upstream = Upstream(MAX_CONNECTIONS + 4, options.stallTimeoutMs, tracker, options.tlsCa, proxy, options.proxyMode == PROXY_MODE_AUTO, redactingLog, upstreamDns(), socketFactory)
            val id = ByteArray(16).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
            val session = Session(
                SessionInit(
                    id = id, sourceUrl = sourceUrl, link = null, opts = options, upstream = upstream, tracker = tracker,
                    dispatcher = dispatcher, scheduler = scheduler, log = redactingLog, onIdle = { dropSession(it.id, "idle timeout") },
                    hostLimits = hostLimits, viaProxy = hostOf(firstUrl ?: sourceUrl)?.let(upstream::routesViaProxy) ?: false,
                    tailIndex = tailIndex, firstUrl = firstUrl?.takeIf { it != sourceUrl }, nodes = nodes,
                ),
            )
            register(session)
            val host = hostOf(firstUrl ?: sourceUrl)
            val info = session.info("${srv.origin}/s/$id").copy(
                viaProxy = host?.let(upstream::routesViaProxy) ?: false, route = host?.let(upstream::routeLabel) ?: "直连",
                hostConnectionLimit = host?.let { hostLimits.peek(it)?.limit },
            )
            redactingLog("info", "session ${id.take(6)}.. opened lazily for ${redactUrl(sourceUrl)}${if (firstUrl != null && firstUrl != sourceUrl) " (first hop known)" else ""} (passthroughFirst=${options.passthroughFirst}, threads=${options.threads}..${options.maxConnections}, target ${mbps(options.engageTargetBps.toDouble())})")
            info
        }
    }


    private fun register(session: Session) {
        val victims = ArrayList<Session>()
        synchronized(lock) {
            while (sessions.size >= maxSessions) {
                val victim = lastActive.entries
                    .sortedWith(compareBy({ if (sessions[it.key]?.busy == true) 1 else 0 }, { it.value }))
                    .firstOrNull()?.key ?: break
                sessions.remove(victim)?.let { victims.add(it) }
                lastActive.remove(victim)
            }
            sessions[session.id] = session
            lastActive[session.id] = System.currentTimeMillis()
        }
        for (v in victims) {
            v.close()
            redactingLog("info", "session ${v.id.take(6)}.. closed: evicted (too many sessions)")
        }
    }

    fun stats(sessionId: String): AccelStats? = synchronized(lock) { sessions[sessionId] }?.stats()

    fun close(sessionId: String) = onIoThread {
        blockingStep("release")
        dropSession(sessionId, "closed by caller")
    }

    fun setDefaults(opts: AccelOptions) {
        synchronized(lock) { defaults = defaults.overlay(opts) }
    }


    fun dispose() {
        val all: List<Session>
        val srv: LoopbackServer?
        synchronized(lock) {
            disposed = true
            all = sessions.values.toList()
            sessions.clear()
            lastActive.clear()
            srv = server
            server = null
        }


        onIoThread {
            blockingStep("dispose")
            for (s in all) s.close()
            srv?.close()
        }
        nodeScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        scheduler.shutdownNow()
        ioExecutor.shutdownNow()
    }



    private fun blockingStep(what: String) {
        onBlockingStep?.invoke(what)
    }






    private fun <T> onIoThread(block: () -> T): T {
        if (onIoThreadFlag.get() == true) return block()
        val task = try {
            ioExecutor.submit(Callable { block() })
        } catch (_: RejectedExecutionException) {
            return block()
        }
        return try {
            task.get()
        } catch (e: ExecutionException) {
            throw (e.cause as? RuntimeException) ?: RuntimeException(e.cause)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw AccelException(AccelErrorCode.Closed, "interrupted while closing")
        }
    }

    private fun dropSession(id: String, why: String) {
        val s = synchronized(lock) {
            lastActive.remove(id)
            sessions.remove(id)
        } ?: return
        s.close()
        redactingLog("info", "session ${id.take(6)}.. closed: $why")
    }

    private fun ensureServer(): LoopbackServer = synchronized(lock) {
        server ?: LoopbackServer(dispatcher, cors = true, bindPort = fixedPort) { sessionId, req, res ->
            val s = synchronized(lock) { sessions[sessionId]?.also { lastActive[sessionId] = System.currentTimeMillis() } }
            if (s == null) {
                res.sendError(404, "unknown_session", "unknown session")
            } else {
                try {
                    s.serve(req.method, req.headers["range"], req.headers["if-range"], res)
                } finally {
                    synchronized(lock) { if (lastActive.containsKey(sessionId)) lastActive[sessionId] = System.currentTimeMillis() }
                }
            }
        }.also { server = it }
    }
}
