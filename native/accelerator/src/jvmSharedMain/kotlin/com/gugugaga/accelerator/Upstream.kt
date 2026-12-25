package com.gugugaga.accelerator

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.EventListener
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManager
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException


internal class ConnectionTracker {
    private val active = AtomicInteger(0)
    private val peakValue = AtomicInteger(0)

    fun open() {
        val n = active.incrementAndGet()
        peakValue.accumulateAndGet(n) { a, b -> maxOf(a, b) }
    }

    fun close() {
        active.updateAndGet { maxOf(0, it - 1) }
    }

    val current: Int get() = active.get()
    val peak: Int get() = peakValue.get()
}


private class CallInfo {
    @Volatile
    var connecting = false
}







internal class Upstream(
    maxSockets: Int,
    stallTimeoutMs: Long,
    private val tracker: ConnectionTracker,
    tlsCa: List<String> = emptyList(),

    private val proxy: AccelProxy? = null,

    private val proxyFallback: Boolean = true,
    private val log: AccelLogger = { _, _ -> },

    dns: okhttp3.Dns? = null,

    socketFactory: javax.net.SocketFactory? = null,
) {
    private val dispatcher = Dispatcher().apply {
        val limit = maxOf(64, maxSockets * 4)
        maxRequests = limit
        maxRequestsPerHost = limit
    }
    private val poolSize = maxSockets
    @Volatile private var pool = ConnectionPool(maxSockets, 15, TimeUnit.SECONDS)


    private val oldPools = java.util.concurrent.CopyOnWriteArrayList<ConnectionPool>()

    @Volatile private var client: OkHttpClient = OkHttpClient.Builder()

        .proxy(java.net.Proxy.NO_PROXY)
        .protocols(listOf(Protocol.HTTP_1_1))
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(stallTimeoutMs, TimeUnit.MILLISECONDS)
        .writeTimeout(stallTimeoutMs, TimeUnit.MILLISECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .dispatcher(dispatcher)
        .connectionPool(pool)
        .also { b -> if (dns != null) b.dns(dns) }
        .also { b -> if (socketFactory != null) b.socketFactory(socketFactory) }
        .eventListenerFactory { _ ->
            object : EventListener() {
                override fun connectStart(call: Call, inetSocketAddress: java.net.InetSocketAddress, proxy: java.net.Proxy) {
                    call.request().tag(CallInfo::class.java)?.connecting = true
                }
            }
        }
        .also { b ->

            val tm = trustManagerWithExtraCa(tlsCa) ?: return@also
            val ctx = SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(tm), null) }
            b.sslSocketFactory(ctx.socketFactory, tm)
        }
        .build()


    @Volatile private var proxied: OkHttpClient? = proxy?.let { p ->
        client.newBuilder().proxy(p.toJavaProxy()).apply { if (proxyFallback) connectTimeout(PROXY_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS) }.build()
    }


    private val directHosts = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()


    private val proxiedOk = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()


    fun routesViaProxy(host: String): Boolean =
        proxied != null && !proxy!!.bypasses(host) && host.lowercase() !in directHosts


    fun routeLabel(host: String): String = when {
        routesViaProxy(host) -> "代理"
        proxied != null && host.lowercase() in directHosts -> "直连（代理不可用）"
        else -> "直连"
    }







    suspend fun get(url: String, headers: Map<String, String>, onCall: (Call) -> Unit = {}): UpstreamResponse {
        val httpUrl = url.toHttpUrlOrNull() ?: throw AccelException(AccelErrorCode.InvalidUrl, "invalid upstream url")
        var staleRetryUsed = false
        val host = httpUrl.host.lowercase()
        while (true) {
            val viaProxy = routesViaProxy(host)
            val fastFail = viaProxy && proxyFallback && host !in proxiedOk
            val info = CallInfo()
            val rb = Request.Builder().url(httpUrl).get().tag(CallInfo::class.java, info)
            for ((k, v) in headers) rb.header(k, v)
            val call = (if (viaProxy) proxied!! else client).newCall(rb.build())
            onCall(call)
            tracker.open()
            try {
                val response = if (fastFail) {
                    kotlinx.coroutines.withTimeoutOrNull(PROXY_HEADERS_TIMEOUT_MS) { call.await() }
                        ?: run { call.cancel(); throw IOException("proxy: no response in $PROXY_HEADERS_TIMEOUT_MS ms") }
                } else {
                    call.await()
                }


                if (fastFail && (response.code == 502 || response.code == 503)) {
                    val code = response.code
                    response.close()
                    throw IOException("proxy answered HTTP $code")
                }
                if (viaProxy) proxiedOk.add(host)
                return UpstreamResponse(response, tracker)
            } catch (e: CancellationException) {
                tracker.close()
                call.cancel()
                throw e
            } catch (e: IOException) {
                tracker.close()
                if (fastFail && (!call.isCanceled() || e.message?.startsWith("proxy:") == true)) {

                    if (directHosts.add(host)) log("info", "system proxy unusable for a CDN host (${e.javaClass.simpleName}): direct from now on")
                    continue
                }
                if (!staleRetryUsed && !info.connecting && !call.isCanceled() && isStaleConnectionError(e)) {
                    staleRetryUsed = true
                    continue
                }
                throw e.toAccelException()
            }
        }
    }





    @Synchronized
    fun useFreshConnections() {
        val old = pool
        val fresh = ConnectionPool(poolSize, 15, TimeUnit.SECONDS)
        pool = fresh
        client = client.newBuilder().connectionPool(fresh).build()
        proxied = proxied?.newBuilder()?.connectionPool(fresh)?.build()
        oldPools += old
        old.evictAll()
    }


    fun shutdown() {
        dispatcher.cancelAll()
        pool.evictAll()
        for (p in oldPools) p.evictAll()
        dispatcher.executorService.shutdown()
    }

    val idleConnections: Int get() = pool.idleConnectionCount()
    val totalConnections: Int get() = pool.connectionCount()
}


