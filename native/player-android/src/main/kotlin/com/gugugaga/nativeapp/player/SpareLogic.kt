package com.gugugaga.nativeapp.player


data class SpareTarget(val url: String, val headers: Map<String, String>) {

    val hostKey: String = Regex("""^(https?)://([^/?#]+)""", RegexOption.IGNORE_CASE).find(url)?.let { "${it.groupValues[1].lowercase()}://${it.groupValues[2].lowercase()}" } ?: ""

    override fun toString(): String = "SpareTarget(headers=${headers.keys.sorted()})"
}


sealed interface SpareResult {

    data class Warm(val ms: Long) : SpareResult


    data class Refused(val code: Int) : SpareResult


    data class Failed(val reason: String) : SpareResult
}











class CdnSpare(
    private val schedule: (delayMs: Long, task: () -> Unit) -> () -> Unit,
    private val warm: (SpareTarget) -> SpareResult,
    private val log: (String) -> Unit = {},
    private val refreshMs: Long = 30_000,
    private val afterOpenMs: Long = 400,
) {

    @Volatile
    var enabled: Boolean = true

    private val lock = Any()
    private var active = false
    private var target: SpareTarget? = null
    private var cancelPending: (() -> Unit)? = null
    private val refused = HashSet<String>()


    @Volatile
    var warmUps = 0
        private set


    fun start() {
        synchronized(lock) {
            if (active) return
            active = true
            if (target != null) scheduleLocked(afterOpenMs)
        }
    }


    fun pause() {
        synchronized(lock) {
            active = false
            cancelPending?.invoke()
            cancelPending = null
        }
    }


    fun stop() {
        synchronized(lock) {
            active = false
            target = null
            refused.clear()
            cancelPending?.invoke()
            cancelPending = null
        }
    }


    fun opened(t: SpareTarget) {
        if (t.hostKey.isEmpty()) return
        synchronized(lock) {
            target = t
            if (active && enabled && t.hostKey !in refused) scheduleLocked(afterOpenMs)
        }
    }

    private fun scheduleLocked(delayMs: Long) {
        cancelPending?.invoke()
        cancelPending = schedule(delayMs) { run() }
    }

    private fun run() {
        val t = synchronized(lock) {
            cancelPending = null
            target?.takeIf { active && enabled && it.hostKey !in refused }
        } ?: return
        val r = warm(t)
        synchronized(lock) {
            warmUps++
            if (r is SpareResult.Refused) {
                refused += t.hostKey
                log("spare: host refused a 1-byte range (HTTP ${r.code}), no spare for it")
                return
            }
            if (r is SpareResult.Failed) log("spare: warm-up failed (${r.reason})")
            if (active && enabled && target?.hostKey == t.hostKey && cancelPending == null) scheduleLocked(refreshMs)
        }
        if (r is SpareResult.Warm) log("spare: warm in ${r.ms} ms")
    }
}
