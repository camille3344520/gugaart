package com.gugaart.tvbox

import kotlinx.serialization.json.JsonObject

object TvBoxParser {
    /**
     * 只做 type 1（JSON 解析接口）：`parse.url + 地址`，按 `flags` 匹配线路优先；
     * 依次尝试，返回第一个拿到直链的 [TvPlay]。type 0（网页嗅探）暂不做，返回 null。
     */
    suspend fun resolve(play: TvPlay, parses: List<TvBoxParse>, http: TvBoxHttp): TvPlay? {
        val jsonParses = parses.filter { it.type == 1 && it.url.isNotBlank() }
        if (jsonParses.isEmpty()) return null

        val ordered = orderByFlag(jsonParses, play.flag)
        for (parse in ordered) {
            val requestUrl = parse.url + play.url
            val resp = runCatching { http.get(requestUrl, parse.header) }.getOrNull() ?: continue
            if (resp.status !in 200..299) continue

            val ct = resp.headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value
            val bodyText = decodeText(resp.body, ct).trim().removePrefix("\uFEFF").trim()
            val obj = runCatching {
                val cleaned = stripJsonCommentsAndTrailingCommas(bodyText)
                tvBoxJson.parseToJsonElement(cleaned) as? JsonObject
            }.getOrNull() ?: continue

            val dataObj = obj["data"] as? JsonObject
            val resolvedUrl = obj.str("url") ?: dataObj?.str("url") ?: continue
            if (!isUsableResolvedUrl(resolvedUrl, originalUrl = play.url)) continue

            val mergedHeaders = LinkedHashMap<String, String>()
            for ((k, v) in play.headers) putHeader(mergedHeaders, k, v)
            for ((k, v) in parse.header) putHeader(mergedHeaders, k, v)
            val respHeaders = obj["header"].toStringMap()
                .ifEmpty { obj["headers"].toStringMap() }
                .ifEmpty { dataObj?.get("header").toStringMap() }
                .ifEmpty { dataObj?.get("headers").toStringMap() }
            for ((k, v) in respHeaders) putHeader(mergedHeaders, k, v)

            return TvPlay(
                url = resolvedUrl,
                headers = mergedHeaders,
                needParse = false,
                jx = false,
                flag = play.flag,
            )
        }
        return null
    }

    private fun orderByFlag(parses: List<TvBoxParse>, flag: String): List<TvBoxParse> {
        if (flag.isBlank()) {
            val general = parses.filter { it.flags.isEmpty() }
            val specific = parses.filter { it.flags.isNotEmpty() }
            return general + specific
        }
        val matched = ArrayList<TvBoxParse>()
        val general = ArrayList<TvBoxParse>()
        val others = ArrayList<TvBoxParse>()
        for (p in parses) {
            when {
                p.flags.any { it.equals(flag, ignoreCase = true) } -> matched.add(p)
                p.flags.isEmpty() -> general.add(p)
                else -> others.add(p)
            }
        }
        return matched + general + others
    }

    private fun isUsableResolvedUrl(url: String, originalUrl: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://") &&
            !lower.startsWith("rtmp://") && !lower.startsWith("rtsp://")
        ) {
            return false
        }
        val path = lower.substringBefore('#').substringBefore('?')
        if (path.endsWith(".html") || path.endsWith(".htm") || path.endsWith(".shtml")) {
            return false
        }
        if (url == originalUrl && !isDirectMediaUrl(url)) return false
        return true
    }
}
