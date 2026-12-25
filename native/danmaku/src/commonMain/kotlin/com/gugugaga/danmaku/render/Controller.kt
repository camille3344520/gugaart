package com.gugugaga.danmaku.render

import com.gugugaga.danmaku.DanmakuItem
import com.gugugaga.danmaku.DanmakuMode
import com.gugugaga.danmaku.jsRound
import com.gugugaga.danmaku.jsToFixed
import com.gugugaga.danmaku.settings.DEFAULT_DANMAKU_SETTINGS
import com.gugugaga.danmaku.settings.DanmakuSettings
import com.gugugaga.danmaku.settings.PerfTier
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min


enum class BackendKind(val id: String) { Direct("direct"), Sprite("sprite") }


enum class BackendPreference { Auto, Direct, Sprite }

class VisualParams(

    val shadow: Boolean,
    val opacity: Double,





    val shadowLayers: Int = if (shadow) 2 else 0,
)


interface RenderBackend : DanmakuBackend {
    val kind: BackendKind


    fun resize(geo: Geometry, dpr: Double)
    fun setVisual(visual: VisualParams)


    fun setPlayback(running: Boolean, rate: Double, tD: Double)


    fun frame(tD: Double, now: Double, running: Boolean, actives: List<ActiveComment>)


    fun trim()
    fun destroy()





    fun setLook(look: DanmakuLook) {}
}

class QualityChange(val backend: BackendKind, val tier: Tier, val level: Int, val reason: String)

class RendererOptions(
    val backend: BackendPreference = BackendPreference.Auto,

    val initialTier: Tier = Tier.Mid,




    val dprCap: Double = 3.0,

    val displayRefreshHz: Double = 0.0,

    val fixedDurationMs: Double = 4000.0,

    val scrollDurationMs: Double = 8000.0,

    val adaptive: Boolean = true,
    val settings: DanmakuSettings = DEFAULT_DANMAKU_SETTINGS,
    val onQualityChange: ((QualityChange) -> Unit)? = null,
)

class RendererStats(
    val fps: Double,
    val onScreen: Int,
    val dropped: Int,
    val backend: BackendKind,
    val tier: Tier,

    val p95: Double,

    val level: Int,

    val refreshHz: Double,
    val clockState: ClockState,

    val spawned: Int,

    val frameCostMs: Double,
)


private const val RESIZE_REBUILD_INTERVAL_MS = 150.0







