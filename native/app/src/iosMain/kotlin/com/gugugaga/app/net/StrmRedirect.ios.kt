package com.gugugaga.app.net

import io.ktor.client.HttpClient
import io.ktor.client.engine.ProxyBuilder
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.takeFrom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout







actual suspend fun resolveRedirectOnce(url: String, headers: Map<String, String>, proxy: String?, timeoutMs: Int): String? {
    val client = HttpClient(Darwin) {
        followRedirects = false
        expectSuccess = false
        engine {
            configureSession { timeoutIntervalForRequest = timeoutMs / 1000.0 }
            proxy?.let { p -> runCatching { Url(p) }.getOrNull()?.takeIf { it.host.isNotEmpty() && it.port > 0 }?.let { this.proxy = ProxyBuilder.http(it) } }
        }
    }
    return try {
        withTimeout(timeoutMs.toLong()) {
            val target = encodeForRequest(url)
            val res = client.get(target) {
                headers.forEach { (k, v) -> header(k, v) }
                header(HttpHeaders.Range, "bytes=0-0")
            }
            val code = res.status.value
            val loc = res.headers[HttpHeaders.Location]
            lastStrmHopOutcome = if (code in 300..399 && !loc.isNullOrBlank()) "$code" else "HTTP $code"
            if (code in 300..399 && !loc.isNullOrBlank()) {
                URLBuilder(target).takeFrom(loc).buildString().takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            } else {
                null
            }
        }
    } catch (e: TimeoutCancellationException) {

        lastStrmHopOutcome = "Timeout"
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        lastStrmHopOutcome = e::class.simpleName ?: "error"
        null
    } finally {
        client.close()
    }
}
