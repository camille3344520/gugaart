package com.gugaart.ui.lock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.idle.IdleClock
import com.gugugaga.core.KeyValueStore
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay







object PrivateGate {

    var open: Boolean by mutableStateOf(false)
        private set


    var away: Boolean by mutableStateOf(false)
        private set


    var veiled: Boolean by mutableStateOf(false)

    private var seeing by mutableStateOf(false)
    private var seenAt: TimeMark? = null


    var watching: Boolean
        get() = seeing
        set(v) {
            if (seeing && !v) seenAt = TimeSource.Monotonic.markNow()
            seeing = v
        }


    var lingering: Boolean by mutableStateOf(false)
        private set


    internal var onShut: (() -> Unit)? = null


    var grace: Duration = Duration.ZERO


    val IDLE = 10.minutes


    val DESK_GRACE = 1.minutes


    internal var ticket = 0
        private set

    private var awayAt: TimeMark? = null
    private var then: (() -> Unit)? = null
    private var otherwise: (() -> Unit)? = null


    internal var asking = false
        private set





    fun ask(lockOn: Boolean, otherwise: () -> Unit = {}, then: () -> Unit = {}): Boolean {
        if (open) {
            then()
            return true
        }
        if (AppLock.task != null) return false
        ticket++
        asking = true
        this.then = then
        this.otherwise = otherwise
        AppLock.begin(if (lockOn) LockTask.Private else LockTask.Set)
        return true
    }




    suspend fun verify(secure: KeyValueStore, pin: String): PinResult? {
        if (!AppLock.pinSaved(secure)) return null
        val r = AppLock.check(secure, pin)
        return if (r == PinResult.Ok && !AppLock.matches(secure, pin)) null else r
    }


    internal fun passed(ticket: Int = this.ticket) {
        if (!asking || ticket != this.ticket) return
        val go = then
        forget()
        if (AppLock.task == LockTask.Private) AppLock.done()
        open = true
        go?.invoke()
    }


    internal fun openWithApp() {
        open = true
    }


    internal fun dismissed() {
        if (!asking) return
        val no = otherwise
        forget()
        no?.invoke()
    }


    internal fun replaced() = forget()

    private fun forget() {
        asking = false
        then = null
        otherwise = null
        ticket++
    }


    fun close() {
        if (!open) return
        lingering = watching
        open = false
        closeOverlays()
        if (!lingering) onShut?.invoke()
    }


    internal fun lapse() {
        if (!lingering || watching) return
        lingering = false
        onShut?.invoke()
    }


    internal fun leftPlayer() {
        watching = false
        lingering = false
    }


    internal fun hidden() {
        if (awayAt == null) awayAt = TimeSource.Monotonic.markNow()
        away = true
        if (grace == Duration.ZERO) {

            watching = false
            lingering = false
            close()
        }
    }

    internal fun shown() {
        val at = awayAt
        awayAt = null
        away = false
        if (at != null && at.elapsedNow() >= grace) close()
    }


    fun timedOut(idleMs: Long, watching: Boolean): Boolean = !watching && idleMs >= IDLE.inWholeMilliseconds


    internal fun quietMs(inputMs: Long): Long = minOf(inputMs, seenAt?.elapsedNow()?.inWholeMilliseconds ?: inputMs)


    @Composable
    fun Watch(idle: IdleClock?) {
        LaunchedEffect(away, open) {
            if (away && open) {
                delay(grace.inWholeMilliseconds)
                close()
            }
        }
        if (idle != null) LaunchedEffect(open, idle) {
            while (open) {
                idle.sleep((IDLE.inWholeMilliseconds - quietMs(idle.inputMs())).coerceAtLeast(1_000L))
                if (timedOut(quietMs(idle.inputMs()), watching)) close()
            }
        }
        LaunchedEffect(lingering, watching) {
            if (lingering && !watching) {
                delay(DESK_GRACE.inWholeMilliseconds)
                lapse()
            }
        }
    }

    internal fun openForTest() {
        open = true
    }

    internal fun resetForTest() {
        open = false
        away = false
        veiled = false
        watching = false
        seenAt = null
        lingering = false
        onShut = null
        awayAt = null
        grace = Duration.ZERO
        forget()
    }
}
