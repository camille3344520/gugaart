package com.gugaart.ui.tvbox

/*
 * 同一部片在别的站点的来源（主理人 2026-12-01：「没有资源要会自动换资源，用户肯定希望点开就能看的」）。
 * 搜索页把各站同名同年的结果合成一张卡，点开时把其余的来源登记在这里（按这部片的详情页 routeId）；
 * 播放器（TvBoxPlayerClient）在这个来源的线路都放不了时，按登记的顺序换到下一个来源的同一集。
 * 只在内存里，进程没了就没了；数量有上限。
 */
object TvBoxAlternatives {
    private const val MAX_ITEMS = 60

    private val alts = LinkedHashMap<String, List<TvBoxRef>>()

    /** [primary] 这部片（详情页那一级）的其他来源，按优先顺序；不含它自己。 */
    fun register(primary: TvBoxRef, others: List<TvBoxRef>) {
        val key = primary.item.routeId
        val unique = others.map { it.item }.filter { it != primary.item }.distinct()
        // 同站的十几个版本不能把晚回来的其他站挤出选集。没超限时保持原排序。
        val list = if (unique.size <= TvBoxWorks.MAX_ALTS) unique else {
            val sites = hashSetOf(primary.site)
            val (first, more) = unique.partition { sites.add(it.site) }
            (first + more).take(TvBoxWorks.MAX_ALTS)
        }
        alts.remove(key)
        if (list.isEmpty()) return
        alts[key] = list
        while (alts.size > MAX_ITEMS) alts.remove(alts.keys.first())
    }

    /** 登记过的其他来源；没有 = 空。 */
    fun of(primary: TvBoxRef): List<TvBoxRef> = alts[primary.item.routeId].orEmpty()

    internal fun clear() = alts.clear()
}
