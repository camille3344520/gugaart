package com.gugaart.ui.servers







data class ServerDraft(
    val addresses: List<String>,
    val name: String? = null,
    val user: String? = null,
    val password: String? = null,
) {
    override fun toString(): String = "ServerDraft(addresses=${addresses.size}, user=${user != null}, password=${password != null})"
}


private const val MAX_ADDRESSES = MAX_LINES + 1


const val MAX_SERVER_TEXT = 8_000

const val SERVER_LINK_PREFIX = "gugaart://add?"
private const val POPCORN_PREFIX = "https://bmh.163.com/la/?"


fun readServerText(text: String): ServerDraft? {
    val t = text.trim()
    if (t.isEmpty() || t.length > MAX_SERVER_TEXT) return null
    return readLink(t) ?: readFreeText(t)
}



private fun readLink(t: String): ServerDraft? {
    val start = t.indexOf(SERVER_LINK_PREFIX, ignoreCase = true)
    if (start >= 0) {
        val q = query(t.substring(start + SERVER_LINK_PREFIX.length).substringBefore(' ').substringBefore('\n'))
        val urls = q.filter { it.first == "url" }.mapNotNull { cleanAddress(it.second) }
        if (urls.isEmpty()) return null
        fun one(k: String) = q.firstOrNull { it.first == k }?.second?.takeIf { it.isNotBlank() }
        return ServerDraft(urls.distinct().take(MAX_ADDRESSES), one("name"), one("user"), one("pass"))
    }
    val pop = t.indexOf(POPCORN_PREFIX, ignoreCase = true)
    if (pop >= 0) {
        val q = query(t.substring(pop + POPCORN_PREFIX.length).substringBefore(' ').substringBefore('\n'))
        fun one(k: String) = q.firstOrNull { it.first == k }?.second?.takeIf { it.isNotBlank() }
        val type = one("import")?.lowercase()
        val address = when (type) {
            "emby" -> one("host")?.let { host ->
                val scheme = one("scheme")?.lowercase()?.takeIf { it == "http" || it == "https" }
                val port = one("port")?.toIntOrNull()?.takeIf { it in 1..65535 }
                val path = one("path")?.trim('/')?.takeIf { it.isNotEmpty() }
                (scheme?.let { "$it://" } ?: "") + host + (port?.let { ":$it" } ?: "") + (path?.let { "/$it" } ?: "")
            }
            "jellyfin" -> one("baseurl")
            else -> null
        }?.let(::cleanAddress) ?: return null
        return ServerDraft(listOf(address), one("name"), one("username"), one("password"))
    }
    return null
}


private fun query(q: String): List<Pair<String, String>> = q.substringBefore('#').split('&').mapNotNull { kv ->
    if (kv.isEmpty()) return@mapNotNull null
    val i = kv.indexOf('=')
    if (i < 0) percentDecode(kv) to "" else percentDecode(kv.substring(0, i)) to percentDecode(kv.substring(i + 1))
}

