






package com.gugaart.desktop.upstream

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.win32.StdCallLibrary







internal interface Imm32 : StdCallLibrary {

    fun ImmAssociateContextEx(hWnd: HWND?, hIMC: Pointer?, dwFlags: Int): Pointer?

    companion object {
        val INSTANCE: Imm32 = Native.load("imm32", Imm32::class.java)


        const val IACE_DEFAULT = 0x0010
    }
}
