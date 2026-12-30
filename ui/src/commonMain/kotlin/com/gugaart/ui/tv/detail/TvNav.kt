package com.gugaart.ui.tv.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.gugugaga.ds.focus.FocusRegistry


enum class TvDir { Left, Right, Up, Down }












@Stable
class TvGroups {
    private class Group(val keys: List<String>, val horizontal: Boolean, val default: String?)

    private val groups = HashMap<String, Group>()
    private val last = mutableStateMapOf<String, String>()


    var current: String? by mutableStateOf(null)
        private set


    var currentGroup: String? by mutableStateOf(null)
        private set


    var edge: (group: String, dir: TvDir) -> String? = { _, _ -> null }





    var intercept: ((dir: TvDir) -> Boolean)? = null

    fun set(id: String, keys: List<String>, horizontal: Boolean = true, default: String? = null) {
        groups[id] = Group(keys, horizontal, default)
    }

    fun remove(id: String) {
        groups.remove(id)
    }

    fun has(id: String): Boolean = groups[id]?.keys?.isNotEmpty() == true

    fun groupOf(key: String): String? = groups.entries.firstOrNull { key in it.value.keys }?.key


    fun lastOf(id: String): String? = last[id]


    fun entry(id: String): String? {
        val g = groups[id] ?: return null
        return last[id]?.takeIf { it in g.keys } ?: g.default?.takeIf { it in g.keys } ?: g.keys.firstOrNull()
    }


    fun forget(id: String) {
        last.remove(id)
    }

    fun focusChanged(key: String, focused: Boolean) {
        if (focused) {
            current = key
            groupOf(key)?.let {
                last[it] = key
                currentGroup = it
            }
        } else if (current == key) {
            current = null
        }
    }


    val focused: Boolean get() = current?.let(::groupOf) != null


    fun move(dir: TvDir, registry: FocusRegistry): Boolean {
        if (intercept?.invoke(dir) == true) return true
        val cur = current ?: return false
        val gid = groupOf(cur) ?: return false
        val g = groups[gid] ?: return false
        val along = if (g.horizontal) dir == TvDir.Left || dir == TvDir.Right else dir == TvDir.Up || dir == TvDir.Down
        if (along) {
            val j = g.keys.indexOf(cur) + if (dir == TvDir.Right || dir == TvDir.Down) 1 else -1
            if (j in g.keys.indices) {
                registry.request(g.keys[j])
                return true
            }
        }
        val next = edge(gid, dir) ?: return false
        if (next != STAY) entry(next)?.let { registry.request(it) }
        return true
    }


    fun enter(id: String, registry: FocusRegistry): Boolean = entry(id)?.let { registry.request(it) } == true

    companion object {

        const val STAY = ""
    }
}


suspend fun TvGroups.enterWhenReady(id: String, registry: FocusRegistry): Boolean {
    repeat(40) {
        if (enter(id, registry)) return true
        kotlinx.coroutines.delay(25)
    }
    return false
}

val LocalTvGroups = staticCompositionLocalOf { TvGroups() }


@Composable
fun TvGroup(id: String, keys: List<String>, horizontal: Boolean = true, default: String? = null) {
    val groups = LocalTvGroups.current

    groups.set(id, keys, horizontal, default)
    SideEffect { groups.set(id, keys, horizontal, default) }
}





@Composable
fun TvAfterRetry(id: String, key: String, ready: Boolean, otherwise: String? = null) {
    val groups = LocalTvGroups.current
    val registry = com.gugugaga.ds.focus.LocalFocusRegistry.current
    androidx.compose.runtime.LaunchedEffect(ready) {

        if (!ready || registry.lastFocusedKey != key) return@LaunchedEffect
        if (groups.has(id)) groups.enterWhenReady(id, registry) else if (otherwise != null) groups.enter(otherwise, registry)
    }
}








fun Modifier.tvGroupKeys(groups: TvGroups, registry: FocusRegistry, onRail: () -> Unit, onOther: (Key) -> Boolean = { false }): Modifier = onPreviewKeyEvent { e ->
    val dir = when (e.key) {
        Key.DirectionLeft -> TvDir.Left
        Key.DirectionRight -> TvDir.Right
        Key.DirectionUp -> TvDir.Up
        Key.DirectionDown -> TvDir.Down
        else -> return@onPreviewKeyEvent if (e.type == KeyEventType.KeyDown) onOther(e.key) else false
    }
    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
    if (groups.move(dir, registry)) return@onPreviewKeyEvent true
    if (!groups.focused) return@onPreviewKeyEvent false
    if (dir == TvDir.Left) onRail()
    true
}


fun Modifier.tvMember(groups: TvGroups, key: String): Modifier = onFocusChanged { groups.focusChanged(key, it.isFocused) }
