package com.gugaart.tvbox

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

sealed interface TvBoxLoad {
    data class Config(val config: TvBoxConfig) : TvBoxLoad
    data class Depot(val entries: List<DepotEntry>) : TvBoxLoad
}

data class DepotEntry(
    val name: String,
    val url: String,
)

object TvBoxConfigLoader {
    private val BASE64_IMAGE_PREFIX = Regex("""[A-Za-z0-9]{8}\*\*""")


    internal const val MAX_BYTES = 16 * 1024 * 1024


    suspend fun load(url: String, http: TvBoxHttp, onLoaded: ((body: ByteArray, decodeUrl: String) -> Unit)? = null): TvBoxLoad {
        val pkIdx = url.indexOf(";pk;")
        val fetchUrl = if (pkIdx >= 0) url.substring(0, pkIdx) else url

        if (pkIdx < 0) TvBoxDirect.byPath(fetchUrl)?.let { return TvBoxLoad.Config(it) }
        val resp = http.getAtMost(fetchUrl, emptyMap(), MAX_BYTES)
        if (resp.status !in 200..299) {
            throw IllegalStateException("HTTP ${resp.status} loading TVBox config: $fetchUrl")
        }
        val effectiveBase = resp.finalUrl.ifBlank { fetchUrl }
        val decodeUrl = if (pkIdx >= 0) effectiveBase + url.substring(pkIdx) else effectiveBase

        return decodeInternal(resp.body, decodeUrl, resp.headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value, typed = fetchUrl)
            .also { onLoaded?.invoke(resp.body, decodeUrl) }
    }


    fun decode(body: ByteArray, sourceUrl: String, typed: String = sourceUrl): TvBoxLoad =
        decodeInternal(body, sourceUrl, contentType = null, typed = typed)

    private fun decodeInternal(body: ByteArray, sourceUrl: String, contentType: String?, typed: String): TvBoxLoad {
        val pkIdx = sourceUrl.indexOf(";pk;")
        val cleanUrl = if (pkIdx >= 0) sourceUrl.substring(0, pkIdx) else sourceUrl
        val pkKey = if (pkIdx >= 0) sourceUrl.substring(pkIdx + 4) else null


        val root = decodeToJsonObject(body, pkKey, contentType)
        if (root != null) {
            return if (pkKey == null && TvBoxDirect.isCmsJson(root)) TvBoxLoad.Config(TvBoxDirect.cms(typed, type = 1)) else parseRoot(root, cleanUrl)
        }
        if (pkKey == null) TvBoxDirect.fromText(decodeText(body, contentType), typed)?.let { return TvBoxLoad.Config(it) }
        throw IllegalArgumentException("无法解析 TVBox 订阅配置: $cleanUrl")
    }

    private fun decodeToJsonObject(body: ByteArray, pkKey: String?, contentType: String?): JsonObject? {
        if (body.isEmpty()) return null
        val text = decodeText(body, contentType)

        if (pkKey != null) {
            val compact = text.filterNot { it.isWhitespace() }
            if (isHexString(compact)) {
                val decrypted = runCatching {
                    val keyBytes = padAesKeyOrIv(pkKey).encodeToByteArray()
                    aesEcbDecrypt(hexToBytes(compact), keyBytes).decodeToString()
                }.getOrNull()
                if (decrypted != null) {
                    parseJsonObjectOrNull(decrypted)?.let { return it }
                    val decCompact = decrypted.filterNot { it.isWhitespace() }
                    if (decCompact.startsWith("2423", ignoreCase = true)) {
                        decryptCbcHex(decCompact)?.let { parseJsonObjectOrNull(it) }?.let { return it }
                    }
                }
            }
        }


        parseJsonObjectOrNull(text)?.let { return it }


        val compact = text.filterNot { it.isWhitespace() }
        if (compact.startsWith("2423", ignoreCase = true)) {
            decryptCbcHex(compact)?.let { parseJsonObjectOrNull(it) }?.let { return it }
        }


        val latin1 = CharArray(body.size) { (body[it].toInt() and 0xFF).toChar() }.concatToString()
        for (match in BASE64_IMAGE_PREFIX.findAll(latin1)) {
            val start = match.range.last + 1
            if (start >= latin1.length) continue
            val tailBytes = decodeBase64Lenient(latin1.substring(start)) ?: continue
            val tailText = decodeText(tailBytes, null)
            parseJsonObjectOrNull(tailText)?.let { return it }
            val tailCompact = tailText.filterNot { it.isWhitespace() }
            if (tailCompact.startsWith("2423", ignoreCase = true)) {
                decryptCbcHex(tailCompact)?.let { parseJsonObjectOrNull(it) }?.let { return it }
            }
        }


        val rawB64Bytes = decodeBase64Lenient(compact)
        if (rawB64Bytes != null) {
            val b64Text = decodeText(rawB64Bytes, null)
            parseJsonObjectOrNull(b64Text)?.let { return it }
            val b64Compact = b64Text.filterNot { it.isWhitespace() }
            if (b64Compact.startsWith("2423", ignoreCase = true)) {
                decryptCbcHex(b64Compact)?.let { parseJsonObjectOrNull(it) }?.let { return it }
            }
        }

        return null
    }

