package com.gugaart.ui.player

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.gugugaga.app.AppGraph
import com.gugugaga.core.EngineId
import com.gugugaga.app.player.EnginePref
import com.gugugaga.app.player.EngineSelect
import com.gugugaga.app.player.PlayRequest
import com.gugugaga.app.player.PlaybackSettings
import kotlinx.serialization.json.JsonPrimitive














fun engineShort(id: EngineId?): String = when (id) {
    EngineId.Exoplayer -> "EXO"
    EngineId.Vlc -> "VLC"
    EngineId.Mpv -> "MPV"
    EngineId.Web -> "WEB"
    null -> "—"
}


@Immutable
data class CoreOption(val pref: EnginePref, val label: String, val note: String)


val ANDROID_CORE_ORDER = listOf(EngineId.Exoplayer, EngineId.Vlc, EngineId.Mpv)


val DESKTOP_CORE_ORDER = listOf(EngineId.Mpv, EngineId.Vlc)


fun coreOptions(available: List<EngineId>, android: Boolean): List<CoreOption> = coreOptions(available, if (android) ANDROID_CORE_ORDER else DESKTOP_CORE_ORDER)





fun coreOptions(available: List<EngineId>, order: List<EngineId>): List<CoreOption> = buildList {
    add(CoreOption(EnginePref.Auto, "自动", "失败时自动切换"))
    for (e in order) if (e in available) add(
        when (e) {
            EngineId.Exoplayer -> CoreOption(EnginePref.Exoplayer, "EXO", "硬解 · 省电")
            EngineId.Vlc -> CoreOption(EnginePref.Vlc, "VLC", "网络容错")
            else -> CoreOption(EnginePref.Mpv, "MPV", "格式最全")
        },
    )
}


fun coreOptionsFor(play: PlaySession, graph: AppGraph): List<CoreOption> {
    val ctx = EngineSelect.selectContext(play.platform.platformFacts())

    return coreOptions(ctx.native, if (graph.deps.uiMode == com.gugugaga.ds.theme.UiMode.Desktop) DESKTOP_CORE_ORDER else ANDROID_CORE_ORDER)
}


fun currentEnginePref(graph: AppGraph): EnginePref = PlaybackSettings.of(graph.settings.value).engine


fun coreWordVisible(options: List<CoreOption>): Boolean = options.count { it.pref != EnginePref.Auto } >= 2





class EngineMemory(private val local: com.gugugaga.app.platform.LocalStore) {
    private val map = LinkedHashMap<String, String>()

    init {
        com.gugaart.ui.data.GugaPrefs.parseObject(local.get(KEY))?.forEach { (k, v) -> (v as? JsonPrimitive)?.takeIf { it.isString }?.let { map[k] = it.content } }
    }


    fun get(itemId: String, seriesId: String?): EnginePref? = (seriesId?.let { map[it] } ?: map[itemId])?.let(EnginePref::of)


    fun put(itemId: String, seriesId: String?, pref: EnginePref?) {
        for (k in listOfNotNull(seriesId, itemId)) {
            map.remove(k)
            if (pref != null) map[k] = pref.id
        }
        while (map.size > MAX) map.remove(map.keys.first())
        local.set(KEY, kotlinx.serialization.json.buildJsonObject { map.forEach { (k, v) -> put(k, JsonPrimitive(v)) } }.toString())
    }

    companion object {
        const val KEY = "gugaart.engines.v1"
        const val MAX = 300
    }
}





fun playbackFor(settings: kotlinx.serialization.json.JsonObject, film: EnginePref?, cacheMax: Int = PlaybackCache.maxMiB): PlaybackSettings {
    val stored = PlaybackSettings.of(settings).cacheMiB
    val cache = playbackCacheInUse(stored, cacheMax)
    if (film == null && cache == (stored ?: 0)) return PlaybackSettings.of(settings)
    val p = (settings["playback"] as? kotlinx.serialization.json.JsonObject) ?: kotlinx.serialization.json.JsonObject(emptyMap())
    val own = buildMap {
        film?.let { put("engine", JsonPrimitive(it.id)) }
        if (cache != (stored ?: 0)) put(com.gugugaga.app.player.PLAYBACK_CACHE_KEY, JsonPrimitive(cache))
    }
    return PlaybackSettings(kotlinx.serialization.json.JsonObject(p + own))
}


private fun seriesOf(graph: AppGraph, play: PlaySession): String? =
    if (play.remote == null) play.controller.value.item?.seriesId ?: graph.queries.cachedItem(play.homeItemId)?.seriesId
    else graph.queries.cachedItem(play.homeItemId)?.seriesId


private fun itemOf(play: PlaySession): String = if (play.remote == null) play.controller.currentItemId else play.homeItemId


fun filmEnginePref(play: PlaySession, graph: AppGraph): EnginePref =
    EngineMemory(graph.deps.local).get(itemOf(play), seriesOf(graph, play)) ?: currentEnginePref(graph)





fun shownEnginePref(pref: EnginePref, running: com.gugugaga.core.EngineId?): EnginePref {
    if (pref == EnginePref.Auto || running == null || pref.id == running.id) return pref
    return EnginePref.entries.firstOrNull { it.id == running.id } ?: pref
}


fun setEngineDefault(play: PlaySession, graph: AppGraph, pref: EnginePref) {
    graph.settings.patch("playback", "engine" to JsonPrimitive(pref.id))
    EngineMemory(graph.deps.local).put(itemOf(play), seriesOf(graph, play), null)
}


object PlayerRestart {

    var tick by mutableIntStateOf(0)
        private set

    private var pending: PlayRequest? = null


    internal fun take(): PlayRequest? = pending.also { pending = null }


    internal fun renew() {
        pending = null
        tick++
    }

    fun switchEngine(play: PlaySession, graph: AppGraph, pref: EnginePref) {
        val before = filmEnginePref(play, graph)

        EngineMemory(graph.deps.local).put(itemOf(play), seriesOf(graph, play), pref.takeIf { it != currentEnginePref(graph) })
        val c = play.controller
        val snap = c.value
        val running = snap.engineId
        val same = (pref == EnginePref.Auto && before == EnginePref.Auto) || (running != null && pref.id == running.id)
        if (same) return
        pending = PlayRequest(
            itemId = c.currentItemId,
            mediaSourceId = snap.sourceId,
            startMs = c.clock.value.positionMs.toLong().coerceAtLeast(0L),
            audioIndex = snap.audioIndex,

            subtitleIndex = snap.subtitleIndex ?: -1,


            engineChosen = pref != EnginePref.Auto,
        )

        play.remote?.let { r -> RemotePlay.handOff(RemoteHandoff(play.homeItemId, r.serverId, r.serverName, r.itemId, snap.sourceId)) }
        tick++
    }





    fun switchItem(play: PlaySession, graph: AppGraph, itemId: String, mediaSourceId: String?) {
        val at = play.controller.clock.value.positionMs.toLong().coerceAtLeast(0L)
        pending = PlayRequest(itemId = itemId, mediaSourceId = mediaSourceId?.takeIf { it.isNotEmpty() }, startMs = at)
        tick++
        graph.nav.replace(com.gugugaga.app.nav.Route.Play(itemId, mediaSourceId = mediaSourceId?.takeIf { it.isNotEmpty() }, startMs = at))
    }
}
