package com.gugaart.ui.update

import com.gugaart.ui.screens.update.UpdateConsent
import com.gugugaga.app.AppGraph
import com.gugugaga.app.update.InstallOutcome
import com.gugugaga.app.update.UpdateState












object UpdateStall {

    const val GRACE_MS = 1_500L

    const val MESSAGE = "安装未完成，重试时无需重新下载"


    private const val OLD_MESSAGE = "安装没有完成；重试不用重新下载"


    private var reported = false





    fun current(lastResult: String, version: String, now: Boolean = reported): String = when (lastResult) {
        MESSAGE, OLD_MESSAGE -> if (now) lastResult else ""
        "开始安装 $version" -> ""
        else -> lastResult
    }


    private var listener: ((InstallOutcome) -> Unit)? = null


    private var handedOverAt = 0L

    internal fun listen(l: ((InstallOutcome) -> Unit)?) {
        listener = l
    }

    internal fun handedOver(at: Long) {
        handedOverAt = at
    }


    internal fun answered() {
        handedOverAt = 0L
    }


    fun stalled(state: UpdateState, handedOverAt: Long, now: Long, grace: Long = GRACE_MS): Boolean =
        state is UpdateState.Installing && handedOverAt > 0L && now - handedOverAt >= grace





    fun check(graph: AppGraph, now: Long = com.gugaart.ui.screens.update.UpdateNudge.nowMs()): Boolean {
        val st = graph.updater.state.value
        if (st !is UpdateState.Installing) {
            handedOverAt = 0L
            return false
        }
        if (!stalled(st, handedOverAt, now)) return false
        val report = listener ?: return false
        handedOverAt = 0L
        reported = true
        UpdateConsent.reshow(st.release.versionCode)
        report(InstallOutcome.Failed(MESSAGE))
        return true
    }
}
