package com.gugaart.ui.player

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import com.gugaart.ui.data.ExtraStore
import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.player.PlaybackSettings
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.app.player.PlayerFormat
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.SkipMarkersPref
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ChapterInfo
import com.gugugaga.core.MarkerType
import com.gugugaga.core.SkipMarkers
import com.gugugaga.core.TimeRange
import com.gugugaga.core.msToTicks
import com.gugugaga.core.ticksToMs
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put








data class HandMark(val introStartMs: Long? = null, val introEndMs: Long? = null, val creditsFromEndMs: Long? = null) {
    val empty: Boolean get() = introStartMs == null && introEndMs == null && creditsFromEndMs == null
}

enum class MarkPart { IntroStart, IntroEnd, Credits }


fun handMarkKey(serverId: String?, item: BaseItemDto?): String? {
    if (item == null || item.type != "Episode") return null
    val series = item.seriesId?.takeIf { it.isNotEmpty() } ?: return null
    if (TvBoxRef.isTvBox(item.id)) return "tvbox|$series"
    if (serverId.isNullOrEmpty()) return null
    return "$serverId|$series|${item.parentIndexNumber ?: -1}"
}


class HandMarkMemory(private val store: LocalStore = ExtraStore) {
    private fun all(): LinkedHashMap<String, HandMark> {
        val out = LinkedHashMap<String, HandMark>()
        GugaPrefs.parseObject(store.get(KEY))?.forEach { (k, v) ->
            val o = v as? JsonObject ?: return@forEach
            fun ms(name: String): Long? = (o[name] as? JsonPrimitive)?.content?.toLongOrNull()?.takeIf { it >= 0 }
            val m = HandMark(ms("s"), ms("e"), ms("c"))
            if (!m.empty) out[k] = m
        }
        return out
    }

    fun get(key: String): HandMark? = all()[key]

    fun put(key: String, mark: HandMark) {
        val map = all()
        map.remove(key)
        if (!mark.empty) map[key] = mark
        while (map.size > MAX) map.remove(map.keys.first())
        if (map.isEmpty()) store.remove(KEY)
        else store.set(KEY, buildJsonObject {
            map.forEach { (k, m) ->
                put(k, buildJsonObject {
                    m.introStartMs?.let { put("s", it) }
                    m.introEndMs?.let { put("e", it) }
                    m.creditsFromEndMs?.let { put("c", it) }
                })
            }
        }.toString())
        HandMarks.version++
    }

    companion object {
        const val KEY = "gugaart.skipMarks.v1"
        const val MAX = 300
    }
}


object HandMarks {
    var version by mutableIntStateOf(0)
}


internal const val HIDDEN_MARKER = "GugaHidden"


fun applyHandMark(item: BaseItemDto, mark: HandMark): BaseItemDto {
    val hide = HashSet<String>()
    val added = ArrayList<ChapterInfo>()
    fun add(type: String, ms: Long) = added.add(ChapterInfo(startPositionTicks = msToTicks(ms), markerType = type))
    if (mark.introEndMs != null) {

        hide += MarkerType.IntroStart
        hide += MarkerType.IntroEnd
        mark.introStartMs?.let { add(MarkerType.IntroStart, it) }
        add(MarkerType.IntroEnd, mark.introEndMs)
    } else if (mark.introStartMs != null) {
        hide += MarkerType.IntroStart
        add(MarkerType.IntroStart, mark.introStartMs)
    }
    val run = item.runTimeTicks?.takeIf { it > 0 }?.let { ticksToMs(it) }
    val credits = mark.creditsFromEndMs?.let { d -> run?.let { it - d } }?.takeIf { it > (mark.introEndMs ?: 0L) }
    if (credits != null) {
        hide += MarkerType.CreditsStart
        add(MarkerType.CreditsStart, credits)
    }
    if (added.isEmpty()) return item
    val kept = item.chapters.orEmpty().map { if (it.markerType in hide) it.copy(markerType = HIDDEN_MARKER) else it }
    return item.copy(chapters = kept + added)
}


