package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.gugaart.ui.data.GugaPrefs
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.TrackOption
import com.gugugaga.app.player.Tracks
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EngineId
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put











fun secondSubtitleChoices(snap: PlayerSnapshot, engine: EngineId?): List<TrackOption> {
    if (engine != EngineId.Mpv) return emptyList()
    val r = snap.resolved ?: return emptyList()
    return orderedSubtitles(snap).filter { t ->
        val i = t.index ?: return@filter false
        i != snap.subtitleIndex && Tracks.engineSubtitleId(r.mediaSource, r, engine, i) != null
    }
}


fun secondSubtitleEngineId(snap: PlayerSnapshot, engine: EngineId?, index: Int?): String? {
    if (index == null || engine == null || index == snap.subtitleIndex) return null
    val r = snap.resolved ?: return null
    return Tracks.engineSubtitleId(r.mediaSource, r, engine, index)
}





fun pickSecondSubtitle(remembered: SubChoice?, subs: List<SubTrack>, primary: Int?): Int? {
    if (remembered == null || remembered.off) return null
    val pool = subs.filter { it.index != primary }
    val kind = chineseKindOf(SubTrack(-1, remembered.language, remembered.title))
    val same = pool.firstOrNull { it.language == remembered.language && it.title == remembered.title }
        ?: kind?.let { k -> pool.firstOrNull { chineseKindOf(it) == k } }
        ?: pool.firstOrNull { kind == null && !remembered.language.isNullOrEmpty() && it.language == remembered.language && chineseKindOf(it) == null }
    return same?.index
}


class SecondSubtitleMemory(private val local: LocalStore) {
    private val map = LinkedHashMap<String, String>()

    init {
        GugaPrefs.parseObject(local.get(KEY))?.forEach { (k, v) -> (v as? JsonPrimitive)?.takeIf { it.isString }?.let { map[k] = it.content } }
    }

    fun get(key: String): SubChoice? = SubChoice.decode(map[key])

    fun put(key: String, choice: SubChoice) {
        map.remove(key)
        map[key] = choice.encode()
        while (map.size > MAX) map.remove(map.keys.first())
        local.set(KEY, buildJsonObject { map.forEach { (k, v) -> put(k, v) } }.toString())
    }

    companion object {
        const val KEY = "gugaart.subtitles2.v1"
        const val MAX = 300
    }
}


internal fun subTracksOf(snap: PlayerSnapshot): List<SubTrack> =
    snap.resolved?.mediaSource?.mediaStreams.orEmpty().filter { it.type == "Subtitle" }
        .map { SubTrack(it.index, it.language, it.title ?: it.displayTitle, it.isExternal == true, it.isDefault == true) }


class SecondSubtitleRow(val labels: List<String>, val at: Int, val names: List<com.gugaart.ui.data.TrackName>, val pick: (Int) -> Unit) {

    val below: String? get() = names.getOrNull(at - 1)?.takeIf { n -> names.count { it.plain == n.plain } > 1 }?.below
}

@Composable
fun rememberSecondSubtitleRow(play: PlaySession, snap: PlayerSnapshot): SecondSubtitleRow? {
    val engine by play.controller.engineFlow.collectAsState()
    if (engine?.secondarySubtitle == null) return null
    val choices = secondSubtitleChoices(snap, engine?.id)
    if (choices.isEmpty()) return null
    val current = play.secondSubtitleIndex
    val names = choices.map { trackLabel(snap, it, "Subtitle") }
    return SecondSubtitleRow(

        listOf("关") + names.map { n -> if (names.count { it.text == n.text } > 1) n.line else n.text },
        choices.indexOfFirst { it.index == current }.let { if (it < 0) 0 else it + 1 },
        names,
    ) { i -> play.chooseSecondSubtitle(if (i <= 0) null else choices.getOrNull(i - 1)?.index) }
}





@Composable
fun RememberSecondSubtitleApply(play: PlaySession) {
    val g = LocalGraph.current
    val engine by play.controller.engineFlow.collectAsState()
    val snap by play.controller.snapshot.collectAsState()
    val memory = remember(g) { SecondSubtitleMemory(g.deps.local) }
    val control = engine?.secondarySubtitle

    play.onSecondSubtitleChosen = { index ->
        val s = play.controller.value
        memory.put(s.item?.seriesId ?: s.itemId, SubChoice.of(subTracksOf(s).firstOrNull { it.index == index }))
    }

    val sourceKey = snap.itemId + "|" + snap.resolved?.mediaSource?.id
    val ready = snap.phase == PlayPhase.Ready && snap.resolved != null && snap.item != null
    LaunchedEffect(sourceKey, ready, control != null) {
        if (!ready || control == null) return@LaunchedEffect
        if (play.secondChosenFor == sourceKey) return@LaunchedEffect
        val s = play.controller.value
        play.secondSubtitleIndex = pickSecondSubtitle(memory.get(s.item?.seriesId ?: s.itemId), subTracksOf(s), s.subtitleIndex)
            ?.takeIf { secondSubtitleEngineId(s, engine?.id, it) != null }
    }

    val id = secondSubtitleEngineId(snap, engine?.id, play.secondSubtitleIndex)
    LaunchedEffect(control, id, snap.resolved?.mediaSource?.id) {
        control?.select(id)
    }
}
