package com.gugugaga.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.IconButtonVariant
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.focus.rememberTextEntryGate
import com.gugugaga.ds.focus.textEntryFrame
import com.gugugaga.ds.focus.textEntryInput
import com.gugugaga.ds.theme.GuguTheme







@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSubmit: ((String) -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    large: Boolean = false,
    testTag: String = "search-field",

    glassBody: Boolean = false,
) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val shape = RoundedCornerShape(percent = 50)
    var focused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (focused) g.typingFocusChanged(false) } }

    val gate = rememberTextEntryGate(d.isTv)
    val ring by animateFloatAsState(if (focused || gate.frameFocused) 1f else 0f, tween(PressConfig.DUR_BASE, easing = PressConfig.EaseSpring), label = "searchRing")
    val h = if (large) d.ctlHLg else d.ctlH
    Row(
        modifier
            .fillMaxWidth()
            .then(if (gate.tv && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .textEntryFrame(gate)
            .then(if (gate.tv) Modifier.testTag("$testTag-frame") else Modifier)
            .height(maxOf(h, d.minTouch))
            .then(
                if (glassBody) Modifier.glass(MaterialName.Bar, 999.dp).then(if (ring > 0.5f) Modifier.border(1.5.dp, c.accentSafe, shape) else Modifier)
                else Modifier.clip(shape).background(c.wellFill, shape).border(if (ring > 0.5f) 1.5.dp else 1.dp, if (ring > 0.5f) c.accentSafe else c.border, shape)
            )
            .padding(start = d.r(1f), end = if (value.isNotEmpty()) d.r(0.35f) else d.r(1f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.6f)),
    ) {
        Icon(GuguIcon.Search, c.textDim, d.r(1.2f))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, Modifier.clearAndSetSemantics { }, color = c.textFaint, weight = FontWeight.Medium, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = GuguTheme.type.body.copy(color = c.text, fontWeight = FontWeight.Medium),
                cursorBrush = SolidColor(c.text),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSearch = { onSubmit?.invoke(value) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!gate.tv && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .textEntryInput(gate)
                    .onFocusChanged { f ->
                        if (f.isFocused != focused) {
                            focused = f.isFocused
                            g.typingFocusChanged(f.isFocused)
                        }
                    }
                    .onPreviewKeyEvent { e ->

                        if (e.type == KeyEventType.KeyUp && e.key == Key.Escape && value.isNotEmpty()) {
                            onValueChange("")
                            true
                        } else false
                    }
                    .testTag(testTag)
                    .semantics { contentDescription = placeholder },
            )
        }
        if (value.isNotEmpty()) {

            IconButton(GuguIcon.X, "清除", { onValueChange("") }, variant = IconButtonVariant.Ghost, size = ButtonSize.Sm, modifier = Modifier.testTag("$testTag-clear"))
        }
    }
}
