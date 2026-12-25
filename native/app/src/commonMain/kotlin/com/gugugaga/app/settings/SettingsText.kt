package com.gugugaga.app.settings

import com.gugugaga.ds.icons.GuguIcon
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.math.pow
import kotlin.math.roundToLong








enum class SettingsSection(val key: String, val title: String, val icon: GuguIcon) {
    Appearance("appearance", "外观", GuguIcon.Palette),
    Interface("interface", "界面", GuguIcon.SlidersHorizontal),
    Playback("playback", "播放", GuguIcon.Play),
    Danmaku("danmaku", "弹幕", GuguIcon.MessageSquareText),
    Cache("cache", "缓存", GuguIcon.Archive),
    Extensions("extensions", "扩展", GuguIcon.Puzzle),
    Account("account", "账号与服务器", GuguIcon.Server),
    About("about", "关于", GuguIcon.Info);

    companion object {
        fun of(key: String?): SettingsSection? = entries.firstOrNull { it.key == key }
    }
}


val SETTINGS_GROUPS: List<List<SettingsSection>> = listOf(
    listOf(SettingsSection.Appearance, SettingsSection.Interface, SettingsSection.Playback, SettingsSection.Danmaku),
    listOf(SettingsSection.Cache, SettingsSection.Extensions),
    listOf(SettingsSection.Account, SettingsSection.About),
)

enum class ThemePref(val id: String) { System("system"), Light("light"), Dark("dark");
    companion object { fun of(v: String?) = entries.firstOrNull { it.id == v } ?: Dark }
}

enum class PerfPref(val id: String) { Auto("auto"), High("high"), Mid("mid"), Low("low");
    companion object { fun of(v: String?) = entries.firstOrNull { it.id == v } ?: Auto }
}

private val THEME_LABEL = mapOf(ThemePref.System to "跟随系统", ThemePref.Light to "浅色", ThemePref.Dark to "深色")
private val PERF_LABEL = mapOf(PerfPref.Auto to "材质自动", PerfPref.High to "材质高", PerfPref.Mid to "材质中", PerfPref.Low to "材质低")
private val EFFECTIVE_PERF_LABEL = mapOf("high" to "高", "mid" to "中", "low" to "低")
private val ENGINE_LABEL = mapOf("auto" to "自动引擎", "web" to "内置播放器", "exoplayer" to "ExoPlayer", "vlc" to "libVLC", "mpv" to "mpv", "external" to "外部播放器")
private val SUBTITLE_LABEL = mapOf("smart" to "智能字幕", "default" to "默认字幕", "always" to "始终显示字幕", "onlyForced" to "仅强制字幕", "none" to "不显示字幕")


fun effectivePerfLabel(perf: String, refraction: Boolean): String = "${EFFECTIVE_PERF_LABEL[perf] ?: perf}${if (refraction) "（含折射）" else ""}"

class SubtitleContext(
    val settings: JsonObject,

    val theme: ThemePref,
    val perf: PerfPref,

    val account: Pair<String, String>? = null,
    val appVersion: String,

    val cacheSize: String? = null,
)

private fun JsonObject.str(section: String, key: String): String? = (this[section] as? JsonObject)?.get(key).asString()
private fun JsonObject.bool(section: String, key: String): Boolean? = (this[section] as? JsonObject)?.get(key).asBoolean()


fun settingsSubtitle(section: SettingsSection, ctx: SubtitleContext): String {
    val s = ctx.settings
    return when (section) {
        SettingsSection.Appearance -> "${THEME_LABEL.getValue(ctx.theme)} · ${PERF_LABEL.getValue(ctx.perf)}"
        SettingsSection.Interface -> "首页与详情页"
        SettingsSection.Playback -> "${ENGINE_LABEL[s.str("playback", "engine")] ?: "自动引擎"} · ${SUBTITLE_LABEL[s.str("playback", "subtitleMode")] ?: "智能字幕"}"
        SettingsSection.Danmaku -> {
            val enabled = (s["danmaku"] as? JsonObject)?.get("render")?.jsonObject?.get("enabled").asBoolean() == true
            if (enabled) (if (s.bool("danmaku", "autoMatch") == true) "已开启 · 自动匹配" else "已开启 · 手动匹配") else "未开启"
        }
        SettingsSection.Cache -> ctx.cacheSize ?: "图片、弹幕与临时数据"
        SettingsSection.Extensions -> "恢复默认设置"
        SettingsSection.Account -> ctx.account?.let { "${it.first} · ${it.second}" } ?: "未登录"
        SettingsSection.About -> "版本 ${ctx.appVersion}"
    }
}


fun jsNumberText(e: JsonElement?): String {
    val d = e.asNumber() ?: return "undefined"
    return if (d == kotlin.math.floor(d) && kotlin.math.abs(d) < 1e15) d.toLong().toString() else d.toString()
}


fun formatBytes(bytes: Double?): String? {
    if (bytes == null || !bytes.isFinite() || bytes < 0) return null
    return when {
        bytes < 1024 -> "${(kotlin.math.floor(bytes + 0.5)).toLong()} B"
        bytes < 1024.0 * 1024 -> "${kotlin.math.floor(bytes / 1024 + 0.5).toLong()} KB"
        bytes < 1024.0 * 1024 * 1024 -> "${toFixed(bytes / (1024.0 * 1024), 1)} MB"
        else -> "${toFixed(bytes / (1024.0 * 1024 * 1024), 2)} GB"
    }
}


private fun toFixed(v: Double, digits: Int): String {
    val k = 10.0.pow(digits)
    val r = (v * k).roundToLong() / k
    val s = r.toString()
    val dot = s.indexOf('.')
    return if (dot < 0) s + "." + "0".repeat(digits) else s + "0".repeat(digits - (s.length - dot - 1))
}



val EPISODE_PAGE_SIZES = listOf(10, 20, 30, 50)

data class InterfacePrefs(

    val homeCarousel: Boolean = true,

    val mediaCount: Boolean = true,

    val posterCenter: Boolean = false,

    val detailImage: String = "poster",

    val episodePageSize: Int = 20,
)


fun interfacePrefs(ui: JsonObject?): InterfacePrefs {
    val u = ui ?: JsonObject(emptyMap())
    val d = InterfacePrefs()
    fun b(k: String, def: Boolean) = u[k].asBoolean() ?: def
    val size = u["episodePageSize"].asNumber()
    return InterfacePrefs(
        homeCarousel = b("homeCarousel", d.homeCarousel),
        mediaCount = b("mediaCount", d.mediaCount),
        posterCenter = b("posterCenter", d.posterCenter),
        detailImage = if (u["detailImage"].asString() == "backdrop") "backdrop" else "poster",
        episodePageSize = if (size != null && EPISODE_PAGE_SIZES.any { it.toDouble() == size }) size.toInt() else d.episodePageSize,
    )
}


const val GLASS_STRENGTH_MIN = 0.5
const val GLASS_STRENGTH_MAX = 1.5

fun clampGlassStrength(v: JsonElement?): Double {
    val n = v.asNumber()
    val x = if (n != null && n.isFinite()) n else 1.0
    return kotlin.math.min(GLASS_STRENGTH_MAX, kotlin.math.max(GLASS_STRENGTH_MIN, x))
}
