package com.gugugaga.app.player

import com.gugugaga.core.BaseItemDto
import kotlin.math.abs
import kotlin.math.floor


object PlayerFormat {

    fun formatClock(ms: Double): String {
        val v = if (!ms.isFinite() || ms < 0) 0.0 else ms
        val total = floor(v / 1000).toLong()
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        val ss = s.toString().padStart(2, '0')
        return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$ss" else "$m:$ss"
    }

    fun formatClock(ms: Long): String = formatClock(ms.toDouble())


    fun episodeLabel(item: BaseItemDto): String {
        if (item.type != "Episode") return ""
        val s = item.parentIndexNumber
        val e = item.indexNumber
        if (s == null && e == null) return ""
        return (if (s != null) "S${s.toString().padStart(2, '0')}" else "") + (if (e != null) "E${e.toString().padStart(2, '0')}" else "")
    }


    fun nextEpisodeTitle(item: BaseItemDto): String = listOf(episodeLabel(item), item.name).filter { it.isNotEmpty() }.joinToString(" ")

    data class TitleLines(val title: String, val subtitle: String)


    fun titleLines(item: BaseItemDto?): TitleLines {
        if (item == null) return TitleLines("", "")
        if (item.type == "Episode") {
            val label = episodeLabel(item)
            val title = item.seriesName?.takeIf { it.isNotEmpty() } ?: item.name
            val second = if (item.name != item.seriesName) item.name else ""
            return TitleLines(title, listOf(label, second).filter { it.isNotEmpty() }.joinToString(" · "))
        }
        return TitleLines(item.name, item.productionYear?.takeIf { it != 0 }?.toString() ?: "")
    }

    val RATES: List<Double> = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 3.0)


    fun stepRate(current: Double, dir: Int): Double {
        var idx = RATES.indexOfFirst { abs(it - current) < 0.01 }
        if (idx < 0) idx = RATES.indexOfFirst { it >= current } - (if (dir > 0) 1 else 0)
        val next = (idx + dir).coerceIn(0, RATES.size - 1)
        return RATES[next]
    }


    fun rateLabel(r: Double): String = (if (r == floor(r)) r.toLong().toString() else r.toString()) + "x"
}
