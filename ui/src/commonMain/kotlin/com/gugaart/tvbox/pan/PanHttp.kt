package com.gugaart.tvbox.pan

import com.gugugaga.core.platformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout


class PanRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
) {
    val bodyText: String? get() = body?.decodeToString()

    override fun toString(): String = "PanRequest($method ${PanRedact.url(url)} headers=${headers.keys} body=${body?.size ?: 0}B)"
}


class PanResponse(
    val status: Int,
    val headers: Map<String, List<String>>,
    val body: ByteArray,

    val finalUrl: String,
) {
    val text: String by lazy { body.decodeToString() }

    fun header(name: String): String? = headers[name.lowercase()]?.firstOrNull()


    val setCookies: List<String> get() = headers["set-cookie"].orEmpty().flatMap { PanCookies.splitSetCookie(it) }

    override fun toString(): String = "PanResponse($status ${PanRedact.url(finalUrl)} ${body.size}B)"
}





fun interface PanHttp {
    suspend fun execute(request: PanRequest): PanResponse
}

internal suspend fun PanHttp.get(url: String, headers: Map<String, String> = emptyMap()): PanResponse =
    execute(PanRequest("GET", url, headers))

internal suspend fun PanHttp.postJson(url: String, json: String, headers: Map<String, String> = emptyMap()): PanResponse =
    execute(PanRequest("POST", url, headers + ("Content-Type" to "application/json;charset=UTF-8"), json.encodeToByteArray()))

internal suspend fun PanHttp.postForm(url: String, form: List<Pair<String, String>>, headers: Map<String, String> = emptyMap()): PanResponse =
    execute(PanRequest("POST", url, headers + ("Content-Type" to "application/x-www-form-urlencoded;charset=UTF-8"), formEncode(form).encodeToByteArray()))

private val sharedPanHttp: PanHttp by lazy { KtorPanHttp(platformHttpClient()) }


fun defaultPanHttp(): PanHttp = sharedPanHttp


class KtorPanHttp(private val client: HttpClient, private val timeoutMs: Long = 20_000) : PanHttp {
    override suspend fun execute(request: PanRequest): PanResponse {
        try {
            return withTimeout(timeoutMs) {
                val response = client.request {
                    method = HttpMethod.parse(request.method.uppercase())
                    url(request.url)
                    var contentType: ContentType? = null
                    for ((k, v) in request.headers) {
                        if (k.equals("Content-Type", ignoreCase = true)) {
                            contentType = runCatching { ContentType.parse(v) }.getOrNull()
                            continue
                        }
                        headers.append(k, v)
                    }
                    request.body?.let { setBody(ByteArrayContent(it, contentType ?: ContentType.Application.OctetStream)) }
                }
                val bytes: ByteArray = response.body()
                val headers = LinkedHashMap<String, MutableList<String>>()
                for ((name, values) in response.headers.entries()) headers.getOrPut(name.lowercase()) { ArrayList() }.addAll(values)
                PanResponse(response.status.value, headers, bytes, response.call.request.url.toString())
            }
        } catch (_: TimeoutCancellationException) {
            throw PanException(PanException.Reason.Network, "请求超时")
        } catch (e: CancellationException) {
            throw e
        } catch (e: PanException) {
            throw e
        } catch (e: Throwable) {

            throw PanException(PanException.Reason.Network, "网络错误：${e::class.simpleName ?: "error"}")
        }
    }
}


internal object PanRedact {
    fun url(url: String): String {
        val cut = url.indexOfAny(charArrayOf('?', '#'))
        return if (cut < 0) url else url.substring(0, cut) + "?…"
    }
}
