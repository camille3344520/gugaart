package com.gugugaga.danmaku.render


const val REF_PX = 40.0







class TextMeter(
    private val capacity: Int = 4096,
    private val measure: ((text: String, refPx: Double) -> Double)? = null,
) {
    private val cache = LinkedHashMap<String, Double>()


    var misses = 0
        private set


    fun width(text: String, fontPx: Double): Double {
        var ref = cache[text]
        if (ref == null) {
            ref = measureRef(text)
            misses++
            if (cache.size >= capacity) evict()
            cache[text] = ref
        }
        return (ref * fontPx) / REF_PX
    }


    fun warm(text: String): Boolean {
        if (cache.containsKey(text)) return false
        width(text, REF_PX)
        return true
    }

    fun has(text: String): Boolean = cache.containsKey(text)

    val size: Int get() = cache.size

    fun clear() {
        cache.clear()
    }

    private fun measureRef(text: String): Double {
        val m = measure ?: return estimateWidth(text, REF_PX)
        val w = m(text, REF_PX)
        return if (w > 0 || text.isEmpty()) w else estimateWidth(text, REF_PX)
    }

    private fun evict() {

        var n = capacity shr 2
        val it = cache.keys.iterator()
        while (it.hasNext() && n > 0) {
            it.next()
            it.remove()
            n--
        }
    }
}


fun estimateWidth(text: String, fontPx: Double): Double {
    var em = 0.0
    var i = 0
    while (i < text.length) {
        val c = text[i].code
        if (c < 0x80) em += if (c == 32) 0.3 else 0.56
        else if (c in 0xd800..0xdbff) {

            em += 1.15
            i++
        } else em += 1.0
        i++
    }
    return em * fontPx
}
