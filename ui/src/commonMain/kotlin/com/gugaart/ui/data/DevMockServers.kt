package com.gugaart.ui.data

import com.gugugaga.app.AppGraph
import com.gugugaga.core.ActiveSelection
import com.gugugaga.core.ConnectOptions
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.StoredServer
import com.gugugaga.core.platformHttpClient
import com.gugugaga.core.signIn
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive











object DevMockServers {

    var urls: List<String> = emptyList()

    private val URL = Regex("""^https?://[^\s"\\]+$""")


    fun parseArg(raw: String?): List<String> = raw.orEmpty().split('+').map { it.trim() }.filter { URL.matches(it) }


    fun fromMockAccountJson(raw: String?): List<String> {
        if (raw.isNullOrEmpty()) return emptyList()
        val o = try {
            Json.parseToJsonElement(raw) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return emptyList()
        val list = (o["servers"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.trim() }.orEmpty()
        if (list.isEmpty()) return emptyList()
        val first = (o["server"] as? JsonPrimitive)?.content?.trim()
        return (listOfNotNull(first) + list).filter { URL.matches(it) }.distinct()
    }


    fun localId(url: String): String = "mock-" + (url.substringAfterLast(':').takeWhile { it.isDigit() }.ifEmpty { url.hashCode().toUInt().toString() })


    suspend fun seed(graph: AppGraph) {
        val list = urls
        if (list.isEmpty()) return
        val session = graph.session
        val opts = ConnectOptions(identity = session.identity, transport = graph.deps.transport ?: KtorTransport(platformHttpClient()))
        val have = session.store.listServers().map { it.id }.toSet()
        for (url in list) {
            val id = localId(url)
            if (id in have) continue
            try {
                val res = signIn(url, "demo", "demo", opts, null)
                session.store.saveServer(
                    StoredServer(
                        id = id,
                        name = "Mock ${id.removePrefix("mock-")}",
                        address = res.server.address,
                        accounts = listOf(res.account),
                        activeUserId = res.account.userId,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.log.add("warn", "开发用 Mock 服务器没存上：$url（${e::class.simpleName}）")
            }
        }
        if (session.store.getActive() == null) {
            val first = session.store.getServer(localId(list.first())) ?: return
            val acc = first.accounts.firstOrNull() ?: return
            session.store.setActive(ActiveSelection(first.id, acc.userId))
        }
    }
}
