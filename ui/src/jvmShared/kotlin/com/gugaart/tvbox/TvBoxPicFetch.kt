package com.gugaart.tvbox

import com.gugaart.ui.tvbox.TvBoxPic
import com.gugaart.ui.tvbox.TvBoxPicHeaders
import com.gugaart.ui.tvbox.tvboxPicHeadersFor
import com.gugugaga.core.platformTmdbHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import kotlinx.coroutines.withTimeoutOrNull







private const val PIC_TIMEOUT_MS = 15_000L


private const val PIC_MAX_BYTES = 8 * 1024 * 1024

private const val PIC_MAX_REDIRECTS = 5

private val REDIRECT_STATUS = setOf(301, 302, 303, 307, 308)





fun tvboxPicFetcher(timeoutMs: Long = PIC_TIMEOUT_MS, maxBytes: Int = PIC_MAX_BYTES): suspend (String) -> ByteArray? {

    val client by lazy { platformTmdbHttpClient().config { followRedirects = false } }
    return { url ->
        when {
            url.startsWith("data:", ignoreCase = true) -> dataPicture(url, maxBytes)
            url.startsWith("file:", ignoreCase = true) || url.startsWith("jar:", ignoreCase = true) -> throw IOException("封面地址不支持")
            else -> TvBoxPicHeaders.of(url)?.let { headers ->


                withTimeoutOrNull(timeoutMs) { download(client, url, TvBoxPic(null, headers).fetchHeaders, maxBytes) } ?: throw IOException("封面超时")
            }
        }
    }
}

private suspend fun download(client: HttpClient, url: String, headers: Map<String, String>, maxBytes: Int): ByteArray {
    val origin = URL(url)
    var current = origin
    var send = headers
    var redirects = 0
    while (true) {
        var location: String? = null
        val body = client.prepareGet(current.toString()) {
            header(HttpHeaders.Accept, "image/*,*/*;q=0.5")
            send.forEach { (k, v) -> header(k, asciiHeaderValue(v)) }
        }.execute { response ->
            val status = response.status.value
            when {
                status in REDIRECT_STATUS -> {
                    location = response.headers[HttpHeaders.Location] ?: throw IOException("封面 HTTP $status")
                    null
                }
                response.status.isSuccess() -> readAtMost(response, maxBytes)
                else -> throw IOException("封面 HTTP $status")
            }
        }
        if (body != null) return body
        if (++redirects > PIC_MAX_REDIRECTS) throw IOException("封面跳转次数太多")
        @Suppress("DEPRECATION")
        val next = URL(current, location!!)
        if (next.protocol != "http" && next.protocol != "https") throw IOException("封面跳转地址不支持")

        if (!next.host.equals(origin.host, ignoreCase = true) || (origin.protocol == "https" && next.protocol == "http")) {
            send = TvBoxPic(null, tvboxPicHeadersFor(next.toString(), null).orEmpty()).fetchHeaders
        }
        current = next
    }
}


private suspend fun readAtMost(response: HttpResponse, maxBytes: Int): ByteArray {
    val declared = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
    if (declared != null && declared > maxBytes) throw IOException("封面太大")
    val channel = response.bodyAsChannel()
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val n = channel.readAvailable(buffer, 0, buffer.size)
        if (n < 0) break
        out.write(buffer, 0, n)
        if (out.size() > maxBytes) throw IOException("封面太大")
    }
    return out.toByteArray()
}


private fun dataPicture(url: String, maxBytes: Int): ByteArray {

    if (url.length > maxBytes * 3L + 256) throw IOException("封面太大")
    val comma = url.indexOf(',')
    if (comma < 0) throw IOException("封面 data: 写法不对")
    val meta = url.substring("data:".length, comma).split(';').map { it.trim() }
    if (!meta.first().startsWith("image/", ignoreCase = true)) throw IOException("data: 里不是图片")
    val payload = percentDecoded(url.substring(comma + 1))
    val bytes = if (meta.drop(1).any { it.equals("base64", ignoreCase = true) }) {
        decodeBase64Lenient(payload.decodeToString()) ?: throw IOException("封面 base64 解不开")
    } else {
        payload
    }
    if (bytes.isEmpty()) throw IOException("封面是空的")
    if (bytes.size > maxBytes) throw IOException("封面太大")
    return bytes
}


private fun percentDecoded(text: String): ByteArray {
    val raw = text.encodeToByteArray()
    if ('%' !in text) return raw
    val out = ByteArrayOutputStream(raw.size)
    var i = 0
    while (i < raw.size) {
        if (raw[i] == '%'.code.toByte() && i + 2 < raw.size) {
            val high = Character.digit(raw[i + 1].toInt().toChar(), 16)
            val low = Character.digit(raw[i + 2].toInt().toChar(), 16)
            if (high >= 0 && low >= 0) {
                out.write(high * 16 + low)
                i += 3
                continue
            }
        }
        out.write(raw[i].toInt())
        i++
    }
    return out.toByteArray()
}
