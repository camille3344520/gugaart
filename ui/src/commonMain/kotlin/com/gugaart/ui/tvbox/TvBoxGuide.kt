package com.gugaart.ui.tvbox

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.gugaart.tvbox.TvBoxEpg
import com.gugaart.tvbox.TvProgramme
import com.gugaart.tvbox.decodeText
import com.gugugaga.app.platform.localUtcOffsetMs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull





internal object TvBoxGuide {

    var clock: () -> Long = { com.gugugaga.core.currentTimeMillis() }

    private val answers = HashMap<String, List<TvProgramme>>()
    private val tables = HashMap<String, Map<String, List<TvProgramme>>>()
    private val failed = HashMap<String, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = HashMap<String, Deferred<Map<String, List<TvProgramme>>?>>()

    private const val TIMEOUT_MS = 6_000L
    private const val AGAIN_MS = 600_000L
    private const val DAY_MS = 86_400_000L

    fun clear() {
        answers.clear()
        tables.clear()
        failed.clear()
        running.values.forEach { it.cancel() }
        running.clear()
    }

    private fun local(): Long = clock().let { it + localUtcOffsetMs(it) }


    fun minute(): Int = (local().mod(DAY_MS) / 60_000L).toInt()


    fun has(sub: String, index: Int): Boolean = TvBoxLives.guideAddress(sub, index)?.let(TvBoxEpg::usable) == true

    suspend fun of(sub: String, index: Int, channel: String): List<TvProgramme> {
        val address = TvBoxLives.guideAddress(sub, index)?.takeIf(TvBoxEpg::usable) ?: return emptyList()
        val at = local()
        val day = at.floorDiv(DAY_MS)
        val tvg = TvBoxLives.channel(sub, index, channel)?.tvgId
        val template = TvBoxEpg.isTemplate(address)
        val key = if (template) "$sub|$index|$day|$channel" else "$sub|$index|$day"
        val name = TvBoxEpg.epgName(channel)
        fun pick(table: Map<String, List<TvProgramme>>) = tvg?.let(table::get) ?: table[name].orEmpty()
        if (template) answers[key]?.let { return it } else tables[key]?.let { return pick(it) }
        if (failed[key]?.let { clock() - it < AGAIN_MS } == true) return emptyList()
        val asking = running.getOrPut(key) {
            val url = if (template) TvBoxEpg.fill(address, channel, tvg, civil(day)) else address
            val wanted = if (template) emptySet() else TvBoxLives.cached(sub, index).orEmpty().flatMapTo(HashSet()) { g -> g.channels.flatMap { listOfNotNull(TvBoxEpg.epgName(it.name), it.tvgId) } }
            val offset = localUtcOffsetMs(clock())
            scope.async { load(url) { text -> if (template) mapOf(name to TvBoxEpg.fromJson(text)) else TvBoxEpg.fromXmltv(text, day, offset, wanted) } }
        }
        val table = asking.await()
        running.remove(key)
        if (table == null) {
            failed[key] = clock()
            return emptyList()
        }
        if (template) return table.getValue(name).also { answers[key] = it }
        tables[key] = table
        return pick(table)
    }


    private suspend fun load(url: String, read: (String) -> Map<String, List<TvProgramme>>): Map<String, List<TvProgramme>>? = try {
        withTimeoutOrNull(TIMEOUT_MS) { TvBoxHub.http.getAtMost(url, emptyMap(), TvBoxEpg.MAX_BYTES) }
            ?.takeIf { it.status in 200..299 && !it.cut }
            ?.let { read(decodeText(it.body, it.headers["content-type"])) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun civil(epochDay: Long): String {
        val (y, m, d) = com.gugaart.ui.components.civilFromEpochDay(epochDay)
        fun two(v: Int) = if (v < 10) "0$v" else v.toString()
        return "$y-${two(m)}-${two(d)}"
    }
}


internal class TvGuideNow(val channel: String, val now: TvProgramme?, val next: TvProgramme?, val list: List<TvProgramme> = emptyList()) {
    val nowLine: String? get() = now?.let { "正在播出 ${TvBoxEpg.clock(it.start)}–${TvBoxEpg.clock(it.end)} ${it.title}" }
    val nextLine: String? get() = next?.let { "接下来 ${TvBoxEpg.clock(it.start)} ${it.title}" }
}




@Composable
internal fun rememberTvGuide(sub: String, index: Int, channel: String?, restMs: Long = 0): TvGuideNow? {
    var got by remember(sub, index) { mutableStateOf<Pair<String, List<TvProgramme>>?>(null) }
    var minute by remember { mutableIntStateOf(TvBoxGuide.minute()) }
    val ready = TvBoxLives.cached(sub, index) != null
    LaunchedEffect(sub, index, channel, ready) {
        if (channel == null || !ready || !TvBoxGuide.has(sub, index)) return@LaunchedEffect
        delay(restMs)
        got = channel to TvBoxGuide.of(sub, index, channel)
        minute = TvBoxGuide.minute()
    }
    val (name, list) = got ?: return null
    LaunchedEffect(got) {
        while (true) {
            delay(30_000)
            minute = TvBoxGuide.minute()
        }
    }
    val (now, next) = TvBoxEpg.nowNext(list, minute)
    return TvGuideNow(name, now, next, list)
}


@Composable
internal fun TvBoxGuideText(place: TvBoxLives.Place, style: TextStyle, modifier: Modifier = Modifier) {
    val index = place.ref.site.removePrefix(LIVE_SITE).toIntOrNull() ?: return
    val g = rememberTvGuide(place.ref.sub, index, place.name)?.takeIf { it.channel == place.name } ?: return
    val words = listOfNotNull(g.now?.let { "${TvBoxEpg.clock(it.start)} ${it.title}" }, g.nextLine)
    if (words.isNotEmpty()) BasicText(words.joinToString(" · "), modifier.testTag("tvbox-guide"), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
