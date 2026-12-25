package com.gugugaga.app.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL

actual suspend fun resolveRedirectOnce(url: String, headers: Map<String, String>, proxy: String?, timeoutMs: Int): String? =
    withContext(Dispatchers.IO) {
        try {
            val target = URL(encodeForRequest(url))
            val via = proxy?.let { runCatching { URI(it) }.getOrNull() }?.takeIf { it.host != null && it.port > 0 }
                ?.let { Proxy(Proxy.Type.HTTP, InetSocketAddress(it.host, it.port)) } ?: Proxy.NO_PROXY
            val c = target.openConnection(via) as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.setRequestProperty("Range", "bytes=0-0")
            try {
                val code = c.responseCode
                val loc = c.getHeaderField("Location")
                lastStrmHopOutcome = if (code in 300..399 && !loc.isNullOrBlank()) "$code" else "HTTP $code"
                if (code in 300..399 && !loc.isNullOrBlank()) {
                    URL(target, loc).toString().takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                } else {
                    null
                }
            } finally {
                runCatching { c.inputStream.close() }
                runCatching { c.errorStream?.close() }
                c.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastStrmHopOutcome = e::class.simpleName ?: "error"
            null
        }
    }
