package com.gugugaga.app.nav






class ExitConfirm(private val windowMs: Long = EXIT_CONFIRM_WINDOW_MS, private val clock: () -> Long) {
    private var armedAt: Long? = null


    fun onRootBack(): Boolean {
        val now = clock()
        val first = armedAt
        if (first != null && now - first in 0..windowMs) {
            armedAt = null
            return true
        }
        armedAt = now
        return false
    }


    fun reset() {
        armedAt = null
    }

    companion object {
        const val EXIT_CONFIRM_WINDOW_MS = 2_000L
        const val HINT = "再按一次返回退出"
    }
}
