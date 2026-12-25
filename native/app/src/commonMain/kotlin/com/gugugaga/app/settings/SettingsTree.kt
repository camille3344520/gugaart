package com.gugugaga.app.settings

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min












private fun JsonObject.section(name: String): JsonObject = (this[name] as? JsonObject) ?: JsonObject(emptyMap())
private fun JsonObject.num(k: String, d: Double): Double = this[k].asNumber()?.takeIf { it.isFinite() } ?: d
private fun JsonObject.bool(k: String, d: Boolean): Boolean = this[k].asBoolean() ?: d
private fun JsonObject.str(k: String, d: String): String = this[k].asString() ?: d
private fun JsonObject.strings(k: String, d: List<String>): List<String> = (this[k] as? JsonArray)?.mapNotNull { it.asString() } ?: d

private fun clampD(v: Double, lo: Double, hi: Double) = min(hi, max(lo, v))


private fun jsRound(v: Double): Double = floor(v + 0.5)








val JsonObject.acceleratorSettings: com.gugugaga.accelerator.AcceleratorSettings
    get() {
        val a = section("accelerator")
        val d = com.gugugaga.accelerator.AcceleratorSettings()
        return com.gugugaga.accelerator.AcceleratorSettings(
            enabled = a.bool("enabled", d.enabled),
            preferStrmTarget = a.bool("preferStrmTarget", d.preferStrmTarget),

            threads = com.gugugaga.app.player.StrmSettings.of(this).connections,
            chunkKiB = jsRound(clampD(a.num("chunkKiB", d.chunkKiB.toDouble()), 256.0, 65536.0)).toInt(),
            readAheadMiB = jsRound(clampD(a.num("readAheadMiB", d.readAheadMiB.toDouble()), 8.0, 2048.0)).toInt(),
            cdnUserAgent = a.str("cdnUserAgent", d.cdnUserAgent),
            cdnReferer = a.str("cdnReferer", d.cdnReferer),

            strmProxyMode = com.gugugaga.accelerator.normalizeProxyMode(a[com.gugugaga.app.player.STRM_PROXY_MODE_KEY].asString()),

            cdnPick = com.gugugaga.app.player.StrmSettings.of(this).cdnPick,
        )
    }


private fun numText(d: Double): String = if (d == floor(d) && abs(d) < 1e15) d.toLong().toString() else d.toString()










const val UPDATE_AUTO_DOWNLOAD_KEY = "autoDownload"


val JsonObject.updateAutoDownload: Boolean get() = section("update").bool(UPDATE_AUTO_DOWNLOAD_KEY, true)




data class PlaybackPrefs(
    val engine: String = "auto",
    val externalPlayerId: String? = null,
    val maxBitrateMbps: Int = 0,
    val audioLangs: List<String> = listOf("zh", "chi", "zho", "ja", "jpn"),
    val subtitleLangs: List<String> = listOf("zh-Hans", "zh", "chi", "zho", "zh-Hant"),
    val subtitleMode: String = "smart",
    val autoPlayNext: Boolean = true,
    val skipMarkers: String = "button",
    val seekStepSec: Int = 10,
    val defaultRate: Double = 1.0,
)

val JsonObject.playbackPrefs: PlaybackPrefs
    get() {
        val p = section("playback")
        val d = PlaybackPrefs()
        return PlaybackPrefs(
            engine = p.str("engine", d.engine),
            externalPlayerId = p["externalPlayerId"].asString(),
            maxBitrateMbps = max(0.0, p.num("maxBitrateMbps", 0.0)).toInt(),
            audioLangs = p.strings("audioLangs", d.audioLangs),
            subtitleLangs = p.strings("subtitleLangs", d.subtitleLangs),
            subtitleMode = p.str("subtitleMode", d.subtitleMode),
            autoPlayNext = p.bool("autoPlayNext", d.autoPlayNext),
            skipMarkers = p.str("skipMarkers", d.skipMarkers),
            seekStepSec = clampD(p.num("seekStepSec", d.seekStepSec.toDouble()), 1.0, 600.0).toInt(),
            defaultRate = clampD(p.num("defaultRate", d.defaultRate), 0.25, 4.0),
        )
    }


data class EngineChoice(val id: String, val label: String)

fun engineChoices(androidDevice: Boolean): List<EngineChoice> = buildList {
    add(EngineChoice("auto", if (androidDevice) "自动（自适应多内核）" else "自动（自适应双内核）"))
    if (androidDevice) add(EngineChoice("exoplayer", "ExoPlayer（默认硬解）"))
    add(EngineChoice("mpv", "mpv（FFmpeg 全能内核）"))
    add(EngineChoice("vlc", if (androidDevice) "libVLC（强网络容错）" else "VLC（网络容错内核）"))
    add(EngineChoice("external", "外部播放器"))
}





