package com.gugaart.ui.data

import kotlin.math.ceil
import kotlin.math.max












object ImageSizing {

    val BUCKETS = intArrayOf(240, 360, 480, 600, 800, 960, 1280, 1600, 1920)


    const val MARGIN = 1.25f

    private fun hasPrimary(url: String): Boolean {
        val idx = url.indexOf("/Images/Primary", ignoreCase = true)
        if (idx < 0) return false
        val after = idx + "/Images/Primary".length
        return after == url.length || url[after] == '/' || url[after] == '?'
    }

    private fun replaceMaxWidth(url: String, choose: (asked: Int) -> Int?): String {
        val q = url.indexOf('?')
        if (q < 0) return url
        var pos = q
        while (pos >= 0 && pos < url.length) {
            val idx = url.indexOf("maxWidth=", pos + 1)
            if (idx < 0) return url
            val sep = url[idx - 1]
            if (sep == '?' || sep == '&') {
                val valStart = idx + "maxWidth=".length
                var valEnd = valStart
                while (valEnd < url.length && url[valEnd] in '0'..'9') valEnd++
                if (valEnd > valStart) {
                    val asked = url.substring(valStart, valEnd).toIntOrNull() ?: return url
                    val target = choose(asked) ?: return url
                    if (target == asked) return url
                    return buildString(url.length) {
                        append(url, 0, valStart)
                        append(target)
                        append(url, valEnd, url.length)
                    }
                }
            }
            pos = idx
        }
        return url
    }


    fun forBox(url: String, boxW: Int, boxH: Int): String {
        if (boxW <= 0 || boxH <= 0 || boxH <= boxW) return url
        if (!hasPrimary(url)) return url
        val need = ceil(max(boxW.toFloat(), boxH * 2f / 3f) * MARGIN).toInt()
        val bucket = BUCKETS.firstOrNull { it >= need } ?: return url
        return replaceMaxWidth(url) { asked -> if (bucket >= asked) null else bucket }
    }






    fun strip(url: String, boxW: Int, boxH: Int): String {
        if (boxW <= 0 || boxH <= 0) return url
        val need = ceil(max(boxW * MARGIN, boxH * WIDEST)).toInt()
        val bucket = BUCKETS.firstOrNull { it >= need } ?: return url
        return replaceMaxWidth(url) { asked -> if (bucket >= asked) null else bucket }
    }

    private const val WIDEST = 2.4f




    private const val REMEMBER_MAX = 4096
    private val last = LinkedHashMap<String, String>()


    fun lastFor(url: String): String? {
        val v = last.remove(url) ?: return null
        last[url] = v
        return v
    }


    fun sized(url: String, boxW: Int, boxH: Int): String = forBox(url, boxW, boxH).also {
        last.remove(url)
        last[url] = it
        if (last.size > REMEMBER_MAX) last.entries.iterator().let { i -> i.next(); i.remove() }
    }





    fun hero(url: String, drawnW: Int): String {
        val bucket = BUCKETS.first { it >= minOf(drawnW, HERO_MAX) }
        return replaceMaxWidth(url) { asked -> if (bucket <= asked) null else bucket }
    }

    private const val HERO_MAX = 1600


    fun capWidth(url: String, maxW: Int): String =
        replaceMaxWidth(url) { asked -> if (asked <= maxW) null else maxW }
}
