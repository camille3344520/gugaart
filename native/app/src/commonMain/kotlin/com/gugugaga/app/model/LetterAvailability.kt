package com.gugugaga.app.model

import com.gugugaga.core.AZ_LETTERS
import com.gugugaga.core.LibraryQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.TimeSource











data class LetterProbe(val counts: Map<String, Int> = emptyMap(), val whole: Int? = null, val nonsense: Int? = null)


const val LETTER_PROBE_NONSENSE = "ZZZZZZ"


const val LETTER_PROBE_WORKERS = 3


const val LETTER_PROBE_DELAY_MS = 400L


const val LETTER_PROBE_CACHE_MS = 10 * 60_000L





fun availableLetters(probe: LetterProbe?): Set<String>? {
    if (probe == null) return null
    val whole = probe.whole
    if (probe.nonsense != null && whole != null && whole > 0 && probe.nonsense == whole) return emptySet()


    return AZ_LETTERS.filter { (probe.counts[it] ?: 1) > 0 }.toSet()
}





suspend fun probeLetterAvailability(
    base: LibraryQuery,
    workers: Int = LETTER_PROBE_WORKERS,
    total: suspend (LibraryQuery) -> Int?,
): LetterProbe {

    val scope = base.copy(sortBy = null, sortOrder = null, startIndex = null, limit = null, nameStartsWith = null, nameStartsWithOrGreater = null, nameLessThan = null)
    val whole = try {
        total(scope)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    val nonsense = try {
        total(scope.copy(nameStartsWith = LETTER_PROBE_NONSENSE))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    val counts = LinkedHashMap<String, Int>()
    if (nonsense != null && whole != null && whole > 0 && nonsense == whole) {

        return LetterProbe(counts, whole, nonsense)
    }
    val lock = Mutex()
    var next = 0
    coroutineScope {
        (0 until workers.coerceAtLeast(1)).map {
            launch {
                while (true) {
                    val letter = lock.withLock { if (next < AZ_LETTERS.size) AZ_LETTERS[next++] else null } ?: break
                    val n = try {
                        val one = if (letter == "#") scope.copy(nameLessThan = "A") else scope.copy(nameStartsWith = letter)
                        total(one)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (n != null) lock.withLock { counts[letter] = n }
                }
            }
        }.joinAll()
    }
    return LetterProbe(counts, whole, nonsense)
}


class LetterProbeCache {
    private class Entry(val probe: LetterProbe, val at: TimeSource.Monotonic.ValueTimeMark)

    private val entries = HashMap<String, Entry>()

    fun get(key: String): LetterProbe? {
        val e = entries[key] ?: return null
        if (e.at.elapsedNow().inWholeMilliseconds > LETTER_PROBE_CACHE_MS) {
            entries.remove(key)
            return null
        }
        return e.probe
    }

    fun put(key: String, probe: LetterProbe) {
        entries[key] = Entry(probe, TimeSource.Monotonic.markNow())
        if (entries.size > 64) entries.clear()
    }


    fun clear() = entries.clear()
}


suspend fun letterProbeStartDelay(ms: Long = LETTER_PROBE_DELAY_MS) {
    if (ms > 0) delay(ms)
}