package com.gugaart.ui.screens.home

import com.gugaart.ui.data.Title
import kotlin.random.Random











const val RESUME_SLOTS = 3


const val COOLDOWN_ROUNDS = 2


fun coverKey(t: Title): String = t.seriesId ?: t.seriesName ?: t.id







fun rotateCovers(resume: List<Title>, pool: List<Title>, recent: Set<String>, random: Random, limit: Int = COVER_ISSUES, resumeSlots: Int = RESUME_SLOTS): List<Title> {
    fun distinct(list: List<Title>): List<Title> {
        val seen = HashSet<String>()
        return list.filter { seen.add(coverKey(it)) }
    }
    val watching = distinct(resume)

    fun ranked(list: List<Title>): List<Title> = list.filter { coverKey(it) !in recent }.shuffled(random) + list.filter { coverKey(it) in recent }.shuffled(random)
    val lead = ranked(watching).take(minOf(resumeSlots, limit)).sortedBy { watching.indexOf(it) }
    val used = lead.mapTo(HashSet()) { coverKey(it) }
    val out = ArrayList(lead)
    for (t in ranked(distinct(pool))) {
        if (out.size >= limit) break
        if (used.add(coverKey(t))) out += t
    }
    for (t in watching) {
        if (out.size >= limit) break
        if (used.add(coverKey(t))) out += t
    }
    return out
}





object CoverDeck {
    var live: Boolean = false
    private var random: Random = Random.Default
    private val rounds = ArrayDeque<Set<String>>()


    val recent: Set<String> get() = rounds.flatMapTo(HashSet()) { it }


    private var dealt: List<Title>? = null


    var lastWasNew: Boolean = false
        private set


    private var wantNew = true


    private var owner: Any? = null


    fun requestNew() {
        wantNew = true
    }

    fun next(resume: List<Title>, pool: List<Title>, from: Any? = null): List<Title> {
        if (!live) return coverIssues(resume, pool)

        if (from != null && owner != null && from !== owner) {
            rounds.clear()
            dealt = null
            wantNew = true
        }
        if (from != null) owner = from
        val held = dealt
        if (!wantNew && held != null) {
            lastWasNew = false
            return holdCovers(held, resume, pool)
        }
        wantNew = false
        lastWasNew = true
        val covers = rotateCovers(resume, pool, recent, random)
        rounds.addLast(covers.mapTo(HashSet()) { coverKey(it) })
        while (rounds.size > COOLDOWN_ROUNDS) rounds.removeFirst()
        dealt = covers
        return covers
    }


    fun reset(seed: Long? = null) {
        rounds.clear()
        dealt = null
        wantNew = true
        owner = null
        random = if (seed != null) Random(seed) else Random.Default
    }
}




fun holdCovers(held: List<Title>, resume: List<Title>, pool: List<Title>): List<Title> {
    val fresh = HashMap<String, Title>()
    for (t in resume + pool) fresh.getOrPut(coverKey(t)) { t }
    return held.map { fresh[coverKey(it)] ?: it }
}
