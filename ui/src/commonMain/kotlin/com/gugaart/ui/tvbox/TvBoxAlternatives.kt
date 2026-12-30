package com.gugaart.ui.tvbox








object TvBoxAlternatives {
    private const val MAX_ITEMS = 60

    private val alts = LinkedHashMap<String, List<TvBoxRef>>()


    fun register(primary: TvBoxRef, others: List<TvBoxRef>) {
        val key = primary.item.routeId
        val unique = others.map { it.item }.filter { it != primary.item }.distinct()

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


    fun of(primary: TvBoxRef): List<TvBoxRef> {
        val known = registered(primary).ifEmpty { TvBoxHistory.sourcesOf(primary) }.ifEmpty { TvBoxFavorites.sourcesOf(primary) }

        val shares = TvBoxFolders.sharesOf(primary)
        return if (shares.isEmpty()) known else (known + shares).distinct()
    }


    internal fun registered(primary: TvBoxRef): List<TvBoxRef> = alts[primary.item.routeId].orEmpty()

    internal fun forget(gone: (TvBoxRef) -> Boolean) = alts.keys.forgetWorks(gone)

    internal fun clear() = alts.clear()
}
