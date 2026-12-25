package com.gugaart.ui.danmaku

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.gugugaga.app.settings.SecretKeys
import com.gugugaga.core.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put














data class DanmakuServer(val slot: Int, val url: String)


const val MAX_DANMAKU_SERVERS = 8


const val DANMAKU_SLOTS = 16


fun parseDanmakuServers(raw: String?): List<DanmakuServer>? {
    if (raw.isNullOrBlank()) return null
    val arr = try {
        (Json.parseToJsonElement(raw) as? JsonObject)?.get("servers") as? JsonArray
    } catch (_: Exception) {
        null
    } ?: return null
    return arr.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val slot = (o["slot"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
        val url = (o["url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (slot !in 0 until DANMAKU_SLOTS || url.isEmpty()) null else DanmakuServer(slot, url)
    }.distinctBy { it.slot }.distinctBy { it.url }
}

fun danmakuServersJson(list: List<DanmakuServer>): String = buildJsonObject {
    put("servers", buildJsonArray { list.forEach { s -> add(buildJsonObject { put("slot", s.slot); put("url", s.url) }) } })
}.toString()


fun nextDanmakuSlot(taken: Collection<DanmakuServer>): Int = (0 until DANMAKU_SLOTS).first { s -> taken.none { it.slot == s } }




fun arrangeDanmakuServers(urls: List<String>, old: List<DanmakuServer>): List<DanmakuServer> {
    val out = ArrayList<DanmakuServer>()
    for (u in urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_DANMAKU_SERVERS)) {
        val keep = old.firstOrNull { it.url == u && out.none { o -> o.slot == it.slot } }
        out += keep ?: DanmakuServer(nextDanmakuSlot(out + old.filter { o -> urls.any { it.trim() == o.url } }), u)
    }
    return out
}





fun reconcileDanmakuServers(stored: List<DanmakuServer>?, primary: String): List<DanmakuServer> {
    val list = stored.orEmpty()
    return when {
        list.isEmpty() -> if (primary.isEmpty()) emptyList() else listOf(DanmakuServer(0, primary))
        list.first().url == primary -> list
        primary.isEmpty() -> list.drop(1)
        else -> arrangeDanmakuServers(listOf(primary) + list.drop(1).map { it.url }, list.drop(1))
    }
}


object DanmakuServers {
    const val KEY = "gugaart.danmaku.servers.v1"

    private var store: KeyValueStore? = null
    private var defaultPrimary: String? = null
    private var fromShell = false
    private val _state = MutableStateFlow<List<DanmakuServer>?>(null)


    val state: StateFlow<List<DanmakuServer>?> = _state.asStateFlow()


    fun install(real: KeyValueStore, debugDefault: String?) {
        store = real
        defaultPrimary = debugDefault
        fromShell = true
        _state.value = null
    }


    fun bind(fallback: KeyValueStore, debugDefault: String?) {
        if (fromShell || store === fallback) return
        store = fallback
        defaultPrimary = debugDefault
        _state.value = null
    }


    fun uninstall() {
        store = null
        defaultPrimary = null
        fromShell = false
        _state.value = null
    }


    suspend fun load(): List<DanmakuServer> {
        val s = store ?: return emptyList()

        val primary = (s.get(SecretKeys.DANMAKU_API_URL) ?: defaultPrimary ?: "").trim()
        val list = reconcileDanmakuServers(parseDanmakuServers(s.get(KEY)), primary)
        _state.value = list
        return list
    }


    suspend fun current(): List<DanmakuServer> = _state.value ?: load()


    suspend fun save(urls: List<String>) {
        val s = store ?: return
        val list = arrangeDanmakuServers(urls, current())
        s.set(KEY, danmakuServersJson(list))
        s.set(SecretKeys.DANMAKU_API_URL, list.firstOrNull()?.url.orEmpty())
        _state.value = list
    }


    internal suspend fun primaryChanged() {
        if (store != null) load()
    }
}





class RelaySecureStore(private val real: KeyValueStore) : KeyValueStore {
    override suspend fun get(key: String): String? {
        if (key == SecretKeys.DANMAKU_API_URL) DanmakuRelay.activeBase()?.let { return it }
        return real.get(key)
    }

    override suspend fun set(key: String, value: String) {
        real.set(key, value)
        if (key == SecretKeys.DANMAKU_API_URL) DanmakuServers.primaryChanged()
    }

    override suspend fun remove(key: String) {
        real.remove(key)
        if (key == SecretKeys.DANMAKU_API_URL) DanmakuServers.primaryChanged()
    }
}

@androidx.compose.runtime.Composable
fun rememberDanmakuConfigured(): Boolean {
    val g = com.gugugaga.app.ui.LocalGraph.current
    val dmServers by DanmakuServers.state.collectAsState()
    val secrets by g.secrets.state.collectAsState()
    androidx.compose.runtime.LaunchedEffect(g) {
        g.secrets.load()
        DanmakuServers.bind(g.deps.secure, g.deps.debug.defaultSecrets?.danmakuApiUrl)
        DanmakuServers.load()
    }
    return when {
        dmServers != null -> dmServers!!.isNotEmpty()
        secrets != null -> secrets!!.danmakuApiUrl.isNotBlank()
        else -> true
    }
}
