package com.gugugaga.ds.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugugaga.ds.glass.GlassTheme
import com.gugugaga.ds.physics.FocusRingColors
import com.gugugaga.ds.physics.LocalFocusRingColors
import com.gugugaga.ds.physics.LocalInputMode
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.MotionPrefs







expect fun uiFontFamily(): FontFamily






@Immutable
data class GuguType(
    val family: FontFamily,
    val caption: TextStyle,
    val body: TextStyle,
    val title: TextStyle,
    val heading: TextStyle,
    val display: TextStyle,

    val tag: TextStyle,

    val label: TextStyle,

    val section: TextStyle,
) {
    companion object {
        fun of(d: Dimens, density: Density, family: FontFamily = uiFontFamily()): GuguType {
            fun size(rem: Float): TextUnit = (d.rem.value * rem / density.fontScale).sp
            val zh = LocaleList("zh-CN")
            val trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
            fun st(rem: Float, w: FontWeight, lh: Float) =
                TextStyle(fontFamily = family, fontSize = size(rem), fontWeight = w, lineHeight = (lh).em, localeList = zh, lineHeightStyle = trim)
            return GuguType(
                family = family,
                caption = st(0.8125f, FontWeight.Normal, 1.4f),
                body = st(0.9375f, FontWeight.Normal, 1.5f),
                title = st(1.125f, FontWeight.SemiBold, 1.3f),
                heading = st(1.5f, FontWeight.Bold, 1.25f),
                display = st(2.25f, FontWeight.ExtraBold, 1.15f),
                tag = st(0.6875f, FontWeight.SemiBold, 1.2f),
                label = st(0.75f, FontWeight.SemiBold, 1.2f),
                section = st(1.625f, FontWeight.ExtraBold, 1.2f).copy(letterSpacing = (-0.02f).em),
            )
        }
    }
}


@Immutable
data class GuguThemeValues(

    val preference: ThemeName,

    val theme: ThemeName,
    val immersive: Boolean,
    val uiMode: UiMode,
    val palette: AccentPalette,
    val look: BackdropLook,
    val colors: GuguColors,
    val dimens: Dimens,
    val type: GuguType,
    val motion: MotionPrefs,
) {
    val glassTheme: GlassTheme get() = if (theme == ThemeName.Dark) GlassTheme.Dark else GlassTheme.Light
}

val LocalGuguTheme = staticCompositionLocalOf<GuguThemeValues?> { null }

object GuguTheme {
    val current: GuguThemeValues
        @Composable @ReadOnlyComposable get() = LocalGuguTheme.current ?: fallback()
    val colors: GuguColors @Composable @ReadOnlyComposable get() = current.colors
    val dimens: Dimens @Composable @ReadOnlyComposable get() = current.dimens
    val type: GuguType @Composable @ReadOnlyComposable get() = current.type
    val uiMode: UiMode @Composable @ReadOnlyComposable get() = current.uiMode

    private var cachedFallback: GuguThemeValues? = null
    private fun fallback(): GuguThemeValues = cachedFallback ?: run {
        val d = Dimens.of(UiMode.Desktop)
        GuguThemeValues(
            ThemeName.Dark, ThemeName.Dark, false, UiMode.Desktop, Accent.NEUTRAL, BackdropLook.Wash,
            GuguColors.dark(), d, GuguType.of(d, Density(1f)), MotionPrefs(),
        ).also { cachedFallback = it }
    }
}






@Composable
fun GuguTheme(
    theme: ThemeName = ThemeName.Dark,
    uiMode: UiMode = UiMode.Desktop,
    palette: AccentPalette = Accent.NEUTRAL,
    look: BackdropLook = BackdropLook.Wash,
    motion: MotionPrefs = MotionPrefs(tv = uiMode == UiMode.Tv),

    windowSize: DpSize? = null,
    content: @Composable () -> Unit,
) {
    val inputMode = LocalInputMode.current
    val win = windowSize ?: run {
        val density = LocalDensity.current
        val px = LocalWindowInfo.current.containerSize
        with(density) { DpSize(px.width.toDp(), px.height.toDp()) }
    }
    CompositionLocalProvider(LocalWindowDp provides win) {
    ProvideGugu(theme, theme, immersive = false, uiMode, palette, look, motion) {
        Box(
            Modifier
                .onPreviewKeyEvent { inputMode.keyboard = true; false }
                .pointerInput(inputMode) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            if (inputMode.keyboard) inputMode.keyboard = false
                        }
                    }
                },
            propagateMinConstraints = true,
        ) { content() }
    }
    }
}


val LocalWindowDp = staticCompositionLocalOf { DpSize(1440.dp, 900.dp) }





@Composable
fun ImmersiveScope(content: @Composable () -> Unit) {
    val cur = GuguTheme.current
    ProvideGugu(cur.preference, ThemeName.Dark, immersive = true, cur.uiMode, cur.palette, cur.look, cur.motion, content)
}


@Composable
fun ThemeScope(theme: ThemeName, content: @Composable () -> Unit) {
    val cur = GuguTheme.current
    ProvideGugu(cur.preference, theme, cur.immersive, cur.uiMode, cur.palette, cur.look, cur.motion, content)
}

@Composable
private fun ProvideGugu(
    preference: ThemeName,
    theme: ThemeName,
    immersive: Boolean,
    uiMode: UiMode,
    palette: AccentPalette,
    look: BackdropLook,
    motion: MotionPrefs,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val win = LocalWindowDp.current
    val wDp: Dp = win.width
    val hDp: Dp = win.height
    val dimens = remember(uiMode, wDp, hDp) { Dimens.of(uiMode, wDp, hDp) }
    val type = remember(dimens, density) { GuguType.of(dimens, density) }
    val target = remember(theme, palette, look) { GuguColors.of(theme, palette, look) }
    val colors = animatedColors(target, themeChanged = theme, reduced = motion.reducedMotion)
    val values = GuguThemeValues(preference, theme, immersive, uiMode, palette, look, colors, dimens, type, motion)
    CompositionLocalProvider(
        LocalGuguTheme provides values,
        LocalMotionPrefs provides motion,
        LocalFocusRingColors provides FocusRingColors(colors.focusInner, colors.focusOuter, colors.focusGlow),
        content = content,
    )
}


@Composable
private fun animatedColors(target: GuguColors, themeChanged: ThemeName, reduced: Boolean): GuguColors {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    var lastTheme by remember { mutableStateOf(themeChanged) }
    val t = remember { Animatable(1f) }
    if (target != to) {

        from = GuguColors.lerp(from, to, t.value)
        to = target
    }
    LaunchedEffect(target) {
        if (reduced || from == target) { t.snapTo(1f); return@LaunchedEffect }
        val flip = lastTheme != themeChanged
        lastTheme = themeChanged
        t.snapTo(0f)
        t.animateTo(
            1f,
            if (flip) tween(300, easing = LinearEasing)
            else tween(600, easing = { k -> if (k < 0.5f) 2 * k * k else 1 - (-2 * k + 2) * (-2 * k + 2) / 2 }),
        )
    }
    return GuguColors.lerp(from, to, t.value)
}
