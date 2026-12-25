package com.gugugaga.app.platform

import com.gugugaga.app.AppGraph
import com.gugugaga.ds.components.ToastTone
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.concurrent.Volatile










object CrashGuard {
    @Volatile
    private var reporter: ((Throwable) -> Unit)? = null


    private val seen = LinkedHashSet<String>()


    private val seenLock = SynchronizedObject()

    fun install(report: (Throwable) -> Unit) {
        reporter = report
    }


    fun report(t: Throwable): Boolean {
        val r = reporter ?: return false
        val key = "${t::class.simpleName}: ${t.message}"
        synchronized(seenLock) {
            if (seen.size > 32) seen.clear()
            if (!seen.add(key)) return true
        }
        runCatching { r(t) }
        return true
    }


    fun reset() {
        reporter = null
        synchronized(seenLock) { seen.clear() }
    }
}





fun installCrashReporting(graph: AppGraph) {
    CrashGuard.install { t ->
        val what = "${t::class.simpleName ?: "Throwable"}: ${t.message.orEmpty()}".take(300)
        graph.log.error("未捕获的异常：$what")
        graph.toasts.show("出错了", "已记录，可重试一次", ToastTone.Danger)
    }
}
