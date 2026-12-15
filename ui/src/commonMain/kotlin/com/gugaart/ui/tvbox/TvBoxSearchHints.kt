package com.gugaart.ui.tvbox

import com.gugaart.tvbox.TvVod
import com.gugaart.ui.data.Pinyin
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.search.SearchHistoryStore

/** 只记主动提交的片名，沿用搜索记录的去重和上限，和 Emby、其他订阅分开。 */
internal fun tvBoxRecentSearches(local: LocalStore, sub: String): SearchHistoryStore {
    val prefix = "gugaart.tvbox.$sub."
    return SearchHistoryStore(object : LocalStore {
        override fun get(key: String) = local.get(prefix + key)
        override fun set(key: String, value: String) = local.set(prefix + key, value)
        override fun remove(key: String) = local.remove(prefix + key)
    })
}

/** 只利用浏览过的片单，避免为每个字母并发请求整份订阅。 */
internal object TvBoxCatalog {
    private val names = LinkedHashSet<String>()
    private var owner: String? = null

    fun record(sub: String, items: List<TvVod>) {
        if (owner != sub) {
            names.clear()
            owner = sub
        }
        for (item in items) {
            if (item.isAction || item.isFolder) continue
            val title = item.name.trim()
            if (title.isEmpty() || title.length > 80 || "://" in title) continue
            names.remove(title)
            names.add(title)
        }
        while (names.size > 800) names.remove(names.first())
    }

    fun titles(sub: String) = if (owner == sub) names.toList().asReversed() else emptyList()
}

internal fun tvBoxSuggestions(query: String, titles: List<String>): List<String> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    return titles.asSequence().map(String::trim).filter { it.isNotEmpty() && !it.equals(q, true) }
        .distinctBy { it.lowercase() }.mapNotNull { title ->
            val score = when {
                Pinyin.isInitialsQuery(q) && Pinyin.initials(title) == q -> -1
                else -> Pinyin.score(title, q) ?: return@mapNotNull null
            }
            title to score
        }.sortedBy { it.second }.take(8).map { it.first }.toList()
}

/** 唯一的完整拼音缩写可以直接搜中文。同缩写多部片时交给遥控器选择。 */
internal fun tvBoxExactSuggestion(query: String, hints: List<String>): String? {
    val q = query.trim().lowercase()
    if (q.length < 2 || !Pinyin.isInitialsQuery(q) || q.none { it in 'a'..'z' }) return null
    return hints.singleOrNull { Pinyin.initials(it) == q && it.any { ch -> ch.code > 127 } }
}
