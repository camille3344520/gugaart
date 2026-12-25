package com.gugaart.ui.search

import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Title
import kotlin.concurrent.Volatile















object Tier {
    const val EXACT = 0
    const val PREFIX = 1
    const val SUBSTRING = 2
    const val PINYIN = 3
    const val INITIALS = 4
    const val ABBREV = 5
    const val FUZZY = 6
}


enum class FieldKind { Name, Original, Sort }


class SearchField(val kind: FieldKind, val text: String) {
    val fold: FoldPair = SearchFold.fold(text)
    val pinyin: PinyinKey? = if (text.any { SearchPinyin.syllable(it) != null || SearchPinyin.syllable(SearchFold.simplify(it)) != null }) SearchPinyin.key(text) else null

    val words: List<Word> = wordsOf(text)

    class Word(val text: String, val from: Int, val to: Int)

    companion object {
        fun wordsOf(s: String): List<Word> {
            val out = ArrayList<Word>(4)
            var i = 0
            while (i < s.length) {
                val c = SearchFold.foldChar(s[i])
                if (c.code != 0 && c.code < 0x80) {
                    val sb = StringBuilder()
                    val from = i
                    while (i < s.length) {
                        val d = SearchFold.foldChar(s[i])
                        if (d.code == 0 || d.code >= 0x80) break
                        sb.append(d)
                        i++
                    }
                    out += Word(sb.toString(), from, i - 1)
                } else i++
            }
            return out
        }
    }
}


class SearchDoc<T>(
    val item: T,
    val id: String,
    val name: String,
    val fields: List<SearchField>,

    val kindRank: Int,
    val rating: Float,
)





class SearchHit<T>(
    val doc: SearchDoc<T>,
    val tier: Int,
    val field: FieldKind,
    val range: IntRange?,
    val score: Int,
    val fieldText: String = doc.name,
    val fieldRange: IntRange? = range,
) {
    val item: T get() = doc.item
}


class SearchQuery(raw: String) {
    val text: String = raw.trim()
    val fold: FoldPair = SearchFold.fold(text)
    val hasNumber: Boolean = SearchFold.hasNumber(fold)

    val ascii: Boolean = fold.plain.text.isNotEmpty() && fold.plain.text.all { it in 'a'..'z' || it in '0'..'9' }

    val han: Boolean = fold.plain.text.length >= 2 && fold.plain.text.all { it.code in 0x3400..0x9FFF }
    val words: List<String> = SearchField.wordsOf(text).map { it.text }
    val isEmpty: Boolean get() = fold.plain.text.isEmpty()
}

object SearchMatch {

    fun field(f: SearchField, q: SearchQuery): Triple<Int, IntRange?, Int>? {
        if (q.isEmpty) return null

        if (q.hasNumber) text(f.fold.num, q.fold.num)?.let { return it }
        text(f.fold.plain, q.fold.plain)?.let { return it }
        val py = f.pinyin
        if (q.ascii && py != null) {
            val qs = q.fold.plain.text

            if (qs.length >= 2) {
                var at = py.full.indexOf(qs)
                while (at >= 0) {
                    if (py.starts[at]) return Triple(Tier.PINYIN, py.fullSrc[at]..py.fullSrc[at + qs.length - 1], 0)
                    at = py.full.indexOf(qs, at + 1)
                }
                py.units?.let { u -> SearchPinyin.matchFull(u, qs)?.let { return Triple(Tier.PINYIN, it, 1) } }
            }

            val at = py.initials.indexOf(qs)
            if (at >= 0) return Triple(Tier.INITIALS, py.initialsSrc[at]..py.initialsSrc[at + qs.length - 1], 0)
            py.units?.let { u -> SearchPinyin.matchInitials(u, qs)?.let { return Triple(Tier.INITIALS, it, 1) } }
        }

        if (q.han && q.fold.plain.text.length <= 8) abbrev(f.fold.plain, q.fold.plain.text)?.let { return it }

        if (q.words.isNotEmpty() && f.words.isNotEmpty() && q.words.joinToString("") == q.fold.plain.text) fuzzy(f.words, q.words)?.let { return it }
        return null
    }

    private fun text(f: Folded, q: Folded): Triple<Int, IntRange?, Int>? {
        val qt = q.text
        val ft = f.text
        if (qt.isEmpty() || qt.length > ft.length) return null
        if (ft == qt) return Triple(Tier.EXACT, f.range(0, ft.length), 0)
        if (ft.startsWith(qt)) return Triple(Tier.PREFIX, f.range(0, qt.length), 0)
        val at = ft.indexOf(qt)
        if (at >= 0) return Triple(Tier.SUBSTRING, f.range(at, at + qt.length), 0)
        return null
    }


    private fun abbrev(f: Folded, q: String): Triple<Int, IntRange?, Int>? {
        val t = f.text
        var best: Pair<Int, Int>? = null
        var start = t.indexOf(q[0])
        while (start >= 0) {
            var pos = start
            var ok = true
            for (k in 1 until q.length) {
                pos = t.indexOf(q[k], pos + 1)
                if (pos < 0) {
                    ok = false
                    break
                }
            }
            if (!ok) break
            if (best == null || pos - start < best.second - best.first) best = start to pos
            start = t.indexOf(q[0], start + 1)
        }
        val b = best ?: return null
        val span = b.second - b.first + 1
        if (span > q.length * 4) return null
        return Triple(Tier.ABBREV, f.range(b.first, b.second + 1), span - q.length)
    }