fun engineChoices(kind: com.gugugaga.app.player.PlatformKind): List<EngineChoice> = when (kind) {
    com.gugugaga.app.player.PlatformKind.MacOS -> listOf(
        EngineChoice("auto", "自动（MPV）"),
        EngineChoice("mpv", "mpv（FFmpeg 全能内核）"),
        EngineChoice("external", "外部播放器"),
    )

    com.gugugaga.app.player.PlatformKind.Ios -> listOf(
        EngineChoice("auto", "自动（MPV）"),
        EngineChoice("mpv", "mpv（FFmpeg 全能内核）"),
    )
    com.gugugaga.app.player.PlatformKind.Android, com.gugugaga.app.player.PlatformKind.AndroidTv -> engineChoices(androidDevice = true)
    else -> engineChoices(androidDevice = false)
}

val BITRATE_CHOICES_MBPS = listOf(0, 120, 80, 60, 40, 20, 10, 8, 4, 2)
val SEEK_STEP_CHOICES_SEC = listOf(5, 10, 15, 30, 60)
val RATE_CHOICES = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0)
val SUBTITLE_MODE_CHOICES = listOf(
    EngineChoice("smart", "智能（听得懂音轨时不显示）"),
    EngineChoice("default", "跟随服务器默认"),
    EngineChoice("always", "始终显示"),
    EngineChoice("onlyForced", "仅强制字幕"),
    EngineChoice("none", "不显示"),
)

fun bitrateLabel(mbps: Int): String = if (mbps == 0) "不限制（由服务器决定）" else "$mbps Mbps"
fun rateLabel(r: Double): String = if (r == 1.0) "1.0×（正常）" else "${numText(r)}×"




data class LangOption(val key: String, val label: String, val codes: List<String>)

private val COMMON_LANGS = listOf(
    LangOption("yue", "粤语", listOf("yue")),
    LangOption("ja", "日语", listOf("ja", "jpn")),
    LangOption("en", "英语", listOf("en", "eng")),
    LangOption("ko", "韩语", listOf("ko", "kor")),
    LangOption("fr", "法语", listOf("fr", "fra", "fre")),
    LangOption("de", "德语", listOf("de", "deu", "ger")),
    LangOption("ru", "俄语", listOf("ru", "rus")),
    LangOption("es", "西班牙语", listOf("es", "spa")),
    LangOption("th", "泰语", listOf("th", "tha")),
)

val AUDIO_LANGS: List<LangOption> = listOf(LangOption("zh", "中文", listOf("zh", "chi", "zho"))) + COMMON_LANGS

val SUBTITLE_LANGS: List<LangOption> = listOf(
    LangOption("zh-Hans", "简体中文", listOf("zh-Hans", "zh", "chi", "zho")),
    LangOption("zh-Hant", "繁体中文", listOf("zh-Hant")),
) + COMMON_LANGS


fun keysFromCodes(options: List<LangOption>, codes: List<String>): List<String> {
    val found = ArrayList<Pair<String, Int>>()
    for (o in options) {
        val at = codes.indexOf(o.codes.firstOrNull() ?: "")
        if (at >= 0) found.add(o.key to at)
    }
    return found.sortedBy { it.second }.map { it.first }
}


fun extraCodes(options: List<LangOption>, codes: List<String>): List<String> {
    val known = options.flatMap { it.codes }.toSet()
    return codes.filter { it !in known }
}


fun codesFromKeys(options: List<LangOption>, keys: List<String>, extras: List<String> = emptyList()): List<String> {
    val out = ArrayList<String>()
    for (k in keys) {
        val o = options.firstOrNull { it.key == k } ?: continue
        for (c in o.codes) if (c !in out) out.add(c)
    }
    for (e in extras) if (e !in out) out.add(e)
    return out
}


fun describePriority(options: List<LangOption>, keys: List<String>): String {
    val names = keys.mapNotNull { k -> options.firstOrNull { it.key == k }?.label }
    return if (names.isNotEmpty()) names.joinToString(" › ") else "跟随服务器 / 文件默认"
}




data class DanmakuRenderPrefs(
    val enabled: Boolean = true,
    val opacity: Double = 0.85,
    val fontScale: Double = 1.0,
    val speed: Double = 1.0,
    val area: Double = 0.6,
    val maxOnScreen: Int = 0,
    val scroll: Boolean = true,
    val top: Boolean = true,
    val bottom: Boolean = true,
    val blockWords: List<String> = emptyList(),
    val offsetMs: Int = 0,
    val perfTier: String = "auto",

    val fpsCap: String = "auto",

    val font: com.gugugaga.danmaku.settings.DanmakuFont = com.gugugaga.danmaku.settings.DanmakuFont.NotoSansSC,
    val weight: com.gugugaga.danmaku.settings.DanmakuWeight = com.gugugaga.danmaku.settings.DanmakuWeight.Medium,
    val effect: com.gugugaga.danmaku.settings.DanmakuEffect = com.gugugaga.danmaku.settings.DanmakuEffect.Shadow,

    val outlineWidthDp: Double = 1.0,

    val shadowStrength: Double = 0.6,
)

data class DanmakuPrefs(val autoMatch: Boolean = true, val sourcePriority: List<String> = DEFAULT_DANMAKU_SOURCES, val render: DanmakuRenderPrefs = DanmakuRenderPrefs())

