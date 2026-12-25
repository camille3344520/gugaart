package com.gugaart.ui.data

import com.gugugaga.app.player.SubtitleStyle
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlin.math.abs
import kotlin.math.roundToInt








enum class SubOutline(val id: String, val label: String, val factor: Double) {
    None("none", "无", 0.0), Thin("thin", "细", 0.5), Normal("normal", "标准", 1.0), Thick("thick", "粗", 2.0);

    companion object {
        fun of(id: String?): SubOutline = entries.firstOrNull { it.id == id } ?: Normal
    }
}


enum class SubPosition(val id: String, val label: String, val marginY: Double?) {
    Bottom("bottom", "贴底", 0.02), Default("default", "默认", null), Raised("raised", "抬高", 0.08), High("high", "更高", 0.15);

    companion object {
        fun of(id: String?): SubPosition = entries.firstOrNull { it.id == id } ?: Default
    }
}


const val SUB_SCALE_MIN = 0.5
const val SUB_SCALE_MAX = 2.0
const val SUB_SCALE_STEP = 0.1


fun subScaleStep(v: Double, dir: Int): Double = (((v + dir * SUB_SCALE_STEP) * 100).roundToInt() / 100.0).coerceIn(SUB_SCALE_MIN, SUB_SCALE_MAX)


val SUB_SCALES: List<Double> = (0..((SUB_SCALE_MAX - SUB_SCALE_MIN) / SUB_SCALE_STEP).roundToInt()).map { ((SUB_SCALE_MIN + it * SUB_SCALE_STEP) * 100).roundToInt() / 100.0 }


const val IMPORTED_PREFIX = "imported:"

data class SubStylePrefs(

    val scale: Double = 1.0,
    val bold: Boolean = false,

    val font: String = StyleFont.System.id,
    val outline: SubOutline = SubOutline.Normal,
    val shadow: Boolean = false,
    val position: SubPosition = SubPosition.Default,

    val overrideAss: Boolean = false,

    val hdrDim: Int = SUB_HDR_DEFAULT,
) {
    val isDefault: Boolean get() = this == SubStylePrefs()


    val styleFont: StyleFont? get() = StyleFont.of(font)


    val importedId: String? get() = font.takeIf { it.startsWith(IMPORTED_PREFIX) }?.removePrefix(IMPORTED_PREFIX)

    fun encode(): JsonObject = buildJsonObject {
        put("scale", scale)
        put("bold", bold)
        put("font", font)
        put("outline", outline.id)
        put("shadow", shadow)
        put("position", position.id)
        put("overrideAss", overrideAss)
        put("hdrDim", hdrDim)
    }





    fun toEngine(font: ResolvedFont?, hdr: Boolean = false): SubtitleStyle = SubtitleStyle(
        scale = scale,
        bold = bold,
        fontFamily = font?.family,
        fontFile = font?.file,
        fontsDir = font?.dir,
        outline = outline.factor,
        shadow = shadow,
        marginY = position.marginY,
        overrideAss = overrideAss,
        brightness = if (hdr) hdrDim / 100.0 else 1.0,
    )

    companion object {
        fun parse(o: JsonObject?): SubStylePrefs {
            if (o == null) return SubStylePrefs()
            fun bool(k: String, d: Boolean) = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: d
            fun str(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val scale = (o["scale"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
            val font = str("font")?.takeIf { StyleFont.of(it) != null || (it.startsWith(IMPORTED_PREFIX) && it.length > IMPORTED_PREFIX.length) }
            return SubStylePrefs(
                scale = scale?.let { (it * 100).roundToInt() / 100.0 }?.coerceIn(SUB_SCALE_MIN, SUB_SCALE_MAX) ?: 1.0,
                bold = bool("bold", false),
                font = font ?: StyleFont.System.id,
                outline = SubOutline.of(str("outline")),
                shadow = bool("shadow", false),
                position = SubPosition.of(str("position")),
                overrideAss = bool("overrideAss", false),
                hdrDim = (o["hdrDim"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in SUB_HDR_LEVELS } ?: SUB_HDR_DEFAULT,
            )
        }
    }
}


val SUB_HDR_LEVELS: List<Int> = listOf(100, 85, 70, 55)
const val SUB_HDR_DEFAULT = 85


fun subHdrText(v: Int): String = if (v >= 100) "关" else "$v%"


data class ResolvedFont(val family: String, val file: String, val dir: String)


fun subScaleText(v: Double): String = "${(v * 100).roundToInt()}%"


fun sameScale(a: Double, b: Double): Boolean = abs(a - b) < 0.001
