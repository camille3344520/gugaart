package com.gugaart.tvbox

import kotlinx.coroutines.async
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

interface TvBoxSource {
    val site: TvBoxSite
    suspend fun home(): TvHome
    suspend fun category(tid: String, page: Int, filters: Map<String, String>): TvPage
    suspend fun detail(id: String): TvVodDetail?
    suspend fun search(keyword: String, quick: Boolean = false, page: Int = 1): TvPage
    suspend fun play(flag: String, id: String): TvPlay
    suspend fun action(action: String): TvBoxActionResult? = null






    suspend fun searchWithin(keyword: String, timeoutMs: Long): TvPage? =
        kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { search(keyword, quick = true) }
}

data class TvCategory(val id: String, val name: String)
data class TvFilter(val key: String, val name: String, val options: List<TvFilterOption>)
data class TvFilterOption(val name: String, val value: String)
data class TvHome(val categories: List<TvCategory>, val filters: Map<String, List<TvFilter>>, val list: List<TvVod>)
data class TvPage(val list: List<TvVod>, val page: Int, val pageCount: Int, val total: Int)
data class TvVod(
    val siteKey: String,
    val id: String,
    val name: String,
    val pic: String?,
    val remarks: String?,

    val tag: String? = null,

    val action: String? = null,

    val year: String? = null,

    val area: String? = null,
) {
    val isFolder: Boolean get() = tag.equals("folder", ignoreCase = true)
    val isAction: Boolean get() = tag.equals("action", ignoreCase = true) || !action.isNullOrBlank()
    val actionPayload: String get() = action?.trim()?.takeIf { it.isNotEmpty() } ?: id
}
data class TvVodDetail(
    val siteKey: String,
    val id: String,
    val name: String,
    val pic: String?,
    val typeName: String?,
    val year: String?,
    val area: String?,
    val actor: String?,
    val director: String?,
    val content: String?,
    val remarks: String?,
    val lines: List<TvPlayLine>,
)

data class TvPlayLine(val flag: String, val episodes: List<TvEpisode>)
data class TvEpisode(val name: String, val url: String)
data class TvPlay(
    val url: String,
    val headers: Map<String, String>,
    val needParse: Boolean,
    val jx: Boolean,
    val flag: String,

    val message: String? = null,
)

object TvBoxSources {
    fun of(site: TvBoxSite, config: TvBoxConfig, http: TvBoxHttp): TvBoxSource? = when (site.kind) {
        TvBoxSiteKind.CmsXml -> CmsXmlSource(site, config, http)
        TvBoxSiteKind.CmsJson -> CmsJsonSource(site, config, http)
        TvBoxSiteKind.Remote -> RemoteSource(site, config, http)

        TvBoxSiteKind.SpiderJar -> TvBoxSpiders.source(site, config)

        TvBoxSiteKind.PanSearch -> PanSearchSource(site, config, http)
        TvBoxSiteKind.MyDrive -> TvBoxSpiders.source(site, config)
        else -> null
    }
}

internal fun headersFor(url: String, site: TvBoxSite, config: TvBoxConfig): Map<String, String> {
    val targetHost = extractHost(url)
    val merged = LinkedHashMap<String, String>()
    if (targetHost.isNotEmpty()) {
        for (rule in config.headers) {
            if (hostMatches(rule.host, targetHost)) {
                for ((k, v) in rule.header) putHeader(merged, k, v)
            }
        }
    }
    for ((k, v) in site.header) putHeader(merged, k, v)
    return merged
}

internal fun putHeader(dst: MutableMap<String, String>, rawKey: String, value: String) {
    val key = normalizeHeaderName(rawKey)
    val existingKey = dst.keys.firstOrNull { it.equals(key, ignoreCase = true) }
    if (existingKey != null && existingKey != key) dst.remove(existingKey)
    dst[key] = value
}

private fun normalizeHeaderName(key: String): String = when {
    key.equals("ua", ignoreCase = true) || key.equals("user-agent", ignoreCase = true) -> "User-Agent"
    key.equals("referer", ignoreCase = true) -> "Referer"
    key.equals("cookie", ignoreCase = true) -> "Cookie"
    else -> key.trim()
}

private fun extractHost(url: String): String {
    val afterScheme = url.substringAfter("://", missingDelimiterValue = url)
    val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    val hostPort = authority.substringAfterLast('@')
    if (hostPort.startsWith("[")) {
        return hostPort.substringBefore(']').removePrefix("[").lowercase()
    }
    return hostPort.substringBefore(':').lowercase()
}