    private fun parseJsonObjectOrNull(text: String): JsonObject? {
        val cleaned = stripJsonCommentsAndTrailingCommas(text).trim().removePrefix("\uFEFF").trim()
        if (!cleaned.startsWith("{")) return null
        return runCatching { tvBoxJson.parseToJsonElement(cleaned) as? JsonObject }.getOrNull()
    }






    private fun decryptCbcHex(hex: String): String? {
        if (!isHexString(hex) || !hex.startsWith("2423", ignoreCase = true)) return null
        val sepIdx = findEvenHexIndex(hex, "2324", startIndex = 4)
        if (sepIdx < 4 || hex.length - (sepIdx + 4) <= 26) return null
        return runCatching {
            val keyRaw = hexToBytes(hex.substring(4, sepIdx)).decodeToString().lowercase()
            val ivRaw = hexToBytes(hex.substring(hex.length - 26)).decodeToString().lowercase()
            val key = padAesKeyOrIv(keyRaw).encodeToByteArray()
            val iv = padAesKeyOrIv(ivRaw).encodeToByteArray()
            val cipherBytes = hexToBytes(hex.substring(sepIdx + 4, hex.length - 26))
            aesCbcDecrypt(cipherBytes, key, iv).decodeToString()
        }.getOrNull()
    }

    private fun findEvenHexIndex(hex: String, target: String, startIndex: Int): Int {
        var i = startIndex
        while (i + target.length <= hex.length) {
            if (hex.regionMatches(i, target, 0, target.length, ignoreCase = true)) return i
            i += 2
        }
        return -1
    }

    private fun padAesKeyOrIv(raw: String): String = when {
        raw.length < 16 -> raw + "0".repeat(16 - raw.length)
        raw.length == 16 || raw.length == 24 || raw.length == 32 -> raw
        else -> raw.take(16)
    }

    private fun parseRoot(root: JsonObject, cleanSourceUrl: String): TvBoxLoad {
        val urlsArr = root["urls"] as? JsonArray
        val storeHouseArr = root["storeHouse"] as? JsonArray
        val sitesArr = root["sites"] as? JsonArray

        if ((urlsArr != null && urlsArr.isNotEmpty() || storeHouseArr != null && storeHouseArr.isNotEmpty()) &&
            (sitesArr == null || sitesArr.isEmpty())
        ) {
            val entries = ArrayList<DepotEntry>()
            for (el in urlsArr.orEmpty()) {
                val o = el as? JsonObject ?: continue
                val url = (o.str("url") ?: o.str("sourceUrl"))?.let { resolveTvBoxRef(cleanSourceUrl, it) } ?: continue
                val name = o.str("name") ?: o.str("sourceName") ?: url
                entries.add(DepotEntry(name = name, url = url))
            }
            for (el in storeHouseArr.orEmpty()) {
                val o = el as? JsonObject ?: continue
                val url = (o.str("sourceUrl") ?: o.str("url"))?.let { resolveTvBoxRef(cleanSourceUrl, it) } ?: continue
                val name = o.str("sourceName") ?: o.str("name") ?: url
                entries.add(DepotEntry(name = name, url = url))
            }
            return TvBoxLoad.Depot(entries)
        }

        val spider = root.str("spider")?.let { resolveTvBoxRef(cleanSourceUrl, it) }
        val wallpaper = root.str("wallpaper")?.let { resolveTvBoxRef(cleanSourceUrl, it) }
        val notice = root.str("notice")

        val sites = uniqueKeys(sitesArr.orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            parseSite(o, cleanSourceUrl)
        })

