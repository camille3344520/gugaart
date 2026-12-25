package com.gugugaga.ds.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily









actual fun uiFontFamily(): FontFamily = desktopFamily

@OptIn(ExperimentalTextApi::class)
private val desktopFamily: FontFamily by lazy {
    val name = System.getProperty("gugu.font")
    if (name.isNullOrBlank()) FontFamily.Default else FontFamily(name)
}
