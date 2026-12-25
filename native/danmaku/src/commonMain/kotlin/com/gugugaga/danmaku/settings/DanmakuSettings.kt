package com.gugugaga.danmaku.settings

import com.gugugaga.danmaku.render.Tier
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.floor










data class DanmakuModes(val scroll: Boolean = true, val top: Boolean = true, val bottom: Boolean = true)


enum class PerfTier(val id: String) {
    Auto("auto"), Low("low"), Mid("mid"), High("high");


    fun fixedTier(): Tier? = when (this) { Auto -> null; Low -> Tier.Low; Mid -> Tier.Mid; High -> Tier.High }

    companion object {
        fun fromId(id: String?): PerfTier? = entries.firstOrNull { it.id == id }
    }
}








enum class DanmakuFont(val id: String, val label: String) {

    System("system", "系统字体"),
    NotoSansSC("notoSansSC", "思源黑体"),
    LxgwWenKai("lxgwWenKai", "霞鹜文楷"),
    SmileySans("smileySans", "得意黑"),
    ;

    companion object {
        fun fromId(id: String?): DanmakuFont? = entries.firstOrNull { it.id == id }
    }
}


enum class DanmakuWeight(val id: String, val label: String) {
    Regular("regular", "常规"), Medium("medium", "中等"), Bold("bold", "粗体");

    companion object {
        fun fromId(id: String?): DanmakuWeight? = entries.firstOrNull { it.id == id }
    }
}








enum class DanmakuEffect(val id: String, val label: String) {
    Shadow("shadow", "阴影"),
    Outline("outline", "描边"),
    OutlineShadow("outlineShadow", "描边 + 阴影"),
    Plain("plain", "无"),
    ;

    val hasOutline: Boolean get() = this == Outline || this == OutlineShadow
    val hasShadow: Boolean get() = this == Shadow || this == OutlineShadow

    companion object {
        fun fromId(id: String?): DanmakuEffect? = entries.firstOrNull { it.id == id }
    }
}


data class DanmakuSettings(
    val enabled: Boolean = true,

    val opacity: Double = 0.85,

    val fontScale: Double = 1.0,

    val speed: Double = 1.0,

    val area: Double = 0.6,

    val maxOnScreen: Int = 0,
    val modes: DanmakuModes = DanmakuModes(),

    val blockWords: List<String> = emptyList(),

    val offsetMs: Double = 0.0,
    val perfTier: PerfTier = PerfTier.Auto,

    val fpsCap: Int = 0,

    val font: DanmakuFont = DanmakuFont.NotoSansSC,
    val weight: DanmakuWeight = DanmakuWeight.Medium,
    val effect: DanmakuEffect = DanmakuEffect.Shadow,

    val outlineWidthDp: Double = 1.0,

    val shadowStrength: Double = 0.6,
) {

    fun toJson(): JsonObject = buildJsonObject {
        put("enabled", enabled)
        put("opacity", opacity)
        put("fontScale", fontScale)
        put("speed", speed)
        put("area", area)
        put("maxOnScreen", maxOnScreen)
        put("modes", buildJsonObject { put("scroll", modes.scroll); put("top", modes.top); put("bottom", modes.bottom) })
        put("blockWords", buildJsonArray { blockWords.forEach { add(JsonPrimitive(it)) } })
        put("offsetMs", offsetMs)
        put("perfTier", perfTier.id)
        if (fpsCap <= 0) put("fpsCap", "auto") else put("fpsCap", fpsCap)
        put("font", font.id)
        put("weight", weight.id)
        put("style", effect.id)
        put("outlineWidth", outlineWidthDp)
        put("shadowStrength", shadowStrength)
    }


    fun sanitized(): DanmakuSettings = copy(
        opacity = clampOr(opacity, 0.0, 1.0, 0.85),
        fontScale = clampOr(fontScale, 0.4, 3.0, 1.0),
        speed = clampOr(speed, 0.25, 4.0, 1.0),

        area = clampOr(area, 0.05, 1.0, 0.6),
        maxOnScreen = if (maxOnScreen < 0) 0 else maxOnScreen,
        offsetMs = if (offsetMs.isFinite()) offsetMs else 0.0,
        outlineWidthDp = clampOr(outlineWidthDp, 0.5, 3.0, 1.0),
        shadowStrength = clampOr(shadowStrength, 0.0, 1.0, 0.6),
    )


    val lookKey: String get() = "${font.id}/${weight.id}/${effect.id}/${outlineWidthDp}/${shadowStrength}"
}

private fun clampOr(v: Double, lo: Double, hi: Double, fallback: Double): Double = if (v.isFinite()) (if (v < lo) lo else if (v > hi) hi else v) else fallback


