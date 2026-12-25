package com.gugugaga.app.player

import com.gugugaga.app.platform.LocalStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

enum class HeatSize(val id: String) { Sm("sm"), Md("md"), Lg("lg") }





data class PlayerPrefsData(
    val volume: Double = 1.0,
    val muted: Boolean = false,
    val aspect: AspectMode = AspectMode.Contain,

    val heatmap: Boolean = true,

    val heatPeaks: Boolean = true,
    val heatSize: HeatSize = HeatSize.Md,
) {
    fun toJson(): String = buildJsonObject {
        put("volume", volume)
        put("muted", muted)
        put("aspect", aspect.id)
        put("heatmap", heatmap)
        put("heatPeaks", heatPeaks)
        put("heatSize", heatSize.id)
    }.toString()

    companion object {
        val DEFAULT = PlayerPrefsData()


        fun parse(raw: String?): PlayerPrefsData {
            if (raw.isNullOrEmpty()) return DEFAULT
            val j = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonObject ?: return DEFAULT
            fun prim(k: String) = j[k] as? JsonPrimitive
            val vol = prim("volume")?.takeIf { !it.isString }?.doubleOrNull
            return PlayerPrefsData(
                volume = if (vol != null && vol >= 0 && vol <= 1) vol else DEFAULT.volume,
                muted = truthy(j["muted"]),
                aspect = prim("aspect")?.takeIf { it.isString }?.content?.let { a -> AspectMode.entries.firstOrNull { it.id == a } } ?: DEFAULT.aspect,
                heatmap = prim("heatmap")?.takeIf { !it.isString }?.booleanOrNull ?: DEFAULT.heatmap,
                heatPeaks = prim("heatPeaks")?.takeIf { !it.isString }?.booleanOrNull ?: DEFAULT.heatPeaks,
                heatSize = prim("heatSize")?.takeIf { it.isString }?.content?.let { s -> HeatSize.entries.firstOrNull { it.id == s } } ?: DEFAULT.heatSize,
            )
        }


        private fun truthy(v: kotlinx.serialization.json.JsonElement?): Boolean {
            val p = v as? JsonPrimitive ?: return v != null && v !is kotlinx.serialization.json.JsonNull
            if (p is kotlinx.serialization.json.JsonNull) return false
            if (p.isString) return p.content.isNotEmpty()
            p.booleanOrNull?.let { return it }
            p.doubleOrNull?.let { return it != 0.0 && !it.isNaN() }
            return false
        }
    }
}


class PlayerPrefsStore(private val local: LocalStore?) {
    private val _state = MutableStateFlow(runCatching { PlayerPrefsData.parse(local?.get(KEY)) }.getOrDefault(PlayerPrefsData.DEFAULT))
    val state: StateFlow<PlayerPrefsData> = _state.asStateFlow()
    val value: PlayerPrefsData get() = _state.value

    fun set(patch: (PlayerPrefsData) -> PlayerPrefsData) {
        val next = patch(_state.value)
        _state.value = next
        runCatching { local?.set(KEY, next.toJson()) }
    }

    companion object {

        const val KEY = "gugu.player.prefs.v1"
    }
}
