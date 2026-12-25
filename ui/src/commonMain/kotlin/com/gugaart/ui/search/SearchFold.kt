package com.gugaart.ui.search

import com.gugaart.ui.data.Pinyin












class Folded(val text: String, val src: IntArray) {

    fun range(from: Int, to: Int): IntRange? = if (from < 0 || to <= from || to > src.size) null else src[from]..src[to - 1]

    override fun toString(): String = text
}


class FoldPair(val plain: Folded, val num: Folded)

object SearchFold {

    fun simplify(c: Char): Char {
        if (c.code < 0x3400) return c
        var lo = 0
        var hi = T2S_FROM.length - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val m = T2S_FROM[mid]
            when {
                m < c -> lo = mid + 1
                m > c -> hi = mid - 1
                else -> return T2S_TO[mid]
            }
        }
        return c
    }


    fun foldChar(ch: Char): Char {
        var c = ch
        if (c.code in 0xFF01..0xFF5E) c = (c.code - 0xFEE0).toChar()
        if (c.isHighSurrogate() || c.isLowSurrogate()) return c
        if (!c.isLetterOrDigit()) return 0.toChar()
        if (c.code < 0x80) return c.lowercaseChar()
        if (c.code < 0x250) return unaccent(c.lowercaseChar())
        return simplify(c)
    }

    private fun unaccent(c: Char): Char = when (c) {
        'à', 'á', 'â', 'ã', 'ä', 'å', 'ā' -> 'a'
        'ç' -> 'c'
        'è', 'é', 'ê', 'ë', 'ē' -> 'e'
        'ì', 'í', 'î', 'ï', 'ī' -> 'i'
        'ñ' -> 'n'
        'ò', 'ó', 'ô', 'õ', 'ö', 'ø', 'ō' -> 'o'
        'ù', 'ú', 'û', 'ü', 'ū' -> 'u'
        'ý', 'ÿ' -> 'y'
        else -> c
    }


    fun fold(s: String): FoldPair {
        val plain = foldPlain(s)
        val num = foldNumbers(s, plain)
        return FoldPair(plain, num ?: plain)
    }

    fun foldPlain(s: String): Folded {
        val out = StringBuilder(s.length)
        val src = IntArray(s.length)
        var n = 0
        for (i in s.indices) {
            val c = foldChar(s[i])
            if (c.code == 0) continue
            out.append(c)
            src[n++] = i
        }
        return Folded(out.toString(), src.copyOf(n))
    }


    private fun foldNumbers(s: String, plain: Folded): Folded? {
        val roman = romanTokens(s)
        if (roman.isEmpty() && plain.text.none { it in CN_DIGITS }) return null
        val out = StringBuilder(plain.text.length)
        val src = ArrayList<Int>(plain.text.length)
        var i = 0
        val t = plain.text
        while (i < t.length) {
            val origin = plain.src[i]
            val r = roman[origin]
            if (r != null) {

                val (len, value) = r
                for (d in value.toString()) {
                    out.append(d)
                    src += origin
                }
                i += len
                continue
            }
            if (t[i] in CN_DIGITS) {
                var j = i
                while (j < t.length && t[j] in CN_DIGITS) j++
                val value = cnNumber(t, i, j)
                if (value != null) {
                    val digits = value.toString()
                    for ((k, d) in digits.withIndex()) {
                        out.append(d)
                        src += plain.src[minOf(i + k * (j - i) / digits.length, j - 1)]
                    }
                    i = j
                    continue
                }
            }
            out.append(t[i])
            src += origin
            i++
        }
        return Folded(out.toString(), src.toIntArray())
    }

    private const val CN_DIGITS = "零〇一二两三四五六七八九十百千"

    private fun cnDigit(c: Char): Int = when (c) {
        '零', '〇' -> 0
        '一' -> 1
        '二', '两' -> 2
        '三' -> 3
        '四' -> 4
        '五' -> 5
        '六' -> 6
        '七' -> 7
        '八' -> 8
        '九' -> 9
        else -> -1
    }





    fun cnNumber(t: CharSequence, from: Int = 0, to: Int = t.length): Int? {
        if (to <= from) return null
        var hasDigit = false
        var hasUnit = false
        for (k in from until to) {
            val c = t[k]
            if (cnDigit(c) > 0 || c == '十') hasDigit = true
            if (c == '十' || c == '百' || c == '千') hasUnit = true
        }
        if (!hasDigit) return null
        if (!hasUnit) {

            if (to - from > 6) return null
            var v = 0
            for (k in from until to) v = v * 10 + cnDigit(t[k])
            return v
        }
        var total = 0
        var digit = -1
        var lastUnit = 10_000
        for (k in from until to) {
            val c = t[k]
            val d = cnDigit(c)
            if (d >= 0) {
                if (digit > 0) return null
                digit = d
                continue
            }
            val unit = when (c) {
                '十' -> 10
                '百' -> 100
                '千' -> 1000
                else -> return null
            }
            if (unit >= lastUnit) return null
            if (digit == 0) return null
            total += (if (digit < 0) 1 else digit) * unit
            if (digit < 0 && unit != 10) return null
            lastUnit = unit
            digit = -1
        }
        if (digit > 0) total += digit
        return total
    }


    private fun romanTokens(s: String): Map<Int, Pair<Int, Int>> {
        var out: HashMap<Int, Pair<Int, Int>>? = null
        var i = 0
        while (i < s.length) {
            if (s[i] in "IVX" && (i == 0 || !s[i - 1].isLetterOrDigit())) {
                var j = i
                while (j < s.length && s[j] in "IVX") j++
                if (j - i >= 2 && (j == s.length || !s[j].isLetterOrDigit())) {
                    romanValue(s, i, j)?.let { v -> (out ?: HashMap<Int, Pair<Int, Int>>().also { out = it })[i] = (j - i) to v }
                }
                i = j
            } else i++
        }
        return out ?: emptyMap()
    }

    private val ROMAN = (1..39).associateBy { roman(it) }

    private fun roman(n: Int): String {
        val tens = arrayOf("", "X", "XX", "XXX")
        val ones = arrayOf("", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX")
        return tens[n / 10] + ones[n % 10]
    }

    private fun romanValue(s: String, from: Int, to: Int): Int? = ROMAN[s.substring(from, to)]


    fun hasNumber(q: FoldPair): Boolean = q.num !== q.plain || q.plain.text.any { it in '0'..'9' }
}





