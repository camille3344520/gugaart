package com.gugugaga.app.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.glass.LocalFlatGlass
import com.gugugaga.ds.glass.LocalGlassNested
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.LocalOnGlass
import com.gugugaga.ds.theme.UiMode





object PlayerColors {

    val Pill = Color(0x990A0A0E)
    val PillRim = Color(0x29FFFFFF)


    val Card = Color(0xE6101013)





    val Panel = Color(0xFF17171B)


    val State = Color(0xFF08080A)
    val Hair = Color(0x24FFFFFF)
    val Warn = Color(0xFFFFD166)
    val Bad = Color(0xFFFF9A9A)

    val TextDim = Color(0xFFC8CEE8)


    val TextOnPill = Color(0xFFE6E9F4)
}









internal val PlayerGlassMaterial = MaterialName.Bar





internal fun Modifier.playerGlass(cornerRadius: Dp): Modifier = composed {
    if (LocalFlatGlass.current != null) {
        clip(RoundedCornerShape(cornerRadius)).background(PlayerColors.Pill)
    } else {
        glass(PlayerGlassMaterial, cornerRadius)
    }
}


@Stable
class PlayerFocus {
    var kind by mutableStateOf(KeyTarget.Other)
}

val LocalPlayerFocus = staticCompositionLocalOf { PlayerFocus() }


@Composable
fun playerButtonSize(): Dp {
    val d = GuguTheme.dimens
    return when (d.mode) {
        UiMode.Tv -> d.ctlHLg
        UiMode.Phone -> max(d.ctlH, d.minTouch)
        UiMode.Desktop -> d.ctlH
    }
}









@Composable
fun PlayerPill(modifier: Modifier = Modifier, height: Dp? = null, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(percent = 50)
    val sized = if (height != null) modifier.height(height) else modifier

    if (LocalFlatGlass.current != null) {
        Row(
            sized.background(PlayerColors.Pill, shape).border(1.dp, PlayerColors.PillRim, shape).padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            content = content,
        )
    } else {

        Row(
            sized.glass(PlayerGlassMaterial, 999.dp).padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            CompositionLocalProvider(LocalGlassNested provides true, LocalOnGlass provides true) { content() }
        }
    }
}










@Composable
fun PlayerIconButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    toggled: Boolean = false,
    size: Dp = playerButtonSize(),
    focusRequester: FocusRequester? = null,
    glass: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val press = rememberPressState(PressKind.Button)
    val focus = LocalPlayerFocus.current
    Box(
        modifier
            .size(size)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { if (it.isFocused) focus.kind = KeyTarget.Button else if (focus.kind == KeyTarget.Button) focus.kind = KeyTarget.Other }
            .focusRing(press, CircleShape)
            .pressGraphics(press)
            .then(if (glass) Modifier.playerGlass(999.dp) else Modifier.clip(CircleShape))
            .then(if (toggled) Modifier.background(Color(0x29FFFFFF), CircleShape) else Modifier)
            .pressHighlight(press, CircleShape)
            .pressable(press, enabled = enabled, label = label, onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {



        Box(Modifier.alpha(if (enabled) 1f else 0.4f), contentAlignment = Alignment.Center) { content() }
    }
}






@Composable
fun PlayerTextButton(label: String, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = playerButtonSize(), enabled: Boolean = true, glass: Boolean = false) {
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .height(size)
            .widthIn(min = size)
            .focusRing(press, shape)
            .pressGraphics(press)
            .then(if (glass) Modifier.playerGlass(999.dp) else Modifier.clip(shape))
            .pressHighlight(press, shape)
            .pressable(press, enabled = enabled, label = label, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {

        Box(Modifier.alpha(if (enabled) 1f else 0.4f), contentAlignment = Alignment.Center) {
            Text(text, color = Color.White, weight = FontWeight.SemiBold, style = GuguTheme.type.caption, maxLines = 1)
        }
    }
}

@Composable
fun playerIconSize(): Dp = playerButtonSize() * 0.46f


@Composable
fun playerIconSize(size: Dp): Dp = size * 0.46f


@Composable
fun PIcon(icon: GuguIcon, filled: Boolean = false) = Icon(icon, Color.White, playerIconSize(), strokeWidth = 2.1f, filled = filled)

@Composable
fun PGlyph(glyph: PlayerGlyph) = GlyphIcon(glyph, Color.White, playerIconSize(), strokeWidth = 2.1f)






@Composable
fun FavoriteButton(favorite: Boolean?, busy: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, size: Dp = playerButtonSize(), glass: Boolean = false) {
    val on = favorite == true
    val pop = remember { Animatable(1f) }
    LaunchedEffect(on) {
        if (on) {
            pop.snapTo(0.82f)
            pop.animateTo(1f, androidx.compose.animation.core.spring(0.45f, 420f))
        }
    }
    PlayerIconButton(if (on) "取消收藏" else "收藏", onToggle, modifier, enabled = favorite != null, size = size, glass = glass) {
        val s = playerIconSize(size)
        val red = GuguTheme.colors.dangerFill
        Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = if (busy) 0.85f else 1f }, contentAlignment = Alignment.Center) {
            if (on) Icon(GuguIcon.Heart, red, s, strokeWidth = 0.01f, filled = true)
            Icon(GuguIcon.Heart, Color.White, s, strokeWidth = if (on) 1.6f else 2.1f)
        }
    }
}








