package com.gugaart.ui.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs












object DanmakuDefaults {

    const val AREA = 0.1
    const val FONT_SCALE = 1.5


    const val TV_OPACITY = 1.0
    const val TV_STYLE = "outline"


    const val UPSTREAM_AREA = 0.6
    const val UPSTREAM_FONT_SCALE = 1.0
    const val UPSTREAM_OPACITY = 0.85
    const val UPSTREAM_STYLE = "shadow"

    private fun untouched(v: JsonElement?, upstream: Double): Boolean {
        if (v == null) return true
        val d = (v as? JsonPrimitive)?.doubleOrNull ?: return false
        return abs(d - upstream) < 1e-9
    }

    private fun untouched(v: JsonElement?, upstream: String): Boolean {
        if (v == null) return true
        val p = v as? JsonPrimitive ?: return false
        return p.isString && p.content == upstream
    }





    fun seed(stored: JsonObject?, tv: Boolean = false): JsonObject? {
        val cur = stored ?: JsonObject(emptyMap())
        val next = cur.toMutableMap()
        if (untouched(cur["area"], UPSTREAM_AREA)) next["area"] = JsonPrimitive(AREA)
        if (untouched(cur["fontScale"], UPSTREAM_FONT_SCALE)) next["fontScale"] = JsonPrimitive(FONT_SCALE)
        if (tv) {
            if (untouched(cur["opacity"], UPSTREAM_OPACITY)) next["opacity"] = JsonPrimitive(TV_OPACITY)
            if (untouched(cur["style"], UPSTREAM_STYLE)) next["style"] = JsonPrimitive(TV_STYLE)
        }
        return if (next == cur) null else JsonObject(next)
    }
}
