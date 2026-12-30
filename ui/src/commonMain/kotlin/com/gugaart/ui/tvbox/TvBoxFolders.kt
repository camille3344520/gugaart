package com.gugaart.ui.tvbox

import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.TvBoxPanCenter
import com.gugaart.tvbox.TvBoxQuality
import com.gugaart.tvbox.TvBoxSource
import com.gugaart.tvbox.TvVod
import com.gugaart.tvbox.TvVodDetail
import kotlinx.coroutines.CancellationException








internal object TvBoxFolders {
    private const val MAX_KNOWN = 400


    private const val MAX_GROUPS = 3
    private const val ENOUGH = 4


    private const val MAX_TRIES = 4
    private const val MAX_SHARES = 8

    private val known = LinkedHashSet<String>()
    private val shares = LinkedHashMap<String, List<TvBoxRef>>()


    fun note(ref: TvBoxRef) {
        known += ref.item.routeId
        while (known.size > MAX_KNOWN) known.remove(known.first())
    }

    fun has(ref: TvBoxRef): Boolean = ref.item.routeId in known


    fun sharesOf(ref: TvBoxRef): List<TvBoxRef> = shares[ref.item.routeId].orEmpty()

    fun forget(gone: (TvBoxRef) -> Boolean) {
        known.forgetWorks(gone)
        shares.keys.forgetWorks(gone)
    }

    fun clear() {
        known.clear()
        shares.clear()
    }




    suspend fun detailOf(ref: TvBoxRef, source: TvBoxSource, title: String?, sure: Boolean = has(ref)): TvVodDetail? {
        val first = source.category(ref.vod, 1, emptyMap()).list.filter { !it.isAction }
        if (first.isEmpty() || !sure && !tvboxInsideOf(title, first)) return null
        val (groups, loose) = first.partition { it.isFolder }
        val status = if (first.any { SpiderPan.detect(it.name) != null }) TvBoxPanCenter.status(TvBoxHub.http) else null
        fun rank(v: TvVod) = tvboxLoginRank(SpiderPan.detect(v.name), status)

        val found = LinkedHashMap<TvVod, Int>()
        for (v in loose) found[v] = rank(v)
        for (group in groups.sortedBy(::rank).take(MAX_GROUPS)) {
            if (found.size >= ENOUGH) break
            for (v in quietly { source.category(group.id, 1, emptyMap()).list }.orEmpty()) if (!v.isAction && !v.isFolder) found[v] = rank(group)
        }
        val order = tvboxShareOrder(title, found.keys.toList()) { found[it] ?: 0 }
        for ((i, share) in order.take(MAX_TRIES).withIndex()) {
            val d = quietly { source.detail(share.id) } ?: continue
            if (d.lines.none { it.episodes.isNotEmpty() }) continue
            val rest = (order.drop(i + 1)).take(MAX_SHARES).map { TvBoxRef(ref.sub, it.siteKey.ifEmpty { ref.site }, it.id) }
            for (r in rest) title?.let { TvBoxDetails.rememberTitle(r, it) }
            shares[ref.item.routeId] = rest
            while (shares.size > MAX_KNOWN) shares.remove(shares.keys.first())

            return d.copy(id = ref.vod, name = title ?: d.name, pic = TvBoxCardArt.known(ref))
        }
        return null
    }

    private suspend fun <T> quietly(ask: suspend () -> T): T? = try {
        ask()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}


internal fun tvboxInsideOf(title: String?, list: List<TvVod>): Boolean {
    val key = tvboxTitleKey(title.orEmpty())
    if (key.isEmpty() || list.isEmpty()) return false
    return list.all { v -> if (v.isFolder) tvboxPanGroup(v.name) else key in tvboxTitleKey(v.name) }
}


internal fun tvboxPanGroup(name: String): Boolean = name.length <= 12 && (SpiderPan.detect(name) != null || PAN_GROUP.containsMatchIn(name))

private val PAN_GROUP = Regex("网盘|云盘|线路|磁力|直链")


internal fun tvboxShareOrder(title: String?, list: List<TvVod>, rank: (TvVod) -> Int = { 0 }): List<TvVod> {
    val key = tvboxTitleKey(title.orEmpty())
    return list.sortedWith(compareBy({ if (key.isEmpty() || key in tvboxTitleKey(it.name)) 0 else 1 }, rank, { -TvBoxQuality.tier(it.name, it.remarks) }))
}





internal fun tvboxFilmFolder(v: TvVod, shown: List<TvVod>): Boolean {
    if (!v.isFolder || v.pic.isNullOrBlank() || shown.any { it.isFolder && tvboxPanGroup(it.name) }) return false
    val seen = shown.mapNotNull { it.pic?.takeIf(String::isNotBlank) }.groupingBy { it }.eachCount()
    return seen[v.pic] == 1 && shown.count { seen[it.pic] == 1 } * 5 >= shown.size * 4 && shown.size >= MIN_WALL
}


private const val MIN_WALL = 4





internal fun tvboxShareList(folder: String?, shown: List<TvVod>): Boolean {
    if (folder == null || shown.isEmpty()) return false
    val key = tvboxTitleKey(folder)
    val seen = shown.mapNotNull { it.pic?.takeIf(String::isNotBlank) }.groupingBy { it }.eachCount()
    val posters = shown.count { v -> seen[v.pic] == 1 && !tvboxPanGroup(v.name) && (key.isEmpty() || key !in tvboxTitleKey(v.name)) }
    return posters * 2 < shown.size
}


internal fun tvboxShareName(name: String): String {
    val plain = buildString {
        for (c in name) append(if (c.isSurrogate() || c.code > 0x7F && c.category in DECOR || c == '\u200D' || c == '\uFE0F') ' ' else c)
    }
    return plain.replace(EMPTY_PAIR, " ").replace(SPACE_RUN, " ").trim().trim('|', '｜', '·', '-', ' ').ifEmpty { name.trim() }
}

private val DECOR = setOf(CharCategory.OTHER_SYMBOL, CharCategory.MATH_SYMBOL, CharCategory.MODIFIER_SYMBOL)
private val EMPTY_PAIR = Regex("""《\s*》|【\s*】|\[\s*]|（\s*）|\(\s*\)|〖\s*〗|「\s*」""")
private val SPACE_RUN = Regex("""\s+""")
