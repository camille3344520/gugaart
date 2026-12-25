package com.gugugaga.accelerator

internal const val DEFAULT_USER_AGENT = "GuguGagaEmby/0.1 (accelerator)"






internal data class AccelOptions(
    val threads: Double? = null,
    val chunkKiB: Double? = null,
    val readAheadMiB: Double? = null,
    val maxRedirects: Double? = null,
    val headers: Map<String, String>? = null,
    val cdnHeaders: Map<String, String>? = null,
    val reresolveOnExpire: Boolean? = null,
    val adaptiveChunk: Boolean? = null,
    val idleTimeoutMs: Double? = null,
    val trimIdleMs: Double? = null,
    val maxAttemptsPerBlock: Double? = null,
    val retryBaseMs: Double? = null,
    val retryMaxMs: Double? = null,
    val stallTimeoutMs: Double? = null,
    val readerStallMs: Double? = null,







    val hotStallMs: Double? = null,
    val userAgent: String? = null,

    val tlsCa: List<String>? = null,





    val headChunkKiB: Double? = null,
    val headMiB: Double? = null,

    val adaptiveConcurrency: Boolean? = null,

    val proxyMode: String? = null,





    val passthroughFirst: Boolean? = null,

    val maxConnections: Double? = null,

    val engageFloorBps: Double? = null,

    val bitrateBps: Double? = null,

    val nodePick: Boolean? = null,
) {

    fun overlay(o: AccelOptions?): AccelOptions {
        if (o == null) return this
        return AccelOptions(
            threads = o.threads ?: threads,
            chunkKiB = o.chunkKiB ?: chunkKiB,
            readAheadMiB = o.readAheadMiB ?: readAheadMiB,
            maxRedirects = o.maxRedirects ?: maxRedirects,
            headers = o.headers ?: headers,
            cdnHeaders = o.cdnHeaders ?: cdnHeaders,
            reresolveOnExpire = o.reresolveOnExpire ?: reresolveOnExpire,
            adaptiveChunk = o.adaptiveChunk ?: adaptiveChunk,
            idleTimeoutMs = o.idleTimeoutMs ?: idleTimeoutMs,
            trimIdleMs = o.trimIdleMs ?: trimIdleMs,
            maxAttemptsPerBlock = o.maxAttemptsPerBlock ?: maxAttemptsPerBlock,
            retryBaseMs = o.retryBaseMs ?: retryBaseMs,
            retryMaxMs = o.retryMaxMs ?: retryMaxMs,
            stallTimeoutMs = o.stallTimeoutMs ?: stallTimeoutMs,
            readerStallMs = o.readerStallMs ?: readerStallMs,
            hotStallMs = o.hotStallMs ?: hotStallMs,
            userAgent = o.userAgent ?: userAgent,
            tlsCa = o.tlsCa ?: tlsCa,
            headChunkKiB = o.headChunkKiB ?: headChunkKiB,
            headMiB = o.headMiB ?: headMiB,
            adaptiveConcurrency = o.adaptiveConcurrency ?: adaptiveConcurrency,
            proxyMode = o.proxyMode ?: proxyMode,
            passthroughFirst = o.passthroughFirst ?: passthroughFirst,
            maxConnections = o.maxConnections ?: maxConnections,
            engageFloorBps = o.engageFloorBps ?: engageFloorBps,
            bitrateBps = o.bitrateBps ?: bitrateBps,
            nodePick = o.nodePick ?: nodePick,
        )
    }
}

internal data class NormalizedOptions(
    val threads: Int,
    val chunkBytes: Int,
    val windowBytes: Long,
    val maxRedirects: Int,
    val headers: Map<String, String>,
    val cdnHeaders: Map<String, String>,
    val reresolveOnExpire: Boolean,
    val adaptiveChunk: Boolean,
    val idleTimeoutMs: Long,
    val trimIdleMs: Long,
    val maxAttemptsPerBlock: Int,
    val retryBaseMs: Long,
    val retryMaxMs: Long,
    val stallTimeoutMs: Long,
    val readerStallMs: Long,

    val hotStallMs: Long,
    val userAgent: String,
    val tlsCa: List<String>,

    val headChunkBytes: Int = 0,

    val headBytes: Long = 0,
    val adaptiveConcurrency: Boolean = false,
    val proxyMode: String = PROXY_MODE_DIRECT,

    val passthroughFirst: Boolean = false,

    val maxConnections: Int = threads,

    val engageTargetBps: Long = ENGAGE_FLOOR_BPS,

    val nodePick: Boolean = false,
)


