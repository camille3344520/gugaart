package com.gugugaga.accelerator

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit















internal const val PROBE_BYTES = 4L * 1024 * 1024


internal const val PROBE_TIME_MS = 2_500L


internal const val PICK_MARGIN = 1.3


internal const val PIN_MS = 15 * 60_000L


internal const val REPICK_GAP_MS = 60_000L


internal const val MAX_CANDIDATES = 6


internal fun interface NodeSource {
    suspend fun lookup(host: String): List<InetAddress>
}


internal data class NodeProbe(val ip: InetAddress, val bps: Double)


internal data class NodePin(val ip: InetAddress, val bps: Double, val until: Long)





internal typealias NodeProber = suspend (url: String, ip: InetAddress, headers: Map<String, String>, from: Long) -> Double


internal class NodePicker(
    private val scope: CoroutineScope,
    private val sources: List<NodeSource>,
    private val prober: NodeProber,
    private val log: AccelLogger = { _, _ -> },
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private val pins = ConcurrentHashMap<String, NodePin>()
    private val lastPick = ConcurrentHashMap<String, Long>()
    private val running = ConcurrentHashMap.newKeySet<String>()


    private val history = ConcurrentHashMap<String, MutableMap<String, Pair<InetAddress, Double>>>()


    fun pinned(host: String): NodePin? {
        val p = pins[host.lowercase()] ?: return null
        if (clock() > p.until) {
            pins.remove(host.lowercase(), p)
            return null
        }
        return p
    }






    fun requestPick(host: String, url: String, headers: Map<String, String>, from: Long, currentBps: Double, targetBps: Double = 0.0, onPinned: () -> Unit = {}) {
        val h = host.lowercase()
        val now = clock()
        val last = lastPick[h]
        if (last != null && now - last < REPICK_GAP_MS) return
        if (!running.add(h)) return
        lastPick[h] = now
        scope.launch {
            try {
                if (pick(h, url, headers, from, currentBps, targetBps)) onPinned()
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                log("debug", "node pick for $h failed: ${e.javaClass.simpleName}")
            } finally {
                running.remove(h)
            }
        }
    }


    internal suspend fun pick(host: String, url: String, headers: Map<String, String>, from: Long, currentBps: Double, targetBps: Double = 0.0): Boolean {
        val current = pinned(host)?.ip
        val found = LinkedHashMap<String, InetAddress>()

        current?.let { found[it.hostAddress] = it }
        val lists = coroutineScope { sources.map { s -> async { runCatching { withTimeoutOrNull(3_000) { s.lookup(host) } }.getOrNull().orEmpty() } }.awaitAll() }
        val system = lists.firstOrNull().orEmpty()
        for (ip in system) found.putIfAbsent(ip.hostAddress, ip)
        history[host]?.values?.sortedByDescending { it.second }?.forEach { (ip, _) -> found.putIfAbsent(ip.hostAddress, ip) }
        for (l in lists.drop(1)) for (ip in l) found.putIfAbsent(ip.hostAddress, ip)
        val baselineIp = current ?: system.firstOrNull()
        val candidates = found.values.take(MAX_CANDIDATES)
        if (candidates.size <= 1) {
            log("debug", "node pick for $host: one node only (${candidates.firstOrNull()?.let(::ipText) ?: "?"}), nothing to compare")
            return false
        }
        val results = ArrayList<NodeProbe>()
        for (ip in candidates) {
            val bps = runCatching { prober(url, ip, headers, from) }
                .onFailure { e -> if (e is kotlinx.coroutines.CancellationException) throw e; log("debug", "node probe ${ipText(ip)} failed: ${e.javaClass.simpleName} ${redactText(e.message ?: "")}") }
                .getOrDefault(0.0)
            results += NodeProbe(ip, bps)
            if (bps > 0) history.getOrPut(host) { ConcurrentHashMap() }.merge(ip.hostAddress, ip to bps) { a, b -> if (b.second > a.second) b else a }
        }
        val base = results.firstOrNull { it.ip.hostAddress == baselineIp?.hostAddress }?.bps?.takeIf { it > 0 } ?: currentBps
        val best = results.filter { it.bps > 0 }.maxByOrNull { it.bps }
        log("info", "节点优选 $host: " + results.joinToString("，") { "${ipText(it.ip)} ${if (it.bps > 0) mbps(it.bps) else "失败"}" })


        if (targetBps > 0 && base >= targetBps) {
            log("info", "节点优选 $host: 现在的节点不慢（${mbps(base)}），不换")
            return false
        }
        if (best == null || best.ip.hostAddress == baselineIp?.hostAddress || best.bps < base * PICK_MARGIN) return false
        pins[host] = NodePin(best.ip, best.bps, clock() + PIN_MS)
        log("info", "节点优选 $host: 换到 ${ipText(best.ip)}（${mbps(best.bps)}，原来 ${mbps(base)}）")
        return true
    }


    fun pinnedDns(delegate: Dns): Dns = Dns { host -> pinned(host)?.let { listOf(it.ip) } ?: delegate.lookup(host) }
}


