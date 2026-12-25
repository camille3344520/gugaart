package com.gugugaga.ds.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp







@Immutable
data class GuguColors(
    val theme: ThemeName,
    val bg: Color,
    val bg2: Color,
    val text: Color,
    val textDim: Color,
    val textFaint: Color,
    val textDisabled: Color,

    val pageColor: Color,

    val accent: Color,
    val accentHi: Color,
    val accentLo: Color,
    val accentSafe: Color,
    val onAccentSafe: Color,
    val accentSafeText: Color,
    val accentOnArt: Color,
    val accentSoft: Color,
    val accentLine: Color,

    val border: Color,
    val borderStrong: Color,
    val hairline: Color,
    val fill1: Color,
    val fill2: Color,
    val track: Color,
    val switchOff: Color,
    val mask: Color,
    val tooltipBg: Color,
    val tooltipText: Color,
    val bufferFill: Color,
    val wellFill: Color,
    val skeletonBg: Color,
    val skeletonShine: Color,
    val glassHoverFill: Color,
    val glassNestedFill: Color,
    val glassNestedHover: Color,

    val glassSolidTop: Color,
    val glassSolidBottom: Color,

    val prominentTop: Color,
    val prominentBottom: Color,
    val prominentFg: Color,
    val prominentRim: Color,

    val prominentFx: Color,

    val tabThumbTop: Color,
    val tabThumbBottom: Color,
    val tabThumbRim: Color,

    val tabSelected: Color = Color(0xFF3D8BFF),

    val onArtBg: Color = Color(10, 10, 14).copy(alpha = 0.74f),
    val onArtFg: Color = Color.White,
    val onArtRim: Color = Color.White.copy(alpha = 0.26f),

    val success: Color,
    val successSoft: Color,
    val successOn: Color,
    val warning: Color,
    val warningSoft: Color,
    val warningOn: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dangerOn: Color,
    val dangerFill: Color = Color(0xFFD92D20),
    val rating: Color = Color(0xFFF5C84B),
    val ratingFg: Color = Color(0xFF2B1F00),

    val unwatched: Color = Color(0xFFE53935),

    val focusInner: Color,
    val focusOuter: Color,
    val focusGlow: Color,

    val ambientSaturate: Float,
    val ambientBrightness: Float,
    val ambientDimTop: Color,
    val ambientDimBottom: Color,
    val ambientVigTop: Color,
    val ambientVigBottom: Color,
) {
    val isDark: Boolean get() = theme == ThemeName.Dark






    val onGlassDim: Color get() = if (isDark) textDim else text
    val onGlassFaint: Color get() = if (isDark) textDim else text






    val onGlassDanger: Color get() = if (isDark) Color(0xFFFFBDB6) else Color(0xFF5C0A06)
    val prominentBrush: Brush get() = Brush.verticalGradient(listOf(prominentTop, prominentBottom))
    val tabThumbBrush: Brush get() = Brush.verticalGradient(listOf(tabThumbTop, tabThumbBottom))

    companion object {
        private fun rgba(r: Int, g: Int, b: Int, a: Float) = Color(r, g, b).copy(alpha = a)


        fun dark(palette: AccentPalette = Accent.NEUTRAL, look: BackdropLook = BackdropLook.Wash): GuguColors {
            val safe = palette.safeFor(ThemeName.Dark, look)
            val accent = hexColor(palette.accent)
            val hi = hexColor(palette.hi)
            val accSafe = hexColor(safe.safe)
            return GuguColors(
                theme = ThemeName.Dark,
                bg = Color(0xFF08080A), bg2 = Color(0xFF101016),
                text = Color(0xFFFFFFFF), textDim = Color(0xFFD6D6DE), textFaint = Color(0xFFB4B4BE), textDisabled = Color(0xFF6A6A74),
                pageColor = hexColor(palette.dominant.getValue(ThemeName.Dark)),
                accent = accent, accentHi = hi, accentLo = hexColor(palette.lo),
                accentSafe = accSafe, onAccentSafe = hexColor(safe.onSafe), accentSafeText = hexColor(safe.safeText),
                accentOnArt = hexColor(palette.onArt),
                accentSoft = accent.copy(alpha = 0.22f), accentLine = hi.copy(alpha = 0.55f),
                border = rgba(255, 255, 255, 0.12f), borderStrong = rgba(255, 255, 255, 0.2f), hairline = rgba(255, 255, 255, 0.09f),
                fill1 = rgba(255, 255, 255, 0.09f), fill2 = rgba(255, 255, 255, 0.16f), track = rgba(255, 255, 255, 0.16f),
                switchOff = rgba(120, 120, 128, 0.4f), mask = rgba(0, 0, 0, 0.6f),
                tooltipBg = rgba(40, 40, 46, 0.94f), tooltipText = Color(0xFFF5F5F7), bufferFill = rgba(255, 255, 255, 0.26f),
                wellFill = rgba(0, 0, 0, 0.28f), skeletonBg = rgba(255, 255, 255, 0.1f), skeletonShine = rgba(255, 255, 255, 0.2f),
                glassHoverFill = rgba(255, 255, 255, 0.12f), glassNestedFill = rgba(255, 255, 255, 0.07f), glassNestedHover = rgba(255, 255, 255, 0.14f),
                glassSolidTop = rgba(50, 49, 56, 0.96f), glassSolidBottom = rgba(36, 35, 42, 0.96f),
                prominentTop = rgba(255, 255, 255, 0.95f), prominentBottom = rgba(255, 255, 255, 0.86f), prominentFg = Color(0xFF14141A),
                prominentRim = hi.copy(alpha = 0.75f), prominentFx = accent,
                tabThumbTop = rgba(255, 255, 255, 0.1f), tabThumbBottom = rgba(255, 255, 255, 0.1f), tabThumbRim = rgba(255, 255, 255, 0f),
                success = Color(0xFF30D158), successSoft = rgba(48, 209, 88, 0.16f), successOn = Color(0xFF5DE88A),
                warning = Color(0xFFFF9F0A), warningSoft = rgba(255, 159, 10, 0.16f), warningOn = Color(0xFFFFC04D),
                danger = Color(0xFFFF453A), dangerSoft = rgba(255, 69, 58, 0.18f), dangerOn = Color(0xFFFFA39B),
                focusInner = rgba(10, 10, 16, 0.34f), focusOuter = accSafe, focusGlow = accSafe.copy(alpha = 0.55f),
                ambientSaturate = 1.05f, ambientBrightness = 0.55f,
                ambientDimTop = rgba(8, 8, 10, 0.3f), ambientDimBottom = rgba(8, 8, 10, 0.5f),
                ambientVigTop = rgba(6, 6, 8, 0.86f), ambientVigBottom = rgba(6, 6, 8, 0.82f),
            )
        }


        fun light(palette: AccentPalette = Accent.NEUTRAL, look: BackdropLook = BackdropLook.Wash): GuguColors {
            val safe = palette.safeFor(ThemeName.Light, look)
            val accent = hexColor(palette.accent)
            val lo = hexColor(palette.lo)
            val accSafe = hexColor(safe.safe)
            return GuguColors(
                theme = ThemeName.Light,
                bg = Color(0xFFEFEEEC), bg2 = Color(0xFFE4E3E0),
                text = Color(0xFF1A1A1F), textDim = Color(0xFF3E3E46), textFaint = Color(0xFF4C4C54), textDisabled = Color(0xFFA0A0A8),
                pageColor = hexColor(palette.dominant.getValue(ThemeName.Light)),
                accent = accent, accentHi = hexColor(palette.hi), accentLo = lo,
                accentSafe = accSafe, onAccentSafe = hexColor(safe.onSafe), accentSafeText = hexColor(safe.safeText),
                accentOnArt = hexColor(palette.onArt),
                accentSoft = lo.copy(alpha = 0.16f), accentLine = lo.copy(alpha = 0.5f),
                border = rgba(0, 0, 0, 0.09f), borderStrong = rgba(0, 0, 0, 0.18f), hairline = rgba(0, 0, 0, 0.1f),
                fill1 = rgba(0, 0, 0, 0.06f), fill2 = rgba(255, 255, 255, 0.7f), track = rgba(0, 0, 0, 0.12f),
                switchOff = rgba(120, 120, 128, 0.3f), mask = rgba(0, 0, 0, 0.34f),
                tooltipBg = rgba(28, 28, 32, 0.94f), tooltipText = Color(0xFFF5F5F7), bufferFill = rgba(0, 0, 0, 0.22f),
                wellFill = rgba(0, 0, 0, 0.06f), skeletonBg = rgba(0, 0, 0, 0.09f), skeletonShine = rgba(255, 255, 255, 0.7f),
                glassHoverFill = rgba(0, 0, 0, 0.12f), glassNestedFill = rgba(0, 0, 0, 0.05f), glassNestedHover = rgba(0, 0, 0, 0.1f),
                glassSolidTop = rgba(255, 255, 255, 0.96f), glassSolidBottom = rgba(243, 242, 240, 0.94f),
                prominentTop = rgba(40, 40, 46, 0.95f), prominentBottom = rgba(18, 18, 22, 0.93f), prominentFg = Color.White,
                prominentRim = accent.copy(alpha = 0.85f), prominentFx = Color.White,
                tabThumbTop = rgba(0, 0, 0, 0.1f), tabThumbBottom = rgba(0, 0, 0, 0.1f), tabThumbRim = rgba(0, 0, 0, 0f), tabSelected = Color(0xFF1F6FEB),
                success = Color(0xFF34C759), successSoft = rgba(52, 199, 89, 0.14f), successOn = Color(0xFF0A4A1E),
                warning = Color(0xFFFF9500), warningSoft = rgba(255, 149, 0, 0.14f), warningOn = Color(0xFF6A2E00),
                danger = Color(0xFFFF3B30), dangerSoft = rgba(255, 59, 48, 0.12f), dangerOn = Color(0xFF7A0F08),
                focusInner = Color.White, focusOuter = accSafe, focusGlow = accSafe.copy(alpha = 0.35f),
                ambientSaturate = 1f, ambientBrightness = 1.02f,
                ambientDimTop = rgba(244, 243, 240, 0.62f), ambientDimBottom = rgba(244, 243, 240, 0.78f),
                ambientVigTop = rgba(246, 245, 243, 0.94f), ambientVigBottom = rgba(246, 245, 243, 0.9f),
            )
        }

        fun of(theme: ThemeName, palette: AccentPalette = Accent.NEUTRAL, look: BackdropLook = BackdropLook.Wash): GuguColors =
            if (theme == ThemeName.Dark) dark(palette, look) else light(palette, look)


        fun lerp(a: GuguColors, b: GuguColors, t: Float): GuguColors {
            if (t <= 0f) return a
            if (t >= 1f) return b
            fun c(x: Color, y: Color) = lerp(x, y, t)
            fun f(x: Float, y: Float) = x + (y - x) * t
            return b.copy(
                bg = c(a.bg, b.bg), bg2 = c(a.bg2, b.bg2), text = c(a.text, b.text), textDim = c(a.textDim, b.textDim),
                textFaint = c(a.textFaint, b.textFaint), textDisabled = c(a.textDisabled, b.textDisabled), pageColor = c(a.pageColor, b.pageColor),
                accent = c(a.accent, b.accent), accentHi = c(a.accentHi, b.accentHi), accentLo = c(a.accentLo, b.accentLo),
                accentSafe = c(a.accentSafe, b.accentSafe), onAccentSafe = c(a.onAccentSafe, b.onAccentSafe), accentSafeText = c(a.accentSafeText, b.accentSafeText),
                accentOnArt = c(a.accentOnArt, b.accentOnArt), accentSoft = c(a.accentSoft, b.accentSoft), accentLine = c(a.accentLine, b.accentLine),
                border = c(a.border, b.border), borderStrong = c(a.borderStrong, b.borderStrong), hairline = c(a.hairline, b.hairline),
                fill1 = c(a.fill1, b.fill1), fill2 = c(a.fill2, b.fill2), track = c(a.track, b.track), switchOff = c(a.switchOff, b.switchOff),
                skeletonBg = c(a.skeletonBg, b.skeletonBg), skeletonShine = c(a.skeletonShine, b.skeletonShine),
                prominentTop = c(a.prominentTop, b.prominentTop), prominentBottom = c(a.prominentBottom, b.prominentBottom), prominentFg = c(a.prominentFg, b.prominentFg),
                prominentRim = c(a.prominentRim, b.prominentRim), tabThumbTop = c(a.tabThumbTop, b.tabThumbTop), tabThumbBottom = c(a.tabThumbBottom, b.tabThumbBottom), tabSelected = c(a.tabSelected, b.tabSelected),
                focusOuter = c(a.focusOuter, b.focusOuter), focusGlow = c(a.focusGlow, b.focusGlow), focusInner = c(a.focusInner, b.focusInner),
                ambientSaturate = f(a.ambientSaturate, b.ambientSaturate), ambientBrightness = f(a.ambientBrightness, b.ambientBrightness),
                ambientDimTop = c(a.ambientDimTop, b.ambientDimTop), ambientDimBottom = c(a.ambientDimBottom, b.ambientDimBottom),
                ambientVigTop = c(a.ambientVigTop, b.ambientVigTop), ambientVigBottom = c(a.ambientVigBottom, b.ambientVigBottom),
            )
        }
    }
}
