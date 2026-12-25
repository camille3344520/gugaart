package com.gugugaga.accelerator








fun isLanHost(host: String): Boolean {
    val h = host.trim().trim('[', ']').lowercase().trimEnd('.')
    if (h.isEmpty() || h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa")) return true
    ipv4Head(h)?.let { (a, b) ->
        return a == 127 || a == 10 || a == 0 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254) || (a == 100 && b in 64..127)
    }
    if (h.contains(':')) {
        return h == "::1" || h.startsWith("fe8") || h.startsWith("fe9") || h.startsWith("fea") || h.startsWith("feb") || h.startsWith("fc") || h.startsWith("fd") ||
            h.startsWith("::ffff:127.") || h.startsWith("::ffff:10.") || h.startsWith("::ffff:192.168.")
    }
    return !h.contains('.')
}

private fun ipv4Head(h: String): Pair<Int, Int>? {
    val p = h.split('.')
    if (p.size != 4) return null
    val n = p.map { s -> if (s.isEmpty() || !s.all(Char::isDigit) || s.length > 3) return null else s.toInt().takeIf { it in 0..255 } ?: return null }
    return n[0] to n[1]
}
