package com.gugugaga.danmaku.heat

import com.gugugaga.core.jsNumberToString
import com.gugugaga.danmaku.DanmakuItem
import com.gugugaga.danmaku.DanmakuMode
import com.gugugaga.danmaku.jsRound
import com.gugugaga.danmaku.render.parseRegexWord
import com.gugugaga.danmaku.jsTrim
import com.gugugaga.danmaku.settings.DanmakuModes
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt








const val HEAT_MIN_BUCKETS = 60
const val HEAT_MAX_BUCKETS = 240


const val HEAT_MIN_TOTAL = 10


const val HEAT_MIN_PEAK_TOTAL = 30
private const val DEFAULT_SIGMA = 1.4
private const val ROBUST_PERCENTILE = 0.98


private const val PEAK_LIFT = 1.5

private fun clamp(v: Double, lo: Double, hi: Double): Double = min(hi, max(lo, v))
private fun clampInt(v: Int, lo: Int, hi: Int): Int = min(hi, max(lo, v))


fun bucketsForWidth(widthPx: Double): Int {
    if (!widthPx.isFinite() || widthPx <= 0) return 120
    return clampInt(jsRound(widthPx / 3).toInt(), HEAT_MIN_BUCKETS, HEAT_MAX_BUCKETS)
}


fun quantizeBuckets(buckets: Int): Int = clampInt((jsRound(buckets / 10.0) * 10).toInt(), HEAT_MIN_BUCKETS, HEAT_MAX_BUCKETS)

class HeatModel(

    val values: DoubleArray,

    val rates: DoubleArray,
    val bucketMs: Double,
    val durationMs: Double,

    val total: Int,
)

class HeatOptions(

    val sigma: Double = DEFAULT_SIGMA,

    val percentile: Double = ROBUST_PERCENTILE,

    val offsetMs: Double = 0.0,
)

private fun toBuckets(n: Double): Int = if (n.isFinite()) clamp(floor(n), 1.0, 4096.0).toInt() else 120

private fun emptyModel(durationMs: Double, n: Int): HeatModel =
    HeatModel(DoubleArray(n), DoubleArray(n), if (durationMs > 0) durationMs / n else 0.0, if (durationMs > 0) durationMs else 0.0, 0)


fun gaussianSmooth(src: DoubleArray, sigma: Double): DoubleArray {
    val n = src.size
    val out = DoubleArray(n)
    if (n == 0) return out
    if (!(sigma > 0)) {
        for (i in 0 until n) out[i] = src[i]
        return out
    }
    val r = max(1, kotlin.math.ceil(sigma * 3).toInt())
    val w = DoubleArray(r + 1)
    for (k in 0..r) w[k] = exp(-(k * k).toDouble() / (2 * sigma * sigma))
    for (i in 0 until n) {
        var acc = 0.0
        var wsum = 0.0
        for (k in -r..r) {
            val j = i + k
            if (j < 0 || j >= n) continue
            val wk = w[if (k < 0) -k else k]
            acc += src[j] * wk
            wsum += wk
        }
        out[i] = acc / wsum
    }
    return out
}


fun percentileOf(values: DoubleArray, p: Double): Double {
    val n = values.size
    if (n == 0) return 0.0
    val s = values.copyOf()
    s.sort()
    val pos = clamp(p, 0.0, 1.0) * (n - 1)
    val lo = floor(pos).toInt()
    val hi = min(n - 1, lo + 1)
    return s[lo] + (s[hi] - s[lo]) * (pos - lo)
}