    private fun fuzzy(words: List<SearchField.Word>, q: List<String>): Triple<Int, IntRange?, Int>? {
        val used = BooleanArray(words.size)
        var typos = 0
        var from = Int.MAX_VALUE
        var to = -1
        for (qw in q) {
            var hit = -1
            var typo = false
            for ((i, w) in words.withIndex()) {
                if (used[i]) continue
                if (w.text.startsWith(qw)) {
                    hit = i
                    typo = false
                    break
                }
                if (hit < 0 && qw.length >= 5 && qw.all { it in 'a'..'z' } && (within1(qw, w.text) || (w.text.length > qw.length && within1(qw, w.text.substring(0, qw.length))))) {
                    hit = i
                    typo = true
                }
            }
            if (hit < 0) return null
            used[hit] = true
            if (typo) typos++
            from = minOf(from, words[hit].from)
            to = maxOf(to, words[hit].to)
        }
        return Triple(Tier.FUZZY, from..to, typos * 100 + (words.size - q.size))
    }


    fun within1(a: String, b: String): Boolean {
        if (a == b) return true
        val la = a.length
        val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        var i = 0
        while (i < la && i < lb && a[i] == b[i]) i++
        if (la == lb) {
            if (a.regionMatches(i + 1, b, i + 1, la - i - 1)) return true

            return i + 1 < la && a[i] == b[i + 1] && a[i + 1] == b[i] && a.regionMatches(i + 2, b, i + 2, la - i - 2)
        }
        return if (la > lb) a.regionMatches(i + 1, b, i, lb - i) else a.regionMatches(i, b, i + 1, la - i)
    }


    fun <T> doc(d: SearchDoc<T>, q: SearchQuery): SearchHit<T>? {
        var best: SearchHit<T>? = null
        for (f in d.fields) {
            val m = field(f, q) ?: continue
            if (best == null || m.first < best.tier || (m.first == best.tier && m.third < best.score)) {
                best = SearchHit(d, m.first, f.kind, if (f.kind == FieldKind.Name) m.second else null, m.third, f.text, m.second)
                if (m.first == Tier.EXACT && f.kind == FieldKind.Name) break
            }
        }
        return best
    }



    private val ORDER: Comparator<SearchHit<*>> = compareBy<SearchHit<*>> { it.tier }
        .thenBy { it.field.ordinal }
        .thenBy { it.score }
        .thenBy { it.doc.kindRank }

        .thenBy { it.doc.name.length }
        .thenByDescending { it.doc.rating }
        .thenBy { it.doc.name }


    fun <T> search(docs: List<SearchDoc<T>>, q: SearchQuery, limit: Int = Int.MAX_VALUE): List<SearchHit<T>> {
        if (q.isEmpty) return emptyList()
        val out = ArrayList<SearchHit<T>>()
        for (d in docs) doc(d, q)?.let { out += it }
        out.sortWith(ORDER)
        return if (out.size > limit) out.subList(0, limit).toList() else out
    }


    fun range(name: String, query: String): IntRange? {
        val q = SearchQuery(query)
        if (q.isEmpty) return null
        return field(SearchField(FieldKind.Name, name), q)?.second
    }
}


data class EpisodeAsk(val series: String, val season: Int?, val episode: Int)

object EpisodeAsks {
    private const val CN = "零〇一二两三四五六七八九十百千"
    private val SXE = Regex("""^(.*?)[\s._-]*[sS](\d{1,2})\s*[eE][pP]?(\d{1,4})$""")
    private val DI = Regex("""^(.+?)\s*第\s*([0-9$CN]+)\s*[集话話回]$""")
    private val EP = Regex("""^(.+?)\s+[eE][pP]?\s*(\d{1,4})$""")
    private val EP_HAN = Regex("""^(.*[㐀-鿿])\s*[eE][pP]?\s*(\d{1,4})$""")
    private val SPACED = Regex("""^(.+?)\s+([0-9$CN]+)$""")
    private val GLUED = Regex("""^(.*[㐀-鿿])(\d{1,4})$""")

