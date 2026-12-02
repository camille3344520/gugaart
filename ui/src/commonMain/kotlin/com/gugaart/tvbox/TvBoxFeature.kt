package com.gugaart.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * TVBox 总开关（主理人 2026-11-30：打包分开，普通用户用普通版，需要 TVBox 再装 TVBox 版；只有安卓手机/电视开）。
 * 默认 `false`（普通版与 Windows / Mac / iPhone 均不出现任何 TVBox 入口，也不读本机已存的 TVBox 状态）；
 * 安卓 TVBox 版壳启动时设为 `true`。
 */
object TvBoxFeature {
    var enabled: Boolean by mutableStateOf(false)
}
