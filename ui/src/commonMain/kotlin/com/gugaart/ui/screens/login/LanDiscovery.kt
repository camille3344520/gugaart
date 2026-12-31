package com.gugaart.ui.screens.login

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject


const val EMBY_DISCOVERY_PORT = 7359
const val EMBY_DISCOVERY_QUERY = "who is EmbyServer?"


const val JELLYFIN_DISCOVERY_QUERY = "Who is JellyfinServer?"


@Immutable
data class DiscoveredServer(
    val id: String,
    val name: String,
    val address: String,
    val version: String = "",
)

interface LanDiscovery {
    fun discover(timeoutMs: Long = 1600L): Flow<DiscoveredServer>
}

expect fun platformLanDiscovery(): LanDiscovery?


object LanDiscoveryOverride {
    var current: LanDiscovery? = null

    var disablePlatformDefault: Boolean = false
}

internal fun resolveLanDiscovery(explicit: LanDiscovery?): LanDiscovery? =
    explicit ?: LanDiscoveryOverride.current ?: if (LanDiscoveryOverride.disablePlatformDefault) null else platformLanDiscovery()


fun parseDiscoveryPacket(raw: String): DiscoveredServer? {
    val obj = try {
        Json.parseToJsonElement(raw.trim()).jsonObject
    } catch (_: Exception) {
        return null
    }
    return parseDiscoveryJson(obj)
}

private fun parseDiscoveryJson(obj: JsonObject): DiscoveredServer? {
    val lower = HashMap<String, String>(obj.size)
    for ((k, v) in obj) {
        val p = v as? JsonPrimitive ?: continue
        if (p.isString) lower[k.lowercase()] = p.content.trim()
    }
    val rawAddr = lower["address"]?.takeIf { it.isNotEmpty() }
        ?: lower["endpointaddress"]?.takeIf { it.isNotEmpty() }?.let { ep ->
            if (ep.contains("://")) ep else "http://$ep"
        }
        ?: return null
    val id = lower["id"]?.takeIf { it.isNotEmpty() } ?: rawAddr
    val name = lower["name"]?.takeIf { it.isNotEmpty() } ?: "Emby 服务器"
    val version = lower["version"]?.takeIf { it.isNotEmpty() }?.let(::shortVersion).orEmpty()
    return DiscoveredServer(id = id, name = name, address = rawAddr, version = version)
}


fun discoverySubtitle(s: DiscoveredServer): String = listOfNotNull(
    s.version.takeIf { it.isNotBlank() }?.let { "Emby ${shortVersion(it)}" },
    s.address,
).joinToString(" · ")
