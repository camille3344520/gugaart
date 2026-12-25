package com.gugaart.ui.subtitle

import com.gugaart.ui.player.danmakuCore
import com.gugaart.ui.player.normTitle
import com.gugugaga.app.AppGraph
import com.gugugaga.danmaku.match.DanmakuAnime
import com.gugugaga.danmaku.match.t2s
import com.gugugaga.danmaku.settings.parseDanmakuPrefsFromBlob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull










object SubtitleAliases {
    private val cache = HashMap<String, List<String>>()


    const val TIMEOUT_MS = 15_000L


    const val KEY_PREFIX = "gugaart.subtitle-aliases.v1:"

    suspend fun of(g: AppGraph, series: String): List<String> {
        val key = series.trim()
        if (key.isEmpty()) return emptyList()
        cache[key]?.let { return it }
        runCatching { g.deps.local.get(KEY_PREFIX + key) }.getOrNull()?.let { saved ->
            val list = saved.split('\n').filter { it.isNotBlank() }
            cache[key] = list
            return list
        }
        val hits = try {
            val m = g.danmaku.matcher(parseDanmakuPrefsFromBlob(g.settings.value).sourcePriority) ?: return emptyList()
            withTimeoutOrNull(TIMEOUT_MS) { m.searchAnime(key) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return emptyList()
        val found = aliasesFrom(hits, key)
        cache[key] = found

        if (hits.isNotEmpty()) runCatching { g.deps.local.set(KEY_PREFIX + key, found.joinToString("\n")) }
        return found
    }


    private val NUM_STAGE = Regex("""(?i)\b[0-9]{1,2}(?:st|nd|rd|th)\s*stage\b""")

    private fun key(s: String): String = normTitle(t2s(s))


    fun clean(name: String): String =
        danmakuCore(name).replace(NUM_STAGE, " ").trim().trimEnd(':', '：', '-', '·', ' ').trim()


    fun aliasesFrom(hits: List<DanmakuAnime>, series: String): List<String> {
        val want = key(series)
        if (want.isEmpty()) return emptyList()
        val out = LinkedHashMap<String, String>()
        for (a in hits) {
            val names = listOf(a.title) + a.aliases
            if (names.none { key(clean(it)) == want }) continue
            for (n in names) {
                val c = clean(n)
                val k = key(c)
                if (k.isNotEmpty() && k != want) out.getOrPut(k) { c }
            }
        }
        return out.values.toList()
    }


    fun reset() = cache.clear()
}