private fun hostMatches(ruleHost: String, targetHost: String): Boolean {
    val pattern = ruleHost.trim().lowercase().substringBefore(':')
    if (pattern.isEmpty()) return false
    if (pattern == "*") return true
    if (pattern.startsWith("*.")) {
        val suffix = pattern.substring(2)
        return targetHost == suffix || targetHost.endsWith(".$suffix")
    }
    return targetHost == pattern
}

internal fun filterCategories(raw: List<TvCategory>, configured: List<String>?): List<TvCategory> {
    if (configured.isNullOrEmpty()) return raw
    val byName = LinkedHashMap<String, TvCategory>(raw.size)

    for (c in raw) byName.getOrPut(c.name.trim()) { c }
    val out = ArrayList<TvCategory>(configured.size)
    val seenIds = HashSet<String>()
    for (wanted in configured) {
        val cat = byName[wanted.trim()] ?: continue
        if (seenIds.add(cat.id)) out.add(cat)
    }
    return out
}

internal fun parsePlayLines(vodPlayFrom: String?, vodPlayUrl: String?): List<TvPlayLine> {
    val rawUrl = vodPlayUrl?.trim().orEmpty()
    if (rawUrl.isEmpty()) return emptyList()
    val froms = vodPlayFrom?.split("$$$").orEmpty()
    val groups = rawUrl.split("$$$")
    val lines = ArrayList<TvPlayLine>(groups.size)
    for (i in groups.indices) {
        val group = groups[i].trim()
        if (group.isEmpty()) continue
        val flag = froms.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() } ?: "线路${i + 1}"
        val episodes = parseEpisodes(group)
        if (episodes.isNotEmpty()) lines.add(TvPlayLine(flag = flag, episodes = episodes))
    }
    return lines
}

private val ENTITY = Regex("&(?:[#\\-\u0001](x?[0-9a-fA-F]{1,6})|(amp|quot|apos|lt|gt|nbsp));", RegexOption.IGNORE_CASE)
private val UPDATED_TO_QUALITY = Regex("""^\s*更新?(?:至|到)\s*(?=(?i:hd|tc|ts|bd|web|dvd|[48]k|(?:720|1080|2160)p|蓝光|高清|超清|抢先|正片))""")


internal fun tvboxRemark(s: String): String = UPDATED_TO_QUALITY.replaceFirst(s, "")

private val NUMBER_ENTITY = Regex("&#(x?[0-9a-fA-F]{1,6});")





internal fun tvboxPlain(s: String): String = if ('&' !in s) s else ENTITY.replace(s) { m ->
    val number = m.groupValues[1]
    if (number.isNotEmpty()) {
        val code = if (number[0] == 'x' || number[0] == 'X') number.drop(1).toIntOrNull(16) else number.toIntOrNull()
        code?.takeIf { it in 32..0xd7ff }?.toChar()?.toString() ?: m.value
    } else when (m.groupValues[2].lowercase()) {
        "amp" -> "&"
        "quot" -> "\""
        "apos" -> "'"
        "lt" -> "<"
        "gt" -> ">"
        else -> " "
    }
}

internal fun parseEpisodes(rawEpisodes: String): List<TvEpisode> {
    val episodes = ArrayList<TvEpisode>()

    val safe = if ("&#" in rawEpisodes) NUMBER_ENTITY.replace(rawEpisodes) { "&\u0001" + it.groupValues[1] + ";" } else rawEpisodes
    for (token in safe.split('#')) {
        val t = token.trim()
        if (t.isEmpty()) continue
        val dollar = t.indexOf('$')
        if (dollar >= 0) {
            val name = tvboxPlain(t.substring(0, dollar)).trim().ifEmpty { "第${episodes.size + 1}集" }
            val url = t.substring(dollar + 1).trim().replace('\u0001', '#')
            if (url.isNotEmpty()) episodes.add(TvEpisode(name = name, url = url))
        } else {
            episodes.add(TvEpisode(name = "第${episodes.size + 1}集", url = t.replace('\u0001', '#')))
        }
    }
    return episodes
}

private val DIRECT_MEDIA_EXTENSIONS = setOf(
    "m3u8", "mp4", "flv", "mkv", "webm", "ts", "avi", "mov", "wmv", "m4s", "mpd", "mp3", "aac", "m4a",
)

