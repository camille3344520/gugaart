package com.gugugaga.accelerator






internal class SpeedMeter(
    private val windowMs: Long = 3000,
    private val bucketMs: Long = 100,
    private val minElapsedMs: Long = 250,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class Bucket(var id: Long = -1, var bytes: Long = 0)

    private val buckets = Array(((windowMs + bucketMs - 1) / bucketMs + 1).toInt()) { Bucket() }
    private var firstTs = -1L
    private var lastTs = -1L

    @Synchronized
    fun add(bytes: Long) {
        if (bytes <= 0) return
        val t = now()
        if (firstTs < 0 || t - lastTs > windowMs) firstTs = t
        lastTs = t
        val id = t / bucketMs
        val b = buckets[(id % buckets.size).toInt()]
        if (b.id != id) {
            b.id = id
            b.bytes = 0
        }
        b.bytes += bytes
    }


    @Synchronized
    fun bps(): Double {
        if (firstTs < 0) return 0.0
        val t = now()
        val curId = t / bucketMs
        val minId = curId - windowMs / bucketMs
        var sum = 0L
        for (b in buckets) if (b.id > minId && b.id <= curId) sum += b.bytes
        if (sum == 0L) return 0.0
        val elapsed = minOf(windowMs, maxOf(minElapsedMs, t - firstTs))
        return sum * 1000.0 / elapsed
    }
}