class PinyinKey(

    val full: String,

    val fullSrc: IntArray,

    val starts: BooleanArray,

    val initials: String,
    val initialsSrc: IntArray,

    val units: List<PinyinUnit>?,
)


class PinyinUnit(val readings: List<String>, val initials: String, val src: Int)

object SearchPinyin {
    private val syllables: List<String> by lazy { listOf("") + PINYIN_SYLLABLES.split(' ') }

    private val alt: Map<Char, List<String>> by lazy {
        PINYIN_ALT.split(' ').filter { it.length > 1 }.associate { it[0] to it.substring(1).split(',') }
    }


    fun syllable(c: Char): String? {
        val i = c.code - PINYIN_FULL_FIRST
        if (i < 0 || i * 2 + 1 >= PINYIN_FULL.length) return null
        val idx = PINYIN_FULL[i * 2].digitToInt(36) * 36 + PINYIN_FULL[i * 2 + 1].digitToInt(36)
        return if (idx == 0) null else syllables[idx]
    }


    fun readings(c: Char): List<String> {
        val main = syllable(c) ?: syllable(SearchFold.simplify(c))
        val more = alt[c] ?: alt[SearchFold.simplify(c)]
        return when {
            main == null -> more.orEmpty()
            more == null -> listOf(main)
            else -> listOf(main) + more
        }
    }

    fun key(s: String): PinyinKey {
        val full = StringBuilder(s.length * 3)
        val fullSrc = ArrayList<Int>(s.length * 3)
        val starts = ArrayList<Boolean>(s.length * 3)
        val ini = StringBuilder(s.length)
        val iniSrc = ArrayList<Int>(s.length)
        val units = ArrayList<PinyinUnit>(s.length)
        var multi = false
        for ((i, raw) in s.withIndex()) {
            val c = if (raw.code in 0xFF01..0xFF5E) (raw.code - 0xFEE0).toChar() else raw
            val rs = readings(c)
            val initial = Pinyin.initialOf(c)
            if (rs.isNotEmpty()) {
                for ((k, ch) in rs[0].withIndex()) {
                    full.append(ch)
                    fullSrc += i
                    starts += k == 0
                }
            } else if (c.code < 0x80 && c.isLetterOrDigit()) {
                full.append(c.lowercaseChar())
                fullSrc += i
                starts += true
            }
            if (initial != null) {
                ini.append(initial)
                iniSrc += i
                val readingsHere = rs.ifEmpty { listOf(c.lowercaseChar().toString()) }
                val inis = buildString {
                    append(initial)
                    for (r in readingsHere) if (r[0] !in this) append(r[0])
                }
                if (readingsHere.size > 1 || inis.length > 1) multi = true
                units += PinyinUnit(readingsHere, inis, i)
            }
        }
        return PinyinKey(full.toString(), fullSrc.toIntArray(), starts.toBooleanArray(), ini.toString(), iniSrc.toIntArray(), units.takeIf { multi })
    }


    fun matchFull(units: List<PinyinUnit>, q: String): IntRange? {
        for (i in units.indices) {
            val end = from(units, i, q, 0)
            if (end >= 0) return units[i].src..units[end].src
        }
        return null
    }

    private fun from(u: List<PinyinUnit>, i: Int, q: String, at: Int): Int {
        if (i >= u.size) return -1
        val rest = q.length - at
        for (r in u[i].readings) {
            if (rest <= r.length) {
                if (r.regionMatches(0, q, at, rest)) return i
            } else if (q.regionMatches(at, r, 0, r.length)) {
                val e = from(u, i + 1, q, at + r.length)
                if (e >= 0) return e
            }
        }
        return -1
    }


    fun matchInitials(units: List<PinyinUnit>, q: String): IntRange? {
        if (q.length > units.size) return null
        outer@ for (i in 0..units.size - q.length) {
            for (k in q.indices) if (q[k] !in units[i + k].initials) continue@outer
            return units[i].src..units[i + q.length - 1].src
        }
        return null
    }
}
