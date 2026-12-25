






package com.gugaart.desktop.upstream

import com.sun.jna.Native
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions


@Suppress("FunctionName")
private interface SpiUser32 : StdCallLibrary {
    fun SystemParametersInfo(uiAction: Int, uiParam: Int, pvParam: IntByReference, fWinIni: Int): Boolean
}


private const val SPI_GETCLIENTAREAANIMATION = 0x1042





internal fun windowsReducedMotion(): Boolean = runCatching {
    if (!System.getProperty("os.name").orEmpty().startsWith("Windows")) return@runCatching false
    val user32 = Native.load("user32", SpiUser32::class.java, W32APIOptions.DEFAULT_OPTIONS)
    val on = IntByReference(1)
    user32.SystemParametersInfo(SPI_GETCLIENTAREAANIMATION, 0, on, 0) && on.value == 0
}.getOrDefault(false)