@Composable
fun DanmakuButtonGlyph(on: Boolean, warn: Boolean, size: Dp = playerIconSize()) {
    Box(contentAlignment = Alignment.Center) {
        Icon(if (on) GuguIcon.Danmaku else GuguIcon.DanmakuOff, Color.White.copy(alpha = if (on) 1f else 0.78f), size, strokeWidth = 2.1f)
        if (warn) {
            Box(
                Modifier.offset(x = size * 0.42f, y = -size * 0.42f).size(size * 0.24f)
                    .background(GuguTheme.colors.dangerFill, CircleShape)
                    .testTag("player-danmaku-warn"),
            )
        }
    }
}








@Composable
fun PlayerTag(
    text: String,
    modifier: Modifier = Modifier,
    dim: Boolean = false,
    tabular: Boolean = false,
    color: Color = if (dim) PlayerColors.TextOnPill else Color.White,
) {
    val st = GuguTheme.type.caption.let { if (tabular) it.copy(fontFeatureSettings = "tnum") else it }.copy(shadow = playerReadoutShadow())
    Box(modifier.playerGlass(999.dp).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, style = st, color = color, weight = FontWeight.SemiBold, maxLines = 1)
    }
}







@Composable
internal fun playerReadoutShadow(): Shadow {
    val blur = with(androidx.compose.ui.platform.LocalDensity.current) { READOUT_SHADOW_BLUR_DP.dp.toPx() }
    return Shadow(Color.Black.copy(alpha = READOUT_SHADOW_ALPHA), Offset.Zero, blur)
}


internal const val READOUT_SHADOW_BLUR_DP = 6f


internal const val READOUT_SHADOW_ALPHA = 0.8f














@Composable
fun PlayerSpeedText(
    label: String?,
    modifier: Modifier = Modifier,
    plate: Boolean = true,
    color: Color = Color.White.copy(alpha = if (plate) 0.92f else 1f),
) {
    if (label == null) return
    val text = @Composable {
        Text(
            label,
            Modifier.testTag("player-net-speed"),
            color = color,
            weight = FontWeight.Medium,
            style = GuguTheme.type.caption.copy(fontFeatureSettings = "tnum", shadow = playerTextShadow()),
            maxLines = 1,
        )
    }
    if (plate) {
        Box(modifier.playerGlass(999.dp).padding(horizontal = 8.dp, vertical = 3.dp)) { text() }
    } else {
        Box(modifier.padding(horizontal = 2.dp)) { text() }
    }
}







@Composable
fun SeekRailSlot(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Box(modifier.height(seekRailHeight()), contentAlignment = Alignment.Center, content = content)
}






@Composable
internal fun playerTextShadow(): Shadow {
    val blur = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
    return Shadow(Color.Black.copy(alpha = 0.6f), Offset.Zero, blur)
}






@Composable
fun PlayerPinButton(on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, size: Dp = 32.dp, glass: Boolean = false) {
    PlayerIconButton(
        if (on) "取消置顶" else "窗口置顶", onToggle, modifier.testTag("player-pin"),
        toggled = on, size = size, glass = glass,
    ) {
        com.gugugaga.ds.icons.Icon(com.gugugaga.ds.icons.GuguIcon.Pin, Color.White, playerIconSize(size), filled = on, strokeWidth = 2.1f)
    }
}
