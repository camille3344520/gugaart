package com.gugugaga.danmaku.ui

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle












@OptIn(ExperimentalTextApi::class)
internal actual fun danmakuFontFamily(): FontFamily {
    val name = danmakuFontFamilyName() ?: return FontFamily.Default
    return FontFamily(name)
}


internal fun danmakuFontFamilyName(): String? = chosenFamily


internal val DANMAKU_FONT_CANDIDATES = listOf(
    "Microsoft YaHei UI",
    "Microsoft YaHei",
    "DengXian",
    "等线",
    "Noto Sans CJK SC",
    "Source Han Sans SC",
    "SimHei",
)

private val chosenFamily: String? by lazy {
    val override = System.getProperty("gugu.danmakuFont")?.trim()
    val candidates = (if (override.isNullOrEmpty()) emptyList() else listOf(override)) + DANMAKU_FONT_CANDIDATES
    candidates.firstOrNull(::installed)
}


internal fun installed(family: String): Boolean =
    runCatching { FontMgr.default.matchFamilyStyle(family, FontStyle.NORMAL) != null }.getOrDefault(false)


internal fun danmakuTypeface(): org.jetbrains.skia.Typeface? =
    danmakuFontFamilyName()?.let { name -> runCatching { FontMgr.default.matchFamilyStyle(name, FontStyle.BOLD) }.getOrNull() }