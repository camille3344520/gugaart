package com.gugugaga.core

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put









data class StoredLine(val address: AddressParts, val remark: String = "")

data class SignInAddress(val url: String, val parts: AddressParts, val remark: String)

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content


fun parseLinesBlob(raw: String?): Map<String, List<StoredLine>> {
    if (raw.isNullOrEmpty()) return emptyMap()
    val root = try {
        Json.parseToJsonElement(raw)
    } catch (_: Exception) {
        return emptyMap()
    }
    if (root !is JsonObject) return emptyMap()
    val out = LinkedHashMap<String, List<StoredLine>>()
    for ((id, lines) in root) {
        if (lines !is JsonArray) continue
        val ok = lines.mapNotNull { l ->
            val o = l as? JsonObject ?: return@mapNotNull null
            val addr = o["address"] as? JsonObject ?: return@mapNotNull null
            val protocol = addr.string("protocol")
            val host = addr.string("host")
            val port = addr.string("port")
            val path = addr.string("path")
            if ((protocol != "http" && protocol != "https") || host == null || port == null || path == null) return@mapNotNull null
            StoredLine(AddressParts(if (protocol == "https") Protocol.Https else Protocol.Http, host, port, path), o.string("remark") ?: "")
        }
        if (ok.isNotEmpty()) out[id] = ok
    }
    return out
}

fun encodeLinesBlob(blob: Map<String, List<StoredLine>>): String = buildJsonObject {
    for ((id, lines) in blob) {
        put(
            id,
            buildJsonArray {
                for (l in lines) {
                    add(
                        buildJsonObject {
                            put(
                                "address",
                                buildJsonObject {
                                    put("protocol", l.address.protocol.scheme)
                                    put("host", l.address.host)
                                    put("port", l.address.port)
                                    put("path", l.address.path)
                                },
                            )
                            put("remark", l.remark)
                        },
                    )
                }
            },
        )
    }
}.toString()


class LineStore(private val kv: KeyValueStore, private val key: String = StorageKeys.SERVER_LINES) {
    suspend fun load(serverId: String): List<StoredLine> = parseLinesBlob(kv.get(key))[serverId] ?: emptyList()

    suspend fun save(serverId: String, lines: List<StoredLine>) {
        val blob = LinkedHashMap(parseLinesBlob(kv.get(key)))
        val clean = lines.filter { isValidAddress(it.address) }
        if (clean.isNotEmpty()) blob[serverId] = clean else blob.remove(serverId)
        kv.set(key, encodeLinesBlob(blob))
    }

    suspend fun remove(serverId: String) = save(serverId, emptyList())
}





fun signInAddresses(main: AddressParts, lines: List<StoredLine>): List<SignInAddress> {
    val out = ArrayList<SignInAddress>()
    val seen = ArrayList<AddressParts>()
    fun add(parts: AddressParts, remark: String) {
        if (!isValidAddress(parts) || seen.any { sameParts(it, parts) }) return
        seen.add(parts)
        out.add(SignInAddress(assembleUrl(parts), parts, remark))
    }
    add(main, "")
    for (l in lines) add(l.address, l.remark)
    return out
}


fun linesAfterSignIn(all: List<SignInAddress>, usedIndex: Int): List<StoredLine> =
    all.filterIndexed { i, _ -> i != usedIndex }.map { StoredLine(it.parts, it.remark) }


fun lineFromBaseUrl(baseUrl: String, remark: String = ""): StoredLine? =
    parseAddressInput(baseUrl)?.let { StoredLine(it.parts, remark) }






suspend fun <T : Any> firstReachable(lines: List<StoredLine>, probe: suspend (url: String) -> T?): Pair<StoredLine, T>? {
    for (line in lines) {
        if (!isValidAddress(line.address)) continue
        try {
            val result = probe(assembleUrl(line.address))
            if (result != null) return line to result
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }
    return null
}
