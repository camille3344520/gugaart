package com.gugugaga.app.net
















data class SystemProxyInfo(

    val type: String,
    val host: String,
    val port: Int,

    val source: String,

    val noProxy: List<String> = emptyList(),
) {

    val display: String get() = "${if (host.contains(':')) "[$host]" else host}:$port"


    val mpvUrl: String? get() = if (type == "http") "http://$display" else null


    fun bypasses(host: String): Boolean = ProxyRules.isLocalHost(host) || ProxyRules.matchesBypass(host.trim('[', ']').lowercase(), noProxy)

    override fun toString(): String = "SystemProxyInfo($type, $source)"
}


object ProxyRules {

    fun isLocalHost(host: String): Boolean {
        val h = host.trim().trim('[', ']').lowercase().trimEnd('.')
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
        val n = p.map { s -> if (s.isEmpty() || !s.all(Char::isDigit) || s.length > 3) return null else s.toInt().takeIf { it in 0..255 } ?: return null }
        return n[0] to n[1]
    }






    fun matchesBypass(host: String, entries: List<String>): Boolean = entries.any { raw ->
        val r = raw.trim().lowercase()
        if (r.isEmpty()) return@any false
        if (r == "*") return@any true
        if (r == "<local>") return@any !host.contains('.')
        val noPort = when {
            r.startsWith("[") -> r.substringAfter('[').substringBefore(']')
            r.count { it == ':' } == 1 -> r.substringBefore(':')
            else -> r
        }.removePrefix("http://").removePrefix("https://")
        val stripped = noPort.removePrefix("*.").removePrefix(".")
        if (stripped.contains('*')) {
            val re = Regex("^" + stripped.split('*').joinToString(".*") { Regex.escape(it) } + "$")
            return@any re.matches(host) || (noPort.startsWith("*.") && host.endsWith(".${stripped}"))
        }
        stripped.isNotEmpty() && (host == stripped || host.endsWith(".$stripped"))
    }


    fun splitBypass(text: String?): List<String> = (text ?: "").split(',', ';', ' ', '\t').map { it.trim().lowercase() }.filter { it.isNotEmpty() }





    fun parseProxyUrl(raw: String?): Triple<String, String, Int>? {
        val s = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val scheme = if (s.contains("://")) s.substringBefore("://").lowercase() else "http"
        var rest = if (s.contains("://")) s.substringAfter("://") else s
        rest = rest.substringBefore('/').substringAfterLast('@')
        val type = if (scheme.startsWith("socks")) "socks" else if (scheme == "http" || scheme == "https") "http" else return null
        val host: String
        val portText: String?
        if (rest.startsWith("[")) {
            host = rest.substringAfter('[').substringBefore(']')
            portText = rest.substringAfter("]", "").removePrefix(":").ifEmpty { null }
        } else {
            host = rest.substringBefore(':')
            portText = if (rest.contains(':')) rest.substringAfter(':') else null
        }
        if (host.isEmpty()) return null
        val port = portText?.toIntOrNull() ?: if (portText == null) (if (type == "socks") 1080 else if (scheme == "https") 443 else 80) else return null
        if (port !in 1..65535) return null
        return Triple(type, host, port)
    }





    fun parseWindowsProxyServer(value: String?, https: Boolean = true): Triple<String, String, Int>? {
        val v = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (!v.contains('=')) return parseProxyUrl(v)
        val map = v.split(';').mapNotNull { e ->
            val k = e.substringBefore('=', "").trim().lowercase()
            val x = e.substringAfter('=', "").trim()
            if (k.isEmpty() || x.isEmpty()) null else k to x
        }.toMap()
        val order = if (https) listOf("https", "http") else listOf("http", "https")
        for (k in order) map[k]?.let { e -> parseProxyUrl(if (e.contains("://")) e else "http://$e")?.let { return it } }
        map["socks"]?.let { e -> parseProxyUrl(if (e.contains("://")) e else "socks://$e")?.let { return it } }
        return null
    }





    fun detect(env: Map<String, String>, windows: Triple<Boolean, String?, String?>?, props: (String) -> String?): SystemProxyInfo? {
        fun envOf(vararg names: String): String? = names.firstNotNullOfOrNull { n -> env.entries.firstOrNull { it.key.equals(n, ignoreCase = true) }?.value?.trim()?.takeIf { it.isNotEmpty() } }
        val envNoProxy = splitBypass(envOf("NO_PROXY"))
        parseProxyUrl(envOf("HTTPS_PROXY") ?: envOf("HTTP_PROXY") ?: envOf("ALL_PROXY"))?.let { (t, h, p) ->
            return SystemProxyInfo(t, h, p, "环境变量", envNoProxy)
        }
        if (windows != null && windows.first) {
            parseWindowsProxyServer(windows.second)?.let { (t, h, p) ->
                return SystemProxyInfo(t, h, p, "Windows 系统代理", splitBypass(windows.third) + envNoProxy)
            }
        }
        for (pre in listOf("https", "http")) {
            val h = props("$pre.proxyHost")?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val port = props("$pre.proxyPort")?.trim()?.toIntOrNull()?.takeIf { it in 1..65535 } ?: if (pre == "https") 443 else 80
            return SystemProxyInfo("http", h, port, "系统属性", splitBypass(props("http.nonProxyHosts")?.replace('|', ',')) + envNoProxy)
        }
        props("socksProxyHost")?.trim()?.takeIf { it.isNotEmpty() }?.let { h ->
            val port = props("socksProxyPort")?.trim()?.toIntOrNull()?.takeIf { it in 1..65535 } ?: 1080
            return SystemProxyInfo("socks", h, port, "系统属性", envNoProxy)
        }
        return null
    }
}


const val PROXY_MODE_AUTO = "auto"


const val PROXY_MODE_DIRECT = "direct"


const val PROXY_MODE_PROXY = "proxy"


fun normalizeProxyMode(v: String?): String = when (v) {
    PROXY_MODE_DIRECT, PROXY_MODE_PROXY -> v
    else -> PROXY_MODE_AUTO
}





expect fun detectSystemProxy(): SystemProxyInfo?