internal fun ipText(ip: InetAddress): String = if (ip is Inet6Address) "[${ip.hostAddress}]" else ip.hostAddress




internal val ECS_SUBNETS = listOf(
    "202.96.209.0/24",
    "202.106.0.0/24",
    "202.96.128.0/24",
    "211.136.112.0/24",
)

private val dohClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .proxy(java.net.Proxy.NO_PROXY)
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .callTimeout(3, TimeUnit.SECONDS)
        .build()
}

private fun ipLiterals(text: String): List<InetAddress> =
    Regex("""\b(\d{1,3}(?:\.\d{1,3}){3})\b""").findAll(text).mapNotNull { m ->
        val parts = m.groupValues[1].split('.').map { it.toInt() }
        if (parts.any { it > 255 }) null else runCatching { InetAddress.getByAddress(parts.map { it.toByte() }.toByteArray()) }.getOrNull()
    }.distinctBy { it.hostAddress }.toList()

private fun get(url: String): String? = runCatching {
    dohClient.newCall(Request.Builder().url(url).header("Accept", "application/dns-json").build()).execute().use { r ->
        if (r.isSuccessful) r.body.string() else null
    }
}.getOrNull()


internal fun defaultNodeSources(): List<NodeSource> = listOf(
    NodeSource { host -> runCatching { InetAddress.getAllByName(host).toList() }.getOrDefault(emptyList()) },
    NodeSource { host ->
        val q = java.net.URLEncoder.encode(host, "UTF-8")
        (listOf<String?>(null) + ECS_SUBNETS).flatMap { ecs ->
            val extra = ecs?.let { "&edns_client_subnet=" + java.net.URLEncoder.encode(it, "UTF-8") }.orEmpty()
            get("https://223.5.5.5/resolve?name=$q&type=1&short=1$extra")?.let(::ipLiterals).orEmpty()
        }.distinctBy { it.hostAddress }
    },
    NodeSource { host -> get("http://119.29.29.29/d?dn=" + java.net.URLEncoder.encode(host, "UTF-8"))?.let(::ipLiterals).orEmpty() },
)





internal fun defaultNodeProber(socketFactory: javax.net.SocketFactory? = null): NodeProber = { url, ip, headers, from ->
    val client = OkHttpClient.Builder()
        .proxy(java.net.Proxy.NO_PROXY)
        .apply { if (socketFactory != null) socketFactory(socketFactory) }
        .protocols(listOf(Protocol.HTTP_1_1))
        .dns { _ -> listOf(ip) }
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .connectTimeout(1_500, TimeUnit.MILLISECONDS)
        .readTimeout(PROBE_TIME_MS, TimeUnit.MILLISECONDS)
        .callTimeout(PROBE_TIME_MS + 2_000, TimeUnit.MILLISECONDS)
        .build()
    try {
        kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.IO) {
            val rb = Request.Builder().url(url)
            for ((k, v) in headers) rb.header(k, v)
            rb.header("Range", "bytes=$from-${from + PROBE_BYTES - 1}")
            client.newCall(rb.build()).execute().use { r ->
                if (r.code !in 200..299) return@use 0.0
                val input = r.body.byteStream()
                val buf = ByteArray(64 * 1024)
                val first = input.read(buf)
                if (first <= 0) return@use 0.0
                val t0 = System.nanoTime()
                var got = 0L
                val deadline = t0 + PROBE_TIME_MS * 1_000_000
                while (got < PROBE_BYTES - first && System.nanoTime() < deadline) {
                    val n = input.read(buf)
                    if (n < 0) break
                    got += n
                }
                val sec = (System.nanoTime() - t0) / 1e9
                if (sec <= 0.0 || got <= 0) 0.0 else got / sec
            }
        }
    } finally {
        client.connectionPool.evictAll()
        client.dispatcher.executorService.shutdown()
    }
}
