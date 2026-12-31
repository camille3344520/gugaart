package com.gugaart.tvbox

data class TvLiveGroup(
    val name: String,
    val channels: List<TvLiveChannel>,
)

data class TvLiveChannel(
    val name: String,
    val urls: List<String>,
    val logo: String?,
    val tvgId: String?,

    val headers: Map<String, Map<String, String>> = emptyMap(),
)

object TvBoxLiveParser {
    private val EXTINF_ATTR_RE = Regex("""([A-Za-z0-9_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s,]+))""")

    private class MutableChannel(
        val name: String,
        val urls: MutableList<String> = ArrayList(),
        var logo: String? = null,
        var tvgId: String? = null,
        val headers: MutableMap<String, Map<String, String>> = LinkedHashMap(),
    )

    private class GroupAccumulator {
        private val groups = LinkedHashMap<String, LinkedHashMap<String, MutableChannel>>()


        fun add(groupName: String, channelName: String, urls: List<String>, logo: String?, tvgId: String?, headers: Map<String, String> = emptyMap()) {
            val gName = groupName.trim().ifEmpty { "默认" }
            val cName = channelName.trim()
            if (cName.isEmpty() || urls.isEmpty()) return
            val groupMap = groups.getOrPut(gName) { LinkedHashMap() }
            val ch = groupMap.getOrPut(cName) { MutableChannel(cName) }
            if (ch.logo == null && !logo.isNullOrBlank()) ch.logo = logo.trim()
            if (ch.tvgId == null && !tvgId.isNullOrBlank()) ch.tvgId = tvgId.trim()
            for (u in urls) {
                val (clean, own) = splitLiveHeaders(u.trim())
                if (clean.isEmpty()) continue
                if (clean !in ch.urls) ch.urls.add(clean)
                val all = LinkedHashMap(headers)
                for ((k, v) in own) putHeader(all, k, v)
                if (all.isNotEmpty() && clean !in ch.headers) ch.headers[clean] = all
            }
        }

        fun build(): List<TvLiveGroup> = groups.map { (gName, chMap) ->
            TvLiveGroup(
                name = gName,
                channels = chMap.values.map { ch ->
                    TvLiveChannel(
                        name = ch.name,
                        urls = ch.urls.toList(),
                        logo = ch.logo,
                        tvgId = ch.tvgId,
                        headers = ch.headers.toMap(),
                    )
                },
            )
        }
    }

    private val GUIDE_ATTR = Regex("(?i)\\b(?:x-tvg-url|url-tvg)\\s*=\\s*\"([^\"]*)\"")


    fun guideAddress(text: String): String? {
        val head = text.removePrefix("\uFEFF").trimStart().substringBefore('\n')
        if (!head.startsWith("#EXTM3U", ignoreCase = true)) return null
        return GUIDE_ATTR.find(head)?.groupValues?.get(1)?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun parse(text: String): List<TvLiveGroup> {
        val normalized = text.removePrefix("\uFEFF")
        if (normalized.isBlank()) return emptyList()
        val lines = normalized.lines()
        val isM3u = lines.any {
            val t = it.trimStart()
            t.startsWith("#EXTM3U", ignoreCase = true) || t.startsWith("#EXTINF", ignoreCase = true)
        }
        return if (isM3u) parseM3u(lines) else parseTxt(lines)
    }

    private fun parseM3u(lines: List<String>): List<TvLiveGroup> {
        val acc = GroupAccumulator()
        var pendingGroup: String? = null
        var pendingName: String? = null
        var pendingLogo: String? = null
        var pendingTvgId: String? = null
        val pendingHeaders = LinkedHashMap<String, String>()

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> continue
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val commaIdx = findExtinfComma(line)
                    val meta = if (commaIdx >= 0) line.substring(0, commaIdx) else line
                    val title = if (commaIdx >= 0) line.substring(commaIdx + 1).trim() else ""

                    var groupTitle: String? = null
                    var logo: String? = null
                    var tvgId: String? = null
                    var tvgName: String? = null

                    for (m in EXTINF_ATTR_RE.findAll(meta)) {
                        val k = m.groupValues[1].lowercase()
                        val v = m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } }.trim()
                        when (k) {
                            "group-title" -> if (v.isNotEmpty()) groupTitle = v
                            "tvg-logo" -> if (v.isNotEmpty()) logo = v
                            "tvg-id" -> if (v.isNotEmpty()) tvgId = v
                            "tvg-name" -> if (v.isNotEmpty()) tvgName = v
                        }
                    }

