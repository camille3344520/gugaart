package com.gugaart.ui.data





object Pinyin {

    fun initialOf(ch: Char): Char? {
        val c = ch.code
        return when {
            c in PINYIN_FIRST until PINYIN_FIRST + PINYIN_INITIALS.length -> PINYIN_INITIALS[c - PINYIN_FIRST]
            ch in 'a'..'z' || ch in '0'..'9' -> ch
            ch in 'A'..'Z' -> ch.lowercaseChar()
            else -> null
        }
    }


    fun initials(name: String): String = buildString { for (ch in name) initialOf(ch)?.let(::append) }


    fun isInitialsQuery(q: String): Boolean = q.isNotEmpty() && q.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }





    fun match(name: String, query: String): IntRange? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val at = name.indexOf(q, ignoreCase = true)
        if (at >= 0) return at until at + q.length



        val cq = q.filterNot { it.isWhitespace() }
        if (cq.isNotEmpty()) {
            val keep = ArrayList<Int>(name.length)
            val cn = StringBuilder(name.length)
            for ((i, ch) in name.withIndex()) if (!ch.isWhitespace()) { keep += i; cn.append(ch) }
            val hit = cn.indexOf(cq, ignoreCase = true)
            if (hit >= 0) return keep[hit]..keep[hit + cq.length - 1]
        }
        if (!isInitialsQuery(q)) return null

        val pos = ArrayList<Int>(name.length)
        val ini = StringBuilder(name.length)
        for ((i, ch) in name.withIndex()) initialOf(ch)?.let { pos += i; ini.append(it) }
        val hit = ini.indexOf(q.lowercase())
        if (hit < 0) return null
        return pos[hit]..pos[hit + q.length - 1]
    }


    fun score(name: String, query: String): Int? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val at = name.indexOf(q, ignoreCase = true)
        if (at >= 0) return at
        val r = match(name, q) ?: return null
        return 1000 + r.first
    }
}