class DanmakuController(
    private val opts: RendererOptions = RendererOptions(),

    private val now: () -> Double,

    private val devicePixelRatio: () -> Double = { 1.0 },

    measure: ((text: String, refPx: Double) -> Double)? = null,
    private val backendFactory: (BackendKind) -> RenderBackend,
) {
    private var settings: DanmakuSettings = opts.settings.sanitized()

    private val clock = SteadyClock()
    private var clockSource: () -> PlayerClockSample = { PlayerClockSample(0.0, 1.0, paused = true, buffering = false, sampledAt = now()) }
    private val adaptive = AdaptiveController(AdaptiveOptions(displayRefreshHz = opts.displayRefreshHz))
    private val adaptiveEnabled = opts.adaptive

    private val timeline = Timeline()
    private val meter = TextMeter(measure = measure)
    val engine = DanmakuEngine(meter, EngineOptions(scrollDurationMs = opts.scrollDurationMs, fixedDurationMs = opts.fixedDurationMs), now, timeline)
    private var backend: RenderBackend? = null
    var backendKind: BackendKind = BackendKind.Direct
        private set

    private var mounted = false
    private var width = 0.0
    private var height = 0.0
    private var dpr = 1.0
    private var layoutKey = ""
    private var visual = VisualParams(shadow = true, opacity = settings.opacity)


    private var look: DanmakuLook? = null

    private var destroyed = false
    private var hidden = false
    private var lastTs = 0.0





    private var frameSkew = 0.0
    private var lastRenderTs = 0.0
    private var capInterval = 0.0
    private var frameCost = 0.0
    private var needRebuild = true
    private var resizePending = false
    private var lastResizeRebuild = Double.NEGATIVE_INFINITY
    private var lastRunning: Boolean? = null
    private var lastRate = 1.0
    private var lastTD = 0.0
    private var disabledFlushed = false
    private var level = 0

    init {
        engine.blocker.set(settings.blockWords)
        updateCapInterval()
    }




    fun mount(widthPx: Double, heightPx: Double) {
        if (destroyed) return
        if (mounted) unmount()
        mounted = true
        width = max(1.0, widthPx)
        height = max(1.0, heightPx)
        engine.blocker.set(settings.blockWords)
        level = 0
        syncParams(true)
        installBackend(pickBackend())
        engine.resetPrefetch()
        needRebuild = true
        lastTs = 0.0
    }

    fun setClockSource(get: () -> PlayerClockSample) {
        clockSource = get
    }

    fun load(items: List<DanmakuItem>) {
        timeline.load(items)
        engine.resetPrefetch()
        needRebuild = true
    }


    fun load(prepared: PreparedComments) {
        timeline.load(prepared)
        engine.resetPrefetch()
        needRebuild = true
    }

    fun push(items: List<DanmakuItem>) {
        timeline.push(items)
    }

    fun setSettings(patch: DanmakuSettings) {
        if (destroyed) return
        val prev = settings
        settings = patch.sanitized()
        val next = settings
        if (next.fpsCap != prev.fpsCap) updateCapInterval()
        if (!mounted) return

        if (next.perfTier != prev.perfTier) {
            level = 0
            adaptive.reset(0)
        }

        if (!next.enabled && prev.enabled) {
            engine.clearActive()
            disabledFlushed = false
        }
        if (next.enabled && !prev.enabled) needRebuild = true
        if (next.offsetMs != prev.offsetMs) needRebuild = true


        val modesOn = (next.modes.scroll && !prev.modes.scroll) || (next.modes.top && !prev.modes.top) || (next.modes.bottom && !prev.modes.bottom)
        if (modesOn) needRebuild = true
        if (!next.modes.scroll || !next.modes.top || !next.modes.bottom) {
            engine.params = engine.params.copy(modeScroll = next.modes.scroll, modeTop = next.modes.top, modeBottom = next.modes.bottom)
            engine.removeWhere { c -> !modeOn(next, c.mode) }
        }


        if (next.blockWords != prev.blockWords) {
            engine.blocker.set(next.blockWords)
            engine.removeWhere { c -> engine.blocker.blocks(c.item.text) }
            if (prev.blockWords.any { it !in next.blockWords }) needRebuild = true
        }

        if (syncParams(false)) needRebuild = true
    }









    fun setLook(next: DanmakuLook) {
        if (destroyed || next == look) return
        val prev = look
        look = next
        if (prev != null && prev.style == next.style) {
            backend?.setLook(next)
            return
        }
        meter.clear()


        engine.remeasureLive()
        backend?.setLook(next)
    }


    fun resize(widthPx: Double, heightPx: Double) {
        if (!mounted) return
        noteSize(widthPx, heightPx)
    }


    fun seeked(positionMs: Double) {
        if (destroyed) return
        clock.reset(positionMs, now() + frameSkew)
        needRebuild = true
    }


    fun setHidden(h: Boolean) {
        if (h == hidden) return
        hidden = h
        if (h) {
            backend?.setPlayback(false, lastRate, lastTD)
            lastRunning = null
        } else {

            needRebuild = true
            lastTs = 0.0
            lastRunning = null
        }
    }

    fun getSettings(): DanmakuSettings = settings

    fun stats(): RendererStats {
        val st = adaptive.stats
        val mean = st.mean(60)
        return RendererStats(
            fps = if (mean > 0) jsRound(1000 / mean * 10) / 10 else 0.0,
            onScreen = engine.active.size,
            dropped = engine.dropped,
            backend = backendKind,
            tier = currentTier(),
            p95 = jsRound(st.percentile(0.95) * 100) / 100,
            level = level,
            refreshHz = adaptive.refreshHz(),
            clockState = clock.state,
            spawned = engine.spawned,
            frameCostMs = jsRound(frameCost * 1000) / 1000,
        )
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        unmount()
    }




    fun tick(ts: Double) {
        if (destroyed || !mounted || hidden) return

        frameSkew = ts - now()
        val dt = if (lastTs > 0) ts - lastTs else 0.0
        lastTs = ts
        if (dt > 0) onInterval(ts, dt)

        if (capInterval > 0 && ts - lastRenderTs < capInterval) return
        lastRenderTs = ts

        val t0 = now()
        renderFrame(ts)
        val cost = now() - t0
        frameCost += (cost - frameCost) * 0.05
    }



    private fun unmount() {
        engine.clearActive()
        engine.destroy()
        backend?.destroy()
        backend = null
        mounted = false
        lastRunning = null
    }

    private fun currentTier(): Tier {
        val fixed = settings.perfTier.fixedTier()
        if (fixed != null) return fixed
        return effectiveTier(opts.initialTier, level)
    }

    private fun baseTier(): Tier = settings.perfTier.fixedTier() ?: opts.initialTier

    private fun updateCapInterval() {
        val c = settings.fpsCap
        capInterval = if (c <= 0) 0.0 else (1000.0 / c) * 0.9
    }

    private fun pickBackend(): BackendKind = when (opts.backend) {
        BackendPreference.Direct -> BackendKind.Direct
        BackendPreference.Sprite -> BackendKind.Sprite
        BackendPreference.Auto -> if (settings.perfTier == PerfTier.Auto && adaptiveEnabled && ladderEffect(level).forceSprites) BackendKind.Sprite else BackendKind.Direct
    }

    private fun installBackend(kind: BackendKind) {
        if (!mounted) return
        if (backend != null) {
            engine.clearActive()
            backend?.destroy()
        }
        val b = backendFactory(kind)
        b.resize(engine.geo, dpr)
        b.setVisual(visual)
        look?.let(b::setLook)
        backend = b
        backendKind = kind
        engine.setBackend(b)
        lastRunning = null
        needRebuild = true
    }





    private fun syncParams(force: Boolean): Boolean {
        val s = settings
        val auto = s.perfTier == PerfTier.Auto
        val lvl = if (auto && adaptiveEnabled) level else 0
        val lad = ladderEffect(lvl)
        val tp = tierParams(baseTier())

        val baseCap = if (s.maxOnScreen > 0) s.maxOnScreen else tp.max
        val cap = max(8, jsRound(baseCap * lad.capFactor).toInt())
        val shadow = tp.shadow && lad.shadow


        val shadowLayers = if (!s.effect.hasShadow) 0 else if (shadow) 2 else 1



        val newDpr = spriteDpr(devicePixelRatio(), opts.dprCap, lad.dprFactor)

        val dprChanged = newDpr != dpr
        val visualChanged = shadowLayers != visual.shadowLayers || dprChanged
        visual = VisualParams(shadow = shadowLayers > 0, opacity = s.opacity, shadowLayers = shadowLayers)
        dpr = newDpr

        val key = "${width}x$height|${s.fontScale}|${s.area}|${s.speed}"
        val layoutChanged = force || key != layoutKey
        val params = EngineParams(
            speed = s.speed,
            fontScale = s.fontScale,
            area = s.area,
            modeScroll = s.modes.scroll,
            modeTop = s.modes.top,
            modeBottom = s.modes.bottom,
            cap = cap,
            spawnBudget = tp.spawnBudget,
        )
        if (layoutChanged) {
            engine.configure(width, height, params)
            layoutKey = key
        } else {
            engine.params = params
            engine.enforceCap()
        }
        backend?.let { b ->
            b.setVisual(visual)
            if (visualChanged || layoutChanged) b.resize(engine.geo, dpr)
        }
        return layoutChanged || dprChanged
    }

    private fun noteSize(w: Double, h: Double) {
        if (!(w >= 1 && h >= 1)) return
        if (abs(w - width) < 0.5 && abs(h - height) < 0.5) return
        width = w
        height = h
        resizePending = true
    }

    private fun onInterval(ts: Double, dt: Double) {
        if (settings.perfTier != PerfTier.Auto || !adaptiveEnabled) {
            if (dt < 250) adaptive.stats.push(dt, ts)
            return
        }
        val step = adaptive.onFrame(ts, dt)
        if (step == 0) return
        level = adaptive.level
        val kind = pickBackend()
        syncParams(false)
        if (kind != backendKind) installBackend(kind)
        needRebuild = true
        opts.onQualityChange?.invoke(
            QualityChange(
                backendKind,
                currentTier(),
                level,
                if (step > 0) "p95 ${jsToFixed(adaptive.lastP95, 1)}ms > ${jsToFixed(adaptive.lastThreshold, 1)}ms" else "stable",
            ),
        )
    }

    private fun renderFrame(ts: Double) {
        val backend = this.backend ?: return
        clock.update(clockSource(), ts)
        val tM = clock.read(ts)
        if (clock.consumeJump()) needRebuild = true
        val tD = tM - settings.offsetMs
        lastTD = tD
        val running = clock.running
        val rate = clock.rate

        if (lastRunning == null || running != lastRunning || rate != lastRate) {
            lastRunning = running
            lastRate = rate
            backend.setPlayback(running, rate, tD)
        }

        if (!settings.enabled) {
            if (!disabledFlushed) {
                engine.clearActive()
                backend.frame(tD, ts, false, engine.active)
                disabledFlushed = true
            }
            return
        }

        if (resizePending && ts - lastResizeRebuild >= RESIZE_REBUILD_INTERVAL_MS) {
            resizePending = false
            lastResizeRebuild = ts
            syncParams(false)
            needRebuild = true
        }
        if (needRebuild) {
            needRebuild = false
            engine.rebuild(tD)
            backend.trim()
        }
        engine.step(tD)
        backend.frame(tD, ts, running, engine.active)
    }
}

private fun modeOn(s: DanmakuSettings, m: DanmakuMode): Boolean = when (m) {
    DanmakuMode.Scroll -> s.modes.scroll
    DanmakuMode.Top -> s.modes.top
    DanmakuMode.Bottom -> s.modes.bottom
}