val DEFAULT_DANMAKU_SETTINGS = DanmakuSettings()


data class DanmakuPrefs(

    val autoMatch: Boolean = true,

    val sourcePriority: List<String> = listOf("bilibili", "tencent", "iqiyi", "youku", "mgtv"),
    val render: DanmakuSettings = DEFAULT_DANMAKU_SETTINGS,
)


enum class HeatSize(val id: String) { Small("sm"), Medium("md"), Large("lg") }

data class HeatPrefs(

    val heatmap: Boolean = true,

    val heatPeaks: Boolean = true,

    val heatSize: HeatSize = HeatSize.Medium,
)

private fun JsonElement?.boolOrNull(): Boolean? = (this as? JsonPrimitive)?.takeIf { !it.isString && it !is JsonNull && (it.content == "true" || it.content == "false") }?.content?.toBooleanStrict()
private fun JsonElement?.numberOrNull(): Double? = (this as? JsonPrimitive)?.takeIf { !it.isString && it !is JsonNull && it.content != "true" && it.content != "false" }?.content?.toDoubleOrNull()?.takeIf { it.isFinite() }
private fun JsonElement?.stringOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content






fun parseDanmakuSettings(render: JsonElement?): DanmakuSettings {
    val o = render as? JsonObject ?: return DEFAULT_DANMAKU_SETTINGS
    val d = DEFAULT_DANMAKU_SETTINGS
    val modes = o["modes"] as? JsonObject
    val fps = o["fpsCap"]
    return DanmakuSettings(
        enabled = o["enabled"].boolOrNull() ?: d.enabled,
        opacity = o["opacity"].numberOrNull() ?: d.opacity,
        fontScale = o["fontScale"].numberOrNull() ?: d.fontScale,
        speed = o["speed"].numberOrNull() ?: d.speed,
        area = o["area"].numberOrNull() ?: d.area,
        maxOnScreen = o["maxOnScreen"].numberOrNull()?.let { floor(it + 0.5).toInt() } ?: d.maxOnScreen,
        modes = DanmakuModes(
            scroll = modes?.get("scroll").boolOrNull() ?: d.modes.scroll,
            top = modes?.get("top").boolOrNull() ?: d.modes.top,
            bottom = modes?.get("bottom").boolOrNull() ?: d.modes.bottom,
        ),
        blockWords = (o["blockWords"] as? JsonArray)?.mapNotNull { it.stringOrNull() } ?: d.blockWords,
        offsetMs = o["offsetMs"].numberOrNull() ?: d.offsetMs,
        perfTier = PerfTier.fromId(o["perfTier"].stringOrNull()) ?: d.perfTier,

        fpsCap = fps.numberOrNull()?.let { if (it > 0) floor(it + 0.5).toInt() else 0 } ?: 0,


        font = DanmakuFont.fromId(o["font"].stringOrNull()) ?: d.font,
        weight = DanmakuWeight.fromId(o["weight"].stringOrNull()) ?: d.weight,
        effect = DanmakuEffect.fromId(o["style"].stringOrNull()) ?: d.effect,
        outlineWidthDp = o["outlineWidth"].numberOrNull() ?: d.outlineWidthDp,
        shadowStrength = o["shadowStrength"].numberOrNull() ?: d.shadowStrength,
    )
}


fun parseDanmakuPrefs(section: JsonElement?): DanmakuPrefs {
    val o = section as? JsonObject ?: return DanmakuPrefs()
    val d = DanmakuPrefs()
    return DanmakuPrefs(
        autoMatch = o["autoMatch"].boolOrNull() ?: d.autoMatch,
        sourcePriority = (o["sourcePriority"] as? JsonArray)?.mapNotNull { it.stringOrNull() } ?: d.sourcePriority,
        render = parseDanmakuSettings(o["render"]),
    )
}


fun parseDanmakuPrefsFromBlob(blob: JsonElement?): DanmakuPrefs = parseDanmakuPrefs((blob as? JsonObject)?.get("danmaku"))


fun parseHeatPrefs(playerPrefs: JsonElement?): HeatPrefs {
    val o = playerPrefs as? JsonObject ?: return HeatPrefs()
    val d = HeatPrefs()
    return HeatPrefs(
        heatmap = o["heatmap"].boolOrNull() ?: d.heatmap,
        heatPeaks = o["heatPeaks"].boolOrNull() ?: d.heatPeaks,
        heatSize = HeatSize.entries.firstOrNull { it.id == o["heatSize"].stringOrNull() } ?: d.heatSize,
    )
}
