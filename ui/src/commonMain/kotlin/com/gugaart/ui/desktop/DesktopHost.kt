package com.gugaart.ui.desktop

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp








enum class WindowKeysStyle { DrawnRight, SystemLeft }


enum class ModifierGlyph { Ctrl, Cmd }


enum class SelfUpdate { Install, OpenDmg, None }

@Immutable
data class DesktopHost(

    val windowKeys: WindowKeysStyle = WindowKeysStyle.DrawnRight,

    val leadingInsetPx: Float = 0f,

    val active: Boolean = true,
    val modifier: ModifierGlyph = ModifierGlyph.Ctrl,

    val safeTop: Dp = 0.dp,

    val platformName: String = "Windows",
    val selfUpdate: SelfUpdate = SelfUpdate.Install,
)

val LocalDesktopHost = staticCompositionLocalOf { DesktopHost() }