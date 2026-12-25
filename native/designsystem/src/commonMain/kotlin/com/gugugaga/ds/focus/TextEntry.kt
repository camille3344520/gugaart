package com.gugugaga.ds.focus

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager







@Stable
class TextEntryGate internal constructor(val tv: Boolean) {

    var editing by mutableStateOf(!tv)
        internal set


    val frame = FocusRequester()


    val input = FocusRequester()


    var frameFocused by mutableStateOf(false)
        internal set
}

@Composable
fun rememberTextEntryGate(tv: Boolean): TextEntryGate = remember(tv) { TextEntryGate(tv) }


fun Modifier.textEntryFrame(gate: TextEntryGate, enabled: Boolean = true): Modifier = if (!gate.tv) this else this
    .focusRequester(gate.frame)
    .onFocusChanged { gate.frameFocused = it.isFocused }
    .onKeyEvent { e ->
        if (!enabled) return@onKeyEvent false
        val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
        if (!ok) return@onKeyEvent false
        if (e.type == KeyEventType.KeyUp) {
            gate.editing = true
            if (!runCatching { gate.input.requestFocus() }.getOrDefault(false)) gate.editing = false
        }
        true
    }
    .focusable(enabled)


fun Modifier.textEntryInput(gate: TextEntryGate): Modifier = if (!gate.tv) this.focusRequester(gate.input) else composed {
    val focusManager = LocalFocusManager.current


    val imeShown = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var imeWasShown by remember { mutableStateOf(false) }
    LaunchedEffect(imeShown, gate.editing) {
        if (!gate.editing) imeWasShown = false
        else if (imeShown) imeWasShown = true
        else if (imeWasShown) {
            imeWasShown = false
            gate.editing = false
            runCatching { gate.frame.requestFocus() }
        }
    }
    this
        .focusProperties { canFocus = gate.editing }
        .focusRequester(gate.input)
        .onFocusChanged { if (!it.isFocused && gate.editing && !it.hasFocus) gate.editing = false }
        .onPreviewKeyEvent { e ->
            when (e.key) {
                Key.Escape, Key.Back -> {

                    if (e.type == KeyEventType.KeyUp) {
                        gate.editing = false
                        runCatching { gate.frame.requestFocus() }
                    }
                    true
                }
                Key.DirectionUp, Key.DirectionDown -> {
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                    gate.editing = false
                    runCatching { gate.frame.requestFocus() }
                    focusManager.moveFocus(if (e.key == Key.DirectionUp) FocusDirection.Up else FocusDirection.Down)
                    true
                }
                else -> false
            }
        }
}
