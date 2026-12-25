package com.gugugaga.core

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI















class SystemProxySelector(
    private val fallback: ProxySelector?,
    private val env: Map<String, String> = System.getenv(),
) : ProxySelector() {
    private fun envOf(vararg names: String): String? = names.firstNotNullOfOrNull { n -> env[n]?.trim()?.takeIf { it.isNotEmpty() } }

    private val noProxy: List<String> = (envOf("NO_PROXY", "no_proxy") ?: "").split(',', ';', ' ').map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    override fun select(uri: URI?): List<Proxy> {
        val host = uri?.host?.trim('[', ']')?.lowercase() ?: return DIRECT
        if (isLocalHost(host) || matchesNoProxy(host, noProxy)) return DIRECT
        val scheme = uri.scheme?.lowercase()
        val fromEnv = when (scheme) {
            "https", "wss" -> envOf("HTTPS_PROXY", "https_proxy")
            "http", "ws" -> envOf("HTTP_PROXY", "http_proxy")
            else -> null
        } ?: envOf("ALL_PROXY", "all_proxy")
        if (fromEnv != null) parseProxy(fromEnv)?.let { return listOf(it) }
        val sys = try { fallback?.select(uri) } catch (_: Exception) { null }
        return sys?.takeIf { it.isNotEmpty() } ?: DIRECT
    }

    override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
        try { if (uri != null && sa != null && ioe != null) fallback?.connectFailed(uri, sa, ioe) } catch (_: Exception) {  }
    }

    companion object {
        private val DIRECT = listOf(Proxy.NO_PROXY)


        fun isLocalHost(host: String): Boolean {
            val h = host.trim('[', ']').lowercase().trimEnd('.')
            if (h.isEmpty() || h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa")) return true
            ipv4(h)?.let { (a, b) ->
                return a == 127 || a == 10 || a == 0 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254) || (a == 100 && b in 64..127)
            }
            if (h.contains(':')) {
                return h == "::1" || h.startsWith("fe8") || h.startsWith("fe9") || h.startsWith("fea") || h.startsWith("feb") || h.startsWith("fc") || h.startsWith("fd") ||
                    h.startsWith("::ffff:127.") || h.startsWith("::ffff:10.") || h.startsWith("::ffff:192.168.")
            }

            return !h.contains('.')
        }

        private fun ipv4(h: String): Pair<Int, Int>? {
            val p = h.split('.')
            if (p.size != 4) return null
            val n = p.map { it.toIntOrNull()?.takeIf { v -> v in 0..255 && it.isNotEmpty() && it.all(Char::isDigit) } ?: return null }
            return n[0] to n[1]
        }


        fun matchesNoProxy(host: String, entries: List<String>): Boolean = entries.any { raw ->
            if (raw == "*") return@any true

            val noPort = when {
                raw.startsWith("[") -> raw.substringAfter('[').substringBefore(']')
                raw.count { it == ':' } == 1 -> raw.substringBefore(':')
                else -> raw
            }
            val e = noPort.removePrefix("*").removePrefix(".")
            e.isNotEmpty() && (host == e || host.endsWith(".$e"))
        }


        fun parseProxy(raw: String): Proxy? {
            val withScheme = if (raw.contains("://")) raw else "http://$raw"
            val u = try { URI(withScheme) } catch (_: Exception) { return null }
            val host = u.host ?: return null
            val scheme = u.scheme?.lowercase()
            val type = if (scheme != null && scheme.startsWith("socks")) Proxy.Type.SOCKS else Proxy.Type.HTTP
            val port = if (u.port > 0) u.port else when (scheme) { "https" -> 443; "socks", "socks4", "socks5", "socks5h" -> 1080; else -> 80 }
            return Proxy(type, InetSocketAddress.createUnresolved(host, port))
        }

        @Volatile private var installed: SystemProxySelector? = null







        fun install(): SystemProxySelector = installed ?: synchronized(this) {
            installed ?: run {
                if (System.getProperty("java.net.useSystemProxies") == null) System.setProperty("java.net.useSystemProxies", "true")
                val current = ProxySelector.getDefault()
                val s = current as? SystemProxySelector ?: SystemProxySelector(current)
                try { ProxySelector.setDefault(s) } catch (_: SecurityException) {  }
                installed = s
                s
            }
        }
    }
}