fun buildHeatModel(timesMs: DoubleArray, durationSec: Double, buckets: Double, opts: HeatOptions = HeatOptions(), count: Int = timesMs.size): HeatModel {
    val n = toBuckets(buckets)
    val durationMs = durationSec * 1000
    if (!durationMs.isFinite() || durationMs <= 0) return emptyModel(0.0, n)
    val offset = if (opts.offsetMs.isFinite()) opts.offsetMs else 0.0
    val counts = DoubleArray(n)
    val scale = n / durationMs
    var total = 0
    for (i in 0 until count) {
        val t = timesMs[i] + offset
        if (!(t >= 0) || t > durationMs) continue
        var idx = floor(t * scale).toInt()
        if (idx >= n) idx = n - 1
        counts[idx] += 1.0
        total++
    }
    if (total == 0) return emptyModel(durationMs, n)
    val sigma = opts.sigma
    val bucketMs = durationMs / n

    val rates = gaussianSmooth(counts, sigma).let { sm -> DoubleArray(n) { (sm[it] * 60_000) / bucketMs } }


    val rawRef = percentileOf(counts, opts.percentile)
    val clip = if (rawRef > 0) rawRef * 3 else Double.POSITIVE_INFINITY
    val smooth = gaussianSmooth(DoubleArray(n) { min(counts[it], clip) }, sigma)
    var mx = 0.0
    for (v in smooth) if (v > mx) mx = v
    var ref = percentileOf(smooth, opts.percentile)
    if (!(ref > 1e-9)) ref = mx
    val values = if (ref > 0) DoubleArray(n) { min(1.0, smooth[it] / ref) } else DoubleArray(n)
    return HeatModel(values, rates, bucketMs, durationMs, total)
}

fun buildHeatModel(timesMs: DoubleArray, durationSec: Double, buckets: Int, opts: HeatOptions = HeatOptions()): HeatModel = buildHeatModel(timesMs, durationSec, buckets.toDouble(), opts)


fun buildHeatModel(items: List<DanmakuItem>, durationSec: Double, buckets: Int, opts: HeatOptions = HeatOptions()): HeatModel =
    buildHeatModel(DoubleArray(items.size) { items[it].timeMs.toDouble() }, durationSec, buckets, opts)


fun buildDanmakuHeat(timesMs: DoubleArray, durationSec: Double, buckets: Double, opts: HeatOptions = HeatOptions()): DoubleArray = buildHeatModel(timesMs, durationSec, buckets, opts).values



class HeatPeak(
    val index: Int,

    val timeMs: Double,
    val value: Double,

    val prominence: Double,

    val perMinute: Int,
)







fun findHeatPeaks(model: HeatModel, minProminence: Double = 0.25, maxPeaks: Int = 8): List<HeatPeak> {
    val v = model.values
    val n = v.size
    if (n < 3 || model.total < HEAT_MIN_PEAK_TOTAL || maxPeaks <= 0) return emptyList()
    val medianRate = percentileOf(model.rates, 0.5)
    val found = ArrayList<HeatPeak>()
    var i = 0
    while (i < n) {
        val left = if (i > 0) v[i - 1] else Double.NEGATIVE_INFINITY
        if (!(v[i] > left)) {
            i++
            continue
        }

        var j = i
        while (j + 1 < n && v[j + 1] == v[i]) j++
        val right = if (j + 1 < n) v[j + 1] else Double.NEGATIVE_INFINITY
        if (!(v[i] > right)) {
            i++
            continue
        }
        val idx = floor((i + j) / 2.0).toInt()
        val h = v[i]

        var lmin = if (i > 0) h else Double.NEGATIVE_INFINITY
        var k = i - 1
        while (k >= 0 && v[k] <= h) {
            lmin = min(lmin, v[k])
            k--
        }
        var rmin = if (j < n - 1) h else Double.NEGATIVE_INFINITY
        k = j + 1
        while (k < n && v[k] <= h) {
            rmin = min(rmin, v[k])
            k++
        }
        val base = max(lmin, rmin)
        val prominence = h - (if (base.isFinite()) base else 0.0)
        i = j + 1
        if (prominence + 1e-9 < minProminence) continue

        if (model.rates[idx] < PEAK_LIFT * medianRate) continue
        found.add(HeatPeak(idx, (idx + 0.5) * model.bucketMs, h, prominence, jsRound(model.rates[idx]).toInt()))
    }
    found.sortWith { a, b ->
        if (a.prominence != b.prominence) (if (b.prominence - a.prominence > 0) 1 else -1)
        else if (a.value != b.value) (if (b.value - a.value > 0) 1 else -1)
        else a.index - b.index
    }
    val minGap = max(2, jsRound(n * 0.05).toInt())
    val kept = ArrayList<HeatPeak>()
    for (p in found) {
        if (kept.size >= maxPeaks) break
        if (kept.any { abs(it.index - p.index) < minGap }) continue
        kept.add(p)
    }
    return kept.sortedBy { it.index }
}


