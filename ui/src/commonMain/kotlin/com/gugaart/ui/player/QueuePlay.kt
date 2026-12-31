package com.gugaart.ui.player

import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.core.BaseItemDto









class QueueClient(private val inner: PlayerClient, private val queued: () -> List<BaseItemDto>) : PlayerClient by inner {
    override suspend fun getEpisodes(seriesId: String): List<BaseItemDto> =
        queued().takeIf { q -> q.any { it.type == "Episode" && it.seriesId == seriesId } } ?: inner.getEpisodes(seriesId)
}

class QueueLine(
    val items: () -> List<BaseItemDto>,

    val jump: (BaseItemDto) -> Unit,
    private val autoPlay: () -> Boolean,

    private val stillAfter: () -> Int,
) {

    var runs = 0


    var rolledFrom: String? = null

    fun neighbour(id: String, delta: Int): BaseItemDto? {
        val q = items()
        val i = q.indexOfFirst { it.id == id }
        return if (i < 0) null else q.getOrNull(i + delta)
    }


    fun label(id: String): String? {
        val q = items()
        val i = q.indexOfFirst { it.id == id }
        return if (i < 0 || q.size < 2) null else "${i + 1} / ${q.size}"
    }


    fun fill(s: PlayerSnapshot): PlayerSnapshot {
        val prev = s.prev ?: neighbour(s.itemId, -1)
        val next = s.next ?: neighbour(s.itemId, 1)
        return if (prev === s.prev && next === s.next) s else s.copy(prev = prev, next = next)
    }


    fun rollsOn(s: PlayerSnapshot, sleepEnded: Boolean): Boolean =
        s.phase == PlayPhase.Ended && s.switching == null && s.next == null && !sleepEnded && autoPlay() &&
            (rolledFrom == s.itemId || stillAfter() <= 0 || runs < stillAfter()) && neighbour(s.itemId, 1) != null
}


fun stepWord(item: BaseItemDto?): String = if (item == null || item.type == "Episode") "集" else "部"