                    pendingGroup = groupTitle ?: pendingGroup

                    if (pendingName != null) pendingHeaders.clear()
                    pendingName = title.ifEmpty { tvgName.orEmpty() }
                    pendingLogo = logo
                    pendingTvgId = tvgId
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val grp = line.substringAfter(':').trim()
                    if (grp.isNotEmpty()) pendingGroup = grp
                }
                line.startsWith(VLC_OPTION, ignoreCase = true) -> {
                    val name = VLC_HEADERS[line.substring(VLC_OPTION.length).substringBefore('=').trim().lowercase()]
                    val value = asciiHeaderValue(line.substringAfter('=', "").trim().removeSurrounding("\""))
                    if (name != null && value.isNotEmpty()) putHeader(pendingHeaders, name, value)
                }
                line.startsWith("#") -> continue
                else -> {
                    val name = pendingName?.takeIf { it.isNotEmpty() } ?: splitLiveHeaders(line).first
                    acc.add(
                        groupName = pendingGroup ?: "默认",
                        channelName = name,
                        urls = listOf(line),
                        logo = pendingLogo,
                        tvgId = pendingTvgId,
                        headers = pendingHeaders.toMap(),
                    )
                    pendingGroup = null
                    pendingName = null
                    pendingLogo = null
                    pendingTvgId = null
                    pendingHeaders.clear()
                }
            }
        }
        return acc.build()
    }


    private const val VLC_OPTION = "#EXTVLCOPT:"
    private val VLC_HEADERS = mapOf("http-user-agent" to "User-Agent", "http-referrer" to "Referer", "http-referer" to "Referer")

    private val HEADER_NAME = Regex("[A-Za-z][A-Za-z0-9-]*")





    internal fun splitLiveHeaders(raw: String): Pair<String, Map<String, String>> {
        val bar = raw.indexOf('|')
        if (bar <= 0) return raw to emptyMap()
        val out = LinkedHashMap<String, String>()
        for (part in raw.substring(bar + 1).split('&')) {
            val name = part.substringBefore('=', "").trim()
            val value = asciiHeaderValue(decodeUrlComponent(part.substringAfter('=', "")).trim())
            if (HEADER_NAME.matches(name) && value.isNotEmpty()) putHeader(out, name, value)
        }
        return if (out.isEmpty()) raw to emptyMap() else raw.substring(0, bar).trim() to out
    }

    private fun findExtinfComma(line: String): Int {
        var inDouble = false
        var inSingle = false
        var lastComma = -1
        for (i in line.indices) {
            val c = line[i]
            when {
                c == '"' && !inSingle -> inDouble = !inDouble
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == ',' && !inDouble && !inSingle -> lastComma = i
            }
        }
        return lastComma
    }

    private fun parseTxt(lines: List<String>): List<TvLiveGroup> {
        val acc = GroupAccumulator()
        var currentGroup = "默认"
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue
            val genreIdx = line.indexOf(",#genre#", ignoreCase = true)
            if (genreIdx >= 0) {
                currentGroup = line.substring(0, genreIdx).trim().ifEmpty { "默认" }
                continue
            }
            val comma = line.indexOf(',')
            if (comma <= 0) continue
            val name = line.substring(0, comma).trim()
            val rawUrls = line.substring(comma + 1).trim()
            if (name.isEmpty() || rawUrls.isEmpty()) continue
            val urls = rawUrls.split('#').map { it.trim() }.filter { it.isNotEmpty() }
            acc.add(
                groupName = currentGroup,
                channelName = name,
                urls = urls,
                logo = null,
                tvgId = null,
            )
        }
        return acc.build()
    }
}
