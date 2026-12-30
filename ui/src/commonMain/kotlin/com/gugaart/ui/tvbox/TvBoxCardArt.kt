package com.gugaart.ui.tvbox





internal object TvBoxCardArt {
    private const val MAX = 200

    private val posters = LinkedHashMap<String, String>()


    fun note(ref: TvBoxRef?, poster: String?) {
        if (ref == null || poster.isNullOrBlank()) return
        val key = ref.item.routeId
        posters.remove(key)
        posters[key] = poster
        while (posters.size > MAX) posters.remove(posters.keys.first())
    }

    fun of(ref: TvBoxRef): String? = posters[ref.item.routeId]


    fun known(ref: TvBoxRef): String? = of(ref) ?: TvBoxSearchStore.current?.groupFor(ref.item)?.picVod?.let { v ->
        tvboxPicUrl(v.pic, TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == v.siteKey }?.api)
    }

    internal fun forget(gone: (TvBoxRef) -> Boolean) = posters.keys.forgetWorks(gone)

    internal fun clear() = posters.clear()
}
