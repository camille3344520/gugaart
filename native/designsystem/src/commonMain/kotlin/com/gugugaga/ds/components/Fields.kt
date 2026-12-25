package com.gugugaga.ds.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import com.gugugaga.ds.focus.rememberTextEntryGate
import com.gugugaga.ds.focus.textEntryFrame
import com.gugugaga.ds.focus.textEntryInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.theme.GuguTheme








data class FloatFieldGeometry(val h: Dp, val labelH: Dp, val restTop: Dp, val floatTop: Dp, val scale: Float, val inputTop: Dp, val padBottom: Dp, val inputLineH: Dp)

fun floatFieldGeometry(rem: Dp, large: Boolean): FloatFieldGeometry {
    fun r(x: Float) = rem * x
    val h = r(if (large) 4.25f else 3.5f)
    val labelH = r(0.9375f * 1.5f)
    val scale = if (large) 0.76f else 0.78f
    val inset = r(if (large) 0.55f else 0.45f)
    val inputTop = inset + labelH * scale + r(0.0625f)
    val inputLineH = r((if (large) 1.05f else 0.9375f) * 1.5f)
    return FloatFieldGeometry(h, labelH, (h - labelH) / 2, inset, scale, inputTop, inset, inputLineH)
}












@Composable
fun FloatField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leading: GuguIcon? = null,
    trailing: (@Composable () -> Unit)? = null,
    placeholder: String? = null,
    alwaysFloat: Boolean = false,
    error: String? = null,
    hint: String? = null,
    password: Boolean = false,
    large: Boolean = false,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    testTag: String? = null,
    maxLength: Int? = null,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val density = LocalDensity.current
    val source = remember { MutableInteractionSource() }
    val inputFocused by source.collectIsFocusedAsState()

    val gate = rememberTextEntryGate(d.isTv)
    val focused = inputFocused || gate.frameFocused
    val hovered by source.collectIsHoveredAsState()
    val shape = RoundedCornerShape(d.radiusLg)
    val h = d.r(if (large) 4.25f else 3.5f)
    val floated = focused || value.isNotEmpty() || alwaysFloat
    val lift by animateFloatAsState(if (floated) 1f else 0f, tween(360, easing = PressConfig.EaseLiquid), label = "fieldLabel")
    val fill by animateColorAsState(if (focused || hovered) c.fill2 else c.fill1, tween(PressConfig.DUR_BASE), label = "fieldFill")
    val ringA by animateFloatAsState(if (focused) 1f else 0f, tween(PressConfig.DUR_BASE, easing = PressConfig.EaseSpring), label = "fieldRing")
    val invalid = error != null
    val geo = floatFieldGeometry(d.rem, large)
    val textStyle: TextStyle = GuguTheme.type.body.copy(
        color = c.text, fontWeight = FontWeight.Medium,
        fontSize = if (large) remSp(1.05f) else GuguTheme.type.body.fontSize,
    )
    val leadW = if (leading != null) d.r(3f) else d.r(1f)
    val trailW = if (trailing != null) d.r(3.5f) else d.r(1f)
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(h)
                .then(if (testTag != null) Modifier.testTag("$testTag-well") else Modifier)
                .then(if (gate.tv && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .textEntryFrame(gate, enabled)
                .hoverable(source)
                .drawBehind {
                    val r = CornerRadius(d.radiusLg.toPx())
                    drawRoundRect(fill, cornerRadius = r)
                    drawRoundRect(c.border, cornerRadius = r, style = Stroke(1.dp.toPx()), topLeft = Offset(0.5f, 0.5f), size = Size(size.width - 1f, size.height - 1f))
                    if (ringA > 0.01f && !invalid) {
                        val glow = 4.dp.toPx()
                        drawRoundRect(c.accentSafe.copy(alpha = 0.22f * ringA), cornerRadius = CornerRadius(r.x + glow), style = Stroke(glow), topLeft = Offset(-glow / 2f, -glow / 2f), size = Size(size.width + glow, size.height + glow))
                        drawRoundRect(c.accentSafe.copy(alpha = ringA), cornerRadius = r, style = Stroke(1.5.dp.toPx()), topLeft = Offset(0.75f, 0.75f), size = Size(size.width - 1.5f, size.height - 1.5f))
                    }
                    if (invalid) drawRoundRect(c.dangerFill, cornerRadius = r, style = Stroke(1.5.dp.toPx()), topLeft = Offset(0.75f, 0.75f), size = Size(size.width - 1.5f, size.height - 1.5f))
                }
                .alpha(if (enabled) 1f else 0.55f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (leading != null) Box(Modifier.width(leadW).height(h).padding(start = d.r(0.25f)), contentAlignment = Alignment.Center) { Icon(leading, c.textDim, d.r(1.2f)) }

            Box(
                Modifier.fillMaxWidth().height(h).padding(start = leadW, end = trailW, top = geo.inputTop, bottom = geo.padBottom),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = { v -> onValueChange(if (maxLength != null && v.length > maxLength) v.take(maxLength) else v) },
                    enabled = enabled,
                    singleLine = true,
                    textStyle = textStyle,
                    cursorBrush = SolidColor(c.text),
                    interactionSource = source,
                    visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType, imeAction = imeAction, autoCorrectEnabled = false),

                    keyboardActions = if (onImeAction == null) KeyboardActions.Default else KeyboardActions(onNext = { onImeAction() }, onGo = { onImeAction() }, onDone = { onImeAction() }, onSearch = { onImeAction() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (!gate.tv && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                        .textEntryInput(gate)
                        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                        .semantics { contentDescription = label }
                        .onFocusChanged { onFocusChange?.invoke(it.isFocused) },
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty() && placeholder != null && floated) {
                                Text(placeholder, color = c.textFaint, weight = FontWeight.Medium, maxLines = 1, style = textStyle)
                            }
                            inner()
                        }
                    },
                )
            }


            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = leadW, end = trailW, top = geo.restTop)
                    .height(geo.labelH)
                    .graphicsLayer {
                        translationY = with(density) { (geo.floatTop - geo.restTop).toPx() } * lift
                        val s = 1f - (1f - geo.scale) * lift
                        scaleX = s; scaleY = s
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                    .then(if (testTag != null) Modifier.testTag("$testTag-label") else Modifier),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    label,
                    color = if (focused && !invalid) c.accentSafeText else c.textDim,
                    weight = FontWeight.Medium,
                    maxLines = 1,
                    style = GuguTheme.type.body,
                )
            }
            if (trailing != null) Box(Modifier.align(Alignment.CenterEnd).padding(end = d.r(0.35f)), contentAlignment = Alignment.Center) { trailing() }
        }
        val message = error ?: hint
        if (message != null) {
            Text(message, Modifier.padding(start = d.r(1f), top = d.r(0.35f)), style = GuguTheme.type.caption, color = if (invalid) c.danger else c.textFaint, maxLines = 3)
        }
    }
}
