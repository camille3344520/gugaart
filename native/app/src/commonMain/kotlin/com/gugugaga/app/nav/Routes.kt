package com.gugugaga.app.nav

import com.gugugaga.core.decodeURIComponentLenient
import com.gugugaga.core.encodeURIComponent










sealed interface Route {

    val path: String

    data class Login(val switch: Boolean = false, val server: String? = null, val user: String? = null) : Route {
        override val path: String get() = Paths.login(switch, server, user)
    }

    data object Home : Route {
        override val path: String get() = Paths.home()
    }

    data object Discover : Route {
        override val path: String get() = Paths.discover()
    }

    data class Search(val q: String? = null) : Route {
        override val path: String get() = Paths.search(q)
    }

    data class Settings(val section: String? = null) : Route {
        override val path: String get() = Paths.settings(section)
    }

    data class History(val tab: String? = null) : Route {
        override val path: String get() = if (tab.isNullOrEmpty()) Paths.history() else "${Paths.history()}?tab=${encodeURIComponent(tab)}"
    }

    data object Servers : Route {
        override val path: String get() = Paths.servers()
    }


    data class Library(val id: String, val query: String? = null) : Route {
        override val path: String get() = Paths.library(id, query)
    }


    data class Browse(val kind: BrowseKind, val value: String? = null, val query: String? = null) : Route {
        override val path: String get() = Paths.browse(kind, value, query)
    }

    data class Item(val id: String) : Route {
        override val path: String get() = Paths.item(id)
    }

    data class Play(val id: String, val mediaSourceId: String? = null, val startMs: Long? = null, val audio: Int? = null, val subtitle: Int? = null) : Route {
        override val path: String get() = Paths.play(id, mediaSourceId, startMs, audio, subtitle)
    }


    data class NotFound(override val path: String) : Route
}

enum class BrowseKind(val id: String) {
    Favorites("favorites"), Genre("genre"), Studio("studio"), Person("person"), Year("year"), Tag("tag");

    companion object {
        fun of(id: String): BrowseKind? = entries.firstOrNull { it.id == id }
    }
}


object Paths {
    fun login(switch: Boolean = false, server: String? = null, user: String? = null): String {
        val q = ArrayList<String>()
        if (switch) q += "switch=1"
        if (!server.isNullOrEmpty()) q += "server=${formEncode(server)}"
        if (!user.isNullOrEmpty()) q += "user=${formEncode(user)}"
        return "/login" + if (q.isEmpty()) "" else "?" + q.joinToString("&")
    }

    fun home() = "/"
    fun discover() = "/discover"
    fun search(q: String? = null) = if (!q.isNullOrEmpty()) "/search?q=${encodeURIComponent(q)}" else "/search"
    fun history() = "/history"
    fun servers() = "/servers"
    fun settings(section: String? = null) = if (!section.isNullOrEmpty()) "/settings/$section" else "/settings"
    fun library(parentId: String, query: String? = null) = "/library/$parentId" + if (!query.isNullOrEmpty()) "?$query" else ""
    fun browse(kind: BrowseKind, value: String? = null, query: String? = null) =
        "/browse/${kind.id}" + (if (!value.isNullOrEmpty()) "/${encodeURIComponent(value)}" else "") + if (!query.isNullOrEmpty()) "?$query" else ""
    fun item(id: String) = "/item/$id"
    fun play(id: String, mediaSourceId: String? = null, startMs: Long? = null, audio: Int? = null, subtitle: Int? = null): String {
        val q = ArrayList<String>()
        if (!mediaSourceId.isNullOrEmpty()) q += "ms=${formEncode(mediaSourceId)}"
        if (startMs != null) q += "t=$startMs"
        if (audio != null) q += "a=$audio"
        if (subtitle != null) q += "s=$subtitle"
        return "/play/$id" + if (q.isEmpty()) "" else "?" + q.joinToString("&")
    }






