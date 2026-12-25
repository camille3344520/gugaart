package com.gugugaga.danmaku.match

import com.gugugaga.core.jsNumberToString
import com.gugugaga.danmaku.jsTrim
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive






internal fun JsonElement?.isNullish(): Boolean = this == null || this is JsonNull

internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject
internal fun JsonElement?.arr(): JsonArray? = this as? JsonArray

internal fun JsonObject.field(k: String): JsonElement? = this[k]


internal fun JsonElement?.strOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content


internal fun JsonElement?.jsNumber(): Double = when {
    this == null -> Double.NaN
    this is JsonNull -> 0.0
    this is JsonPrimitive -> when {
        isString -> {
            val t = jsTrim(content)
            if (t.isEmpty()) 0.0 else t.toDoubleOrNull()?.takeIf { !t.endsWith("d", true) && !t.endsWith("f", true) } ?: Double.NaN
        }
        content == "true" -> 1.0
        content == "false" -> 0.0
        else -> content.toDoubleOrNull() ?: Double.NaN
    }
    else -> Double.NaN
}


internal fun JsonElement?.jsString(): String = when {
    this == null -> "undefined"
    this is JsonNull -> "null"
    this is JsonPrimitive -> if (isString) content else content.toDoubleOrNull()?.let(::jsNumberToString) ?: content
    this is JsonArray -> joinToString(",") { if (it is JsonNull) "" else it.jsString() }
    else -> "[object Object]"
}


internal fun JsonElement?.stringOr(default: String): String = if (isNullish()) default else jsString()


internal fun JsonElement?.asLongId(): Long = jsNumber().let { if (it.isFinite()) it.toLong() else 0L }


internal fun JsonElement?.asIntOr0(): Int = (if (isNullish()) 0.0 else jsNumber()).let { if (it.isFinite()) it.toInt() else 0 }

internal fun JsonElement?.listOrEmpty(): List<JsonElement> = (this as? JsonArray) ?: emptyList()
