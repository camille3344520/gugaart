package com.gugugaga.danmaku.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import com.gugugaga.danmaku.render.DanmakuLook
import com.gugugaga.danmaku.res.*
import com.gugugaga.danmaku.settings.DanmakuFont
import com.gugugaga.danmaku.settings.DanmakuSettings
import com.gugugaga.danmaku.settings.DanmakuWeight
import org.jetbrains.compose.resources.Font as ResourceFont
import org.jetbrains.compose.resources.FontResource














@Composable
fun rememberDanmakuFontFamily(font: DanmakuFont): FontFamily = when (font) {
    DanmakuFont.System -> danmakuFontFamily()
    DanmakuFont.NotoSansSC -> bundledFontFamily(Res.font.danmaku_noto_sans_sc_medium)
    DanmakuFont.LxgwWenKai -> bundledFontFamily(Res.font.danmaku_lxgw_wenkai)
    DanmakuFont.SmileySans -> bundledFontFamily(Res.font.danmaku_smiley_sans)
}






@Composable
private fun bundledFontFamily(resource: FontResource): FontFamily {
    val face = ResourceFont(resource, weight = FontWeight.Medium)
    return remember(face) { FontFamily(face) }
}


fun danmakuFontWeight(weight: DanmakuWeight): FontWeight = when (weight) {
    DanmakuWeight.Regular -> FontWeight.Normal
    DanmakuWeight.Medium -> FontWeight.Medium
    DanmakuWeight.Bold -> FontWeight.Bold
}











val LocalDanmakuFontOverride = staticCompositionLocalOf<FontFamily?> { null }






@Composable
fun rememberDanmakuTextStyle(settings: DanmakuSettings): TextStyle {
    val family = LocalDanmakuFontOverride.current ?: rememberDanmakuFontFamily(settings.font)
    val weight = danmakuFontWeight(settings.weight)
    return remember(family, weight) { TextStyle(fontFamily = family, fontWeight = weight, localeList = LocaleList("zh-CN")) }
}


@Composable
fun rememberDanmakuLook(settings: DanmakuSettings): DanmakuLook {
    val style = rememberDanmakuTextStyle(settings)
    return remember(style, settings.effect, settings.outlineWidthDp, settings.shadowStrength) {
        DanmakuLook(style, settings.effect, settings.outlineWidthDp, settings.shadowStrength)
    }
}