    fun itemTarget(id: String, type: String?): String =
        if (type == "CollectionFolder" || type == "UserView" || type == "Folder") library(id) else item(id)
}


private fun formEncode(s: String): String {
    val sb = StringBuilder()
    for (c in encodeURIComponent(s)) {
        when (c) {
            '!' -> sb.append("%21")
            '~' -> sb.append("%7E")
            '*' -> sb.append("%2A")
            '\'' -> sb.append("%27")
            '(' -> sb.append("%28")
            ')' -> sb.append("%29")
            else -> sb.append(c)
        }
    }
    return sb.toString().replace("%20", "+")
}

private fun formDecode(s: String): String = decodeURIComponentLenient(s.replace('+', ' '))


fun parseQuery(query: String?): Map<String, String> {
    if (query.isNullOrEmpty()) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (pair in query.split('&')) {
        if (pair.isEmpty()) continue
        val i = pair.indexOf('=')
        val k = formDecode(if (i < 0) pair else pair.substring(0, i))
        val v = if (i < 0) "" else formDecode(pair.substring(i + 1))
        if (k !in out) out[k] = v
    }
    return out
}


fun splitPath(raw: String): Pair<String, String?> {
    var p = raw.trim().removePrefix("#")
    val hash = p.indexOf('#')
    if (hash >= 0) p = p.substring(0, hash)
    val q = p.indexOf('?')
    var path = if (q >= 0) p.substring(0, q) else p
    val query = if (q >= 0) p.substring(q + 1) else null
    if (!path.startsWith("/")) path = "/$path"
    if (path.length > 1) path = path.trimEnd('/').ifEmpty { "/" }
    return path to query
}


fun parseRoute(raw: String): Route {
    val (path, query) = splitPath(raw)
    val q = parseQuery(query)
    val seg = path.split('/').filter { it.isNotEmpty() }
    val none = Route.NotFound(path + if (query != null) "?$query" else "")
    if (seg.isEmpty()) return Route.Home
    return when (seg[0]) {
        "login" -> if (seg.size == 1) Route.Login(q["switch"] == "1", q["server"]?.takeIf { it.isNotEmpty() }, q["user"]?.takeIf { it.isNotEmpty() }) else none
        "discover" -> if (seg.size == 1) Route.Discover else none
        "search" -> if (seg.size == 1) Route.Search(q["q"]?.takeIf { it.isNotEmpty() }) else none
        "settings" -> when (seg.size) {
            1 -> Route.Settings()
            2 -> Route.Settings(formDecode(seg[1]))
            else -> none
        }
        "history" -> if (seg.size == 1) Route.History(q["tab"]?.takeIf { it.isNotEmpty() }) else none
        "servers" -> if (seg.size == 1) Route.Servers else none
        "library" -> if (seg.size == 2) Route.Library(decodeURIComponentLenient(seg[1]), query?.takeIf { it.isNotEmpty() }) else none
        "browse" -> {
            val kind = seg.getOrNull(1)?.let { BrowseKind.of(it) }
            when {
                kind == null -> none
                seg.size == 2 -> Route.Browse(kind, null, query?.takeIf { it.isNotEmpty() })
                seg.size == 3 -> Route.Browse(kind, decodeURIComponentLenient(seg[2]), query?.takeIf { it.isNotEmpty() })
                else -> none
            }
        }
        "item" -> if (seg.size == 2) Route.Item(decodeURIComponentLenient(seg[1])) else none
        "play" -> if (seg.size == 2) {

            Route.Play(decodeURIComponentLenient(seg[1]), q["ms"]?.takeIf { it.isNotEmpty() }, q["t"]?.toDoubleOrNull()?.let { kotlin.math.floor(it + 0.5).toLong() }, q["a"]?.toIntOrNull(), q["s"]?.let { if (it == "off") -1 else it.toIntOrNull() })
        } else none
        else -> none
    }
}