fun nextPeakAfter(peaks: List<HeatPeak>, positionMs: Double, marginMs: Double = 1500.0): HeatPeak? = peaks.firstOrNull { it.timeMs > positionMs + marginMs }


fun prevPeakBefore(peaks: List<HeatPeak>, positionMs: Double, marginMs: Double = 1500.0): HeatPeak? = peaks.lastOrNull { it.timeMs < positionMs - marginMs }


fun peakNear(peaks: List<HeatPeak>, ms: Double, toleranceMs: Double): HeatPeak? {
    var best: HeatPeak? = null
    var bestD = toleranceMs
    for (p in peaks) {
        val d = abs(p.timeMs - ms)
        if (d <= bestD) {
            best = p
            bestD = d
        }
    }
    return best
}


fun rateAt(model: HeatModel, ms: Double): Int {
    if (!(model.bucketMs > 0) || !(ms >= 0) || ms > model.durationMs) return 0
    val i = min(model.rates.size - 1, floor(ms / model.bucketMs).toInt())
    return jsRound(model.rates.getOrElse(i) { 0.0 }).toInt()
}



class HeatFilter(val modes: DanmakuModes, val blockWords: List<String>)


fun heatFilterKey(f: HeatFilter): String =
    "${if (f.modes.scroll) 1 else 0}${if (f.modes.top) 1 else 0}${if (f.modes.bottom) 1 else 0}\u0001${f.blockWords.joinToString("\u0000")}"





fun makeHeatPredicate(f: HeatFilter): (DanmakuItem) -> Boolean {
    val literals = ArrayList<String>()
    val patterns = ArrayList<Regex>()
    for (raw in f.blockWords) {
        val w = jsTrim(raw)
        if (w.isEmpty()) continue
        val re = parseRegexWord(w)
        if (re != null) {
            patterns.add(re)
            continue
        }
        literals.add(w.lowercase())
    }
    val modes = f.modes
    return { item ->
        val on = when (item.mode) {
            DanmakuMode.Scroll -> modes.scroll
            DanmakuMode.Top -> modes.top
            DanmakuMode.Bottom -> modes.bottom
        }
        if (!on) false
        else {
            var ok = true
            if (literals.isNotEmpty()) {
                val lower = item.text.lowercase()
                for (w in literals) if (lower.contains(w)) { ok = false; break }
            }
            if (ok) for (re in patterns) if (re.containsMatchIn(item.text)) { ok = false; break }
            ok
        }
    }
}


fun visibleTimes(items: List<DanmakuItem>, f: HeatFilter): DoubleArray {
    val ok = makeHeatPredicate(f)
    val out = DoubleArray(items.size)
    var k = 0
    for (it in items) if (ok(it)) out[k++] = it.timeMs.toDouble()
    return out.copyOf(k)
}






class HeatCache {
    private var list: List<DanmakuItem>? = null
    private val times = LinkedHashMap<String, DoubleArray>()
    private val models = LinkedHashMap<String, HeatModel>()


    var computed = 0
        private set

    private fun own(l: List<DanmakuItem>) {
        if (list !== l) {
            list = l
            times.clear()
            models.clear()
        }
    }

    private fun key(f: HeatFilter, offsetMs: Double, durationSec: Double, buckets: Int): String =
        "${heatFilterKey(f)}|${jsNumberToString(jsRound(offsetMs))}|${jsNumberToString(jsRound(durationSec * 1000))}|$buckets"

    fun peek(l: List<DanmakuItem>, f: HeatFilter, offsetMs: Double, durationSec: Double, buckets: Int): HeatModel? {
        if (list !== l) return null
        return models[key(f, offsetMs, durationSec, buckets)]
    }

