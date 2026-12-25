package com.gugugaga.danmaku.render

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min












class PlayerClockSample(
    val positionMs: Double,
    val rate: Double = 1.0,
    val paused: Boolean = false,
    val buffering: Boolean = false,
    val sampledAt: Double,
    val durationMs: Double = 0.0,
)







fun layerWantsFrames(s: PlayerClockSample): Boolean = !s.paused && !s.buffering

enum class ClockState(val id: String) { Idle("idle"), Running("running"), Paused("paused"), Buffering("buffering") }

class DanmakuClock(

    private val hardResetMs: Double = 200.0,

    private val maxSlew: Double = 0.05,

    private val tauMs: Double = 1200.0,

    private val staleMs: Double = 2000.0,

    private val guardMs: Double = 600.0,
) {

    private var pos = 0.0
    private var sampledAt = 0.0
    private var rate_ = 1.0
    private var paused = true
    private var buffering = false
    private var hasSample = false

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
                val sTarget = if (sRunning) s.positionMs + clampStale(now - s.sampledAt, staleMs) * rate else s.positionMs
                if (abs(sTarget - peek(now)) > hardResetMs) return
            }
            guardUntil = 0.0
        }

        val newRunning = !s.paused && !s.buffering
        if (!hasSample) {
            hasSample = true
            copy(s, rate)
            est = if (newRunning) s.positionMs + clampStale(now - s.sampledAt, staleMs) * rate else s.positionMs
            estAt = now
            state_ = stateOf(s)
            return
        }


        read(now)
        val wasRunning = state_ == ClockState.Running
        copy(s, rate)
        state_ = stateOf(s)
        if (wasRunning && !newRunning) {

            if (abs(s.positionMs - est) > hardResetMs * max(1.0, rate)) jumped = true
            est = s.positionMs
        }
    }


    fun read(nowIn: Double): Double {
        var now = nowIn
        if (!hasSample) return 0.0
        if (now < estAt) now = estAt
        val dt = now - estAt
        if (state_ == ClockState.Running) {
            val rate = rate_
            est += dt * rate
            val target = pos + clampStale(now - sampledAt, staleMs) * rate
            val err = target - est
            if (abs(err) > hardResetMs * max(1.0, rate)) {
                est = target
                jumped = true
            } else if (dt > 0) {
                val lim = maxSlew * dt * rate
                var corr = err * min(1.0, dt / tauMs)
                if (corr > lim) corr = lim else if (corr < -lim) corr = -lim
                est += corr
            }
        } else {
            val err = pos - est
            if (abs(err) > hardResetMs) jumped = true
            est = pos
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


    private fun peek(now: Double): Double {
        if (!hasSample) return 0.0
        if (state_ != ClockState.Running) return est
        return est + max(0.0, now - estAt) * rate_
    }

    private fun copy(s: PlayerClockSample, rate: Double) {
        pos = s.positionMs
        sampledAt = s.sampledAt
        rate_ = rate
        paused = s.paused
        buffering = s.buffering
    }
}

private fun stateOf(s: PlayerClockSample): ClockState = if (s.buffering) ClockState.Buffering else if (s.paused) ClockState.Paused else ClockState.Running

private fun clampStale(dt: Double, stale: Double): Double = if (dt > stale) stale else dt