    fun parse(raw: String): EpisodeAsk? {
        val s = buildString { for (c in raw.trim()) append(if (c.code in 0xFF01..0xFF5E) (c.code - 0xFEE0).toChar() else if (c == '　') ' ' else c) }
        if (s.isEmpty()) return null
        SXE.matchEntire(s)?.let { m -> return EpisodeAsk(m.groupValues[1].trim(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }
        for (re in listOf(DI, EP, EP_HAN, SPACED, GLUED)) {
            val m = re.matchEntire(s) ?: continue
            val series = m.groupValues[1].trim()
            val n = number(m.groupValues[2]) ?: continue
            if (series.isEmpty() || n <= 0) continue
            return EpisodeAsk(series, null, n)
        }
        return null
    }

    private fun number(s: String): Int? = s.toIntOrNull() ?: SearchFold.cnNumber(s)
}





class LibraryEngine(titles: List<Title>, episodes: List<Title>, people: List<Person>) {
    val titleDocs: List<SearchDoc<Title>> = titles.distinctBy { it.id }.map { titleDoc(it) }
    val episodeDocs: List<SearchDoc<Title>> = episodes.distinctBy { it.id }.map { episodeDoc(it) }
    val personDocs: List<SearchDoc<Person>> = people.distinctBy { it.id }.map { personDoc(it) }
    private val bySeries: Map<String, List<SearchDoc<Title>>> = episodeDocs.filter { it.item.seriesId != null }.groupBy { it.item.seriesId!! }

    val size: Int get() = titleDocs.size + episodeDocs.size + personDocs.size

    fun titles(query: String, limit: Int = 30): List<SearchHit<Title>> = SearchMatch.search(titleDocs, SearchQuery(query), limit)

    fun people(query: String, limit: Int = 12): List<SearchHit<Person>> = SearchMatch.search(personDocs, SearchQuery(query), limit)


    fun episodes(query: String, limit: Int = 30): List<SearchHit<Title>> {
        val direct = direct(query)
        val named = SearchMatch.search(episodeDocs, SearchQuery(query), limit)
        val seen = direct.map { it.doc.id }.toHashSet()
        return (direct + named.filter { seen.add(it.doc.id) }).take(limit)
    }


    fun direct(query: String): List<SearchHit<Title>> = directWithSeries(query)?.second.orEmpty()


    fun directWithSeries(query: String): Pair<SearchHit<Title>?, List<SearchHit<Title>>>? {
        val ask = EpisodeAsks.parse(query) ?: return null
        val seriesDocs = titleDocs.filter { it.item.kind == Kind.Series }
        val candidates: List<Pair<SearchHit<Title>?, List<SearchDoc<Title>>>> = if (ask.series.isEmpty()) {
            listOf(null to episodeDocs)
        } else {
            SearchMatch.search(seriesDocs, SearchQuery(ask.series), 5).filter { it.tier <= Tier.PINYIN }.map { it to bySeries[it.doc.id].orEmpty() }
        }
        for ((series, eps) in candidates) {
            val hits = eps.filter { it.item.episodeNo == ask.episode && (ask.season == null || it.item.seasonNo == ask.season) }
                .sortedWith(compareBy<SearchDoc<Title>> { if (it.item.seasonNo == 1) 0 else 1 }.thenBy { it.item.seasonNo ?: 0 })
            if (hits.isEmpty()) continue
            val out = hits.take(if (series == null) 30 else 6).map { SearchHit(it, Tier.EXACT, FieldKind.Name, null, 0) }
            return series to out
        }
        return null
    }

    companion object {
        fun titleDoc(t: Title): SearchDoc<Title> {
            val fields = ArrayList<SearchField>(3)
            val name = SearchField(FieldKind.Name, t.name)
            fields += name
            val seen = hashSetOf(name.fold.plain.text)
            t.originalTitle?.let { SearchField(FieldKind.Original, it) }?.takeIf { seen.add(it.fold.plain.text) }?.let { fields += it }
            t.sortName?.let { SearchField(FieldKind.Sort, it) }?.takeIf { seen.add(it.fold.plain.text) }?.let { fields += it }
            val rank = when (t.kind) {
                Kind.Movie, Kind.Series -> 0
                Kind.BoxSet -> 1
                Kind.Episode -> 3
                Kind.Person -> 4
                else -> 2
            }
            return SearchDoc(t, t.id, t.name, fields, rank, t.rating?.toFloatOrNull() ?: 0f)
        }

        fun episodeDoc(t: Title): SearchDoc<Title> = SearchDoc(t, t.id, t.name, listOf(SearchField(FieldKind.Name, t.name)), 3, t.rating?.toFloatOrNull() ?: 0f)

        fun personDoc(p: Person): SearchDoc<Person> = SearchDoc(p, p.id, p.name, listOf(SearchField(FieldKind.Name, p.name)), 4, 0f)
    }
}





internal object DocMemo {
    private class Entry<T>(val list: List<T>, val docs: List<SearchDoc<T>>)

    @Volatile
    private var titles: Entry<Title>? = null

    @Volatile
    private var people: Entry<Person>? = null

    fun titles(list: List<Title>): List<SearchDoc<Title>> {
        titles?.takeIf { it.list === list }?.let { return it.docs }
        val docs = list.distinctBy { it.id }.map { LibraryEngine.titleDoc(it) }
        titles = Entry(list, docs)
        return docs
    }


    fun seedPeople(list: List<Person>, docs: List<SearchDoc<Person>>) {
        people = Entry(list, docs)
    }

    fun people(list: List<Person>): List<SearchDoc<Person>> {
        people?.takeIf { it.list === list }?.let { return it.docs }
        val docs = list.distinctBy { it.id }.map { LibraryEngine.personDoc(it) }
        people = Entry(list, docs)
        return docs
    }
}
