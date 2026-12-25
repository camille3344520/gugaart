package com.gugugaga.desktop.win32

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.POINT
import com.sun.jna.platform.win32.WinDef.RECT
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.Component





@Suppress("FunctionName")
interface User32Ex : StdCallLibrary {
    fun BeginDeferWindowPos(nNumWindows: Int): Pointer?
    fun DeferWindowPos(hWinPosInfo: Pointer?, hWnd: HWND, hWndInsertAfter: HWND?, x: Int, y: Int, cx: Int, cy: Int, uFlags: Int): Pointer?
    fun EndDeferWindowPos(hWinPosInfo: Pointer?): Boolean
    fun IsIconic(hWnd: HWND): Boolean
    fun WindowFromPoint(pt: POINT.ByValue): HWND?
    fun GetDpiForWindow(hWnd: HWND): Int
    fun GetClassNameW(hWnd: HWND, buf: CharArray, max: Int): Int
    fun GetWindowLongPtrW(hWnd: HWND, index: Int): Long
    fun SetWindowLongPtrW(hWnd: HWND, index: Int, value: Long): Long

    fun GetWindowRgn(hWnd: HWND, hRgn: com.sun.jna.platform.win32.WinDef.HRGN): Int

    fun SetForegroundWindow(hWnd: HWND): Boolean
    fun AttachThreadInput(idAttach: Int, idAttachTo: Int, fAttach: Boolean): Boolean
    fun ShowWindow(hWnd: HWND, nCmdShow: Int): Boolean
    fun BringWindowToTop(hWnd: HWND): Boolean

    companion object {
        val I: User32Ex = Native.load("user32", User32Ex::class.java, W32APIOptions.DEFAULT_OPTIONS)
    }
}

object Win32 {
    const val GWL_STYLE = -16
    const val GWL_EXSTYLE = -20
    const val GWLP_HWNDPARENT = -8
    const val WS_CHILD = 0x40000000L
    const val WS_VISIBLE = 0x10000000L
    const val WS_CLIPCHILDREN = 0x02000000L
    const val WS_CLIPSIBLINGS = 0x04000000L
    const val WS_EX_TOPMOST = 0x00000008L
    const val WS_EX_TRANSPARENT = 0x00000020L
    const val WS_EX_TOOLWINDOW = 0x00000080L
    const val WS_EX_APPWINDOW = 0x00040000L
    const val WS_EX_LAYERED = 0x00080000L
    const val WS_EX_NOREDIRECTIONBITMAP = 0x00200000L
    const val WS_EX_NOACTIVATE = 0x08000000L
    const val SWP_NOSIZE = 0x0001
    const val SWP_NOMOVE = 0x0002
    const val SWP_NOZORDER = 0x0004
    const val SWP_NOACTIVATE = 0x0010
    const val SWP_NOOWNERZORDER = 0x0200
    const val GW_HWNDNEXT = 2
    const val GW_OWNER = 4
    const val GA_ROOT = 2
    const val SW_RESTORE = 9

    private val u = User32.INSTANCE
    private val x = User32Ex.I

    fun hwnd(value: Long): HWND = HWND(Pointer(value))
    fun value(h: HWND?): Long = if (h == null) 0L else Pointer.nativeValue(h.pointer)


    fun hwndOf(c: Component): Long = Native.getComponentID(c)

    data class R(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left
        val height get() = bottom - top
        fun maxDelta(o: R): Int = maxOf(kotlin.math.abs(left - o.left), kotlin.math.abs(top - o.top), kotlin.math.abs(right - o.right), kotlin.math.abs(bottom - o.bottom))
        override fun toString() = "[$left,$top ${width}x$height]"
    }

    fun rect(h: Long): R? {
        if (h == 0L) return null
        val r = RECT()
        if (!u.GetWindowRect(hwnd(h), r)) return null
        return R(r.left, r.top, r.right, r.bottom)
    }

    fun cursor(): Pair<Int, Int> {
        val p = POINT()
        u.GetCursorPos(p)
        return p.x to p.y
    }

    fun exStyle(h: Long): Long = x.GetWindowLongPtrW(hwnd(h), GWL_EXSTYLE)
    fun style(h: Long): Long = x.GetWindowLongPtrW(hwnd(h), GWL_STYLE)
    fun setStyle(h: Long, v: Long) = x.SetWindowLongPtrW(hwnd(h), GWL_STYLE, v)
    fun setExStyle(h: Long, v: Long) = x.SetWindowLongPtrW(hwnd(h), GWL_EXSTYLE, v)
    fun owner(h: Long): Long = value(u.GetWindow(hwnd(h), WinDef_DWORD(GW_OWNER)))
    fun parent(h: Long): Long = value(u.GetParent(hwnd(h)))
    fun root(h: Long): Long = value(u.GetAncestor(hwnd(h), GA_ROOT))
    fun isVisible(h: Long): Boolean = u.IsWindowVisible(hwnd(h))
    fun isIconic(h: Long): Boolean = x.IsIconic(hwnd(h))
    fun isWindow(h: Long): Boolean = u.IsWindow(hwnd(h))
    fun foreground(): Long = value(u.GetForegroundWindow())
    fun dpi(h: Long): Int = runCatching { x.GetDpiForWindow(hwnd(h)) }.getOrDefault(0)

