package com.gugugaga.app.player

import com.gugugaga.core.EngineId
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.SubtitleMode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull





interface PlayerPlatform {

    fun platformFacts(): PlatformFacts


    fun createEngine(id: EngineId): PlayerEngine?






    fun prewarm(id: EngineId) {}






    val videoUnderUi: Boolean get() = true


    fun caps(id: EngineId): PlaybackCapsPatch? = null





    val preloader: MediaPreloader? get() = null


    fun keepAwake(on: Boolean) {}





    fun playerVisible(visible: Boolean) {}







    fun shortcutKeys(on: Boolean) {}





    val urlRewriter: UrlRewriter get() = UrlRewriter.Identity


    val externalPlayers: ExternalPlayers? get() = null


    val systemVolume: SystemLevel? get() = null


    val brightness: SystemLevel? get() = null





    val pictureInPicture: PictureInPicture? get() = null


    val canRotate: Boolean get() = false


    fun rotate() {}





    val screenshots: Screenshots? get() = null
}





interface Screenshots {




    suspend fun save(): String
}


interface PictureInPicture {
    val active: Boolean

    fun toggle()
}


interface SystemLevel {
    fun get(): Double
    fun set(value01: Double)
}


interface ExternalPlayers {
    suspend fun list(): List<ExternalPlayerInfo>


    suspend fun open(playerId: String, url: String, title: String?, startMs: Long?, headers: Map<String, String>?)
}

data class ExternalPlayerInfo(val id: String, val name: String)

private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
private fun JsonObject.num(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()
private fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
private fun JsonObject.list(k: String): List<String>? = (this[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { s -> s.isString }?.content }


enum class SkipMarkersPref { Off, Button, Auto }


class PlaybackSettings(private val p: JsonObject) {
    val engine: EnginePref get() = EnginePref.of(p.str("engine"))
    val externalPlayerId: String? get() = p.str("externalPlayerId")
    val maxBitrateMbps: Double get() = p.num("maxBitrateMbps") ?: 0.0
    val audioLangs: List<String> get() = p.list("audioLangs") ?: emptyList()
    val subtitleLangs: List<String> get() = p.list("subtitleLangs") ?: emptyList()
    val subtitleMode: SubtitleMode get() = when (p.str("subtitleMode")) {
        "always" -> SubtitleMode.Always
        "default" -> SubtitleMode.Default
        "onlyForced" -> SubtitleMode.OnlyForced
        "none" -> SubtitleMode.None
        else -> SubtitleMode.Smart
    }
    val autoPlayNext: Boolean get() = p.bool("autoPlayNext") ?: true
    val skipMarkers: SkipMarkersPref get() = when (p.str("skipMarkers")) {
        "off" -> SkipMarkersPref.Off
        "auto" -> SkipMarkersPref.Auto
        else -> SkipMarkersPref.Button
    }

    val onlineMarkers: Boolean get() = p.bool("onlineMarkers") ?: true

    val stillWatchingAfter: Int get() = p.num(PLAYBACK_STILL_WATCHING_KEY)?.toInt()?.takeIf { it in PLAYBACK_STILL_WATCHING_CHOICES } ?: PLAYBACK_STILL_WATCHING_DEFAULT
    val seekStepSec: Double get() = p.num("seekStepSec") ?: 10.0
    val defaultRate: Double get() = p.num("defaultRate") ?: 1.0





    val cacheMiB: Int? get() = p.num(PLAYBACK_CACHE_KEY)?.toInt()?.takeIf { it > 0 && it in PLAYBACK_CACHE_CHOICES }


    val prebufferSec: Int? get() = p.num(PLAYBACK_PREBUFFER_KEY)?.toInt()?.takeIf { it > 0 && it in PLAYBACK_PREBUFFER_CHOICES }

    companion object {
        fun of(settings: JsonObject): PlaybackSettings = PlaybackSettings((settings["playback"] as? JsonObject) ?: JsonObject(emptyMap()))
    }
}


const val PLAYBACK_CACHE_KEY = "cacheMiB"


val PLAYBACK_CACHE_CHOICES: List<Int> = listOf(0, 256, 512, 1024, 2048)


const val PLAYBACK_PREBUFFER_KEY = "prebufferSec"


val PLAYBACK_PREBUFFER_CHOICES: List<Int> = listOf(0, 60, 180, 300, 600)


fun playbackPrebufferLabel(sec: Int): String = if (sec <= 0) "自动" else "${sec / 60} 分钟"


fun playbackCacheLabel(mib: Int): String = when {
    mib <= 0 -> "自动"
    mib >= 1024 && mib % 1024 == 0 -> "${mib / 1024} GB"
    else -> "$mib MB"
}