val DEFAULT_DANMAKU_SOURCES = listOf("bilibili", "tencent", "iqiyi", "youku", "mgtv")
val DANMAKU_SOURCE_NAMES = mapOf("bilibili" to "哔哩哔哩", "tencent" to "腾讯视频", "iqiyi" to "爱奇艺", "youku" to "优酷", "mgtv" to "芒果 TV", "dandanplay" to "弹弹play")

val JsonObject.danmakuPrefs: DanmakuPrefs
    get() {
        val s = section("danmaku")
        val r = s.section("render")
        val m = r.section("modes")
        val d = DanmakuRenderPrefs()
        val fps = r["fpsCap"]
        return DanmakuPrefs(
            autoMatch = s.bool("autoMatch", true),
            sourcePriority = s.strings("sourcePriority", DEFAULT_DANMAKU_SOURCES),
            render = DanmakuRenderPrefs(
                enabled = r.bool("enabled", d.enabled),
                opacity = clampD(r.num("opacity", d.opacity), 0.0, 1.0),
                fontScale = clampD(r.num("fontScale", d.fontScale), 0.3, 4.0),
                speed = clampD(r.num("speed", d.speed), 0.2, 4.0),

                area = clampD(r.num("area", d.area), 0.05, 1.0),
                maxOnScreen = max(0.0, r.num("maxOnScreen", 0.0)).toInt(),
                scroll = m.bool("scroll", true),
                top = m.bool("top", true),
                bottom = m.bool("bottom", true),
                blockWords = r.strings("blockWords", emptyList()),
                offsetMs = r.num("offsetMs", 0.0).toInt(),
                perfTier = r.str("perfTier", d.perfTier),
                fpsCap = fps.asNumber()?.takeIf { it.isFinite() }?.let { numText(it) } ?: fps.asString() ?: d.fpsCap,

                font = com.gugugaga.danmaku.settings.DanmakuFont.fromId(r.str("font", d.font.id)) ?: d.font,
                weight = com.gugugaga.danmaku.settings.DanmakuWeight.fromId(r.str("weight", d.weight.id)) ?: d.weight,
                effect = com.gugugaga.danmaku.settings.DanmakuEffect.fromId(r.str("style", d.effect.id)) ?: d.effect,
                outlineWidthDp = clampD(r.num("outlineWidth", d.outlineWidthDp), 0.5, 3.0),
                shadowStrength = clampD(r.num("shadowStrength", d.shadowStrength), 0.0, 1.0),
            ),
        )
    }


val DEFAULT_DANMAKU_RENDER_JSON: JsonObject get() = (DEFAULT_SETTINGS["danmaku"] as JsonObject)["render"] as JsonObject


fun formatOffset(ms: Int): String {
    val s = ms / 1000.0
    val tenths = floor(abs(s) * 10 + 0.5).toLong()
    val text = "${tenths / 10}.${tenths % 10}"
    return (if (s > 0) "+" else if (s < 0) "-" else "") + text + " s"
}


fun parseBlockWords(text: String): List<String> = text.split(Regex("[\n,，、]")).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

fun jsonStrings(list: List<String>): JsonArray = JsonArray(list.map { JsonPrimitive(it) })




val HOME_SECTION_IDS = listOf("resume", "libraries", "nextup", "latestMovies", "latestSeries", "latest", "random", "favorites")

val HOME_SECTION_LABELS = mapOf(
    "resume" to "继续观看", "libraries" to "媒体库", "nextup" to "下一集", "latestMovies" to "最新电影",
    "latestSeries" to "最新剧集", "latest" to "最近添加", "random" to "为你推荐", "favorites" to "收藏",
)


fun normalizeHomeSections(sections: List<String>): List<String> {
    val out = ArrayList<String>()
    for (s in sections) if (s in HOME_SECTION_IDS && s !in out) out.add(s)
    HOME_SECTION_IDS.forEachIndexed { i, id ->
        if (id in out) return@forEachIndexed
        var at = 0
        for (j in i - 1 downTo 0) {
            val k = out.indexOf(HOME_SECTION_IDS[j])
            if (k >= 0) {
                at = k + 1
                break
            }
        }
        out.add(at, id)
    }
    return out
}


fun isHomeSectionHidden(hidden: List<String>, id: String, viewId: String? = null): Boolean {
    if (id in hidden) return true
    return id == "latest" && viewId != null && "latest:$viewId" in hidden
}


fun hasLatestShelf(collectionType: String?): Boolean = collectionType in setOf("movies", "tvshows", "homevideos", "musicvideos")

val JsonObject.homeSections: List<String> get() = normalizeHomeSections(section("home").strings("sections", HOME_SECTION_IDS))
val JsonObject.homeHidden: List<String> get() = section("home").strings("hidden", emptyList())


fun <T> List<T>.moved(i: Int, delta: Int): List<T> {
    val j = i + delta
    if (i !in indices || j !in indices) return this
    return toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
}