    fun model(l: List<DanmakuItem>, f: HeatFilter, offsetMs: Double, durationSec: Double, buckets: Int): HeatModel {
        own(l)
        val key = key(f, offsetMs, durationSec, buckets)
        models[key]?.let { return it }
        val fk = heatFilterKey(f)
        var t = times[fk]
        if (t == null) {
            t = visibleTimes(l, f)
            if (times.size >= 6) times.clear()
            times[fk] = t
        }
        val m = buildHeatModel(t, durationSec, buckets, HeatOptions(offsetMs = offsetMs))
        computed++
        if (models.size >= 16) models.clear()
        models[key] = m
        return m
    }
}


class HeatView(val model: HeatModel, val peaks: List<HeatPeak>, val curve: HeatCurve)


fun heatViewOf(model: HeatModel): HeatView? {
    if (model.total < HEAT_MIN_TOTAL) return null
    return HeatView(model, findHeatPeaks(model), heatCurve(model.values))
}




class CurveSegment(val x0: Double, val y0: Double, val c1x: Double, val c1y: Double, val c2x: Double, val c2y: Double, val x1: Double, val y1: Double)





class HeatCurve(val w: Double, val h: Double, val segments: List<CurveSegment>) {

    fun svgLine(): String {
        if (segments.isEmpty()) return ""
        val sb = StringBuilder("M${r1(segments[0].x0)},${r1(segments[0].y0)}")
        for (s in segments) sb.append("C${r1(s.c1x)},${r1(s.c1y)} ${r1(s.c2x)},${r1(s.c2y)} ${r1(s.x1)},${r1(s.y1)}")
        return sb.toString()
    }


    fun svgArea(): String = if (segments.isEmpty()) "" else "${svgLine()}L${r1(w)},${r1(h)}L0,${r1(h)}Z"
}

private fun r1(n: Double): String = jsNumberToString(jsRound(n * 10) / 10)


fun heatCurve(values: DoubleArray, w: Double = 1000.0, h: Double = 100.0, pad: Double = 3.0): HeatCurve {
    val n = values.size
    if (n == 0) return HeatCurve(w, h, emptyList())
    val top = pad
    val base = h - 0.5
    fun y(v: Double): Double = base - min(1.0, max(0.0, if (v.isFinite()) v else 0.0)) * (base - top)
    val xs = ArrayList<Double>()
    val ys = ArrayList<Double>()
    xs.add(0.0)
    ys.add(y(values[0]))
    for (i in 0 until n) {
        xs.add(((i + 0.5) / n) * w)
        ys.add(y(values[i]))
    }
    xs.add(w)
    ys.add(y(values[n - 1]))
    val m = xs.size


    val dx = DoubleArray(m - 1) { xs[it + 1] - xs[it] }
    val slope = DoubleArray(m - 1) { (ys[it + 1] - ys[it]) / dx[it] }
    val t = DoubleArray(m)
    t[0] = slope[0]
    t[m - 1] = slope[m - 2]
    for (i in 1 until m - 1) {
        val a = slope[i - 1]
        val b = slope[i]
        t[i] = if (a * b <= 0) 0.0 else (a + b) / 2
    }
    for (i in 0 until m - 1) {
        val s = slope[i]
        if (s == 0.0) {
            t[i] = 0.0
            t[i + 1] = 0.0
            continue
        }
        val a = t[i] / s
        val b = t[i + 1] / s
        val k = a * a + b * b
        if (k > 9) {
            val tau = 3 / sqrt(k)
            t[i] = tau * a * s
            t[i + 1] = tau * b * s
        }
    }
    val segs = ArrayList<CurveSegment>(m - 1)
    for (i in 0 until m - 1) {
        val h3 = dx[i] / 3
        val x0 = xs[i]
        val y0 = ys[i]
        val x1 = xs[i + 1]
        val y1 = ys[i + 1]
        segs.add(CurveSegment(x0, y0, x0 + h3, y0 + t[i] * h3, x1 - h3, y1 - t[i + 1] * h3, x1, y1))
    }
    return HeatCurve(w, h, segs)
}
