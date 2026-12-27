package com.gugaart.ui.screens.settings

import androidx.compose.runtime.staticCompositionLocalOf
import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.data.GugaSettingsStore
import com.gugaart.ui.data.upstreamText
import com.gugugaga.app.settings.AUDIO_LANGS
import com.gugugaga.app.settings.bitrateLabel
import com.gugugaga.app.settings.SettingsSection
import com.gugugaga.app.settings.SubtitleContext
import com.gugugaga.app.settings.keysFromCodes
import com.gugugaga.app.settings.playbackPrefs
import com.gugugaga.app.settings.settingsSubtitle
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs
import kotlin.math.roundToInt










enum class GugaSection(val key: String, private val label: String, private val latin: String) {

    Account("account", "服务器与账号", "ACCOUNT"),
    Playback("playback", "播放", "PLAYBACK"),
    Picture("picture", "画面与声音", "PICTURE & SOUND"),
    Subs("subtitles", "字幕", "SUBTITLES"),
    Danmaku("danmaku", "弹幕", "DANMAKU"),
    Appearance("appearance", "外观", "APPEARANCE"),
    Network("network", "网络与缓存", "NETWORK & CACHE"),
    System("system", "系统", "SYSTEM");

    private val sources: Boolean get() = this == Account && com.gugaart.tvbox.TvBoxFeature.enabled
    val title: String get() = if (sources) "片源" else label
    val english: String get() = if (sources) "SOURCES" else latin


    val number: String get() = (ordinal + 1).toString().padStart(2, '0')

    companion object {
        fun of(key: String?): GugaSection? = when (key) {
            null, "" -> null
            SETTINGS_SITES -> Account
            "interface" -> Appearance
            "strm", "cache", "extensions" -> Network
            SettingsPart.BACKUP, SettingsPart.DIAGNOSTICS, OpenSourceLicenses.KEY, "about", "advanced" -> System
            else -> entries.firstOrNull { it.key == key }
        }
    }
}


object SettingsPart {
    const val BACKUP = "backup"
    const val DIAGNOSTICS = "diagnostics"
}


const val SETTINGS_SITES = "sites"


class SummaryFacts(
    val settings: JsonObject,
    val prefs: GugaPrefs,
    val account: Pair<String, String>? = null,
    val appVersion: String = "",
    val cache: String? = null,
    val danmakuConfigured: Boolean = true,

    val source: Pair<String, Int?>? = null,

    val update: String = "",
)


fun engineSummaryLabel(id: String?): String = when (id) {
    "exoplayer" -> "EXO"
    "vlc" -> "VLC"
    "mpv" -> "MPV"
    "external" -> "外部播放器"
    "web" -> "WEB"
    else -> "自动"
}


fun sectionSummary(section: GugaSection, f: SummaryFacts): String {
    val ctx = SubtitleContext(f.settings, com.gugugaga.app.settings.ThemePref.Dark, com.gugugaga.app.settings.PerfPref.Auto, f.account, f.appVersion, f.cache)
    val p = f.settings.playbackPrefs
    return when (section) {
        GugaSection.Account -> f.source?.let { (name, sites) -> listOfNotNull(name, sites?.let { "$it 个站点" }).joinToString(" · ") } ?: settingsSubtitle(SettingsSection.Account, ctx)
        GugaSection.Playback -> (if (p.autoPlayNext) "自动下一集" else "自动下一集已关闭") + " · 步长 ${p.seekStepSec} 秒"

        GugaSection.Picture -> {
            val engine = engineSummaryLabel(p.engine)
            val audio = keysFromCodes(AUDIO_LANGS, p.audioLangs).firstOrNull()?.let { k -> AUDIO_LANGS.firstOrNull { it.key == k }?.label }
            listOfNotNull("内核" + (if (engine.first() < '\u0080') " " else "") + engine, audio?.let { "音轨$it" }).joinToString(" · ")
        }

        GugaSection.Subs -> "默认字幕 " + f.prefs.subtitleDefault.label
        GugaSection.Danmaku -> if (!f.danmakuConfigured) "未配置" else settingsSubtitle(SettingsSection.Danmaku, ctx)
        GugaSection.Appearance -> if (f.prefs.spotColorFollowsCover) "主题色跟随海报" else "主题色固定朱红"
        GugaSection.Network -> listOfNotNull("画质上限 " + bitrateLabel(p.maxBitrateMbps).substringBefore('（'), f.cache).joinToString(" · ")
        GugaSection.System -> listOf(f.appVersion, upstreamText(f.update).substringBefore('（')).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "更新 · 应用锁 · 备份" }
    }
}




fun <T : Comparable<T>> stepChoice(choices: List<T>, current: T, delta: Int, distance: (T, T) -> Double): T {
    if (choices.isEmpty()) return current
    val at = choices.indices.minBy { distance(choices[it], current) }
    return choices[(at + delta).coerceIn(0, choices.lastIndex)]
}

fun stepInt(choices: List<Int>, current: Int, delta: Int): Int = stepChoice(choices, current, delta) { a, b -> abs(a - b).toDouble() }

fun stepDouble(choices: List<Double>, current: Double, delta: Int): Double = stepChoice(choices, current, delta) { a, b -> abs(a - b) }


fun stepRange(value: Double, step: Double, min: Double, max: Double, delta: Int): Double {
    val n = ((value + step * delta) / step).roundToInt() * step
    return ((n.coerceIn(min, max)) * 1000).roundToInt() / 1000.0
}


fun percentText(v: Double): String = "${(v * 100).roundToInt()}%"


fun scaleText(v: Double): String {
    val h = (v * 100).roundToInt()
    return if (h % 10 == 0) "${h / 100}.${h % 100 / 10}×" else "${h / 100}.${(h % 100).toString().padStart(2, '0')}×"
}


val AREA_CHOICES: List<Pair<Double, String>> = listOf(0.1 to "10%", 0.25 to "¼ 屏", 0.5 to "半屏", 0.75 to "¾ 屏", 1.0 to "全屏")

fun areaChoice(area: Double): Double? = AREA_CHOICES.firstOrNull { abs(it.first - area) < 0.011 }?.first





val LocalGugaSettings = staticCompositionLocalOf<GugaSettingsStore?> { null }





val LocalGugaSettingsSink = staticCompositionLocalOf<((GugaSettingsStore) -> Unit)?> { null }
