package com.gugaart.ui.danmaku

import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import com.gugugaga.core.TransportResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.time.TimeSource












data class RelayRequest(val method: String, val target: String, val body: String?, val headers: Map<String, String>)


data class RelayResponse(val status: Int, val body: String, val contentType: String = "application/json; charset=utf-8")


fun interface RelayHost {
    fun start(handle: suspend (RelayRequest) -> RelayResponse): String
}


fun encodeId(slot: Int, id: Long): Long = id * DANMAKU_SLOTS + slot


fun decodeId(n: Long): Pair<Int, Long> = n.mod(DANMAKU_SLOTS.toLong()).toInt() to n.floorDiv(DANMAKU_SLOTS.toLong())


fun encodeTextId(slot: Int, id: String): String = id.toLongOrNull()?.let { encodeId(slot, it).toString() } ?: "g$slot-$id"

fun decodeTextId(id: String): Pair<Int, String>? {
    id.toLongOrNull()?.let { n -> return decodeId(n).let { (s, v) -> s to v.toString() } }
    val m = Regex("^g(\\d{1,2})-(.*)$").matchEntire(id) ?: return null
    return m.groupValues[1].toInt() to m.groupValues[2]
}

private val ID_KEYS = setOf("animeId", "episodeId", "bangumiId")


fun rewriteIds(e: JsonElement, slot: Int): JsonElement = when (e) {
    is JsonObject -> JsonObject(e.mapValues { (k, v) -> if (k in ID_KEYS && v is JsonPrimitive) rewriteId(v, slot) else rewriteIds(v, slot) })
    is JsonArray -> JsonArray(e.map { rewriteIds(it, slot) })
    else -> e
}

private fun rewriteId(v: JsonPrimitive, slot: Int): JsonPrimitive = when {
    v.isString -> JsonPrimitive(encodeTextId(slot, v.content))
    v.longOrNull != null -> JsonPrimitive(encodeId(slot, v.longOrNull!!))
    else -> v
}

private fun parseObject(text: String): JsonObject? = try {
    Json.parseToJsonElement(text) as? JsonObject
} catch (_: Exception) {
    null
}

private fun ok(r: TransportResponse?): Boolean = r != null && r.status in 200..299


private fun hasItems(r: TransportResponse?, key: String): Boolean = ok(r) && ((parseObject(r!!.text)?.get(key) as? JsonArray)?.isNotEmpty() == true)

private fun error(status: Int, message: String) = RelayResponse(status, """{"errorCode":$status,"success":false,"errorMessage":"$message"}""")