    fun className(h: Long): String {
        val buf = CharArray(256)
        val n = x.GetClassNameW(hwnd(h), buf, buf.size)
        return String(buf, 0, maxOf(0, n))
    }

    fun pidOf(h: Long): Long {
        val pid = IntByReference()
        u.GetWindowThreadProcessId(hwnd(h), pid)
        return pid.value.toLong() and 0xffffffffL
    }

    fun windowFromPoint(px: Int, py: Int): Long {
        val p = POINT.ByValue(px, py)
        return value(x.WindowFromPoint(p))
    }

    fun children(h: Long): List<Long> {
        val out = mutableListOf<Long>()
        u.EnumChildWindows(hwnd(h), WinUser.WNDENUMPROC { child, _ -> out += value(child); true }, null)
        return out
    }

    fun topLevelWindowsOf(pid: Long): List<Long> {
        val out = mutableListOf<Long>()
        u.EnumWindows(WinUser.WNDENUMPROC { w, _ ->
            if (pidOf(value(w)) == pid) out += value(w)
            true
        }, null)
        return out
    }


    fun isAbove(above: Long, below: Long): Boolean {
        var h = u.GetWindow(hwnd(above), WinDef_DWORD(GW_HWNDNEXT))
        var guard = 0
        while (h != null && guard++ < 10_000) {
            if (value(h) == below) return true
            h = u.GetWindow(h, WinDef_DWORD(GW_HWNDNEXT))
        }
        return false
    }






    fun deferMove(windows: List<Pair<Long, R>>, moveOnly: Boolean = false) {
        var hdwp = x.BeginDeferWindowPos(windows.size)
        val flags = SWP_NOZORDER or SWP_NOACTIVATE or SWP_NOOWNERZORDER or (if (moveOnly) SWP_NOSIZE else 0)
        for ((h, r) in windows) {
            hdwp = x.DeferWindowPos(hdwp, hwnd(h), null, r.left, r.top, r.width, r.height, flags) ?: break
        }
        if (hdwp != null) x.EndDeferWindowPos(hdwp)
    }

    fun setPos(h: Long, r: R) {
        u.SetWindowPos(hwnd(h), null, r.left, r.top, r.width, r.height, SWP_NOZORDER or SWP_NOACTIVATE or SWP_NOOWNERZORDER)
    }


    fun threadId(h: Long): Int = u.GetWindowThreadProcessId(hwnd(h), null)









    fun setForegroundWindow(h: Long): Boolean = runCatching {
        val target = hwnd(h)
        if (isIconic(h)) x.ShowWindow(target, SW_RESTORE)
        val fg = u.GetForegroundWindow()
        val fgThread = if (fg != null) threadId(value(fg)) else 0
        val curThread = com.sun.jna.platform.win32.Kernel32.INSTANCE.GetCurrentThreadId()
        val attached = fgThread != 0 && fgThread != curThread && x.AttachThreadInput(curThread, fgThread, true)
        try {
            x.BringWindowToTop(target)
            x.SetForegroundWindow(target)
        } finally {
            if (attached) x.AttachThreadInput(curThread, fgThread, false)
        }
    }.getOrDefault(false)

    fun describeEx(ex: Long): String = buildList {
        if (ex and WS_EX_LAYERED != 0L) add("LAYERED")
        if (ex and WS_EX_TRANSPARENT != 0L) add("TRANSPARENT")
        if (ex and WS_EX_NOREDIRECTIONBITMAP != 0L) add("NOREDIRECTIONBITMAP")
        if (ex and WS_EX_NOACTIVATE != 0L) add("NOACTIVATE")
        if (ex and WS_EX_APPWINDOW != 0L) add("APPWINDOW")
        if (ex and WS_EX_TOOLWINDOW != 0L) add("TOOLWINDOW")
        if (ex and WS_EX_TOPMOST != 0L) add("TOPMOST")
    }.joinToString("|").ifEmpty { "0" }
}

@Suppress("FunctionName")
private fun WinDef_DWORD(v: Int) = com.sun.jna.platform.win32.WinDef.DWORD(v.toLong())
