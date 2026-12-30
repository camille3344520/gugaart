package com.gugaart.ui.screens.home

import com.gugaart.ui.data.Kind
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


    @kotlin.concurrent.Volatile
    private var rounds: List<Set<String>> = emptyList()


    val recent: Set<String> get() = rounds.flatMapTo(HashSet()) { it }


    private var dealt: List<Title>? = null


    var lastWasNew: Boolean = false
        private set


    private var wantNew = true


    private var owner: Any? = null


    fun requestNew() {
        wantNew = true
    }


    fun holds(from: Any?): Boolean = !live || !wantNew && dealt != null && from === owner





    fun adopt(covers: List<Title>, from: Any): Boolean {
        if (!live || covers.isEmpty() || from === owner && dealt != null) return false
        rounds = listOf(covers.mapTo(HashSet()) { coverKey(it) })
        owner = from
        dealt = covers
        wantNew = false
        lastWasNew = false
        return true
    }


    fun unseen(resume: List<Title>, pool: List<Title>): List<Title> {
        val seen = (resume + pool).mapTo(HashSet()) { coverKey(it) }
        return dealt.orEmpty().filter { coverKey(it) !in seen }
    }


    fun settle(asked: Set<String>, got: List<Title>) {
        val fresh = got.associateBy { it.id }
        dealt = dealt?.mapNotNull { if (it.id in asked) fresh[it.id] else it }?.ifEmpty { null }
        if (dealt == null) wantNew = true
    }


    fun ahead(ready: List<Title>, resume: List<Title>, pool: List<Title>): List<Title> =
        if (live) nextWave(ready, resume, pool, recent, random) else coverIssues(resume, pool)

    fun next(resume: List<Title>, pool: List<Title>, from: Any? = null): List<Title> {
        if (!live) return coverIssues(resume, pool)

        if (from != null && owner != null && from !== owner) {
            rounds = emptyList()
            dealt = null
            wantNew = true
        }
        if (from != null) owner = from
        val held = dealt
        if (!wantNew && held != null) {
            lastWasNew = false
            val now = holdCovers(held, resume, pool)
            if (now.size >= COVER_ISSUES) return now

            val have = now.mapTo(HashSet()) { coverKey(it) }
            val more = rotateCovers(emptyList(), pool + resume, recent + have, random).filter { coverKey(it) !in have }.take(COVER_ISSUES - now.size)
            if (more.isNotEmpty()) {
                dealt = held + more
                rounds = rounds.dropLast(1) + listOf(rounds.lastOrNull().orEmpty() + more.map { coverKey(it) })
            }
            return now + more
        }
        wantNew = false
        lastWasNew = true
        val covers = rotateCovers(resume, pool, recent, random)
        rounds = (rounds + listOf(covers.mapTo(HashSet()) { coverKey(it) })).takeLast(COOLDOWN_ROUNDS)
        dealt = covers
        return covers
    }


    fun forget() {
        rounds = emptyList()
        dealt = null
        wantNew = true
    }


    fun reset(seed: Long? = null) {
        rounds = emptyList()
        dealt = null
        wantNew = true
        owner = null
        random = if (seed != null) Random(seed) else Random.Default
    }
}




fun nextWave(ready: List<Title>, resume: List<Title>, pool: List<Title>, recent: Set<String>, random: Random, limit: Int = COVER_ISSUES): List<Title> {
    val watching = resume.associateBy { coverKey(it) }
    val fresh = pool.associateBy { coverKey(it) }
    val kept = ready.mapNotNull { t ->
        val key = coverKey(t)
        watching[key] ?: (fresh[key] ?: t).takeIf { t.progress <= 0f && t.kind != Kind.Episode }
    }
    if (kept.size >= limit) return kept.take(limit)
    val used = kept.mapTo(HashSet()) { coverKey(it) }

    val slots = (RESUME_SLOTS - kept.count { coverKey(it) in watching }).coerceAtLeast(0)
    val more = rotateCovers(resume, pool, recent + used, random, limit, slots).filter { coverKey(it) !in used }.take(limit - kept.size)
    return (kept + more).sortedBy { if (coverKey(it) in watching) 0 else 1 }
}




fun holdCovers(held: List<Title>, resume: List<Title>, pool: List<Title>): List<Title> {
    val fresh = HashMap<String, Title>()
    for (t in resume + pool) fresh.getOrPut(coverKey(t)) { t }
    return held.map { fresh[coverKey(it)] ?: it }
}
