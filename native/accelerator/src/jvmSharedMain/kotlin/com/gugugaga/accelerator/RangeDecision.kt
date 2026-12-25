package com.gugugaga.accelerator


internal sealed interface RangeDecision {

    data object Full : RangeDecision


    data class Partial(val start: Long, val end: Long) : RangeDecision


    data object Unsatisfiable : RangeDecision
}

internal data class Validators(val etag: String? = null, val lastModified: String? = null)

private fun ifRangeMatches(ifRange: String, v: Validators): Boolean {
    val s = ifRange.trim()
    if (s.startsWith("\"") || s.startsWith("W/")) {

        val etag = v.etag
        return !s.startsWith("W/") && !etag.isNullOrEmpty() && !etag.startsWith("W/") && etag == s
    }

    val lm = v.lastModified
    return !lm.isNullOrEmpty() && lm.trim() == s
}

private val RANGE_HEADER = Regex("^\\s*([A-Za-z]+)\\s*=\\s*(.*?)\\s*$")
private val SUFFIX_SPEC = Regex("^-\\s*(\\d+)$")
private val CLOSED_SPEC = Regex("^(\\d+)\\s*-\\s*(\\d*)$")


private fun satLong(digits: String): Long = digits.toLongOrNull() ?: Long.MAX_VALUE







internal fun decideRange(rangeHeader: String?, ifRangeHeader: String?, total: Long, validators: Validators = Validators()): RangeDecision {
    if (rangeHeader == null || rangeHeader.isBlank()) return RangeDecision.Full
    if (ifRangeHeader != null && !ifRangeMatches(ifRangeHeader, validators)) return RangeDecision.Full

    val m = RANGE_HEADER.matchEntire(rangeHeader) ?: return RangeDecision.Full
    if (!m.groupValues[1].equals("bytes", ignoreCase = true)) return RangeDecision.Full
    val spec = m.groupValues[2]
    if (spec.contains(',')) return RangeDecision.Full

    SUFFIX_SPEC.matchEntire(spec)?.let { s ->
        val n = satLong(s.groupValues[1])
        if (n == 0L || total == 0L) return RangeDecision.Unsatisfiable
        return RangeDecision.Partial(maxOf(0L, total - n), total - 1)
    }
    val closed = CLOSED_SPEC.matchEntire(spec) ?: return RangeDecision.Full
    val start = satLong(closed.groupValues[1])
    val endRaw = closed.groupValues[2]
    val end = if (endRaw.isEmpty()) Long.MAX_VALUE else satLong(endRaw)
    if (end < start) return RangeDecision.Full
    if (total == 0L || start >= total) return RangeDecision.Unsatisfiable
    return RangeDecision.Partial(start, minOf(end, total - 1))
}







internal fun leadRangeOf(rangeHeader: String?): Pair<Long, Long?>? {
    if (rangeHeader == null || rangeHeader.isBlank()) return 0L to null
    val m = RANGE_HEADER.matchEntire(rangeHeader) ?: return 0L to null
    if (!m.groupValues[1].equals("bytes", ignoreCase = true)) return 0L to null
    val spec = m.groupValues[2]
    if (spec.contains(',')) return 0L to null
    if (SUFFIX_SPEC.matchEntire(spec) != null) return null
    val closed = CLOSED_SPEC.matchEntire(spec) ?: return 0L to null
    val start = satLong(closed.groupValues[1])
    val endRaw = closed.groupValues[2]
    if (endRaw.isEmpty()) return start to null
    val end = satLong(endRaw)
    if (end < start) return 0L to null
    return start to end
}

internal data class ResponseHead(val status: Int, val headers: LinkedHashMap<String, String>)

internal data class EntityMeta(
    val total: Long,
    val contentType: String,
    val etag: String? = null,
    val lastModified: String? = null,

    val acceptsRanges: Boolean,
)


internal fun buildResponseHead(d: RangeDecision, m: EntityMeta): ResponseHead {
    val base = LinkedHashMap<String, String>()
    base["Content-Type"] = m.contentType
    base["Accept-Ranges"] = if (m.acceptsRanges) "bytes" else "none"
    base["Cache-Control"] = "no-store"
    if (!m.etag.isNullOrEmpty()) base["ETag"] = m.etag
    if (!m.lastModified.isNullOrEmpty()) base["Last-Modified"] = m.lastModified
    return when (d) {
        is RangeDecision.Partial -> {
            base["Content-Length"] = (d.end - d.start + 1).toString()
            base["Content-Range"] = "bytes ${d.start}-${d.end}/${m.total}"
            ResponseHead(206, base)
        }
        RangeDecision.Unsatisfiable -> {
            base["Content-Length"] = "0"
            base["Content-Range"] = "bytes */${m.total}"
            ResponseHead(416, base)
        }
        RangeDecision.Full -> {
            base["Content-Length"] = m.total.toString()
            ResponseHead(200, base)
        }
    }
}
