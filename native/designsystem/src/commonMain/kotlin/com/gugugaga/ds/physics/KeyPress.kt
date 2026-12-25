package com.gugugaga.ds.physics

import androidx.compose.foundation.focusable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role

















fun Modifier.keyPressable(
    state: PressState,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    label: String? = null,
    onLongClick: (() -> Unit)? = null,





    leaf: Boolean = false,
    onClick: () -> Unit = {},
): Modifier {
    state.onClick = onClick
    state.onLongClick = onLongClick
    return this
        .focusRequester(state.focusRequester)
        .then(KeyPressElement(state, enabled, role, label, onLongClick, leaf, onClick))
        .focusable(enabled)
}

private class KeyPressElement(
    val state: PressState,
    val enabled: Boolean,
    val role: Role?,
    val label: String?,
    val onLongClick: (() -> Unit)?,
    val leaf: Boolean,
    val onClick: () -> Unit,
) : ModifierNodeElement<KeyPressNode>() {
    override fun create() = KeyPressNode(state, enabled, role, label, onLongClick, leaf, onClick)

    override fun update(node: KeyPressNode) {
        val semanticsChanged = node.enabled != enabled || node.role != role || node.label != label || node.leaf != leaf || (node.longClickHandler == null) != (onLongClick == null)
        if (node.state !== state) {
            node.state.keyDownHere = false
            node.state.cancelKeyHold()
            node.state = state
            node.lastFocused = null
        }
        node.enabled = enabled
        node.role = role
        node.label = label
        node.leaf = leaf
        node.longClickHandler = onLongClick
        node.clickHandler = onClick
        if (semanticsChanged) node.invalidateSemantics()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "keyPressable"
        properties["enabled"] = enabled
        properties["label"] = label
    }

    override fun equals(other: Any?): Boolean = other is KeyPressElement && other.state === state && other.enabled == enabled &&
        other.role == role && other.label == label && other.leaf == leaf && other.onLongClick === onLongClick && other.onClick === onClick

    override fun hashCode(): Int {
        var h = state.hashCode()
        h = 31 * h + enabled.hashCode()
        h = 31 * h + (role?.hashCode() ?: 0)
        h = 31 * h + (label?.hashCode() ?: 0)
        h = 31 * h + (onLongClick?.hashCode() ?: 0)
        h = 31 * h + leaf.hashCode()
        h = 31 * h + onClick.hashCode()
        return h
    }
}

private class KeyPressNode(
    var state: PressState,
    var enabled: Boolean,
    var role: Role?,
    var label: String?,
    var longClickHandler: (() -> Unit)?,
    var leaf: Boolean,
    var clickHandler: () -> Unit,
) : Modifier.Node(), KeyInputModifierNode, FocusEventModifierNode, SemanticsModifierNode, CompositionLocalConsumerModifierNode {

    override val shouldAutoInvalidate: Boolean get() = false

    override val shouldClearDescendantSemantics: Boolean get() = leaf


    var lastFocused: Boolean? = null

    override fun onFocusEvent(focusState: FocusState) {
        val now = focusState.isFocused
        if (lastFocused == now) return
        lastFocused = now
        val s = state
        s.focused = now
        if (now) {
            s.registry?.lastFocusedPress = s
        } else {

            s.keyDownHere = false
            s.cancelKeyHold()
        }
    }

    override fun onDetach() {

        if (lastFocused == true) {
            state.keyDownHere = false
            state.cancelKeyHold()
        }
        lastFocused = null
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!enabled) return false
        val k = event.key
        val activate = k == Key.Enter || k == Key.Spacebar || k == Key.NumPadEnter || k == Key.DirectionCenter
        if (!activate) return false
        val s = state
        return when (event.type) {
            KeyEventType.KeyDown -> {
                if (!s.pressed) s.press(s.start)

                if (!s.keyDownHere) {
                    s.keyDownHere = true
                    s.startKeyHold(currentValueOf(LocalViewConfiguration).longPressTimeoutMillis)
                }
                true
            }
            KeyEventType.KeyUp -> {

                val mine = s.keyDownHere
                s.keyDownHere = false
                s.cancelKeyHold()
                s.release()
                val long = s.keyLongFired
                s.keyLongFired = false
                if (mine && !long) s.onClick()
                true
            }
            else -> false
        }
    }

    override fun onPreKeyEvent(event: KeyEvent): Boolean = false

    override fun SemanticsPropertyReceiver.applySemantics() {
        this@KeyPressNode.role?.let { role = it }
        val enabled = this@KeyPressNode.enabled
        this@KeyPressNode.label?.let { contentDescription = it }
        if (!enabled) disabled()
        onClick {
            if (enabled) clickHandler()
            enabled
        }
        if (longClickHandler != null) {
            onLongClick {
                if (enabled) longClickHandler?.invoke()
                enabled
            }
        }
    }
}
