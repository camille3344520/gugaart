package com.gugugaga.app.settings

import com.gugugaga.app.platform.LocalStore
import com.gugugaga.ds.theme.BackdropLook
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive






class SettingsStore(private val local: LocalStore) {
    private val _state = MutableStateFlow(loadSettings(local.get(SettingsKeys.SETTINGS)))
    val state: StateFlow<JsonObject> = _state.asStateFlow()
    val value: JsonObject get() = _state.value

    fun patch(section: String, vararg values: Pair<String, JsonElement>) = patch(section, JsonObject(linkedMapOf(*values)))

    fun patch(section: String, value: JsonObject) {
        val next = patchSettings(_state.value, section, value)
        _state.value = next
        persist(next)
    }






    fun reset() {
        val next = JsonObject(
            LinkedHashMap(_state.value).also {
                it.putAll(DEFAULT_SETTINGS)
                it.remove("update")
            },
        )
        _state.value = next
        persist(next)
    }

    private fun persist(s: JsonObject) = local.set(SettingsKeys.SETTINGS, s.toString())
}


class UiSettings(val ui: JsonObject) {
    val theme: ThemePref get() = ThemePref.of(ui["theme"].asString())
    val perf: PerfPref get() = PerfPref.of(ui["perf"].asString())






    val backdropLook: BackdropLook get() = BackdropLook.Wash
    val glassStrength: Double get() = clampGlassStrength(ui["glass"])
    val interfacePrefs: InterfacePrefs get() = interfacePrefs(ui)
}

val JsonObject.uiSettings: UiSettings get() = UiSettings((this["ui"] as? JsonObject) ?: JsonObject(emptyMap()))

fun jsonString(v: String): JsonElement = JsonPrimitive(v)
