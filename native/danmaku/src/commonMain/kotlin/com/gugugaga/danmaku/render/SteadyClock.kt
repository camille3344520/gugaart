package com.gugugaga.danmaku.render

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min






















class SteadyClock(

    private val hardResetMs: Double = 200.0,

    private val seekBackMs: Double = 1500.0,

    private val maxSlew: Double = 0.05,

    private val tauMs: Double = 1200.0,





    private val leadMs: Double = 500.0,

    private val guardMs: Double = 600.0,
) {

    private var pos = 0.0
    private var sampledAt = 0.0
    private var rate_ = 1.0
    private var paused = true
    private var buffering = false
    private var hasSample = false


    private var anchorAt = 0.0





    private var unseen = 0.0

    private var est = 0.0
    private var estAt = 0.0
    private var jumped = false
    private var state_ = ClockState.Idle
    private var guardUntil = 0.0

    val state: ClockState get() = state_


    val rate: Double get() = rate_


    val running: Boolean get() = state_ == ClockState.Running


    fun update(s: PlayerClockSample, now: Double) {
        val rate = if (s.rate > 0 && s.rate.isFinite()) s.rate else 1.0
        if (hasSample && s.sampledAt == sampledAt && s.positionMs == pos && rate == rate_ && s.paused == paused && s.buffering == buffering) return

        if (guardUntil > 0) {
            if (now < guardUntil) {
                val sRunning = !s.paused && !s.buffering
                val sTarget = if (sRunning) s.positionMs + min(now - s.sampledAt, leadMs) * rate else s.positionMs
                if (abs(sTarget - peek(now)) > hardResetMs) return
            }
            guardUntil = 0.0
        }

        val newRunning = !s.paused && !s.buffering
        if (!hasSample) {
            hasSample = true
            copy(s, rate)
            anchorAt = s.sampledAt
            est = if (newRunning) s.positionMs + min(now - s.sampledAt, leadMs) * rate else s.positionMs
            estAt = now
            state_ = steadyStateOf(s)
            return
        }


        read(now)
        val stillAt = state_ == ClockState.Running && newRunning && s.positionMs == pos && rate == rate_
        copy(s, rate)
        if (!stillAt) {
            anchorAt = s.sampledAt
            unseen = 0.0
        }
        state_ = steadyStateOf(s)

        if (!newRunning) settle()
    }


    fun read(nowIn: Double): Double {
        var now = nowIn
        if (!hasSample) return 0.0
        if (now < estAt) now = estAt
        val dt = now - estAt
        if (dt > BLOCKED_GAP_MS) unseen = min(unseen + dt, MAX_UNSEEN_MS)
        if (state_ == ClockState.Running) {
            val rate = rate_
            val reach = leadMs + unseen
            val target = pos + min(now - anchorAt, reach) * rate

            val cap = pos + reach * rate
            val moved = min(est + dt * rate, max(est, cap))
            val err = target - moved
            if (err > hardResetMs * max(1.0, rate) || -err > seekBackMs * max(1.0, rate)) {
                est = target
                jumped = true
            } else if (dt > 0) {
                val lim = maxSlew * dt * rate
                var corr = err * min(1.0, dt / tauMs)
                if (corr > lim) corr = lim else if (corr < -lim) corr = -lim
                est = max(est, min(moved + corr, cap))
            }
        } else {
            settle()
        }
        estAt = now
        return est
    }


    fun reset(positionMs: Double, now: Double) {
        if (!hasSample) {
            hasSample = true
            rate_ = 1.0
            paused = true
            state_ = ClockState.Paused
        }
        pos = positionMs
        sampledAt = now
        anchorAt = now
        unseen = 0.0
        est = positionMs
        estAt = now
        guardUntil = now + guardMs
        jumped = false
    }


    fun consumeJump(): Boolean {
        val j = jumped
        jumped = false
        return j
    }


    private fun settle() {
        val err = pos - est
        if (err > hardResetMs || -err > seekBackMs) {
            est = pos
            jumped = true
        }
    }


    private fun peek(now: Double): Double {
        if (!hasSample) return 0.0
        if (state_ != ClockState.Running) return est
        return min(est + max(0.0, now - estAt) * rate_, max(est, pos + (leadMs + unseen) * rate_))
    }

    private fun copy(s: PlayerClockSample, rate: Double) {
        pos = s.positionMs
        sampledAt = s.sampledAt
        rate_ = rate
        paused = s.paused
        buffering = s.buffering
    }
}


private const val BLOCKED_GAP_MS = 250.0


private const val MAX_UNSEEN_MS = 2000.0

private fun steadyStateOf(s: PlayerClockSample): ClockState = if (s.buffering) ClockState.Buffering else if (s.paused) ClockState.Paused else ClockState.Running
