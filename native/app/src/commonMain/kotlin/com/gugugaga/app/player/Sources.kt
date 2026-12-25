package com.gugugaga.app.player

import com.gugugaga.core.ResolvedCandidate
import com.gugugaga.core.ResolvedPlayback







interface UrlRewriter {

    val active: Boolean get() = true





    suspend fun open(url: String, headers: Map<String, String>, cdnHeaders: Map<String, String>, options: RewriteOptions): RewrittenUrl


    suspend fun close(id: String) {}


    suspend fun stats(id: String): String? = null


    suspend fun startupInfo(id: String): String? = null


    suspend fun live(id: String): MultiConnection? = null

    object Identity : UrlRewriter {
        override val active: Boolean get() = false
        override suspend fun open(url: String, headers: Map<String, String>, cdnHeaders: Map<String, String>, options: RewriteOptions) = RewrittenUrl("", url)
    }
}






data class RewriteOptions(
    val threads: Int = 8,
    val chunkKiB: Int = 4096,
    val readAheadMiB: Int = 128,
    val firstUrl: String? = null,
    val bitrateBps: Long? = null,
)


data class RewrittenUrl(
    val id: String,
    val url: String,

    val detail: String? = null,

    val route: String? = null,
) {
    override fun toString(): String = "RewrittenUrl(id=$id)"
}


object Candidates {
    fun emby(r: ResolvedPlayback): ResolvedCandidate = ResolvedCandidate("emby", r.url, r.headers)


    fun of(r: ResolvedPlayback): List<ResolvedCandidate> = r.candidates.ifEmpty { listOf(emby(r)) }


    fun order(list: List<ResolvedCandidate>, preferStrmTarget: Boolean): List<ResolvedCandidate> {
        val strm = list.filter { it.kind == "strm-target" }
        val emby = list.filter { it.kind == "emby" }
        return if (preferStrmTarget) strm + emby else emby + strm
    }


    fun label(kind: String, accelerated: Boolean = false): String {
        val base = if (kind == "strm-target") "strm直连" else "Emby中转"
        return if (accelerated) "$base · 加速器" else base
    }
}





internal fun hostKeyOf(url: String): String? {
    val scheme = url.indexOf("://")
    if (scheme <= 0) return null
    val start = scheme + 3
    var end = url.length
    for (i in start until url.length) {
        val ch = url[i]
        if (ch == '/' || ch == '?' || ch == '#') {
            end = i
            break
        }
    }
    val authority = url.substring(start, end)
    if (authority.isEmpty()) return null
    val at = authority.lastIndexOf('@')
    return authority.substring(at + 1).lowercase().ifEmpty { null }
}







fun multiConnectionCandidate(kind: String, url: String, playlist: Boolean): Boolean {
    if (kind != "strm-target" || playlist) return false
    if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(url)) return false
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    if (path.endsWith(".m3u8") || path.endsWith(".m3u")) return false
    val host = hostKeyOf(url)?.let { h -> if (h.startsWith("[")) h.substringBefore(']') + "]" else h.substringBefore(':') } ?: return false
    return !com.gugugaga.accelerator.isLanHost(host)
}


fun isPlaylistContainer(container: String?): Boolean = container?.lowercase()?.let { it == "hls" || it.contains("m3u8") } == true