internal fun percentDecode(s: String): String {
    val out = ArrayList<Byte>(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        val hex = if (c == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
        if (hex != null) {
            out += hex.toByte()
            i += 3
        } else {
            s.substring(i, i + 1).encodeToByteArray().forEach { out += it }
            i++
        }
    }
    return out.toByteArray().decodeToString()
}

internal fun percentEncode(s: String): String = buildString {
    for (b in s.encodeToByteArray()) {
        val c = b.toInt() and 0xff
        if (c.toChar() in 'a'..'z' || c.toChar() in 'A'..'Z' || c.toChar() in '0'..'9' || c.toChar() in "-._~") append(c.toChar())
        else append('%').append(c.toString(16).uppercase().padStart(2, '0'))
    }
}




fun serverAddLink(addresses: List<String>, name: String?, user: String?): String {
    val parts = addresses.take(MAX_ADDRESSES).map { "url=" + percentEncode(it) } +
        listOfNotNull(
            name?.takeIf { it.isNotBlank() }?.let { "name=" + percentEncode(it) },
            user?.takeIf { it.isNotBlank() }?.let { "user=" + percentEncode(it) },
        )
    return SERVER_LINK_PREFIX + parts.joinToString("&")
}



private val URL_PATTERN = Regex("https?://[^\\s，。；、\"'<>()（）【】《》|]+", RegexOption.IGNORE_CASE)
private val HOST_PORT = Regex(
    "(?<![A-Za-z0-9._@/-])((?:(?:[A-Za-z0-9_-]+\\.)+[A-Za-z]{2,}|(?:\\d{1,3}\\.){3}\\d{1,3}|localhost):\\d{2,5}(?:/[A-Za-z0-9._~/-]*)?)",
)
private val BARE_HOST = Regex("^(?:(?:[A-Za-z0-9_-]+\\.)+[A-Za-z]{2,}|(?:\\d{1,3}\\.){3}\\d{1,3})(?:/[A-Za-z0-9._~/-]*)?$")


private val NOT_SERVERS = setOf("t.me", "telegram.me", "qm.qq.com", "qun.qq.com", "github.com", "discord.gg", "bmh.163.com")

private const val SEP = "[ \\t]*(?:[:=]|是)[ \\t]*|[ \\t]+"


private fun labelled(labels: String) = Regex("(?<![A-Za-z])(?:$labels)(?:[ \\t]*[:=][ \\t]*\\n?[ \\t]*|[ \\t]*是[ \\t]*|[ \\t]*\\n[ \\t]*|[ \\t]+)([^\\s，。；]+)", RegexOption.IGNORE_CASE)

private val USER = labelled("用户名|账户名|账号名|账号|帐号|账户|用户|username|user|account")
private val PASS = labelled("密码|口令|password|passwd|pwd|pass")
private val PORT = labelled("端口号|端口|port")
private val NAME = labelled("服务器名称|服务器名|名称|服名|备注")
private val ADDRESS_LABEL = labelled("服务器地址|地址|主线路|线路[ \\t]*[0-9一二三四五六七八九十]*|备用地址|服务器|url|host|address|server")

private fun cleanAddress(raw: String): String? {
    var a = raw.trim().trimEnd('.', ',', ';', ':', '!', '?', ']', '}')
    if (a.isEmpty()) return null

    val scheme = a.indexOf("://").let { if (it >= 0) a.substring(0, it + 3) else "" }
    var rest = a.substring(scheme.length)
    val host = rest.substringBefore('/')
    if ('@' in host) rest = host.substringAfterLast('@') + rest.substring(host.length)
    a = scheme + rest
    val name = rest.substringBefore('/').substringBefore(':').lowercase()
    if (name.isEmpty() || name in NOT_SERVERS) return null
    return a.trimEnd('/').takeIf { it.isNotEmpty() }
}

private fun userInfoName(url: String): String? {
    val host = url.substringAfter("://").substringBefore('/')
    if ('@' !in host) return null
    return percentDecode(host.substringBeforeLast('@').substringBefore(':')).takeIf { it.isNotEmpty() }
}

private fun readFreeText(text: String): ServerDraft? {

    var t = text.replace('：', ':').replace('＝', '=').replace('　', ' ').replace("\r", "")
    var user: String? = null
    var password: String? = null
    var name: String? = null


    fun take(pattern: Regex): String? {
        val m = pattern.find(t) ?: return null
        val v = m.groupValues[1]
        t = t.removeRange(m.range).let { it.substring(0, m.range.first) + "\n" + it.substring(m.range.first) }
        return v
    }
    password = take(PASS)
    user = take(USER)
    name = take(NAME)

    val found = ArrayList<Pair<Int, String>>()
    val taken = ArrayList<IntRange>()
    for (m in URL_PATTERN.findAll(t)) {
        if (user == null) user = userInfoName(m.value)
        cleanAddress(m.value)?.let { found += m.range.first to it }
        taken += m.range
    }
    for (m in HOST_PORT.findAll(t)) {
        if (taken.any { m.range.first in it }) continue
        cleanAddress(m.groupValues[1])?.let { found += m.range.first to it }
        taken += m.range
    }

    for (m in ADDRESS_LABEL.findAll(t)) {
        val g = m.groups[1] ?: continue
        val v = m.groupValues[1]
        val at = m.range.last - v.length + 1
        if (taken.any { at in it } || !BARE_HOST.matches(v)) continue
        cleanAddress(v)?.let { found += at to it }
    }
    if (found.isEmpty()) return null
    var addresses = found.sortedBy { it.first }.map { it.second }.distinct()

    val port = PORT.find(t)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..65535 }
    if (port != null) {
        addresses = addresses.map { a ->
            val after = a.substringAfter("://")
            val host = after.substringBefore('/')
            if (':' in host) a else a.removeSuffix(after) + host + ":" + port + after.removePrefix(host)
        }
    }
    return ServerDraft(addresses.take(MAX_ADDRESSES), name, user, password)
}


fun draftSummary(d: ServerDraft): String = "已识别：" + listOfNotNull(
    if (d.addresses.size > 1) "地址 ${d.addresses.size} 个" else "地址",
    d.user?.let { "用户名" },
    d.password?.let { "密码" },
).joinToString("、")

const val NO_SERVER_IN_TEXT = "没有找到服务器地址"
