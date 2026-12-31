package com.gugaart.ui.data

import com.gugugaga.app.platform.LocalStore
import com.gugaart.ui.player.ShaderPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put


enum class SubtitleDefault(val id: String, val label: String) {
    Auto("auto", "自动"),
    Follow("follow", "跟随上次"),
    Off("off", "关闭");

    companion object {
        fun of(id: String?): SubtitleDefault = when (id) {
            "auto", "smart", "chinese" -> Auto
            "follow" -> Follow
            "off" -> Off
            else -> Follow
        }
    }
}

val UPSTREAM_DEFAULT_SUBTITLE_LANGS = listOf("zh-Hans", "zh", "chi", "zho", "zh-Hant")
val DEFAULT_GUGA_SUBTITLE_LANGS = listOf("zh-Hans", "zh", "chi", "zho", "zh-Hant", "en", "eng")

val GUGA_SUBTITLE_LANGS: List<com.gugugaga.app.settings.LangOption> by lazy {

    com.gugugaga.app.settings.SUBTITLE_LANGS.map { o -> o.copy(label = languageName(o.key) ?: o.label) }
}

fun effectiveSubtitleLangs(langs: List<String>, seeded: Boolean): List<String> =
    if (!seeded && langs == UPSTREAM_DEFAULT_SUBTITLE_LANGS) DEFAULT_GUGA_SUBTITLE_LANGS else langs


enum class MascotPref(val id: String, val label: String) {
    On("on", "形象与文字"),
    Subtle("subtle", "仅形象"),
    Off("off", "隐藏");

    companion object {
        fun of(id: String?): MascotPref = entries.firstOrNull { it.id == id } ?: On
    }
}