class DanmakuRelayHandler(
    private val servers: suspend () -> List<DanmakuServer>,
    private val transport: Transport,

    private val graceMs: Long = 1_200,

    private val searchTimeoutMs: Long = 27_000,

    private val commentTimeoutMs: Long = 44_000,
) {
    suspend fun handle(req: RelayRequest): RelayResponse {
        val list = servers()
        if (list.isEmpty()) return error(503, "no danmaku server")
        val path = req.target.substringBefore('?')
        return when {
            path == "/match" && req.method.equals("POST", ignoreCase = true) -> race(list, req)
            path.startsWith("/search/") -> gather(list, req, "animes")
            path.startsWith("/bangumi/") -> routed(list, req, "/bangumi/", rewrite = true)
            path.startsWith("/comment/") -> routed(list, req, "/comment/", rewrite = false)

            else -> one(list.first(), req, req.target, searchTimeoutMs, rewrite = true)
        }
    }

    private suspend fun send(s: DanmakuServer, req: RelayRequest, target: String, timeoutMs: Long): TransportResponse? = try {
        val headers = LinkedHashMap<String, String>()
        req.headers["user-agent"]?.let { headers["User-Agent"] = it }
        req.headers["content-type"]?.let { headers["Content-Type"] = it }
        headers["Accept"] = "application/json"
        withTimeoutOrNull(timeoutMs) {
            transport.execute(TransportRequest(url = s.url.trimEnd('/') + target, method = req.method.uppercase(), headers = headers, body = req.body, timeoutMs = timeoutMs))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun one(s: DanmakuServer, req: RelayRequest, target: String, timeoutMs: Long, rewrite: Boolean): RelayResponse {
        val r = send(s, req, target, timeoutMs) ?: return error(502, "danmaku server unreachable")
        if (!rewrite || !ok(r)) return RelayResponse(r.status, r.text)
        val j = try {
            Json.parseToJsonElement(r.text)
        } catch (_: Exception) {
            return RelayResponse(r.status, r.text)
        }
        return RelayResponse(r.status, rewriteIds(j, s.slot).toString())
    }


    private suspend fun routed(list: List<DanmakuServer>, req: RelayRequest, prefix: String, rewrite: Boolean): RelayResponse {
        val path = req.target.substringBefore('?')
        val query = req.target.substringAfter('?', "")
        val (slot, id) = decodeTextId(decodePath(path.removePrefix(prefix))) ?: return error(404, "unknown id")
        val s = list.firstOrNull { it.slot == slot } ?: return error(404, "unknown id")
        val target = prefix + encodePath(id) + if (query.isNotEmpty()) "?$query" else ""
        return one(s, req, target, if (prefix == "/comment/") commentTimeoutMs else searchTimeoutMs, rewrite)
    }


    private suspend fun gather(list: List<DanmakuServer>, req: RelayRequest, key: String): RelayResponse = coroutineScope {
        val ch = Channel<Pair<DanmakuServer, TransportResponse?>>(list.size)
        val jobs = list.map { s -> launch { ch.send(s to send(s, req, req.target, searchTimeoutMs)) } }
        val got = ArrayList<Pair<DanmakuServer, TransportResponse?>>()
        var firstHit: TimeSource.Monotonic.ValueTimeMark? = null
        while (got.size < list.size) {
            val hit = firstHit
            val next = if (hit == null) {
                ch.receive()
            } else {
                val left = graceMs - hit.elapsedNow().inWholeMilliseconds
                if (left <= 0) break
                withTimeoutOrNull(left) { ch.receive() } ?: break
            }
            got += next
            if (firstHit == null && hasItems(next.second, key)) firstHit = TimeSource.Monotonic.markNow()
        }
        jobs.forEach { it.cancel() }
        merge(got, key, extra = emptyMap())
    }


    private suspend fun race(list: List<DanmakuServer>, req: RelayRequest): RelayResponse = coroutineScope {
        val ch = Channel<Pair<DanmakuServer, TransportResponse?>>(list.size)
        val jobs = list.map { s -> launch { ch.send(s to send(s, req, req.target, searchTimeoutMs)) } }
        val got = ArrayList<Pair<DanmakuServer, TransportResponse?>>()
        var winner: RelayResponse? = null
        while (got.size < list.size) {
            val next = ch.receive()
            got += next
            val (s, r) = next
            val o = if (ok(r)) parseObject(r!!.text) else null
            if (o != null && (o["isMatched"] as? JsonPrimitive)?.booleanOrNull == true && (o["matches"] as? JsonArray)?.isNotEmpty() == true) {
                winner = RelayResponse(r!!.status, rewriteIds(o, s.slot).toString())
                break
            }
        }
        jobs.forEach { it.cancel() }
        winner ?: merge(got, "matches", extra = mapOf("isMatched" to JsonPrimitive(false)))
    }


    private fun merge(got: List<Pair<DanmakuServer, TransportResponse?>>, key: String, extra: Map<String, JsonElement>): RelayResponse {
        val okOnes = got.mapNotNull { (s, r) -> if (ok(r)) parseObject(r!!.text)?.let { s to it } else null }
        if (okOnes.isEmpty()) {
            val first = got.firstNotNullOfOrNull { it.second }
            return if (first != null) RelayResponse(first.status, first.text) else error(502, "danmaku server unreachable")
        }
        val (baseSlot, base) = okOnes.first()
        val items = okOnes.flatMap { (s, o) -> (o[key] as? JsonArray).orEmpty().map { rewriteIds(it, s.slot) } }
        val merged = LinkedHashMap<String, JsonElement>()
        for ((k, v) in base) merged[k] = if (k == key) JsonArray(items) else rewriteIds(v, baseSlot.slot)
        if (key !in merged) merged[key] = JsonArray(items)
        merged.putAll(extra)
        return RelayResponse(200, JsonObject(merged).toString())
    }
}

private fun decodePath(s: String): String = com.gugugaga.core.decodeURIComponentLenient(s)

private fun encodePath(s: String): String = com.gugugaga.core.encodeURIComponent(s)





object DanmakuRelay {
    private var host: RelayHost? = null
    private var handler: DanmakuRelayHandler? = null
    private var base: String? = null
    private val lock = Mutex()

    fun install(host: RelayHost, transport: Transport) {
        this.host = host
        handler = DanmakuRelayHandler({ DanmakuServers.current() }, transport)
    }

    suspend fun activeBase(): String? {
        if (DanmakuServers.current().size < 2) return null
        val h = host ?: return null
        val handle = handler ?: return null
        return lock.withLock {
            base ?: try {
                h.start { req -> handle.handle(req) }.also { base = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }
}
