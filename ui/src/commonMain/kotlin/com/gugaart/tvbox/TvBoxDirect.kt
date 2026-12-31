package com.gugaart.tvbox

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject






object TvBoxDirect {

    const val SITE_KEY = "direct"


    const val GROUP = "直播"


    private val MEDIA = setOf("mp4", "mkv", "avi", "mov", "m4v", "wmv", "webm", "rmvb", "flv", "ts", "m4s", "mpd", "mp3", "aac", "m4a", "flac")

    private val STREAM = Regex("^(https?|rtmps?|rtsp|rtp|udp|mms|srt|igmp)://[^/?#\\s]", RegexOption.IGNORE_CASE)

    private val HLS_TAG = Regex("^#EXT-X-(TARGETDURATION|STREAM-INF|MEDIA-SEQUENCE|ENDLIST|PLAYLIST-TYPE|I-FRAME-STREAM-INF)\\b", RegexOption.MULTILINE)

    private val XML_PROLOG = Regex("^(\\s*(<\\?[\\s\\S]*?\\?>|<!--[\\s\\S]*?-->))*\\s*")

    private val CMS_PARAMS = setOf("ac", "t", "pg", "wd", "ids")


    fun extensionOf(url: String): String {
        val bare = url.substringBefore('#').substringBefore('?')
        val path = if ("://" in bare) bare.substringAfter("://").substringAfter('/', "") else bare
        val name = path.substringAfterLast('/')
        return if ('.' in name) name.substringAfterLast('.').lowercase() else ""
    }

    fun isStreamAddress(s: String): Boolean = STREAM.containsMatchIn(s.trim())


    fun byPath(url: String): TvBoxConfig? = if (isStreamAddress(url) && extensionOf(url) in MEDIA) single(url) else null

    fun isHls(text: String): Boolean = text.trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("#EXTM3U", ignoreCase = true) && HLS_TAG.containsMatchIn(text)


    fun fromText(text: String, url: String): TvBoxConfig? {
        val t = text.removePrefix("\uFEFF").trim()
        if (t.isEmpty()) return null
        if (isCmsXml(t)) return cms(url, type = 0)
        if (isHls(t)) return single(url)

        if (t.startsWith("<") || t.contains("<html", ignoreCase = true) || t.contains("<!doctype", ignoreCase = true)) return null
        val playable = TvBoxLiveParser.parse(t).any { g -> g.channels.any { c -> c.urls.any(::isStreamAddress) } }
        return if (playable) liveList(url) else null
    }

    fun isCmsXml(text: String): Boolean {
        val t = text.removePrefix("\uFEFF").replaceFirst(XML_PROLOG, "")
        fun opens(tag: String) = t.startsWith("<$tag>") || t.startsWith("<$tag ") || t.startsWith("<$tag\n") || t.startsWith("<$tag\r")
        if (opens("list") || opens("class")) return true
        return opens("rss") && (t.contains("<list") || t.contains("<class"))
    }


    fun isCmsJson(root: JsonObject): Boolean {
        if (listOf("sites", "lives", "urls", "storeHouse", "spider", "parses").any { it in root }) return false
        return listOf("class", "list").any { k -> (root[k] as? JsonArray)?.let { a -> a.all { it is JsonObject } } == true }
    }


    fun cmsApi(url: String): String {
        val bare = url.substringBefore('#')
        val q = bare.indexOf('?')
        if (q < 0) return bare
        val kept = bare.substring(q + 1).split('&').filter { it.isNotEmpty() && it.substringBefore('=').lowercase() !in CMS_PARAMS }
        return bare.substring(0, q) + if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
    }

    private fun host(url: String): String =
        url.substringAfter("://", url).substringBefore('/').substringBefore('?').removePrefix("www.").ifEmpty { GROUP }

    fun cms(url: String, type: Int): TvBoxConfig {
        val api = cmsApi(url)
        val site = TvBoxSite(
            key = SITE_KEY, name = host(url), type = type, api = api, ext = null, jar = null,
            searchable = true, quickSearch = true, filterable = false, playerType = null, timeoutSec = null,
            header = emptyMap(), categories = null,
        )
        return empty(url).copy(sites = listOf(site))
    }

    private fun liveList(url: String) = empty(url).copy(lives = listOf(TvBoxLiveSource(host(url), 0, url, epg = null, ua = null, direct = true)))

    private fun single(url: String): TvBoxConfig {
        val name = host(url)
        val channel = TvLiveChannel(name, listOf(url), logo = null, tvgId = null)
        val source = TvBoxLiveSource(name, 0, url, epg = null, ua = null, channels = listOf(TvLiveGroup(GROUP, listOf(channel))), direct = true)
        return empty(url).copy(lives = listOf(source))
    }

    private fun empty(url: String) = TvBoxConfig(
        sourceUrl = url, spider = null, wallpaper = null, notice = null,
        sites = emptyList(), parses = emptyList(), lives = emptyList(), headers = emptyList(), flags = emptyList(),
    )





    fun named(config: TvBoxConfig, name: String): TvBoxConfig {
        val directSite = config.sites.size == 1 && config.sites[0].key == SITE_KEY && config.lives.isEmpty()
        if (!directSite && config.lives.none { it.direct }) return config
        return config.copy(
            sites = if (directSite) listOf(config.sites[0].copy(name = name)) else config.sites,
            lives = config.lives.map { s ->
                if (!s.direct) s
                else s.copy(name = name, channels = s.channels?.map { g -> g.copy(channels = g.channels.map { it.copy(name = name) }) })
            },
        )
    }
}