data class WallPref(
    val genres: Set<String> = emptySet(),
    val decades: Set<String> = emptySet(),
    val states: Set<String> = emptySet(),
    val sort: String? = null,
    val minRating: Int? = null,
) {
    companion object {
        fun parse(o: JsonObject?): WallPref {
            if (o == null) return WallPref()
            fun strs(k: String): Set<String> = (o[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }?.toSet().orEmpty()
            return WallPref(
                genres = strs("genres"),
                decades = strs("decades"),
                states = strs("states"),
                sort = (o["sort"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
                minRating = (o["minRating"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull,
            )
        }
    }

    fun encode(): JsonObject = buildJsonObject {
        put("genres", buildJsonArray { genres.forEach { add(JsonPrimitive(it)) } })
        put("decades", buildJsonArray { decades.forEach { add(JsonPrimitive(it)) } })
        put("states", buildJsonArray { states.forEach { add(JsonPrimitive(it)) } })
        sort?.let { put("sort", it) }
        minRating?.let { put("minRating", it) }
    }
}


data class WallMore(val regions: Set<String> = emptySet(), val uhd: Boolean = false) {
    val empty: Boolean get() = regions.isEmpty() && !uhd

    companion object {
        fun parse(o: JsonObject?): WallMore = WallMore(
            (o?.get("regions") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }?.toSet().orEmpty(),
            (o?.get("uhd") as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
        )
    }

    fun encode(): JsonObject = buildJsonObject {
        put("regions", buildJsonArray { regions.forEach { add(JsonPrimitive(it)) } })
        put("uhd", uhd)
    }
}





data class GugaPrefs(

    val spotColorFollowsCover: Boolean = true,

    val mascot: MascotPref = MascotPref.On,

    val subtitleDefault: SubtitleDefault = SubtitleDefault.Follow,

    val defaultShader: ShaderPreset = ShaderPreset.Off,

    val itemShaders: Map<String, ShaderPreset> = emptyMap(),

    val idleHome: Boolean? = null,
    val coverAutoFlip: Boolean = true,

    val danmakuSeeded: Boolean = false,

    val subLangsSeeded: Boolean = false,

    val tocHintSeen: Boolean = false,

    val wall: Map<String, WallPref> = emptyMap(),

    val libraries: Map<String, LibraryPref> = emptyMap(),

    val wallMore: Map<String, WallMore> = emptyMap(),




    val subtitleOnline: Boolean = true,





    val subtitleAutoBest: Boolean = false,

    val subtitleAutoDownload: Boolean = true,

    val subStyle: SubStylePrefs = SubStylePrefs(),




    val danmakuFont: String? = null,

    val creditsAutoNext: Boolean = true,

    val seekKeys: Boolean = true,
    val stepKeys: Boolean = true,

    val pipAuto: Boolean = true,






    val audioPassthrough: Boolean? = null,




    val matchFrameRate: Boolean = true,

    val downloadWifiOnly: Boolean = true,

    val homeRowOrder: List<String>? = null,

    val homeHidden: Set<String> = emptySet(),

    val dialogueBoost: Boolean = false,

    val audioGainDb: Int = 0,

    val spoilerGuard: Boolean = false,

    val danmakuAvoidPeople: Boolean = false,

    val appLock: Boolean = false,
    val appLockAfterMin: Int = 5,
    val appLockBio: Boolean = true,

    val searchIdeas: Boolean = true,

    val backStepSec: Int = 0,

    val pauseBackSec: Int = 0,
) {

    val audioBoost: com.gugugaga.app.player.AudioBoost get() = com.gugugaga.app.player.AudioBoost(dialogueBoost, audioGainDb)


    val showMascot: Boolean get() = mascot != MascotPref.Off

    val mascotSpeaks: Boolean get() = mascot == MascotPref.On

    fun withWall(id: String, pref: WallPref, more: WallMore): GugaPrefs =
        copy(wall = wall + (id to pref), wallMore = if (more.empty) wallMore - id else wallMore + (id to more))


    fun idleHomeFor(mode: com.gugugaga.ds.theme.UiMode): Boolean = idleHome ?: (mode == com.gugugaga.ds.theme.UiMode.Tv)

    fun audioPassthroughFor(platformLabel: String): Boolean = audioPassthrough ?: audioPassthroughDefault(platformLabel)


    fun shaderFor(itemKey: String?): ShaderPreset = itemKey?.let { itemShaders[it] } ?: defaultShader


    fun withItemShader(itemKey: String, preset: ShaderPreset): GugaPrefs = copy(
        itemShaders = LinkedHashMap(itemShaders).apply {
            remove(itemKey)
            put(itemKey, preset)
        },
    )

    companion object {
        fun parse(raw: String?): GugaPrefs {
            val o = parseObject(raw) ?: return GugaPrefs()
            fun bool(k: String, d: Boolean) = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: d
            val rawMascot = MascotPref.of((o["mascot"] as? JsonPrimitive)?.takeIf { it.isString }?.content)
            val oldNotes = (o["editorNotes"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
            val migratedMascot = when {
                rawMascot == MascotPref.Off -> MascotPref.Off
                rawMascot == MascotPref.Subtle -> MascotPref.Subtle
                oldNotes == false -> MascotPref.Subtle
                else -> MascotPref.On
            }
            return GugaPrefs(
                spotColorFollowsCover = bool("spotColorFollowsCover", true),
                mascot = migratedMascot,
                subtitleDefault = SubtitleDefault.of((o["subtitleDefault"] as? JsonPrimitive)?.takeIf { it.isString }?.content),
                defaultShader = ShaderPreset.of((o["defaultShader"] as? JsonPrimitive)?.takeIf { it.isString }?.content),
                itemShaders = (o["itemShaders"] as? JsonObject)?.mapNotNull { (k, v) ->
                    val id = (v as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
                    val preset = ShaderPreset.entries.firstOrNull { it.id == id } ?: return@mapNotNull null
                    k to preset
                }?.toMap().orEmpty(),
                idleHome = (o["idleHome"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull,
                coverAutoFlip = bool("coverAutoFlip", true),
                spoilerGuard = bool("spoilerGuard", false),
                danmakuAvoidPeople = bool("danmakuAvoidPeople", false),
                appLock = bool("appLock", false),
                appLockAfterMin = (o["appLockAfterMin"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in com.gugaart.ui.lock.AppLock.AFTER_STEPS } ?: 5,
                appLockBio = bool("appLockBio", true),
                searchIdeas = bool("searchIdeas", true),
                backStepSec = (o["backStepSec"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in 1..600 } ?: 0,
                pauseBackSec = (o["pauseBackSec"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in com.gugaart.ui.player.PAUSE_BACK_CHOICES } ?: 0,
                danmakuSeeded = bool("danmakuSeeded", false),
                subLangsSeeded = bool("subLangsSeeded", false),
                tocHintSeen = bool("tocHintSeen", false),
                wall = (o["wall"] as? JsonObject)?.mapValues { (_, v) -> WallPref.parse(v as? JsonObject) }.orEmpty(),
                libraries = parseLibraries(o["libraries"]),
                wallMore = (o["wallMore"] as? JsonObject)?.mapValues { (_, v) -> WallMore.parse(v as? JsonObject) }?.filterValues { !it.empty }.orEmpty(),
                subtitleOnline = bool("subtitleOnline", true),
                subtitleAutoBest = bool("subtitleAutoBest", false),

                subtitleAutoDownload = (o["subtitleAutoDownload"] as? JsonPrimitive)?.content != "off",
                subStyle = SubStylePrefs.parse(o["subStyle"] as? JsonObject).withFine(o["subFine"] as? JsonObject),
                creditsAutoNext = bool("creditsAutoNext", true),
                seekKeys = bool("seekKeys", true),
                stepKeys = bool("stepKeys", true),
                pipAuto = bool("pipAuto", true),
                audioPassthrough = (o["audioPassthrough"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull,
                matchFrameRate = bool("matchFrameRate", true),
                downloadWifiOnly = bool("downloadWifiOnly", true),
                homeRowOrder = strings(o["homeRowOrder"]),
                homeHidden = strings(o["homeHidden"])?.toSet().orEmpty(),
                dialogueBoost = bool("dialogueBoost", false),
                audioGainDb = (o["audioGainDb"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull()?.takeIf { it in com.gugugaga.app.player.AUDIO_GAIN_STEPS } ?: 0,
                danmakuFont = (o["danmakuFont"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { id -> StyleFont.of(id)?.let { it.danmaku == null } == true },
            )
        }

        private fun strings(e: kotlinx.serialization.json.JsonElement?): List<String>? =
            (e as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }

        internal fun parseObject(raw: String?): JsonObject? = try {
            raw?.takeIf { it.isNotBlank() }?.let { Json.parseToJsonElement(it).jsonObject }
        } catch (_: Exception) {
            null
        }
    }


    fun encode(previous: String? = null): String = buildJsonObject {

        parseObject(previous)?.forEach { (k, v) -> if (k != "danmakuFont" && k != "itemShaders" && k != "idleHome" && k != "editorNotes" && k != "audioPassthrough" && k != "homeRowOrder" && k != "wallMore" && k != "libraries" && k != "subFine") put(k, v) }
        put("spotColorFollowsCover", spotColorFollowsCover)
        put("mascot", mascot.id)
        put("subtitleDefault", subtitleDefault.id)
        put("defaultShader", defaultShader.id)
        if (itemShaders.isNotEmpty()) put("itemShaders", buildJsonObject { itemShaders.forEach { (k, v) -> put(k, v.id) } })
        idleHome?.let { put("idleHome", it) }
        put("coverAutoFlip", coverAutoFlip)
        put("spoilerGuard", spoilerGuard)
        put("danmakuAvoidPeople", danmakuAvoidPeople)
        put("appLock", appLock)
        put("appLockAfterMin", appLockAfterMin)
        put("appLockBio", appLockBio)
        put("searchIdeas", searchIdeas)
        put("backStepSec", backStepSec)
        put("pauseBackSec", pauseBackSec)
        put("danmakuSeeded", danmakuSeeded)
        put("subLangsSeeded", subLangsSeeded)
        put("tocHintSeen", tocHintSeen)
        put("wall", buildJsonObject { wall.forEach { (k, v) -> put(k, v.encode()) } })
        if (libraries.isNotEmpty()) put("libraries", encodeLibraries(libraries))
        if (wallMore.isNotEmpty()) put("wallMore", buildJsonObject { wallMore.forEach { (k, v) -> put(k, v.encode()) } })
        put("subtitleOnline", subtitleOnline)
        put("subtitleAutoBest", subtitleAutoBest)
        if (subtitleAutoDownload) put("subtitleAutoDownload", true) else put("subtitleAutoDownload", "off")
        put("subStyle", subStyle.encode())
        subStyle.fine()?.let { put("subFine", it) }
        put("creditsAutoNext", creditsAutoNext)
        put("seekKeys", seekKeys)
        put("stepKeys", stepKeys)
        put("pipAuto", pipAuto)
        audioPassthrough?.let { put("audioPassthrough", it) }
        put("matchFrameRate", matchFrameRate)
        put("downloadWifiOnly", downloadWifiOnly)
        homeRowOrder?.let { order -> put("homeRowOrder", kotlinx.serialization.json.buildJsonArray { order.forEach { add(JsonPrimitive(it)) } }) }
        put("homeHidden", kotlinx.serialization.json.buildJsonArray { homeHidden.forEach { add(JsonPrimitive(it)) } })
        danmakuFont?.let { put("danmakuFont", it) }
        put("dialogueBoost", dialogueBoost)
        put("audioGainDb", audioGainDb)
    }.toString()
}



fun pipAutoOf(local: LocalStore): Boolean = GugaPrefs.parse(local.get(GugaSettingsStore.KEY)).pipAuto


fun audioPassthroughOf(local: LocalStore, platformLabel: String): Boolean =
    GugaPrefs.parse(local.get(GugaSettingsStore.KEY)).audioPassthroughFor(platformLabel)


fun audioPassthroughDefault(platformLabel: String): Boolean = !platformLabel.startsWith("Windows")


fun audioPassthroughVisible(android: Boolean, mac: Boolean, ios: Boolean): Boolean = if (android) !ios else !mac


fun shaderItemKey(seriesId: String?, itemId: String): String =
    seriesId?.takeIf { it.isNotBlank() } ?: itemId

data class Issue(val volume: Int, val day: String) {
    companion object {
        const val FIRST = 1

        fun parse(raw: String?): Issue? {
            val o = GugaPrefs.parseObject(raw) ?: return null
            val v = (o["volume"] as? JsonPrimitive)?.intOrNull ?: return null
            val d = (o["day"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            return Issue(v.coerceAtLeast(FIRST), d)
        }


        fun next(stored: Issue?, today: String): Issue = when {
            stored == null -> Issue(FIRST, today)
            stored.day == today -> stored
            else -> Issue(stored.volume + 1, today)
        }
    }

    fun encode(): String = buildJsonObject {
        put("volume", volume)
        put("day", day)
    }.toString()

    val label: String get() = "VOL. $volume"
}


class GugaSettingsStore(private val local: LocalStore) {
    private val _prefs = MutableStateFlow(GugaPrefs.parse(local.get(KEY)))
    val prefs: StateFlow<GugaPrefs> = _prefs

    init {
        val raw = local.get(KEY)
        val obj = GugaPrefs.parseObject(raw)
        if (obj != null && "editorNotes" in obj) {
            local.set(KEY, _prefs.value.encode(raw))
        }
    }
    fun update(change: (GugaPrefs) -> GugaPrefs) {
        val next = change(_prefs.value)
        local.set(KEY, next.encode(local.get(KEY)))
        _prefs.value = next
    }


    fun issue(today: String): Issue {
        val stored = Issue.parse(local.get(ISSUE_KEY))
        val now = Issue.next(stored, today)
        if (now != stored) local.set(ISSUE_KEY, now.encode())
        return now
    }

    companion object {
        const val KEY = "gugaart.settings.v1"
        const val ISSUE_KEY = "gugaart.issue.v1"
    }
}