class HandMarksClient(
    private val inner: PlayerClient,
    private val serverId: String?,
    private val memory: HandMarkMemory = HandMarkMemory(),
) : PlayerClient by inner {
    override suspend fun getItem(itemId: String): BaseItemDto {
        val item = inner.getItem(itemId)
        val key = handMarkKey(serverId, item) ?: return item
        return memory.get(key)?.let { applyHandMark(item, it) } ?: item
    }
}


data class MarkResult(val mark: HandMark?, val refused: String? = null)


fun setHandMark(old: HandMark, part: MarkPart, atMs: Long, durationMs: Long): MarkResult {
    val at = atMs.coerceAtLeast(0L)
    return when (part) {
        MarkPart.IntroStart ->
            if (old.introEndMs != null && at >= old.introEndMs) MarkResult(null, "片头开始需早于片头结束")
            else MarkResult(old.copy(introStartMs = at))
        MarkPart.IntroEnd -> when {
            at <= (old.introStartMs ?: 0L) -> MarkResult(null, "片头结束需晚于片头开始")
            durationMs > 0 && at > durationMs / 2 -> MarkResult(null, "片头结束需在本集的前半段")
            else -> MarkResult(old.copy(introEndMs = at))
        }
        MarkPart.Credits -> when {
            durationMs <= 0 -> MarkResult(null, "时长未知，无法标记片尾")
            at < durationMs / 2 || at >= durationMs -> MarkResult(null, "片尾开始需在本集的后半段")
            else -> MarkResult(old.copy(creditsFromEndMs = durationMs - at))
        }
    }
}


fun markAt(mark: HandMark, part: MarkPart, durationMs: Long): Long? = when (part) {
    MarkPart.IntroStart -> mark.introStartMs
    MarkPart.IntroEnd -> mark.introEndMs
    MarkPart.Credits -> mark.creditsFromEndMs?.let { if (durationMs > it) durationMs - it else null }
}


fun withHandMarks(markers: SkipMarkers, mark: HandMark?, durationMs: Long): SkipMarkers {
    if (mark == null) return markers
    val intro = mark.introEndMs?.let { TimeRange(mark.introStartMs ?: 0L, it) } ?: markers.intro
    val credits = markAt(mark, MarkPart.Credits, durationMs)?.let { TimeRange(it, durationMs) } ?: markers.credits
    return markers.copy(intro = intro, credits = credits)
}


@Composable
internal fun handMarkKeyOf(play: PlaySession, snap: PlayerSnapshot): String? {
    val session by LocalGraph.current.session.session.collectAsState()
    return handMarkKey(play.remote?.serverId ?: session?.serverId, snap.item)
}


@Composable
fun shownMarkers(play: PlaySession, snap: PlayerSnapshot): SkipMarkers {
    val key = handMarkKeyOf(play, snap) ?: return snap.markers
    val duration = snap.resolved?.durationMs?.toLong() ?: 0L
    val version = HandMarks.version
    return remember(key, snap.markers, duration, version) { withHandMarks(snap.markers, HandMarkMemory().get(key), duration) }
}


private const val HAND_CREDITS_MIN_MS = 5 * 60_000L


fun handCreditsDue(positionMs: Double, durationMs: Double, fromEndMs: Long): Boolean =
    durationMs >= HAND_CREDITS_MIN_MS && fromEndMs <= durationMs / 2 && positionMs >= durationMs - fromEndMs





@Composable
fun HandCreditsApply(play: PlaySession) {
    val snap by play.controller.snapshot.collectAsState()
    val item = snap.item ?: return
    if (!TvBoxRef.isTvBox(item.id) || snap.markers.credits != null) return
    val fromEnd = remember(play, item.id) { handMarkKey(null, item)?.let { HandMarkMemory().get(it) }?.creditsFromEndMs } ?: return
    val g = LocalGraph.current
    val hasNext = snap.next != null
    LaunchedEffect(play, item.id, fromEnd, hasNext) {
        if (!hasNext) return@LaunchedEffect
        play.controller.engineFlow.first { it != null }
        fun current() = play.controller.clock.value

        play.controller.clock.first { it.durationMs >= HAND_CREDITS_MIN_MS && !handCreditsDue(it.positionMs, it.durationMs, fromEnd) && play.controller.currentItemId == item.id }
        play.controller.clock.first { handCreditsDue(current().positionMs, current().durationMs, fromEnd) }
        val s = PlaybackSettings.of(g.settings.value)
        if (play.controller.currentItemId == item.id && s.skipMarkers == SkipMarkersPref.Auto && s.autoPlayNext) play.controller.playNext(auto = true)
    }
}


