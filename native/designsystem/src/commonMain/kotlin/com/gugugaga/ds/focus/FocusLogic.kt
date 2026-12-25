package com.gugugaga.ds.focus











class BackDispatcher {
    private class Entry(val id: Long, val fn: () -> Boolean)

    private val entries = ArrayList<Entry>()
    private var seq = 0L

    val size: Int get() = entries.size


    fun push(fn: () -> Boolean): () -> Unit {
        val id = ++seq
        entries.add(Entry(id, fn))
        return { entries.removeAll { it.id == id } }
    }


    fun dispatch(): Boolean {
        for (i in entries.indices.reversed()) {
            val e = entries.getOrNull(i) ?: continue
            if (e.fn()) return true
        }
        return false
    }
}






fun centreDelta(start: Float, end: Float, size: Float, margin: Float): Float {
    val m = size * margin
    if (start >= m && end <= size - m) return 0f
    if (end - start >= size - 2 * m) return start - m
    return (start + end) / 2f - size / 2f
}


const val ROUTE_DEFAULT_KEY = "route-default"





class RouteFocusMemory {
    private val byEntry = LinkedHashMap<Long, String>()

    fun remember(entry: Long, key: String) {
        byEntry[entry] = key
    }

    fun recall(entry: Long): String? = byEntry[entry]


    fun retain(live: Collection<Long>) {
        byEntry.keys.retainAll(live.toSet())
    }

    val size: Int get() = byEntry.size
}


enum class EntryFocus {

    Wait,


    Memory,


    Default,


    FirstInPage,


    Done,
}


const val ENTRY_MEMORY_WAIT_MS = 1500L


const val ENTRY_DEFAULT_WAIT_MS = 700L


const val ENTRY_SETTLE_MS = 2500L







fun decideEntryFocus(
    moved: Boolean,
    elapsedMs: Long,
    memoryKey: String?,
    memoryReady: Boolean,
    defaultReady: Boolean,
    focusInPage: Boolean,
    alreadyFellBack: Boolean,
): EntryFocus {
    if (moved || elapsedMs > ENTRY_SETTLE_MS) return EntryFocus.Done
    if (memoryKey != null) {
        if (memoryReady) return EntryFocus.Memory
        if (elapsedMs < ENTRY_MEMORY_WAIT_MS) return EntryFocus.Wait
    }
    if (defaultReady) return EntryFocus.Default
    if (elapsedMs < ENTRY_DEFAULT_WAIT_MS) return EntryFocus.Wait
    if (focusInPage || alreadyFellBack) return EntryFocus.Wait
    return EntryFocus.FirstInPage
}
