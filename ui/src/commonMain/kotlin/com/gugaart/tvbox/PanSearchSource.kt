package com.gugaart.tvbox

import com.gugaart.tvbox.pan.PanKind
import com.gugaart.tvbox.pan.PanLinks
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * 盘搜站点（`csp_S_zpsGuard` / `csp_S_zps`）：
 * `ext` 为 `{"siteUrl": "<盘搜网站>"}`，调 `<siteUrl>/api/search?kw=<片名>`，
 * 过滤出夸克 / UC / 阿里三家网盘分享链接，详情直接还原成单条分享线路，交给网盘链路处理。
 */
internal class PanSearchSource(
    override val site: TvBoxSite,
    private val config: TvBoxConfig,
    private val http: TvBoxHttp,
) : TvBoxSource {
    override suspend fun home(): TvHome = TvHome(
        categories = emptyList(),
        filters = emptyMap(),
        list = emptyList(),
    )

    override suspend fun category(tid: String, page: Int, filters: Map<String, String>): TvPage =
        TvPage(list = emptyList(), page = page, pageCount = 0, total = 0)

    override suspend fun search(keyword: String, quick: Boolean, page: Int): TvPage {
        val kw = keyword.trim()
        if (kw.isEmpty() || page > 1) {
            return TvPage(list = emptyList(), page = page, pageCount = if (kw.isEmpty()) 0 else 1, total = 0)
        }
        val baseUrl = extractSiteUrl(site)
        val searchEndpoint = buildSearchEndpoint(baseUrl)
        val url = mergeQuery(searchEndpoint, mapOf("kw" to kw))
        val body = fetchText(http, url, site, config)
        val root = parseJsonObject(body)
        val items = parsePanSearchItems(root)
        val vods = items.map { item ->
            TvVod(
                siteKey = site.key,
                id = encodeItem(item),
                name = item.name,
                pic = item.pic,
                remarks = item.remarks,
            )
        }
        return TvPage(list = vods, page = 1, pageCount = 1, total = vods.size)
    }

    override suspend fun detail(id: String): TvVodDetail {
        val item = decodeItem(id)
        return TvVodDetail(
            siteKey = site.key,
            id = id,
            name = item.name,
            pic = item.pic,
            typeName = null,
            year = null,
            area = null,
            actor = null,
            director = null,
            content = null,
            remarks = item.remarks,
            lines = listOf(
                TvPlayLine(
                    flag = panLineFlag(item.kind),
                    episodes = listOf(
                        TvEpisode(
                            name = item.name,
                            url = item.shareUrl,
                        ),
                    ),
                ),
            ),
        )
    }

    override suspend fun play(flag: String, id: String): TvPlay = TvPlay(
        url = id,
        headers = emptyMap(),
        needParse = false,
        jx = false,
        flag = flag,
    )

    private data class PanSearchItem(
        val kind: PanKind,
        val shareId: String,
        val shareUrl: String,
        val name: String,
        val remarks: String,
        val pic: String?,
    )

    private fun extractSiteUrl(site: TvBoxSite): String {
        val raw = site.ext?.trim().orEmpty()
        val candidate = when {
            raw.startsWith("{") -> {
                val obj = runCatching { parseJsonObject(raw) }.getOrNull()
                    ?: throw IllegalArgumentException("盘搜站点 ${site.key} 的 ext 不是有效 JSON")
                obj.str("siteUrl") ?: obj.str("url") ?: obj.str("host") ?: obj.str("site")
            }
            raw.isNotEmpty() -> raw
            else -> null
        }?.trim()

        if (candidate.isNullOrEmpty() ||
            (!candidate.startsWith("http://", ignoreCase = true) && !candidate.startsWith("https://", ignoreCase = true))
        ) {
            throw IllegalArgumentException("盘搜站点 ${site.key} 缺少有效的 siteUrl")
        }
        val afterScheme = candidate.substringAfter("://")
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isBlank()) {
            throw IllegalArgumentException("盘搜站点 ${site.key} 的 siteUrl 缺少主机名")
        }
        return candidate
    }

    private fun buildSearchEndpoint(siteUrl: String): String {
        val beforeFrag = siteUrl.substringBefore('#')
        val beforeQuery = beforeFrag.substringBefore('?')
        val clean = beforeQuery.trimEnd('/')
        return if (clean.endsWith("/api/search", ignoreCase = true)) {
            clean
        } else {
            "$clean/api/search"
        }
    }

    private fun parsePanSearchItems(root: JsonObject): List<PanSearchItem> {
        val code = root.intVal("code")
        if (code != null && code != 0) {
            val msg = root.str("message") ?: root.str("msg") ?: "code=$code"
            throw IllegalStateException("盘搜接口返回错误: $msg")
        }

        val dataObj = root["data"] as? JsonObject
        val mergedObj = (dataObj?.get("merged_by_type") as? JsonObject)
            ?: (root["merged_by_type"] as? JsonObject)

        if (mergedObj == null) {
            val isRecognizedEmpty = dataObj != null && (dataObj.intVal("total") != null || dataObj["results"] is JsonArray)
            if (isRecognizedEmpty) return emptyList()
            throw IllegalStateException("盘搜接口返回格式不认识")
        }

        val deduped = LinkedHashMap<String, PanSearchItem>()
        for ((_, groupEl) in mergedObj) {
            val arr = groupEl as? JsonArray ?: continue
            for (el in arr) {
                val obj = el as? JsonObject ?: continue
                val rawUrl = obj.str("url") ?: continue
                val password = obj.str("password") ?: obj.str("pwd")
                val parseInput = if (password != null) "$rawUrl 提取码:$password" else rawUrl
                val ref = PanLinks.parse(parseInput) ?: continue
                if (ref.kind !in SUPPORTED_PAN_KINDS) continue

                val shareUrl = buildShareUrl(rawUrl, ref.passcode)
                val name = obj.str("note")
                    ?: obj.str("title")
                    ?: "${panShortName(ref.kind)}分享 (${ref.shareId})"
                val date = extractDate(obj.str("datetime"))
                val remarks = if (date != null) "${panShortName(ref.kind)} · $date" else panShortName(ref.kind)
                val pic = extractFirstImage(obj["images"])

                val dedupKey = "${ref.kind.name}:${ref.shareId}"
                val existing = deduped[dedupKey]
                if (existing == null) {
                    deduped[dedupKey] = PanSearchItem(
                        kind = ref.kind,
                        shareId = ref.shareId,
                        shareUrl = shareUrl,
                        name = name,
                        remarks = remarks,
                        pic = pic,
                    )
                } else if (PanLinks.parse(existing.shareUrl)?.passcode == null && ref.passcode != null) {
                    deduped[dedupKey] = existing.copy(shareUrl = buildShareUrl(existing.shareUrl, ref.passcode))
                }
            }
        }
        return deduped.values.toList()
    }

    private fun buildShareUrl(rawUrl: String, passcode: String?): String {
        val clean = rawUrl.trim()
        if (passcode.isNullOrEmpty()) return clean
        if (PanLinks.parse(clean)?.passcode != null) return clean
        val fragIdx = clean.indexOf('#')
        val beforeFrag = if (fragIdx >= 0) clean.substring(0, fragIdx) else clean
        val frag = if (fragIdx >= 0) clean.substring(fragIdx) else ""
        val sep = if ('?' in beforeFrag) "&" else "?"
        return "$beforeFrag${sep}pwd=${encodeUrlComponent(passcode)}$frag"
    }

    private fun extractDate(rawDatetime: String?): String? {
        val raw = rawDatetime?.trim() ?: return null
        val m = DATE_PREFIX_RE.find(raw) ?: return null
        val date = m.groupValues[1]
        if (date.startsWith("0001-") || date.startsWith("0000-")) return null
        return date
    }

    private fun extractFirstImage(imagesEl: kotlinx.serialization.json.JsonElement?): String? {
        val arr = imagesEl as? JsonArray ?: return null
        for (el in arr) {
            val s = (el as? JsonPrimitive)?.contentOrNull?.trim() ?: continue
            if (s.startsWith("http://", ignoreCase = true) || s.startsWith("https://", ignoreCase = true)) {
                return s
            }
        }
        return null
    }

    private fun panShortName(kind: PanKind): String = when (kind) {
        PanKind.Quark -> "夸克"
        PanKind.UC -> "UC"
        PanKind.Ali -> "阿里"
    }

    private fun panLineFlag(kind: PanKind): String = when (kind) {
        PanKind.Quark -> "夸克网盘"
        PanKind.UC -> "UC 网盘"
        PanKind.Ali -> "阿里云盘"
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun encodeItem(item: PanSearchItem): String {
        val json = buildJsonObject {
            put("u", item.shareUrl)
            put("n", item.name)
            put("k", item.kind.name)
            put("r", item.remarks)
            item.pic?.let { put("p", it) }
        }.toString()
        return urlSafeB64.encode(json.encodeToByteArray())
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun decodeItem(id: String): PanSearchItem {
        val decoded = runCatching {
            val bytes = urlSafeB64.decode(id)
            parseJsonObject(bytes.decodeToString())
        }.getOrElse { e ->
            throw IllegalArgumentException("无效的盘搜条目 id", e)
        }
        val shareUrl = decoded.str("u") ?: throw IllegalArgumentException("盘搜条目缺少分享链接")
        val name = decoded.str("n") ?: shareUrl
        val kindName = decoded.str("k")
        val kind = PanKind.entries.firstOrNull { it.name == kindName }
            ?: PanLinks.parse(shareUrl)?.kind
            ?: throw IllegalArgumentException("盘搜条目网盘类型无效")
        val ref = PanLinks.parse(shareUrl)
            ?: throw IllegalArgumentException("盘搜条目分享链接无效")
        val remarks = decoded.str("r") ?: panShortName(kind)
        val pic = decoded.str("p")
        return PanSearchItem(
            kind = kind,
            shareId = ref.shareId,
            shareUrl = shareUrl,
            name = name,
            remarks = remarks,
            pic = pic,
        )
    }

    private companion object {
        val SUPPORTED_PAN_KINDS = setOf(PanKind.Quark, PanKind.UC, PanKind.Ali)
        val DATE_PREFIX_RE = Regex("""^(\d{4}-\d{2}-\d{2})""")

        @OptIn(ExperimentalEncodingApi::class)
        val urlSafeB64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)
    }
}