private val WEBPAGE_EXTENSIONS = setOf(
    "html", "htm", "shtml", "xhtml", "php", "asp", "aspx", "jsp",
)

internal fun isDirectMediaUrl(url: String): Boolean {
    val clean = url.trim().substringBefore('#').substringBefore('?').lowercase()
    val lastSeg = clean.substringAfterLast('/')
    val ext = lastSeg.substringAfterLast('.', missingDelimiterValue = "")
    if (ext in DIRECT_MEDIA_EXTENSIONS) return true
    if (ext in WEBPAGE_EXTENSIONS) return false
    return false
}

internal suspend fun fetchText(http: TvBoxHttp, url: String, site: TvBoxSite, config: TvBoxConfig): String {
    val resp = http.get(url, headersFor(url, site, config))
    if (resp.status !in 200..299) {
        throw IllegalStateException("HTTP ${resp.status} for ${site.key}: $url")
    }
    val ct = resp.headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value
    return decodeText(resp.body, ct)
}


internal fun parseJsonObject(text: String): JsonObject = parseCatVodJson(text)

internal fun parseCatVodJson(text: String): JsonObject {
    val cleaned = stripJsonCommentsAndTrailingCommas(text).trim().removePrefix("\uFEFF").trim()
    return tvBoxJson.parseToJsonElement(cleaned) as? JsonObject
        ?: throw IllegalArgumentException("Expected JSON object")
}

internal fun parseCatVodCategories(root: JsonObject): List<TvCategory> =
    (root["class"] as? JsonArray).orEmpty().mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        val id = o.str("type_id") ?: return@mapNotNull null
        val name = o.str("type_name") ?: id
        TvCategory(id = id, name = name)
    }

internal fun parseCatVodList(root: JsonObject, siteKey: String): List<TvVod> =
    (root["list"] as? JsonArray).orEmpty().mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        val action = (o["action"] as? JsonObject)?.toString() ?: o.rawStr("action")?.trim()?.takeIf { it.isNotEmpty() }
        val tag = o.str("vod_tag")?.trim()?.takeIf { it.isNotEmpty() }
        val name = o.str("vod_name")
        val id = o.str("vod_id") ?: if (action != null || tag.equals("action", ignoreCase = true)) {
            action ?: name ?: return@mapNotNull null
        } else return@mapNotNull null
        TvVod(
            siteKey = siteKey,
            id = id,
            name = name?.let(::tvboxPlain) ?: id,
            pic = o.str("vod_pic"),
            remarks = o.str("vod_remarks")?.let(::tvboxRemark),
            tag = tag,
            action = action,
            year = o.str("vod_year"),
            area = o.str("vod_area"),
        )
    }

internal fun parseCatVodPage(root: JsonObject, siteKey: String, requestedPage: Int): TvPage {
    val list = parseCatVodList(root, siteKey)
    val page = root.intVal("page") ?: requestedPage
    val pageCount = root.intVal("pagecount") ?: if (list.isNotEmpty()) 1 else 0
    val total = root.intVal("total") ?: root.intVal("recordcount") ?: list.size
    return TvPage(list = list, page = page, pageCount = pageCount, total = total)
}


