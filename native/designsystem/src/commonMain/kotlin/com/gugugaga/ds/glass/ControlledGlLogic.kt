package com.gugugaga.ds.glass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import com.gugugaga.ds.physics.PressGrowth
import kotlin.math.min




















class GlFrameClock {

    var dirty: Boolean = false
        private set


    var scheduled: Boolean = false
        private set


    var frames: Int = 0
        private set





    fun invalidate(): Boolean {
        dirty = true
        if (scheduled) return false
        scheduled = true
        return true
    }





    fun onVsync(): Boolean {
        if (!scheduled) return false
        if (!dirty) {
            scheduled = false
            return false
        }
        dirty = false
        frames++
        return true
    }


    fun afterFrame(): Boolean {
        if (dirty) {
            scheduled = true
            return true
        }
        scheduled = false
        return false
    }


    fun postpone() {
        scheduled = false
    }


    val idle: Boolean get() = !dirty && !scheduled
}






data class GlShapeDemand(val id: Long, val areaShare: Float, val keepLarge: Boolean = false)








class GlStartupWatch(val timeoutMs: Long = DEFAULT_TIMEOUT_MS) {
    private var deadlineMs = Long.MAX_VALUE


    var mounted: Boolean = false
        private set


    var surfaceSeen: Boolean = false
        private set


    var firstFrameSeen: Boolean = false
        private set


    fun mount(nowMs: Long) {
        if (mounted) return
        mounted = true
        deadlineMs = nowMs + timeoutMs
    }

    fun surfaceArrived() {
        surfaceSeen = true
    }

    fun firstFrameDrawn() {
        firstFrameSeen = true
    }


    fun reset() {
        mounted = false
        surfaceSeen = false
        firstFrameSeen = false
        deadlineMs = Long.MAX_VALUE
    }





    fun expired(nowMs: Long): String? {
        if (!mounted || firstFrameSeen) return null
        if (nowMs < deadlineMs) return null
        return if (!surfaceSeen) "启动超时：${timeoutMs} ms 内没有 SurfaceTexture 或 EGL 窗口表面" else "启动超时：${timeoutMs} ms 内没有画出第一帧"
    }

    companion object {

        const val DEFAULT_TIMEOUT_MS = 3_000L
    }
}







fun admitGlShapes(
    demands: List<GlShapeDemand>,
    maxShapes: Int = GlassBudget.MAX_LIVE,
    maxAreaShare: Float = GlassBudget.MAX_AREA_SHARE,
): Set<Long> {
    val out = LinkedHashSet<Long>()
    if (maxShapes <= 0 || maxAreaShare <= 0f) return out
    var area = 0f
    for (d in demands.sortedBy { it.id }) {
        if (out.size >= maxShapes) break
        val share = if (d.keepLarge) 0f else d.areaShare.coerceAtLeast(0f)

        if (area + share > maxAreaShare + 1e-4f) continue
        area += share
        out.add(d.id)
    }
    return out
}





class GlShapeBudget(
    private val maxShapes: Int = GlassBudget.MAX_LIVE,
    private val maxAreaShare: Float = GlassBudget.MAX_AREA_SHARE,
) {
    private val demands = HashMap<Long, GlShapeDemand>()
    private var sceneArea = 0f


    var admitted: Set<Long> by mutableStateOf(emptySet())
        private set


    var admittedShare: Float = 0f
        private set

    fun update(id: Long, rect: Rect, scene: IntSize, keepLarge: Boolean = false) {
        sceneArea = scene.width.toFloat() * scene.height
        val share = if (sceneArea > 0f) (rect.width.coerceAtLeast(0f) * rect.height.coerceAtLeast(0f)) / sceneArea else 0f
        val next = GlShapeDemand(id, share, keepLarge)
        if (demands[id] == next) return
        demands[id] = next
        recompute()
    }

    fun remove(id: Long) {
        if (demands.remove(id) != null) recompute()
    }

    fun clear() {
        demands.clear()
        admittedShare = 0f
        if (admitted.isNotEmpty()) admitted = emptySet()
    }

    private fun recompute() {
        val next = admitGlShapes(demands.values.toList(), maxShapes, maxAreaShare)
        admittedShare = next.sumOf { demands[it]?.areaShare?.toDouble() ?: 0.0 }.toFloat()
        if (next != admitted) admitted = next
    }
}






fun pressedRect(base: Rect, growth: PressGrowth, progress: Float): Rect {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0f) return base
    val w = base.width * (1f + growth.gx * p)
    val h = base.height * (1f + growth.gy * p)
    return Rect(
        base.center.x - w / 2f,
        base.center.y - h / 2f,
        base.center.x + w / 2f,
        base.center.y + h / 2f,
    )
}





fun glassShapeSpec(
    id: Long,
    rect: Rect,
    radiusPx: Float,
    material: GlassMaterial,
    density: Float,
): GlassShapeSpec {
    val d = if (density > 0f) density else 1f
    return GlassShapeSpec(
        id = id,
        rect = rect,
        radiusPx = min(radiusPx, min(rect.width, rect.height) / 2f).coerceAtLeast(0f),
        material = material,
        density = d,
    )
}