        val parses = (root["parses"] as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            parseParse(o, cleanSourceUrl)
        }

        val lives = parseLives(root["lives"] as? JsonArray, cleanSourceUrl)

        val headers = (root["headers"] as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val host = o.str("host") ?: return@mapNotNull null
            val header = o["header"].toStringMap()
            TvBoxHeaderRule(host = host, header = header)
        }

        val flags = root.strList("flags").orEmpty()

        return TvBoxLoad.Config(
            TvBoxConfig(
                sourceUrl = cleanSourceUrl,
                spider = spider,
                wallpaper = wallpaper,
                notice = notice,
                sites = sites,
                parses = parses,
                lives = lives,
                headers = headers,
                flags = flags,
            )
        )
    }


    internal fun uniqueKeys(sites: List<TvBoxSite>): List<TvBoxSite> {
        val seen = HashMap<String, Int>()
        return sites.map { s ->
            val n = (seen[s.key] ?: 0) + 1
            seen[s.key] = n
            if (n == 1) s else s.copy(key = "${s.key}#$n")
        }
    }

    private fun parseSite(o: JsonObject, baseUrl: String): TvBoxSite? {
        val rawKey = o.str("key")
        val rawName = o.str("name")
        val key = rawKey ?: rawName ?: return null
        val name = rawName ?: key
        val type = o.intVal("type") ?: 0
        val api = o.str("api")?.let { resolveTvBoxRef(baseUrl, it) } ?: ""
        val ext = when (val extEl = o["ext"]) {
            null -> null
            is JsonPrimitive -> {
                if (!extEl.isString) extEl.contentOrNull
                else {
                    val s = extEl.content.trim()
                    if (s.isEmpty()) null else resolveTvBoxRef(baseUrl, s)
                }
            }
            else -> resolveJsonElementRefs(baseUrl, extEl).toString()
        }
        val jar = o.str("jar")?.let { resolveTvBoxRef(baseUrl, it) }
        return TvBoxSite(
            key = key,
            name = name,
            type = type,
            api = api,
            ext = ext,
            jar = jar,
            searchable = o.boolVal("searchable", default = true),
            quickSearch = o.boolVal("quickSearch", default = true),
            filterable = o.boolVal("filterable", default = false),
            playerType = o.intVal("playerType"),
            timeoutSec = o.intVal("timeout") ?: o.intVal("timeoutSec"),
            header = o["header"].toStringMap(),
            categories = o.strList("categories"),
        )
    }

    private fun parseParse(o: JsonObject, baseUrl: String): TvBoxParse? {
        val url = o.str("url")?.let { resolveTvBoxRef(baseUrl, it) } ?: return null
        val name = o.str("name") ?: url
        val type = o.intVal("type") ?: 0

        val extObj: JsonObject? = when (val extEl = o["ext"]) {
            is JsonObject -> extEl
            is JsonPrimitive -> extEl.contentOrNull?.trim()?.takeIf { it.startsWith("{") }?.let {
                runCatching { tvBoxJson.parseToJsonElement(it) as? JsonObject }.getOrNull()
            }
            else -> null
        }

        val flags = o.strList("flags")
            ?: o.strList("flag")
            ?: extObj?.strList("flag")
            ?: extObj?.strList("flags")
            ?: emptyList()

        val header = o["header"].toStringMap().ifEmpty {
            extObj?.get("header").toStringMap()
        }

        return TvBoxParse(
            name = name,
            type = type,
            url = url,
            flags = flags,
            header = header,
        )
    }

    private fun parseLives(arr: JsonArray?, baseUrl: String): List<TvBoxLiveSource> {
        if (arr == null) return emptyList()
        val out = ArrayList<TvBoxLiveSource>()

        val inline = LinkedHashMap<String, LinkedHashMap<String, TvLiveChannel>>()
        var inlineAt = -1
        for (el in arr) {
            val o = el as? JsonObject ?: continue
            val directUrl = o.str("url")
            if (directUrl != null) {
                val resolved = redirectTarget(directUrl) ?: resolveTvBoxRef(baseUrl, directUrl)
                val name = o.str("name") ?: o.str("group") ?: resolved
                out.add(
                    TvBoxLiveSource(
                        name = name,
                        type = o.intVal("type") ?: 0,
                        url = resolved,
                        epg = o.str("epg")?.let { resolveTvBoxRef(baseUrl, it) },
                        ua = o.str("ua"),
                    )
                )
            } else {
                val groupName = o.str("group") ?: o.str("name") ?: "直播"
                val channels = o["channels"] as? JsonArray ?: continue
                for (chEl in channels) {
                    val ch = chEl as? JsonObject ?: continue
                    val chName = ch.str("name") ?: groupName
                    val urls = ch.strList("urls").orEmpty()
                    val first = urls.firstOrNull() ?: continue
                    val redirect = redirectTarget(first)
                    if (redirect == null && groupName != "redirect" && isStreamLine(first)) {
                        val ua = ch.str("ua") ?: o.str("ua")
                        val lines = urls.flatMap { it.split('#') }.map { it.substringBefore('$').trim() }.filter(TvBoxDirect::isStreamAddress)
                        if (lines.isEmpty()) continue
                        if (inlineAt < 0) inlineAt = out.size
                        val group = inline.getOrPut(groupName) { LinkedHashMap() }
                        val old = group[chName]
                        val headers = LinkedHashMap(old?.headers.orEmpty())
                        val clean = lines.map { raw ->
                            val (url, own) = TvBoxLiveParser.splitLiveHeaders(raw)
                            val all = LinkedHashMap<String, String>()
                            if (!ua.isNullOrBlank()) all["User-Agent"] = ua
                            all.putAll(own)
                            if (all.isNotEmpty() && url !in headers) headers[url] = all
                            url
                        }
                        group[chName] = TvLiveChannel(chName, (old?.urls.orEmpty() + clean).distinct(), logo = old?.logo ?: ch.str("logo"), tvgId = null, headers = headers)
                        continue
                    }
                    out.add(
                        TvBoxLiveSource(
                            name = if (redirect != null && groupName == "redirect") ch.str("name") ?: "默认" else chName,
                            type = ch.intVal("type") ?: 0,
                            url = redirect ?: resolveTvBoxRef(baseUrl, first),
                            epg = ch.str("epg")?.let { resolveTvBoxRef(baseUrl, it) } ?: o.str("epg")?.let { resolveTvBoxRef(baseUrl, it) },
                            ua = ch.str("ua") ?: o.str("ua"),
                        )
                    )
                }
            }
        }
        if (inlineAt >= 0) {
            val groups = inline.map { (name, channels) -> TvLiveGroup(name, channels.values.toList()) }
            out.add(inlineAt, TvBoxLiveSource(TvBoxDirect.GROUP, 0, url = "", epg = null, ua = null, channels = groups))
        }
        return out
    }


    private fun isStreamLine(url: String): Boolean {
        val bare = TvBoxLiveParser.splitLiveHeaders(url.substringBefore('#').substringBefore('$')).first
        if (!TvBoxDirect.isStreamAddress(bare)) return false
        return !bare.startsWith("http", ignoreCase = true) || TvBoxDirect.extensionOf(bare).let { it == "m3u8" || it in STREAM_EXTENSIONS }
    }

    private val STREAM_EXTENSIONS = setOf("flv", "ts", "mp4", "mkv", "mpd", "mov", "avi", "webm", "mp3", "aac", "m4a")


    internal fun redirectTarget(url: String): String? {
        if (!url.startsWith("proxy://", ignoreCase = true)) return null
        val params = url.substring("proxy://".length).substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        if (params["do"] != "live") return null
        val ext = decodeUrlComponent(params["ext"].orEmpty()).trim()
        if (TvBoxDirect.isStreamAddress(ext)) return ext
        return decodeBase64Lenient(ext)?.decodeToString()?.trim()?.takeIf(TvBoxDirect::isStreamAddress)
    }
}
