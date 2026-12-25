package com.gugaart.desktop.perf

import javax.swing.SwingUtilities







object UiStallWatch {
    private const val STALL_MS = 250L
    @Volatile private var started = false

    fun start() {
        if (started) return
        started = true
        val t = Thread({
            while (true) {
                val t0 = System.nanoTime()
                try {
                    SwingUtilities.invokeAndWait { }
                } catch (_: Throwable) {
                    return@Thread
                }
                val gapMs = (System.nanoTime() - t0) / 1_000_000
                if (gapMs >= STALL_MS) println("GuguPlayer [perf] ui-stall $gapMs ms")
                try {
                    Thread.sleep(100)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
        }, "gugu-ui-stall-watch")
        t.isDaemon = true
        t.start()
    }
}
