package com.gugaart.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.LocalWindowDp
import com.gugugaga.ds.theme.UiMode

@Immutable
class GugaThemeValues(
    val uiMode: UiMode,
    val colors: GugaColors,
    val dimens: GugaDimens,
    val type: GugaType,
    val player: GugaPlayerType,
)

private val LocalGuga = staticCompositionLocalOf<GugaThemeValues> { error("没有 GugaTheme：界面要包在 GugaartApp / GugaTheme 里") }


object Guga {
    val colors: GugaColors @Composable @ReadOnlyComposable get() = LocalGuga.current.colors
    val dimens: GugaDimens @Composable @ReadOnlyComposable get() = LocalGuga.current.dimens
    val type: GugaType @Composable @ReadOnlyComposable get() = LocalGuga.current.type


    val player: GugaPlayerType @Composable @ReadOnlyComposable get() = LocalGuga.current.player
    val uiMode: UiMode @Composable @ReadOnlyComposable get() = LocalGuga.current.uiMode


    val largeText: Boolean @Composable @ReadOnlyComposable get() = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f


    val room: androidx.compose.ui.unit.Dp @Composable @ReadOnlyComposable get() = LocalWindowDp.current.width / androidx.compose.ui.platform.LocalDensity.current.fontScale


    @Composable
    @ReadOnlyComposable
    fun rem(x: Float): androidx.compose.ui.unit.Dp = dimens.rem * x


    @Composable
    @ReadOnlyComposable
    fun song(size: TextUnit, weight: FontWeight = FontWeight.Normal, color: Color = colors.ink, lineHeight: TextUnit = TextUnit.Unspecified, letterSpacing: TextUnit = TextUnit.Unspecified): TextStyle =
        TextStyle(color = color, fontSize = size, fontFamily = GugaFonts.song, fontWeight = GugaFonts.songWeight(weight), lineHeight = lineHeight, letterSpacing = letterSpacing)


    @Composable
    @ReadOnlyComposable
    fun numeral(size: TextUnit, color: Color = colors.ink, letterSpacing: TextUnit = TextUnit.Unspecified): TextStyle =
        TextStyle(color = color, fontSize = size, fontFamily = GugaFonts.numeral, fontStyle = FontStyle.Italic, letterSpacing = letterSpacing)





    @Composable
    @ReadOnlyComposable
    fun note(size: TextUnit, color: Color = colors.ink, letterSpacing: TextUnit = TextUnit.Unspecified): TextStyle =
        TextStyle(color = color, fontSize = size, fontFamily = GugaFonts.song, fontWeight = GugaFonts.songWeight(FontWeight.Normal), fontStyle = FontStyle.Italic, letterSpacing = letterSpacing)


    @Composable
    @ReadOnlyComposable
    fun kicker(): TextStyle = song(type.kicker, FontWeight.Medium, colors.spot, letterSpacing = 0.3.em)
}







@Composable
fun GugaTheme(spot: Color? = null, animateSpot: Boolean = true, content: @Composable () -> Unit) {
    val uiMode = GuguTheme.current.uiMode
    val width = LocalWindowDp.current.width.value
    val insets = LocalPhoneInsets.current


    val animatedSpot = animateColorAsState(spot ?: GugaColors.SPOT_FALLBACK, tween(if (animateSpot) GugaMotion.SPOT_MS else 0), label = "spot")
    val colors = remember(animatedSpot) { GugaColors(animatedSpot) }
    val values = remember(uiMode, width, insets, colors) {
        GugaThemeValues(
            uiMode = uiMode,
            colors = colors,
            dimens = GugaDimens.of(uiMode, width, insets),
            type = GugaType.of(uiMode, if (uiMode == UiMode.Desktop) desktopRem(width) else 10f),
            player = GugaPlayerType.of(uiMode, if (uiMode == UiMode.Desktop) desktopRem(width) else 10f),
        )
    }
    CompositionLocalProvider(LocalGuga provides values, content = content)
}