internal fun AccelProxy.toJavaProxy(): java.net.Proxy =
    java.net.Proxy(if (type == "socks") java.net.Proxy.Type.SOCKS else java.net.Proxy.Type.HTTP, java.net.InetSocketAddress.createUnresolved(host, port))


internal const val PROXY_CONNECT_TIMEOUT_MS = 3_000L


internal const val PROXY_HEADERS_TIMEOUT_MS = 3_000L

private fun isStaleConnectionError(e: IOException): Boolean {
    if (e is ConnectException || e is UnknownHostException || e is SocketTimeoutException || e is SSLException) return false
    val m = e.message?.lowercase() ?: return true
    return m.contains("reset") || m.contains("broken pipe") || m.contains("unexpected end of stream") || m.contains("connection closed") ||
        m.contains("shutdown") || m.contains("eof")
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) {
            cont.resume(response) { _, _, _ -> response.close() }
        }

        override fun onFailure(call: Call, e: IOException) {
            cont.resumeWithException(e)
        }
    })
    cont.invokeOnCancellation { cancel() }
}


internal class UpstreamResponse(private val response: Response, private val tracker: ConnectionTracker) {
    private val closed = AtomicBoolean(false)

    val status: Int get() = response.code
    fun header(name: String): String? = response.header(name)

    private val responseBody get() = response.body


    val body: InputStream get() = responseBody.byteStream()


    fun drainAndClose(maxBytes: Int = 64 * 1024) {
        try {
            if (responseBody.contentLength() in 0..maxBytes.toLong()) {
                val buf = ByteArray(minOf(maxBytes, 8192))
                val input = responseBody.byteStream()
                var left = maxBytes
                while (left > 0) {
                    val n = input.read(buf, 0, minOf(buf.size, left))
                    if (n < 0) break
                    left -= n
                }
            }
        } catch (_: IOException) {

        } finally {
            close()
        }
    }


    fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                response.close()
            } finally {
                tracker.close()
            }
        }
    }
}
