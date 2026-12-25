package com.gugugaga.desktop.mpv

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.AsynchronousFileChannel
import java.nio.channels.CompletionHandler
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException


interface MpvTransport {

    suspend fun readLine(): String?
    suspend fun writeLine(line: String)
    fun close()
}









class PipeTransport private constructor(private val ch: AsynchronousFileChannel) : MpvTransport {
    private val readBuf = ByteBuffer.allocate(64 * 1024)
    private var acc = ByteArray(16 * 1024)
    private var accLen = 0
    private val writeLock = Mutex()

    companion object {

        fun open(pipe: String): PipeTransport =
            PipeTransport(AsynchronousFileChannel.open(Path.of(pipe), StandardOpenOption.READ, StandardOpenOption.WRITE))


        suspend fun connect(pipe: String, timeoutMs: Long = 8_000, isAlive: () -> Boolean = { true }): PipeTransport {
            val deadline = System.nanoTime() + timeoutMs * 1_000_000
            var last: Exception? = null
            while (System.nanoTime() < deadline) {
                if (!isAlive()) throw IOException("mpv exited before its IPC pipe was ready")
                try {
                    return open(pipe)
                } catch (e: IOException) {
                    last = e
                    delay(60)
                }
            }
            throw IOException("cannot connect to mpv IPC (${last?.message ?: "timeout"})")
        }
    }

    private suspend fun readChunk(): Int = suspendCancellableCoroutine { cont ->
        readBuf.clear()
        ch.read(readBuf, 0L, Unit, object : CompletionHandler<Int, Unit> {
            override fun completed(result: Int, attachment: Unit) = cont.resume(result)
            override fun failed(exc: Throwable, attachment: Unit) = cont.resumeWithException(exc)
        })
    }

    override suspend fun readLine(): String? {
        while (true) {
            for (i in 0 until accLen) {
                if (acc[i] == '\n'.code.toByte()) {
                    val line = String(acc, 0, i, Charsets.UTF_8)
                    System.arraycopy(acc, i + 1, acc, 0, accLen - i - 1)
                    accLen -= i + 1
                    return line
                }
            }
            val n = try {
                readChunk()
            } catch (_: IOException) {
                -1
            }
            if (n < 0) return null
            if (accLen + n > acc.size) acc = acc.copyOf(maxOf(acc.size * 2, accLen + n))
            readBuf.flip()
            readBuf.get(acc, accLen, n)
            accLen += n
        }
    }

    override suspend fun writeLine(line: String) = writeLock.withLock {
        val buf = ByteBuffer.wrap((line + "\n").toByteArray(Charsets.UTF_8))
        while (buf.hasRemaining()) {
            suspendCancellableCoroutine { cont ->
                ch.write(buf, 0L, Unit, object : CompletionHandler<Int, Unit> {
                    override fun completed(result: Int, attachment: Unit) = cont.resume(result)
                    override fun failed(exc: Throwable, attachment: Unit) = cont.resumeWithException(exc)
                })
            }
        }
    }

    override fun close() {
        runCatching { ch.close() }
    }
}


class MpvCommandException(val code: String, message: String) : IOException(message)


class MpvIpcClosedException(message: String) : IOException(message)

private val json = Json { ignoreUnknownKeys = true }


fun toJson(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is JsonElement -> v
    is String -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k.toString() to toJson(x) })
    is Iterable<*> -> JsonArray(v.map(::toJson))
    is Array<*> -> JsonArray(v.map(::toJson))
    else -> JsonPrimitive(v.toString())
}





class MpvIpc(
    private val transport: MpvTransport,
    scope: CoroutineScope,
    private val onEvent: (JsonObject) -> Unit,
    private val onClose: () -> Unit = {},
) {
    private val nextId = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<JsonElement?>>()
    @Volatile
    var closed = false
        private set
    private val reader: Job = scope.launch { readLoop() }

    private suspend fun readLoop() {
        try {
            while (true) {
                val line = transport.readLine() ?: break
                if (line.isBlank()) continue
                val msg = runCatching { json.parseToJsonElement(line) as? JsonObject }.getOrNull() ?: continue
                val rid = (msg["request_id"] as? JsonPrimitive)?.intOrNull
                if (rid != null && msg["event"] == null) {
                    val d = pending.remove(rid) ?: continue
                    val err = (msg["error"] as? JsonPrimitive)?.contentOrNull
                    if (err != null && err != "success") d.completeExceptionally(MpvCommandException(err, "mpv: $err"))
                    else d.complete(msg["data"])
                    continue
                }
                if (msg["event"] != null) runCatching { onEvent(msg) }
            }
        } finally {
            shutdown()
        }
    }

    suspend fun command(args: List<Any?>, timeoutMs: Long = 15_000): JsonElement? {
        if (closed) throw MpvIpcClosedException("mpv ipc closed")
        val id = nextId.getAndIncrement()
        val d = CompletableDeferred<JsonElement?>()
        pending[id] = d
        try {
            val line = buildJsonObject {
                put("command", toJson(args))
                put("request_id", JsonPrimitive(id))
            }.toString()
            try {
                transport.writeLine(line)
            } catch (e: IOException) {
                throw MpvIpcClosedException("mpv ipc write failed: ${e.message}")
            }
            return try {
                withTimeout(timeoutMs) { d.await() }
            } catch (_: TimeoutCancellationException) {
                throw MpvIpcClosedException("mpv command timed out: ${args.firstOrNull()}")
            }
        } finally {
            pending.remove(id)
        }
    }

    suspend fun observe(id: Int, name: String) {
        command(listOf("observe_property", id, name))
    }

    private fun shutdown() {
        if (closed) return
        closed = true
        for ((_, d) in pending) d.completeExceptionally(MpvIpcClosedException("mpv ipc closed"))
        pending.clear()
        runCatching { onClose() }
    }

    fun close() {
        transport.close()
        reader.cancel()
        shutdown()
    }
}


internal fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
internal fun JsonElement?.asDouble(): Double? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()
internal fun JsonElement?.asBool(): Boolean? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull()
internal fun JsonElement?.asString(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
internal fun JsonElement?.prim(): JsonPrimitive? = this as? JsonPrimitive
internal fun JsonElement?.jsonPrimitiveOrNull(): JsonPrimitive? = runCatching { this?.jsonPrimitive }.getOrNull()