private val FONGMI_LINK_TAG = Regex("""\[a\s*=[^\]]*](.*?)\[\s*/\s*a\s*]""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val STRAY_FONGMI_TAG = Regex("""\[\s*/?\s*a(?:\s*=[^\]]*)?]""", RegexOption.IGNORE_CASE)

fun cleanCatVodCredits(raw: String?): String? =
    raw?.let { FONGMI_LINK_TAG.replace(it, "$1") }
        ?.let { STRAY_FONGMI_TAG.replace(it, "") }
        ?.trim()
        ?.takeIf { it.isNotEmpty() }


internal fun parseCatVodDetail(root: JsonObject, siteKey: String, fallbackId: String? = null, fallbackName: String? = null): TvVodDetail? {
    val o = (root["list"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
    val id = o.str("vod_id") ?: fallbackId ?: return null
    val name = o.str("vod_name")?.takeIf { it.isNotBlank() } ?: fallbackName?.takeIf { it.isNotBlank() } ?: id
    val lines = parsePlayLines(o.rawStr("vod_play_from"), o.rawStr("vod_play_url"))
    return TvVodDetail(
        siteKey = siteKey,
        id = id,
        name = tvboxPlain(name),
        pic = o.str("vod_pic"),
        typeName = o.str("type_name"),
        year = o.str("vod_year"),
        area = o.str("vod_area"),
        actor = cleanCatVodCredits(o.str("vod_actor")),
        director = cleanCatVodCredits(o.str("vod_director")),
        content = o.str("vod_content"),
        remarks = o.str("vod_remarks")?.let(::tvboxRemark),
        lines = lines,
    )
}

internal fun parseCatVodFilters(root: JsonObject): Map<String, List<TvFilter>> {
    val filtersObj = root["filters"] as? JsonObject ?: return emptyMap()
    val out = LinkedHashMap<String, List<TvFilter>>()
    for ((tid, el) in filtersObj) {
        val arr = when (el) {
            is JsonArray -> el.mapNotNull { it as? JsonObject }
            is JsonObject -> listOf(el)
            else -> emptyList()
        }
        val list = arr.mapNotNull { f ->
            val key = f.str("key") ?: return@mapNotNull null
            val name = f.str("name") ?: key
            val valArr = (f["value"] as? JsonArray) ?: (f["options"] as? JsonArray)
            val options = valArr.orEmpty().mapNotNull { optEl ->
                val opt = optEl as? JsonObject ?: return@mapNotNull null
                val optName = opt.str("n") ?: opt.str("name") ?: return@mapNotNull null
                val optVal = opt.rawStr("v") ?: opt.rawStr("value") ?: ""
                TvFilterOption(name = optName, value = optVal)
            }
            TvFilter(key = key, name = name, options = options)
        }
        if (list.isNotEmpty()) out[tid] = list
    }
    return out
}

private class CmsJsonSource(
    override val site: TvBoxSite,
    private val config: TvBoxConfig,
    private val http: TvBoxHttp,
) : TvBoxSource {
    override suspend fun home(): TvHome = kotlinx.coroutines.coroutineScope {

        val listText = async { fetchText(http, mergeQuery(site.api, mapOf("ac" to "list")), site, config) }
        val detailText = async { fetchText(http, mergeQuery(site.api, mapOf("ac" to "detail", "pg" to "1")), site, config) }
        val listJson = parseCatVodJson(listText.await())
        val detailJson = parseCatVodJson(detailText.await())
        val rawCats = parseCatVodCategories(listJson).ifEmpty { parseCatVodCategories(detailJson) }
        val cats = filterCategories(rawCats, site.categories)
        val filters = parseCatVodFilters(listJson).ifEmpty { parseCatVodFilters(detailJson) }
        val list = parseCatVodList(detailJson, site.key)
        TvHome(categories = cats, filters = filters, list = list)
    }

    override suspend fun category(tid: String, page: Int, filters: Map<String, String>): TvPage {
        val params = LinkedHashMap<String, String>()
        params["ac"] = "detail"
        params["t"] = tid
        params["pg"] = page.toString()
        for ((k, v) in filters) {
            if (v.isNotBlank()) params[k] = v
        }
        val json = parseCatVodJson(fetchText(http, mergeQuery(site.api, params), site, config))
        return parseCatVodPage(json, site.key, page)
    }

    override suspend fun detail(id: String): TvVodDetail? {
        val url = mergeQuery(site.api, mapOf("ac" to "detail", "ids" to id))
        val json = parseCatVodJson(fetchText(http, url, site, config))
        return parseCatVodDetail(json, site.key)
    }

    override suspend fun search(keyword: String, quick: Boolean, page: Int): TvPage {
        val params = LinkedHashMap<String, String>()
        params["ac"] = "detail"
        params["wd"] = keyword
        if (page > 1) params["pg"] = page.toString()
        val json = parseCatVodJson(fetchText(http, mergeQuery(site.api, params), site, config))
        return parseCatVodPage(json, site.key, page)
    }

    override suspend fun play(flag: String, id: String): TvPlay {
        val direct = isDirectMediaUrl(id)
        return TvPlay(
            url = id,
            headers = headersFor(id, site, config),
            needParse = !direct,
            jx = !direct,
            flag = flag,
        )
    }
}

private class CmsXmlSource(
    override val site: TvBoxSite,
    private val config: TvBoxConfig,
    private val http: TvBoxHttp,
) : TvBoxSource {
    override suspend fun home(): TvHome = kotlinx.coroutines.coroutineScope {
        val listText = async { fetchText(http, mergeQuery(site.api, mapOf("ac" to "list")), site, config) }
        val detailText = async { fetchText(http, mergeQuery(site.api, mapOf("ac" to "detail", "pg" to "1")), site, config) }
        val listRoot = TvBoxXml.parse(listText.await())
        val detailRoot = TvBoxXml.parse(detailText.await())
        val rawCats = parseXmlCategories(listRoot).ifEmpty { parseXmlCategories(detailRoot) }
        val cats = filterCategories(rawCats, site.categories)
        val list = parseXmlVodList(detailRoot, site.key)
        TvHome(categories = cats, filters = emptyMap(), list = list)
    }

    override suspend fun category(tid: String, page: Int, filters: Map<String, String>): TvPage {
        val params = LinkedHashMap<String, String>()
        params["ac"] = "detail"
        params["t"] = tid
        params["pg"] = page.toString()
        for ((k, v) in filters) {
            if (v.isNotBlank()) params[k] = v
        }
        val root = TvBoxXml.parse(fetchText(http, mergeQuery(site.api, params), site, config))
        return parseXmlPage(root, site.key, page)
    }

    override suspend fun detail(id: String): TvVodDetail? {
        val root = TvBoxXml.parse(fetchText(http, mergeQuery(site.api, mapOf("ac" to "detail", "ids" to id)), site, config))
        val video = root?.child("list")?.children("video")?.firstOrNull() ?: return null
        val vid = video.childText("id") ?: return null
        val name = video.childText("name") ?: vid
        val lines = ArrayList<TvPlayLine>()
        val dl = video.child("dl")
        if (dl != null) {
            val dds = dl.children("dd")
            for ((idx, dd) in dds.withIndex()) {
                val raw = dd.text.trim()
                if (raw.isEmpty()) continue
                val ddFlag = dd.attr("flag")?.trim()?.takeIf { it.isNotEmpty() } ?: "线路${idx + 1}"
                if ("$$$" in raw) {
                    lines.addAll(parsePlayLines(ddFlag, raw))
                } else {
                    val episodes = parseEpisodes(raw)
                    if (episodes.isNotEmpty()) lines.add(TvPlayLine(flag = ddFlag, episodes = episodes))
                }
            }
        }
        return TvVodDetail(
            siteKey = site.key,
            id = vid,
            name = name.takeIf { it.isNotBlank() } ?: vid,
            pic = video.childText("pic"),
            typeName = video.childText("type"),
            year = video.childText("year"),
            area = video.childText("area"),
            actor = cleanCatVodCredits(video.childText("actor")),
            director = cleanCatVodCredits(video.childText("director")),
            content = video.childText("des") ?: video.childText("content"),
            remarks = video.childText("note")?.let(::tvboxRemark),
            lines = lines,
        )
    }

    override suspend fun search(keyword: String, quick: Boolean, page: Int): TvPage {
        val params = LinkedHashMap<String, String>()
        params["ac"] = "detail"
        params["wd"] = keyword
        if (page > 1) params["pg"] = page.toString()
        val root = TvBoxXml.parse(fetchText(http, mergeQuery(site.api, params), site, config))
        return parseXmlPage(root, site.key, page)
    }

    override suspend fun play(flag: String, id: String): TvPlay {
        val direct = isDirectMediaUrl(id)
        return TvPlay(
            url = id,
            headers = headersFor(id, site, config),
            needParse = !direct,
            jx = !direct,
            flag = flag,
        )
    }

    private fun parseXmlCategories(root: XmlNode?): List<TvCategory> {
        val cls = root?.child("class") ?: return emptyList()
        return cls.children("ty").mapNotNull { ty ->
            val id = ty.attr("id")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val name = ty.text.trim().ifEmpty { id }
            TvCategory(id = id, name = name)
        }
    }

    private fun parseXmlVodList(root: XmlNode?, siteKey: String): List<TvVod> {
        val listNode = root?.child("list") ?: return emptyList()
        return listNode.children("video").mapNotNull { v ->
            val id = v.childText("id") ?: return@mapNotNull null
            val name = v.childText("name") ?: id
            TvVod(
                siteKey = siteKey,
                id = id,
                name = name,
                pic = v.childText("pic"),
                remarks = v.childText("note")?.let(::tvboxRemark),
                year = v.childText("year"),
                area = v.childText("area"),
            )
        }
    }

    private fun parseXmlPage(root: XmlNode?, siteKey: String, requestedPage: Int): TvPage {
        val listNode = root?.child("list")
        val list = parseXmlVodList(root, siteKey)
        val page = listNode?.attr("page")?.trim()?.toIntOrNull() ?: requestedPage
        val pageCount = listNode?.attr("pagecount")?.trim()?.toIntOrNull() ?: if (list.isNotEmpty()) 1 else 0
        val total = listNode?.attr("recordcount")?.trim()?.toIntOrNull() ?: list.size
        return TvPage(list = list, page = page, pageCount = pageCount, total = total)
    }
}

private class RemoteSource(
    override val site: TvBoxSite,
    private val config: TvBoxConfig,
    private val http: TvBoxHttp,
) : TvBoxSource {
    override suspend fun home(): TvHome {
        val url = mergeQuery(site.api, mapOf("filter" to "true"))
        val json = parseCatVodJson(fetchText(http, url, site, config))
        val cats = filterCategories(parseCatVodCategories(json), site.categories)
        val filters = parseCatVodFilters(json)
        val list = parseCatVodList(json, site.key)
        return TvHome(categories = cats, filters = filters, list = list)
    }

    override suspend fun category(tid: String, page: Int, filters: Map<String, String>): TvPage {
        val extJson = buildJsonObject {
            for ((k, v) in filters) put(k, v)
        }.toString()
        val extB64 = encodeBase64(extJson.encodeToByteArray())
        val params = LinkedHashMap<String, String>()
        params["ac"] = "detail"
        params["t"] = tid
        params["pg"] = page.toString()
        params["ext"] = extB64
        val json = parseCatVodJson(fetchText(http, mergeQuery(site.api, params), site, config))
        return parseCatVodPage(json, site.key, page)
    }

    override suspend fun detail(id: String): TvVodDetail? {
        val url = mergeQuery(site.api, mapOf("ac" to "detail", "ids" to id))
        val json = parseCatVodJson(fetchText(http, url, site, config))
        return parseCatVodDetail(json, site.key)
    }

    override suspend fun search(keyword: String, quick: Boolean, page: Int): TvPage {
        val params = LinkedHashMap<String, String>()
        params["wd"] = keyword
        params["quick"] = quick.toString()
        if (page > 1) params["pg"] = page.toString()
        val json = parseCatVodJson(fetchText(http, mergeQuery(site.api, params), site, config))
        return parseCatVodPage(json, site.key, page)
    }

    override suspend fun play(flag: String, id: String): TvPlay {
        val url = mergeQuery(site.api, mapOf("flag" to flag, "play" to id))
        val json = parseCatVodJson(fetchText(http, url, site, config))
        return parseCatVodPlay(json, site, config, flag)
    }
}


internal fun parseCatVodPlay(json: JsonObject, site: TvBoxSite, config: TvBoxConfig, flag: String): TvPlay {
    var resolvedUrl = extractCatVodPlayUrl(json)

    val prefix = json.str("playUrl")
    if (prefix != null && resolvedUrl.isNotEmpty() && !resolvedUrl.startsWith(prefix)) resolvedUrl = prefix + resolvedUrl
    val mergedHeaders = LinkedHashMap(headersFor(resolvedUrl, site, config))
    val respHeaders = json["header"].toStringMap().ifEmpty { json["headers"].toStringMap() }
    for ((k, v) in respHeaders) putHeader(mergedHeaders, k, v)
    val needParse = json.boolVal("parse", default = false)
    val jx = json.boolVal("jx", default = false)
    val respFlag = json.str("flag") ?: flag
    return TvPlay(
        url = resolvedUrl,
        headers = mergedHeaders,
        needParse = needParse,
        jx = jx,
        flag = respFlag,
        message = json.str("msg")?.trim()?.takeIf { it.isNotEmpty() },
    )
}

private fun extractCatVodPlayUrl(json: JsonObject): String {
    val el = json["url"] ?: return ""
    return when (el) {
        is JsonPrimitive -> el.contentOrNull?.trim().orEmpty()
        is JsonArray -> {
            val strings = el.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            strings.firstOrNull { it.startsWith("http://", true) || it.startsWith("https://", true) }
                ?: strings.getOrNull(1)
                ?: strings.firstOrNull()
                ?: ""
        }
        else -> ""
    }
}