fun markDoneText(part: MarkPart, pref: SkipMarkersPref, tvbox: Boolean): String {
    val scope = if (tvbox) "本剧" else "本季"
    return when {
        pref == SkipMarkersPref.Off -> "已记录。跳过片头片尾当前为关闭"
        tvbox && part == MarkPart.Credits && pref != SkipMarkersPref.Auto -> "已记录。此类剧集的片尾仅在自动跳过时生效"
        pref == SkipMarkersPref.Auto -> "${scope}从下一集起自动跳过"
        else -> "${scope}从下一集起显示跳过"
    }
}




class HandMarkEditor(
    private val play: PlaySession,
    private val key: String,
    private val duration: () -> Long,
    private val pref: SkipMarkersPref,
    private val tvbox: Boolean,
) {
    private val memory = HandMarkMemory()
    val mark: HandMark = memory.get(key) ?: HandMark()

    fun at(part: MarkPart): Long? = markAt(mark, part, duration())

    fun set(part: MarkPart, positionMs: Long, quiet: Boolean = false) {
        val r = setHandMark(mark, part, positionMs, duration())
        val next = r.mark ?: return play.flash(r.refused.orEmpty())
        memory.put(key, next)
        if (!quiet) play.flash(markDoneText(part, pref, tvbox))
    }

    fun clear() {
        memory.put(key, HandMark())
        play.flash("已清除本${if (tvbox) "剧" else "季"}的标记")
    }
}


@Composable
fun rememberHandMarkEditor(play: PlaySession, snap: PlayerSnapshot): HandMarkEditor? {
    val key = handMarkKeyOf(play, snap) ?: return null
    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    val version = HandMarks.version
    val pref = PlaybackSettings.of(settings).skipMarkers
    val known = snap.resolved?.durationMs?.toLong() ?: 0L

    val duration = { play.controller.clock.value.durationMs.toLong().takeIf { it > 0 } ?: known }
    return remember(play, key, known, pref, version) { HandMarkEditor(play, key, duration, pref, TvBoxRef.isTvBox(snap.itemId)) }
}


fun markValueText(part: MarkPart, mark: HandMark, positionMs: Long): String {
    val set = when (part) {
        MarkPart.IntroStart -> mark.introStartMs
        MarkPart.IntroEnd -> mark.introEndMs
        MarkPart.Credits -> mark.creditsFromEndMs
    }
    return when {
        set == null -> "设为当前位置 ${PlayerFormat.formatClock(positionMs)}"
        part == MarkPart.Credits -> "距结尾 ${PlayerFormat.formatClock(set)}"
        else -> PlayerFormat.formatClock(set)
    }
}

internal val MARK_TITLES = listOf(MarkPart.IntroStart to "片头开始", MarkPart.IntroEnd to "片头结束", MarkPart.Credits to "片尾开始")


@Composable
fun HandMarkRows(play: PlaySession, snap: PlayerSnapshot) {
    val editor = rememberHandMarkEditor(play, snap) ?: return
    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    val clock by play.controller.clock.collectAsState()
    val position = clock.positionMs.toLong()
    Column(Modifier.testTag("panel-skip")) {
        PanelSection("片头片尾")
        if (PlaybackSettings.of(settings).skipMarkers == SkipMarkersPref.Off) {
            BasicText("跳过片头片尾已关闭", Modifier.padding(vertical = 4.dp), style = Guga.song(Guga.player.note, color = Guga.colors.faint))
            PanelLink("开启自动跳过") { g.settings.patch("playback", "skipMarkers" to JsonPrimitive("auto")) }
        }
        for ((part, title) in MARK_TITLES) {
            PanelOption(title, editor.at(part) != null, { editor.set(part, position) }, sub = markValueText(part, editor.mark, position))
        }
        if (!editor.mark.empty) PanelLink("清除") { editor.clear() }
    }
}
