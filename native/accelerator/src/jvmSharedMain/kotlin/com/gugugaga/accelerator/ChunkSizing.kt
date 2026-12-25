package com.gugugaga.accelerator

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToLong

internal const val CHUNK_MIN: Long = 1 * MIB
internal const val CHUNK_MAX: Long = 16 * MIB


internal const val TARGET_BLOCK_SECONDS = 1.5


internal const val CHUNK_HYSTERESIS_SAMPLES = 3


internal const val CHUNK_MIN_SAMPLE_BYTES = 512 * 1024


internal fun chunkUpperBound(windowBytes: Long, threads: Int): Long {
    val raw = windowBytes / maxOf(1, threads)
    var c = CHUNK_MAX
    while (c > CHUNK_MIN && c > raw) c /= 2
    return c
}


internal fun snapChunk(bytes: Double, maxBytes: Long = CHUNK_MAX): Long {
    val hi = minOf(CHUNK_MAX, maxOf(CHUNK_MIN, maxBytes))
    if (!(bytes > 0)) return CHUNK_MIN
    val exp = Math.round(ln(bytes / MIB) / ln(2.0))
    val v = (2.0.pow(exp.toDouble()) * MIB).roundToLong()
    return minOf(hi, maxOf(CHUNK_MIN, v))
}


internal fun idealChunkBytes(perConnectionBps: Double, maxBytes: Long = CHUNK_MAX): Long =
    snapChunk(perConnectionBps * TARGET_BLOCK_SECONDS, maxBytes)





internal class ChunkAdvisor(private var current: Long, private var maxBytes: Long) {
    private var ewmaBps = 0.0
    private var streak = 0
    private var proposal: Long? = null


    @Synchronized
    fun sample(bytes: Long, dataMs: Long) {
        if (bytes < CHUNK_MIN_SAMPLE_BYTES || dataMs < 20) return
        val bps = bytes * 1000.0 / dataMs
        ewmaBps = if (ewmaBps == 0.0) bps else ewmaBps * 0.7 + bps * 0.3
        val ideal = idealChunkBytes(ewmaBps, maxBytes)
        if (ideal == current) {
            streak = 0
            proposal = null
            return
        }
        streak = if (ideal == proposal) streak + 1 else 1
        proposal = ideal
    }


    @Synchronized
    fun pending(): Long? = proposal?.takeIf { streak >= CHUNK_HYSTERESIS_SAMPLES }


    @Synchronized
    fun applied(newChunk: Long, newMaxBytes: Long = maxBytes) {
        current = newChunk
        maxBytes = newMaxBytes
        streak = 0
        proposal = null
    }

    val perConnectionBps: Double @Synchronized get() = ewmaBps
}