internal fun AccelOptions.normalize(): NormalizedOptions = NormalizedOptions(
    threads = intOption(threads, 1, 32, 8),
    chunkBytes = (intOption(chunkKiB, 1024, 16384, 4096).toLong() * KIB).toInt(),
    windowBytes = intOption(readAheadMiB, 16, 1024, 128).toLong() * MIB,
    maxRedirects = intOption(maxRedirects, 0, 20, 8),
    headers = lowerKeys(headers),
    cdnHeaders = lowerKeys(cdnHeaders),
    reresolveOnExpire = reresolveOnExpire ?: true,
    adaptiveChunk = adaptiveChunk ?: true,
    idleTimeoutMs = intOption(idleTimeoutMs, 50, 24 * 3_600_000, 20 * 60_000).toLong(),
    trimIdleMs = intOption(trimIdleMs, 50, 3_600_000, 30_000).toLong(),
    maxAttemptsPerBlock = intOption(maxAttemptsPerBlock, 1, 20, 5),
    retryBaseMs = intOption(retryBaseMs, 1, 10_000, 250).toLong(),
    retryMaxMs = intOption(retryMaxMs, 1, 60_000, 5000).toLong(),
    stallTimeoutMs = intOption(stallTimeoutMs, 200, 120_000, 12_000).toLong(),
    readerStallMs = intOption(readerStallMs, 500, 600_000, 45_000).toLong(),
    hotStallMs = intOption(hotStallMs, 0, 60_000, 4_000).toLong(),

    userAgent = userAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_AGENT,
    tlsCa = tlsCa ?: emptyList(),
).let { n ->

    val legacy = System.getProperty("gugu.accel.legacy") == "true"
    val hc = if (legacy) 0L else intOption(headChunkKiB, 0, 4096, DEFAULT_HEAD_CHUNK_KIB).toLong() * KIB
    val hb = if (hc <= 0 || hc >= n.chunkBytes) 0L else intOption(headMiB, 0, 64, DEFAULT_HEAD_MIB).toLong() * MIB / hc * hc
    n.copy(
        headChunkBytes = if (hb > 0) hc.toInt() else 0,
        headBytes = hb,
        adaptiveConcurrency = !legacy && (adaptiveConcurrency ?: true),
        proxyMode = proxyMode?.let(::normalizeProxyMode) ?: PROXY_MODE_DIRECT,
        passthroughFirst = !legacy && passthroughFirst == true,
        maxConnections = if (maxConnections == null) n.threads else intOption(maxConnections, n.threads, MAX_CONNECTIONS, n.threads),
        engageTargetBps = engageTarget(bitrateBps, engageFloorBps),
        nodePick = nodePick == true,
    )
}


internal fun engageTarget(bitrateBps: Double?, floorBps: Double? = null): Long {
    val floor = floorBps?.takeIf { it.isFinite() && it > 0 }?.toLong() ?: ENGAGE_FLOOR_BPS
    val fromRate = bitrateBps?.takeIf { it.isFinite() && it > 0 }?.let { (2 * it / 8).toLong() } ?: 0L
    return maxOf(floor, fromRate)
}


internal const val DEFAULT_HEAD_CHUNK_KIB = 512
internal const val DEFAULT_HEAD_MIB = 16






internal fun acceleratorOptionsFrom(s: AcceleratorSettings, extraCdnHeaders: Map<String, String> = emptyMap()): AccelOptions {
    val cdn = LinkedHashMap<String, String>(extraCdnHeaders)
    if (s.cdnUserAgent.trim().isNotEmpty()) cdn["User-Agent"] = s.cdnUserAgent.trim()
    if (s.cdnReferer.trim().isNotEmpty()) cdn["Referer"] = s.cdnReferer.trim()
    return AccelOptions(
        threads = s.threads.toDouble(),
        chunkKiB = s.chunkKiB.toDouble(),
        readAheadMiB = s.readAheadMiB.toDouble(),
        cdnHeaders = if (cdn.isEmpty()) null else cdn,
        proxyMode = normalizeProxyMode(s.strmProxyMode),
    )
}
