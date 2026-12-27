package com.gugaart.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable





internal fun frontIsNew(was: List<Any?>?, now: List<Any?>): Boolean {
    val first = now.firstOrNull() ?: return false
    val old = was?.firstOrNull() ?: return false
    return first != old && (first !in was || old in now)
}





@Composable
internal fun rememberFrontRow(keys: List<String>): LazyListState {
    val state = rememberLazyListState()
    OnNewFront(keys) { state.requestScrollToItem(0) }
    return state
}


@Composable
internal fun OnNewFront(keys: List<String>, toStart: () -> Unit) {
    val seen = rememberSaveable(saver = listSaver<Array<List<String>>, String>({ it[0] }, { arrayOf(it) })) { arrayOf(keys) }

    SideEffect {
        if (frontIsNew(seen[0], keys)) toStart()
        seen[0] = keys
    }
}


internal fun ScrollState.backToStart(): Boolean {
    if (isScrollInProgress) return false
    dispatchRawDelta(-value.toFloat())
    return true
}
