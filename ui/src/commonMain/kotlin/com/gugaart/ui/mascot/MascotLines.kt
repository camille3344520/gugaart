package com.gugaart.ui.mascot


enum class DayBand {
    Morning, Noon, Evening, Night;

    companion object {

        fun of(hour: Int): DayBand = when (((hour % 24) + 24) % 24) {
            in 5..10 -> Morning
            in 11..16 -> Noon
            in 17..22 -> Evening
            else -> Night
        }
    }
}


class MascotLine(val key: String, val text: String, val band: DayBand?, val minPct: Int?, val maxPct: Int?)





data class LineFacts(
    val title: String? = null,

    val ep: Int? = null,

    val remain: String? = null,

    val pct: Int? = null,

    val time: String? = null,

    val n: Int? = null,

    val next: Int? = null,

    val seen: Int? = null,
) {
    fun value(name: String): String? = when (name) {
        "title" -> title
        "ep" -> ep?.toString()
        "remain" -> remain
        "pct" -> pct?.toString()
        "time" -> time
        "n" -> n?.toString()
        "next" -> next?.toString()
        "seen" -> seen?.toString()
        else -> null
    }
}


object MascotLines {
    private val byKey: Map<String, List<MascotLine>> by lazy { MASCOT_LINE_TABLE.groupBy { it.key } }

    val keys: Set<String> get() = byKey.keys

    fun count(key: String): Int = byKey[key]?.size ?: 0


    fun placeholders(text: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (true) {
            val a = text.indexOf('{', i)
            if (a < 0) break
            val b = text.indexOf('}', a)
            if (b < 0) break
            out += text.substring(a + 1, b)
            i = b + 1
        }
        return out
    }


    fun eligible(line: MascotLine, facts: LineFacts, band: DayBand): Boolean {
        if (line.band != null && line.band != band) return false
        if (line.minPct != null && (facts.pct == null || facts.pct < line.minPct)) return false
        if (line.maxPct != null && (facts.pct == null || facts.pct >= line.maxPct)) return false
        return placeholders(line.text).all { facts.value(it) != null }
    }

    fun fill(text: String, facts: LineFacts): String {
        var out = text
        for (name in placeholders(text)) out = out.replace("{$name}", facts.value(name).orEmpty())
        return out
    }





    fun pick(key: String, facts: LineFacts = LineFacts(), hour: Int = 12, seed: Int = 0, table: List<MascotLine>? = null): String? {
        val band = DayBand.of(hour)
        val pool = (table?.filter { it.key == key } ?: byKey[key].orEmpty()).filter { eligible(it, facts, band) }
        if (pool.isEmpty()) return null
        return fill(pool[((seed % pool.size) + pool.size) % pool.size].text, facts)
    }
}
