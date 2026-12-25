package com.gugugaga.ds.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.gugugaga.ds.glass.LocalGlassNested
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.PressState
import com.gugugaga.ds.physics.drawPressHighlight
import com.gugugaga.ds.physics.focusInset
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguColors
import com.gugugaga.ds.theme.GuguTheme

enum class ButtonVariant { Prominent, Secondary, Ghost, Danger }
enum class ButtonSize { Sm, Md, Lg }

private val Pill = RoundedCornerShape(percent = 50)


internal fun Modifier.flatControl(
    press: PressState,
    shape: Shape,
    fill: Brush?,
    rim: Color? = null,
    highlightTint: Color = Color.White,
    highlightK: Float = 1f,
): Modifier = this
    .focusRing(press, shape)
    .pressGraphics(press)
    .clip(shape)
    .then(if (fill != null) Modifier.background(fill, shape) else Modifier)
    .then(if (rim != null) Modifier.border(1.dp, rim, shape) else Modifier)
    .drawWithContent { drawContent(); drawPressHighlight(press, shape, highlightTint, highlightK) }





internal fun Modifier.flatRow(
    press: PressState,
    shape: Shape,
    focusFill: Color,
    highlightTint: Color = Color.White,
    highlightK: Float = 1f,
): Modifier = this
    .pressGraphics(press)
    .clip(shape)
    .focusInset(press, shape, focusFill)
    .drawWithContent { drawContent(); drawPressHighlight(press, shape, highlightTint, highlightK) }






fun rowFocusFill(c: GuguColors): Color = if (c.isDark) Color.Black.copy(alpha = 0.28f) else c.fill1


internal fun ghostTint(c: GuguColors): Pair<Color, Float> =
    if (c.isDark) Color.White to 1f else Color.Black to PressConfig.HIGHLIGHT_K_LIGHT_GHOST






@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Secondary,
    size: ButtonSize = ButtonSize.Md,
    icon: GuguIcon? = null,
    loading: Boolean = false,
    enabled: Boolean = true,
    pressed: Boolean = false,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val (h, padX, fontRem) = when (size) {
        ButtonSize.Sm -> Triple(d.ctlHSm, d.r(0.9f), 0.8125f)
        ButtonSize.Md -> Triple(d.ctlH, d.r(1.25f), 0.9375f)
        ButtonSize.Lg -> Triple(d.ctlHLg, d.r(1.6f), 1.125f)
    }
    val minH = if (d.isPhone) max(h, d.minTouch) else h
    val press = rememberPressState(PressKind.Button)
    val nested = LocalGlassNested.current
    val active = enabled && !loading
    val fg = when (variant) {
        ButtonVariant.Prominent -> c.prominentFg
        ButtonVariant.Danger -> Color.White
        ButtonVariant.Ghost -> if (pressed) c.text else c.textDim
        ButtonVariant.Secondary -> c.text
    }
    val base = modifier.heightIn(min = minH).groupMember(press)
    val visual = when (variant) {
        ButtonVariant.Prominent -> base.shadow(if (nested) 0.dp else 6.dp, Pill, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.45f))
            .flatControl(press, Pill, c.prominentBrush, c.prominentRim, c.prominentFx, PressConfig.HIGHLIGHT_K_PROMINENT)
        ButtonVariant.Danger -> base.flatControl(press, Pill, Brush.linearGradient(listOf(Color(0xFFD63A2F), Color(0xFFB91F15))), Color.White.copy(alpha = 0.25f))
        ButtonVariant.Ghost -> {
            val (tint, k) = ghostTint(c)
            base.flatControl(press, Pill, if (pressed) Brush.verticalGradient(listOf(c.accentSoft, c.accentSoft)) else null, null, tint, k)
        }


        ButtonVariant.Secondary -> base.focusRing(press, Pill).glass(MaterialName.Bar, 999.dp, press)
            .then(if (pressed) Modifier.background(c.accentSoft, Pill) else Modifier)
    }
    Box(
        visual
            .pressable(press, enabled = active, onClick = onClick)
            .padding(horizontal = padX),
        contentAlignment = Alignment.Center,
    ) {



        Row(
            Modifier.alpha(if (enabled) 1f else 0.45f),
            horizontalArrangement = Arrangement.spacedBy(d.r(fontRem * 0.5f), Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val iconSize = d.r(fontRem * 1.2f)
            val onGlass = variant == ButtonVariant.Secondary || (variant == ButtonVariant.Ghost && com.gugugaga.ds.theme.LocalOnGlass.current)
            CompositionLocalProvider(com.gugugaga.ds.theme.LocalOnGlass provides onGlass) {
                if (loading) Spinner(d.r(fontRem), fg) else if (icon != null) Icon(icon, fg, iconSize, strokeWidth = 2.1f, filled = icon == GuguIcon.Play)
                Text(text, style = GuguTheme.type.body, color = fg, weight = FontWeight.SemiBold, size = remSp(fontRem), maxLines = 1)
            }
        }
    }
}

