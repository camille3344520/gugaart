package com.gugaart.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.gugugaga.app.nav.NavController










class PageStates(private val holder: SaveableStateHolder) {
    private val used = HashSet<Long>()

    @Composable
    fun Page(nav: NavController, slot: Int = 7, content: @Composable () -> Unit) {
        val key = nav.current.key * 8L + slot.coerceIn(0, 7)
        used += key
        holder.SaveableStateProvider(key, content)
    }


    fun retain(stackKeys: List<Long>) {
        val alive = stackKeys.toHashSet()
        val gone = used.filter { (it / 8L) !in alive }
        for (k in gone) {
            holder.removeState(k)
            used -= k
        }
    }
}

@Composable
fun rememberPageStates(nav: NavController): PageStates {
    val holder = rememberSaveableStateHolder()
    val states = remember(holder) { PageStates(holder) }
    val stackKeys = nav.entryKeys()
    LaunchedEffect(stackKeys) { states.retain(stackKeys) }
    return states
}
