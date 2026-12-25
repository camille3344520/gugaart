package com.gugugaga.app.ui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged


















fun wantsShortcutKeys(shortcutsOn: Boolean, typing: Boolean): Boolean = shortcutsOn && !typing






class ImeShortcutSwitch(private val send: (Boolean) -> Unit) {
    private var last: Boolean? = null

    fun set(on: Boolean) {
        if (last == null && !on) return
        if (last == on) return
        last = on
        send(on)
    }

    fun release() {
        if (last == true) send(false)
        last = null
    }
}





fun Modifier.typingFocus(): Modifier = composed {
    val g = LocalGraph.current
    var focused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (focused) g.typingFocusChanged(false) } }
    onFocusChanged { f ->
        if (f.isFocused != focused) {
            focused = f.isFocused
            g.typingFocusChanged(f.isFocused)
        }
    }
}