enum class IconButtonVariant { Glass, Ghost, Prominent }


@Composable
fun IconButton(
    icon: GuguIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: IconButtonVariant = IconButtonVariant.Glass,
    size: ButtonSize = ButtonSize.Md,
    sizeOverride: Dp? = null,
    enabled: Boolean = true,
    pressed: Boolean = false,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val h0 = sizeOverride ?: when (size) { ButtonSize.Sm -> d.ctlHSm; ButtonSize.Md -> d.ctlH; ButtonSize.Lg -> d.ctlHLg }
    val h = if (d.isPhone) max(h0, d.minTouch) else h0
    val press = rememberPressState(PressKind.Button)
    val fg = when (variant) {
        IconButtonVariant.Prominent -> c.prominentFg
        IconButtonVariant.Ghost -> if (pressed) c.text else c.textDim
        IconButtonVariant.Glass -> c.text
    }
    val base = modifier.size(h).groupMember(press)
    val visual = when (variant) {
        IconButtonVariant.Glass -> base.focusRing(press, CircleShape).glass(MaterialName.Clear, h, press)
            .then(if (pressed) Modifier.background(c.accentSoft, CircleShape) else Modifier)
        IconButtonVariant.Ghost -> {
            val (tint, k) = ghostTint(c)
            base.flatControl(press, CircleShape, if (pressed) Brush.verticalGradient(listOf(c.accentSoft, c.accentSoft)) else null, null, tint, k)
        }
        IconButtonVariant.Prominent -> base.flatControl(press, CircleShape, c.prominentBrush, c.prominentRim, c.prominentFx, PressConfig.HIGHLIGHT_K_PROMINENT)
    }
    Box(visual.pressable(press, enabled = enabled, label = label, onClick = onClick), contentAlignment = Alignment.Center) {

        Box(Modifier.alpha(if (enabled) 1f else 0.45f), contentAlignment = Alignment.Center) {
            Icon(icon, fg, h0 * 0.46f, strokeWidth = 2.1f)
        }
    }
}

enum class CircleVariant { Glass, Bar, Prominent }









