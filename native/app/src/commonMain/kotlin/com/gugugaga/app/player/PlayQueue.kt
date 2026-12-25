package com.gugugaga.app.player

import com.gugugaga.core.BaseItemDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random






data class QueueEntry(val id: String, val name: String, val type: String?)






data class PlayQueueState(
    val title: String,
    val entries: List<QueueEntry>,
    val index: Int = 0,
    val shuffled: Boolean = false,
    val total: Int = entries.size,
) {
    val current: QueueEntry? get() = entries.getOrNull(index)
    val hasNext: Boolean get() = index + 1 < entries.size
    val hasPrev: Boolean get() = index > 0


    val label: String get() = "${index + 1} / ${entries.size}"


    val meaningful: Boolean get() = entries.size > 1
}


const val QUEUE_LIMIT = 500


val LocalPlayQueue = androidx.compose.runtime.compositionLocalOf<PlayQueueState?> { null }






fun buildQueue(title: String, items: List<BaseItemDto>, total: Int = items.size, shuffle: Boolean = false, random: Random = Random): PlayQueueState {
    val entries = items.map { QueueEntry(it.id, it.name, it.type) }
    return PlayQueueState(
        title = title,
        entries = if (shuffle) entries.shuffled(random) else entries,
        index = 0,
        shuffled = shuffle,
        total = maxOf(total, entries.size),
    )
}


fun queueStep(state: PlayQueueState, delta: Int): PlayQueueState? {
    val i = state.index + delta
    return if (i in state.entries.indices) state.copy(index = i) else null
}





class PlayQueueStore {
    private val _state = MutableStateFlow<PlayQueueState?>(null)
    val state: StateFlow<PlayQueueState?> = _state.asStateFlow()

    val current: PlayQueueState? get() = _state.value






    var playingId: String? = null
        private set

    fun nowPlaying(id: String) {
        playingId = id
    }

    fun start(queue: PlayQueueState) {
        _state.value = queue.takeIf { it.entries.isNotEmpty() }
        playingId = null
    }


    fun step(delta: Int): QueueEntry? {
        val next = _state.value?.let { queueStep(it, delta) } ?: return null
        _state.value = next
        return next.current
    }


    fun clear() {
        _state.value = null
        playingId = null
    }
}
