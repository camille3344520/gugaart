package com.gugugaga.ds.focus

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import com.gugugaga.ds.physics.PressState


enum class ZoneRestore {

    Nearest,


    Last,
}










@Stable
class FocusRegistry {
    private val requesters = mutableStateMapOf<String, FocusRequester>()
    private val zoneLast = HashMap<String, String>()


    var lastFocusedKey: String? by mutableStateOf(null)
        private set


    var lastFocusedPress: PressState? = null
        internal set


    var onKeyFocused: ((String) -> Unit)? = null


    var keyPresses by mutableLongStateOf(0L)

    fun isAttached(key: String): Boolean = key in requesters


    fun requesterOf(key: String): FocusRequester? = requesters[key]


    fun request(key: String): Boolean {
        val r = requesters[key] ?: return false
        return runCatching { r.requestFocus() }.getOrDefault(false)
    }


    fun zoneLast(zone: String): String? = zoneLast[zone]?.takeIf { it in requesters }


    fun attachedKeys(): Set<String> = requesters.keys.toSet()

    internal fun register(key: String, r: FocusRequester) {
        requesters[key] = r
    }

    internal fun unregister(key: String, r: FocusRequester) {
        if (requesters[key] === r) requesters.remove(key)
    }

    internal fun noteFocused(key: String, zone: String?) {
        lastFocusedKey = key
        if (zone != null) zoneLast[zone] = key
        onKeyFocused?.invoke(key)
    }
}

val LocalFocusRegistry = staticCompositionLocalOf { FocusRegistry() }


val LocalFocusZone = compositionLocalOf<String?> { null }


val LocalBackDispatcher = staticCompositionLocalOf { BackDispatcher() }


fun fullFocusKey(zone: String?, key: String): String = if (zone == null) key else "$zone/$key"






fun Modifier.focusKey(key: String?): Modifier = if (key == null) this else composed {
    val registry = LocalFocusRegistry.current
    val zone = LocalFocusZone.current
    val full = fullFocusKey(zone, key)
    val requester = remember { FocusRequester() }
    DisposableEffect(full, registry) {
        registry.register(full, requester)
        onDispose { registry.unregister(full, requester) }
    }
    this.focusRequester(requester).onFocusChanged { if (it.isFocused) registry.noteFocused(full, zone) }
}


fun Modifier.routeDefault(enabled: Boolean = true): Modifier = if (!enabled) this else composed {

    val registry = LocalFocusRegistry.current
    val requester = remember { FocusRequester() }
    DisposableEffect(registry) {
        registry.register(ROUTE_DEFAULT_KEY, requester)
        onDispose { registry.unregister(ROUTE_DEFAULT_KEY, requester) }
    }
    this.focusRequester(requester)
}







fun Modifier.focusZone(id: String, restore: ZoneRestore = ZoneRestore.Nearest, trap: Boolean = false, trapActive: () -> Boolean = { true }): Modifier = composed {
    val registry = LocalFocusRegistry.current
    this
        .focusProperties {
            if (restore == ZoneRestore.Last) {
                onEnter = {
                    val k = registry.zoneLast(id)
                    if (k != null) registry.request(k)
                }
            }
            if (trap) onExit = { if (trapActive()) cancelFocusChange() }
        }
        .focusGroup()
}


@Composable
fun FocusZoneScope(id: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalFocusZone provides id, content = content)
}






@OptIn(ExperimentalFoundationApi::class)
class BandBringIntoViewSpec(private val margin: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        centreDelta(offset, offset + size, containerSize, margin)
}