@Composable
fun GlassCircleButton(
    icon: GuguIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    variant: CircleVariant = CircleVariant.Glass,
    pressed: Boolean = false,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val dia = if (d.isPhone) max(size, d.minTouch) else if (d.isTv) max(size, d.minTouch) else size
    val press = rememberPressState(PressKind.Button)
    val iconSize = if (size >= 56.dp) d.r(1.5f) else if (d.isTv) d.r(1f) else size * 0.46f
    val activeFill = if (c.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    val visual = when (variant) {
        CircleVariant.Prominent -> modifier.size(dia).flatControl(press, CircleShape, c.prominentBrush, c.prominentRim, c.prominentFx, PressConfig.HIGHLIGHT_K_PROMINENT)
        else -> modifier.size(dia).focusRing(press, CircleShape)
            .glass(if (variant == CircleVariant.Bar) MaterialName.Bar else MaterialName.Clear, dia, press)
            .then(if (pressed) Modifier.background(c.accentSoft, CircleShape) else if (active) Modifier.background(activeFill, CircleShape) else Modifier)
    }
    val iconColor = when {
        variant == CircleVariant.Prominent -> c.prominentFg
        active -> c.accentSafeText
        else -> c.text
    }
    Box(
        visual.pressable(press, enabled = enabled, label = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {


        Box(Modifier.alpha(if (enabled) 1f else 0.42f), contentAlignment = Alignment.Center) {
            if (active) Icon(icon, iconColor.copy(alpha = 0.35f), iconSize, strokeWidth = 0.01f, filled = true)
            Icon(icon, iconColor, iconSize, strokeWidth = 2.1f)
        }
    }
}





@Composable
fun PlayButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    loading: Boolean = false,
    large: Boolean = false,
    icon: GuguIcon = GuguIcon.Play,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val h = d.r(if (large) 3.5f else 3.125f)
    val press = rememberPressState(PressKind.Button)
    Row(
        modifier
            .height(h)
            .widthIn(min = d.r(8f))

            .shadow(8.dp, Pill, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.5f))
            .flatControl(press, Pill, c.prominentBrush, c.prominentRim, c.prominentFx, PressConfig.HIGHLIGHT_K_PROMINENT)
            .pressable(press, enabled = !loading, label = label, onClick = onClick)
            .padding(horizontal = d.r(1.5f)),
        horizontalArrangement = Arrangement.spacedBy(d.r(0.5625f), Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val iconSize = d.r(1.125f * 1.2f)
        if (loading) PetalSpinner(d.r(1.25f * 1.125f), c.prominentFg) else Icon(icon, c.prominentFg, iconSize, filled = true, strokeWidth = 2.1f)
        Column(verticalArrangement = Arrangement.spacedBy(d.r(0.15f * 1.0625f))) {
            Text(label, color = c.prominentFg, weight = FontWeight.Bold, size = remSp(if (subtitle == null) 1.125f else 1.0625f), maxLines = 1, style = GuguTheme.type.body.copy(lineHeight = androidx.compose.ui.unit.TextUnit(1.1f, androidx.compose.ui.unit.TextUnitType.Em)))
            if (subtitle != null) {
                Text(subtitle, color = c.prominentFg.copy(alpha = 0.72f), weight = FontWeight.SemiBold, size = remSp(0.75f), maxLines = 1, style = GuguTheme.type.label.copy(fontFeatureSettings = "tnum"))
            }
        }
    }
}





@Composable
fun actionRowHeight(): Dp {
    val d = GuguTheme.dimens
    return max(d.r(3.125f), d.minTouch + d.r(0.5f))
}







@Composable
fun ActionIconButton(
    icon: GuguIcon,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = label,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val h = actionRowHeight() - d.r(0.5f)
    val (tint, k) = ghostTint(c)
    val activeFill = if (c.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    Row(
        modifier
            .height(h)
            .then(if (label == null) Modifier.widthIn(min = h) else Modifier)
            .groupMember(press)
            .pressGraphics(press)
            .clip(Pill)
            .then(if (active) Modifier.background(activeFill, Pill) else Modifier)
            .focusInset(press, Pill, rowFocusFill(c))
            .drawWithContent { drawContent(); drawPressHighlight(press, Pill, tint, k) }
            .pressable(press, enabled = enabled, label = description, onClick = onClick)
            .alpha(if (enabled) 1f else 0.42f)
            .padding(horizontal = if (label == null) 0.dp else d.r(0.8f)),
        horizontalArrangement = Arrangement.spacedBy(d.r(0.45f), Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val iconSize = d.r(1.2f)
        val iconColor = if (active) c.accentSafeText else c.text
        Box(contentAlignment = Alignment.Center) {
            if (active) Icon(icon, iconColor.copy(alpha = 0.35f), iconSize, strokeWidth = 0.01f, filled = true)
            Icon(icon, iconColor, iconSize, strokeWidth = 2f)
        }
        if (label != null) Text(label, color = c.text, weight = FontWeight.SemiBold, size = remSp(0.875f), maxLines = 1, style = GuguTheme.type.body)
    }
}


@Composable
fun ActionIconRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    GlassGroup(modifier.height(actionRowHeight()), content = content)
}




@Stable
internal class GlassGroupContext(val press: PressState) {
    var coords: LayoutCoordinates? = null
}

internal val LocalGlassGroup = staticCompositionLocalOf<GlassGroupContext?> { null }


internal fun Modifier.groupMember(press: PressState): Modifier = composed {
    val g = LocalGlassGroup.current ?: return@composed this
    val holder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(press, g) {
        press.onPressChange = { down, at ->
            val me = holder[0]
            val gc = g.coords
            val p = if (me != null && gc != null && me.isAttached && gc.isAttached) gc.localPositionOf(me, at) else at
            if (down) g.press.press(p) else g.press.release()
        }
        onDispose { press.onPressChange = null }
    }
    this.onGloballyPositioned { holder[0] = it }
}





@Composable
fun GlassGroup(
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    content: @Composable () -> Unit,
) {
    val d = GuguTheme.dimens
    val groupPress = rememberPressState(PressKind.Button)
    val ctx = remember(groupPress) { GlassGroupContext(groupPress) }
    val plate = modifier
        .onGloballyPositioned { ctx.coords = it }
        .glass(MaterialName.Bar, 999.dp)
        .drawWithContent { drawContent(); drawPressHighlight(groupPress, Pill, Color.White, 1f) }
        .padding(d.r(0.25f))

    val members: @Composable () -> Unit = {
        CompositionLocalProvider(LocalGlassNested provides true, LocalGlassGroup provides ctx, com.gugugaga.ds.theme.LocalOnGlass provides true, com.gugugaga.ds.glass.LocalGlassNestedFill provides null) { content() }
    }
    if (vertical) {
        Column(plate, verticalArrangement = Arrangement.spacedBy(d.r(0.125f))) { members() }
    } else {
        Row(plate, horizontalArrangement = Arrangement.spacedBy(d.r(0.125f)), verticalAlignment = Alignment.CenterVertically) { members() }
    }
}
