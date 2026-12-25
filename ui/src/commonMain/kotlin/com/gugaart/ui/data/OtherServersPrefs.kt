package com.gugaart.ui.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.ui.LocalGraph
import com.gugaart.ui.servers.ServerEntry
import com.gugaart.ui.servers.ServerSwitcher
import com.gugaart.ui.servers.rememberServerSwitcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put










data class OtherServersPrefs(
    val enabled: Boolean = true,
    val servers: Set<String>? = null,
) {

    fun withIncluded(serverId: String, on: Boolean, savedIds: List<String>): OtherServersPrefs {
        val cur = servers
        val next = when {
            cur == null && on -> null
            cur == null -> savedIds.toSet() - serverId
            on -> cur + serverId
            else -> cur - serverId
        }
        return copy(servers = next)
    }

    companion object {
        fun parse(raw: String?): OtherServersPrefs {
            val o = GugaPrefs.parseObject(raw) ?: return OtherServersPrefs()
            return OtherServersPrefs(
                enabled = (o["enabled"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: true,
                servers = (o["servers"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                    ?.toSet(),
            )
        }
    }


    fun encode(previous: String? = null): String = buildJsonObject {
        GugaPrefs.parseObject(previous)?.forEach { (k, v) -> if (k != "servers") put(k, v) }
        put("enabled", enabled)
        servers?.let { set -> put("servers", buildJsonArray { set.forEach { add(JsonPrimitive(it)) } }) }
    }.toString()
}






fun filterOtherServers(saved: List<ServerEntry>, currentServerId: String?, prefs: OtherServersPrefs): List<ServerEntry> {
    if (!prefs.enabled) return emptyList()
    return saved
        .filter { it.serverId != currentServerId }
        .filter { prefs.servers == null || it.serverId in prefs.servers }
        .distinctBy { it.serverId }
}


interface OtherServersPrefsStore {
    val prefs: StateFlow<OtherServersPrefs>
    fun setEnabled(on: Boolean)
    fun setIncluded(serverId: String, on: Boolean)
}





class OtherServersSettings(
    private val local: LocalStore,
    private val savedIds: () -> List<String> = { emptyList() },
) : OtherServersPrefsStore {
    private val _prefs = MutableStateFlow(OtherServersPrefs.parse(local.get(KEY)))
    override val prefs: StateFlow<OtherServersPrefs> = _prefs.asStateFlow()

    override fun setEnabled(on: Boolean) = update { it.copy(enabled = on) }

    override fun setIncluded(serverId: String, on: Boolean) = update { it.withIncluded(serverId, on, savedIds()) }

    private fun update(change: (OtherServersPrefs) -> OtherServersPrefs) {
        val next = change(_prefs.value)
        local.set(KEY, next.encode(local.get(KEY)))
        _prefs.value = next
    }

    companion object {
        const val KEY = "gugaart.otherServers.v1"
    }
}


class FakeOtherServersSettings(
    initial: OtherServersPrefs = OtherServersPrefs(),
    private val savedIds: () -> List<String> = { emptyList() },
) : OtherServersPrefsStore {
    private val _prefs = MutableStateFlow(initial)
    override val prefs: StateFlow<OtherServersPrefs> = _prefs.asStateFlow()

    override fun setEnabled(on: Boolean) {
        _prefs.value = _prefs.value.copy(enabled = on)
    }

    override fun setIncluded(serverId: String, on: Boolean) {
        _prefs.value = _prefs.value.withIncluded(serverId, on, savedIds())
    }
}


@Composable
fun rememberOtherServersPrefs(switcher: ServerSwitcher = rememberServerSwitcher()): OtherServersPrefsStore {
    val graph = LocalGraph.current
    return remember(graph, switcher) {
        OtherServersSettings(graph.deps.local) { switcher.entries.value.map { it.serverId }.distinct() }
    }
}