package com.gugaart.ui.screens.wall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import com.gugaart.ui.data.Load
import com.gugaart.ui.data.Title


enum class WallEnd { More, Done, Cut }


fun wallEndOf(load: Load<*>): WallEnd = when {
    load.complete -> WallEnd.Done
    load.cutShort -> WallEnd.Cut
    else -> WallEnd.More
}





fun wallBehind(part: Pair<List<Title>, Int>?, shown: Pair<List<Title>, Int>?): Boolean {
    val last = shown?.first?.lastOrNull()?.id ?: return false
    return part?.first.orEmpty().none { it.id == last }
}





fun wallFreshen(part: Pair<List<Title>, Int>?, shown: Pair<List<Title>, Int>?): Pair<List<Title>, Int>? {
    if (part == null || shown == null) return shown
    val fresh = HashMap<String, Title>(part.first.size * 2)
    for (t in part.first) fresh[t.id] = t
    var changed = false
    val titles = shown.first.map { was -> fresh[was.id]?.takeIf { it != was }?.also { changed = true } ?: was }
    return if (changed) titles to shown.second else shown
}





fun placeAfterSwap(old: List<Title>, at: Int, new: List<Title>): Int? {
    val id = old.getOrNull(at)?.id ?: return null

    if (new.getOrNull(at)?.id == id) return at
    val where = HashMap<String, Int>(new.size * 2)
    for ((i, t) in new.withIndex()) where[t.id] = i
    for (i in at until old.size) where[old[i].id]?.let { return it }
    for (i in at - 1 downTo 0) where[old[i].id]?.let { return it }
    return null
}





fun rowAfterSwap(old: List<Title>, new: List<Title>, columns: Int, firstRow: Int, held: String? = null): Int? {
    val first = firstRow * columns
    val at = held?.let { id -> old.indexOfFirst { it.id == id } } ?: -1
    if (at < 0) return placeAfterSwap(old, first, new)?.let { it / columns }?.takeIf { it != firstRow }
    val row = (placeAfterSwap(old, at, new) ?: return null) / columns

    return row.takeIf { it != at / columns || old.getOrNull(first)?.id != new.getOrNull(first)?.id }
}


private class WallPlace(var titles: List<Title>? = null, var wall: Any? = null)










@Composable
internal fun KeepWallPlace(titles: List<Title>?, wall: Any?, columns: Int, firstRow: () -> Int, held: () -> String? = { null }, jump: (row: Int) -> Unit) {
    val last = remember { WallPlace() }

    SideEffect {
        val old = last.titles
        val same = last.wall == wall
        if (old === titles && same) return@SideEffect
        last.titles = titles
        last.wall = wall
        if (old == null || titles == null || !same) return@SideEffect
        val row = firstRow()
        if (row < 0) return@SideEffect
        rowAfterSwap(old, titles, columns, row, held())?.let(jump)
    }
}
