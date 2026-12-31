package com.gugaart.ui.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.TvVodDetail
import com.gugaart.ui.data.Rules
import com.gugugaga.app.nav.Route
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.core.currentTimeMillis
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.concurrent.Volatile




















data class TvBoxWatch(

    val item: String,
    val sub: String,
    val name: String,
    val pic: String?,
    val episodeName: String?,

    val line: Int,
    val episode: Int,
    val positionMs: Long,
    val at: Long,

    val no: Int? = null,

    val src: String? = null,

    val durationMs: Long? = null,

    val done: Boolean = false,

    val sources: List<TvBoxRef> = emptyList(),

    val smooth: Boolean? = null,
) {

    val playRef: TvBoxRef? get() = TvBoxRef.parse(item)?.let { r -> if (no != null) r.episodeNo(no) else r.play(line, episode) }





    val route: Route? get() =
        if (done && episodeName != null || TvBoxHub.removed(sub)) Route.Item(item) else playRef?.let { Route.Play(it.routeId, startMs = positionMs.takeIf { ms -> ms > RESUME_MIN_MS }) }


    val lineKey: TvBoxLineKey get() = TvBoxLineKey(src ?: item, line)


    internal val json: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildJsonObject {
            put("i", item); put("u", sub); put("n", name)
            pic?.let { put("p", it) }
            episodeName?.let { put("en", it) }
            put("l", line); put("e", episode); put("ms", positionMs); put("at", at)
            no?.let { put("no", it) }
            src?.let { put("src", it) }
            durationMs?.let { put("d", it) }
            if (done) put("f", 1)
            smooth?.let { put("ok", it) }
            if (sources.isNotEmpty()) put("s", buildJsonArray {
                for (r in sources) add(buildJsonArray { add(r.site); add(r.vod); if (r.sub != sub) add(r.sub) })
            })
        }.toString()
    }
}


internal fun tvboxFinished(positionMs: Long, durationMs: Long?): Boolean {
    if (durationMs == null || durationMs < 30_000) return false
    val left = durationMs - positionMs
    return left * 20 < durationMs && left <= 120_000
}


internal const val TAKES_OVER_MS = 60_000L


private const val SILENT_MS = 15_000L


private const val RESUME_MIN_MS = 5_000L


private val RELEASE_NAME = Regex("""(?<![a-z0-9])(2160p|1080p|720p|web-?dl|webrip|blu-?ray|remux|hevc|[xh]\.?26[45])(?![a-z0-9])|[._](19|20)[0-9]{2}(?=[._ (（【\[]|$)""", RegexOption.IGNORE_CASE)


private val EPISODE_MARK = Regex("""[0-9一二三四五六七八九十百]\s*[集期话回]""")
private val RELEASE_EPISODE = Regex("""s[0-9]{1,2}[._ ]?e([0-9]{1,4})(?![0-9])""", RegexOption.IGNORE_CASE)





internal fun tvboxSeenEpisode(w: TvBoxWatch): String? {
    val ep = w.episodeName?.trim()?.takeIf { it.isNotEmpty() } ?: return null

    if ((w.durationMs ?: 0) >= FILM_LONG_MS && JUST_NUMBER.matchEntire(ep)?.groupValues?.get(1) == "1") return null
    if (EPISODE_MARK.containsMatchIn(ep) || !RELEASE_NAME.containsMatchIn(ep)) return ep
    return RELEASE_EPISODE.find(ep)?.let { "第 ${it.groupValues[1].toInt()} 集" }
}

private const val FILM_LONG_MS = 75 * 60_000L


private val JUST_NUMBER = Regex("""(?:第\s*)?0*([1-9][0-9]{0,3})\s*集?""")





internal fun tvboxSettledEpisode(no: Int?, name: String?): Pair<Int?, String?> {
    val ep = name?.trim()?.takeIf { it.isNotEmpty() } ?: return no to name
    if (no == null) return null to name
    val said = (JUST_NUMBER.matchEntire(ep) ?: RELEASE_EPISODE.find(ep))?.groupValues?.get(1)?.toIntOrNull()

    if (said != null) return (if (said in 1900..2100 || said == tvboxPlainNumber(no)) no else tvboxWithPart(said, ep)) to name
    val film = RELEASE_NAME.containsMatchIn(ep) && !EPISODE_MARK.containsMatchIn(ep) && tvboxEpisodeNumber(ep, -1) == 0
    return if (film) 1 to null else no to name
}


internal fun tvboxSeenWords(w: TvBoxWatch): String = tvboxSeenEpisode(w)?.let { if (it[0].isDigit()) "已看至 $it" else "已看至$it" } ?: when {
    w.done -> "已看完"
    w.positionMs > RESUME_MIN_MS -> "已看至 ${Rules.clock(w.positionMs)}"
    else -> "最近打开"
}


private const val SHORT_MS = 600_000L

object TvBoxHistory {
    private const val KEY = "gugaart.tvbox.history.v1"
    private const val LOCK_KEY = "gugaart.tvbox.lock.v1"
    private const val MAX = 200


    private const val WITH_SOURCES = 50


    private val PRIVATE_ID = Regex("""\.(m3u8|mp4|mkv|flv|ts|avi|mov|mpd)(?![a-z0-9])|token|cookie|passw|secret|signature|credential|api_?key|\b(auth|sign|authorization)\b""", RegexOption.IGNORE_CASE)

    private var local: LocalStore? = null

    var entries: List<TvBoxWatch> by mutableStateOf(emptyList())
        private set


    var locks: Map<String, TvBoxLineKey> by mutableStateOf(emptyMap())
        private set

    fun bind(store: LocalStore) {
        if (local != null) return
        local = store
        entries = read(store.get(KEY))
        locks = readLocks(store.get(LOCK_KEY))
    }


    internal fun clear() {
        entries = emptyList()
        locks = emptyMap()
        local = null
        beat = null
        player = 0
        taken = 0
        removals = 0
        removed = emptyMap()
    }


    @Volatile
    private var removals = 0

    @Volatile
    private var removed: Map<String, Int> = emptyMap()
    private const val ALL = ""


    internal fun removalsNow(): Int = removals

    private fun noteRemoved(keys: List<String>) {
        removed = removed + keys.associateWith { removals + 1 }
        removals++
    }


    private fun nameMark(sub: String, name: String): String? = tvboxTitleKey(name).takeIf { it.isNotEmpty() }?.let { "$sub|$it" }


    private fun isLive(ref: TvBoxRef?): Boolean = ref?.site?.startsWith(LIVE_SITE) == true




    private class Beat(val ref: TvBoxRef, val positionMs: Long, val at: Long, val player: Int, val played: Long) {

        var overshot = false
    }

    private var beat: Beat? = null
    private var player = 0


    fun playerOpened() {
        player++
    }


    internal fun beating(): String? = beat?.takeIf { currentTimeMillis() - it.at < SILENT_MS }?.ref?.routeId

    private var taken = 0





    internal fun takeLeftAt(): String? {
        if (taken == player) return null
        taken = player
        return beat?.takeIf { it.player == player }?.ref?.routeId
    }


    fun record(ref: TvBoxRef, positionMs: Long, now: Long = currentTimeMillis(), since: Int? = null) {
        if (isLive(ref)) return
        val pos = positionMs.coerceAtLeast(0)
        val id = ref.routeId
        val duration = TvBoxPlaying.durationMs(id)
        val finished = tvboxFinished(pos, duration)
        val before = beat
        val gone = if (before == null) SILENT_MS else (now - before.at).coerceAtLeast(0)

        val going = before != null && before.ref == ref && before.player == player && gone < SILENT_MS
        val played = if (going) before.played + (pos - before.positionMs).coerceIn(0, gone) else pos
        val beat = Beat(ref, pos, now, player, if (finished) 0 else played).also { this.beat = it }

        val work = ref.item
        val itemId = work.routeId
        val d = TvBoxDetails.get(ref)
        val linked = find(work)

        val name = TvBoxIdentities.of(work)?.shown ?: TvBoxDetails.titleOf(work) ?: linked?.name?.takeIf { it.isNotEmpty() } ?: d?.name.orEmpty()
        if (name.isEmpty()) return
        if (since != null && listOfNotNull(ALL, itemId, nameMark(ref.sub, name)).any { (removed[it] ?: 0) > since }) return
        val key = tvboxTitleKey(name)
        val old = linked ?: entries.firstOrNull { it.sub == ref.sub && key.isNotEmpty() && tvboxTitleKey(it.name) == key }
        val same = old != null && isAbout(old, ref, d)

        if (same && duration != null && duration < SHORT_MS && duration * 2 < (old.durationMs ?: old.positionMs)) return

        val list = if (ref.no != null) TvBoxWorks.list(work) else TvBoxEpisodeList.EMPTY
        if (finished) beat.overshot = going && before.overshot || same && linked != null && !old.done

        val back = going && before.overshot && !finished && pos > gone + RESUME_MIN_MS
        if (old != null && !back && !takesOver(old, linked != null, same, ref, d, list, pos, played, finished, before, now)) return

        val next = if (finished) nextOf(ref, d, list) else null
        val spot = next ?: ref
        val playing = TvBoxPlaying.of(id)
        val sources = (listOfNotNull(playing?.source?.item) + TvBoxAlternatives.of(work) + listOfNotNull(linked?.let { TvBoxRef.parse(it.item) }))
            .filter { it != work && storable(it) }.distinct().take(TvBoxWorks.MAX_ALTS)
        val no = spot.no
        val w = if (no != null) {

            val label = list.episode(no)?.label ?: old?.episodeName?.takeIf { old.no == no } ?: tvboxNumberLabel(no)
            TvBoxWatch(
                item = itemId,
                sub = ref.sub,
                name = name,
                pic = d?.pic ?: TvBoxCardArt.known(ref) ?: old?.pic,

                episodeName = label.takeIf { list.episodes.size > 1 || list.episodes.isEmpty() && old?.episodeName != null || d != null && tvboxLooksSeries(d.typeName, d.remarks) },
                line = playing?.line ?: old?.line?.takeIf { same } ?: 0,
                episode = playing?.index ?: old?.episode?.takeIf { same } ?: 0,
                positionMs = pos,
                at = now,
                no = no,
                src = if (playing != null) playing.source.item.routeId.takeIf { it != itemId } else old?.src?.takeIf { same },
            )
        } else {
            val line = spot.line ?: 0
            val ep = spot.episode ?: 0
            TvBoxWatch(
                item = itemId,
                sub = ref.sub,
                name = name,
                pic = d?.pic ?: TvBoxCardArt.known(ref) ?: old?.pic,
                episodeName = d?.lines?.getOrNull(line)?.episodes?.takeIf { it.size > 1 }?.getOrNull(ep)?.name?.let(::tvboxFileTitle),
                line = line,
                episode = ep,
                positionMs = pos,
                at = now,
            )
        }.let { w ->
            w.copy(
                positionMs = if (finished) 0 else pos,
                durationMs = if (next != null) null else duration ?: old?.durationMs?.takeIf { same },
                done = finished && next == null,
                sources = sources,
                smooth = old?.smooth?.takeIf { same && next == null && old.lineKey == w.lineKey },
            )
        }

        if (old != null && old === entries.firstOrNull() && old == w.copy(at = old.at)) return

        val alts = TvBoxAlternatives.of(work).mapTo(HashSet()) { it.item.routeId }
        val rest = entries.filterNot { it === old || it.item == itemId || (it.sub == w.sub && (it.item in alts || key.isNotEmpty() && tvboxTitleKey(it.name) == key)) }
        entries = (listOf(w) + rest).take(MAX).mapIndexed { i, e -> if (i >= WITH_SOURCES && e.sources.isNotEmpty()) e.copy(sources = emptyList()) else e }
        save()
    }








    private fun takesOver(
        old: TvBoxWatch, linked: Boolean, same: Boolean, ref: TvBoxRef, d: TvVodDetail?, list: TvBoxEpisodeList,
        pos: Long, played: Long, finished: Boolean, before: Beat?, now: Long,
    ): Boolean {
        if (same && linked) return when {
            finished -> true
            old.done -> played >= TAKES_OVER_MS
            else -> pos > RESUME_MIN_MS || old.positionMs <= RESUME_MIN_MS
        }
        if (d != null && numberOf(ref, d) == null && episodeNoOf(old) != null && (TvBoxPlaying.durationMs(ref.routeId) ?: played) < SHORT_MS) return false
        if (finished || played >= TAKES_OVER_MS) return true
        return before != null && before.player == player && before.ref.item == ref.item && now - before.at < 60_000 && isAbout(old, before.ref, d) && nextOf(before.ref, d, list) == ref
    }


    private fun numberOf(ref: TvBoxRef, d: TvVodDetail?): Int? =
        ref.no ?: d?.lines?.getOrNull(ref.line ?: 0)?.let { tvboxLineNumbers(it.episodes).getOrNull(ref.episode ?: 0) }


    private fun isAbout(w: TvBoxWatch, ref: TvBoxRef, d: TvVodDetail?): Boolean {
        if (ref.no == null && w.no == null && w.item == ref.item.routeId && w.line == (ref.line ?: 0) && w.episode == (ref.episode ?: 0)) return true
        return numberOf(ref, d)?.let { it == episodeNoOf(w) } == true
    }


    private fun nextOf(ref: TvBoxRef, d: TvVodDetail?, list: TvBoxEpisodeList): TvBoxRef? {
        ref.no?.let { no -> return list.playable.firstOrNull { tvboxOrder(it.number) > tvboxOrder(no) }?.let { ref.item.episodeNo(it.number) } }
        val line = ref.line ?: 0
        val ep = ref.episode ?: 0
        val numbers = tvboxLineNumbers(d?.lines?.getOrNull(line)?.episodes ?: return null)
        if (numbers.getOrNull(ep) == null) return null
        return (ep + 1..numbers.lastIndex).firstOrNull { numbers[it] != null }?.let { ref.item.play(line, it) }
    }





    private fun find(item: TvBoxRef): TvBoxWatch? {
        val work = item.item
        val id = work.routeId
        entries.firstOrNull { it.item == id }?.let { return it }
        val known = TvBoxAlternatives.registered(work).mapTo(HashSet()) { it.routeId }
        return entries.firstOrNull { it.no != null && (it.src == id || work in it.sources || it.item in known) }
    }


    internal fun sourcesOf(item: TvBoxRef): List<TvBoxRef> {
        val work = item.item
        val id = work.routeId
        val w = entries.firstOrNull { it.item == id } ?: entries.firstOrNull { it.src == id || work in it.sources } ?: return emptyList()
        return (listOfNotNull(TvBoxRef.parse(w.src), TvBoxRef.parse(w.item)) + w.sources).filter { it != work }.distinct().take(TvBoxWorks.MAX_ALTS)
    }


    internal fun storable(ref: TvBoxRef): Boolean =
        ref.vod.length <= 300 && !isLive(ref) && PanPlace.parse(ref.site) == null && !PRIVATE_ID.containsMatchIn(ref.vod)


    internal fun playedLast(c: TvBoxCandidate): Boolean {
        val source = c.source.routeId
        return entries.any { it.line == c.line && it.episode == c.index && (it.src ?: it.item) == source && it.smooth != false }
    }





    fun episodeNoOf(w: TvBoxWatch, detail: TvVodDetail? = TvBoxRef.parse(w.item)?.let { TvBoxDetails.get(it) }): Int? {
        w.no?.let { return it }
        val eps = detail?.lines?.getOrNull(w.line)?.episodes ?: return null
        return tvboxLineNumbers(eps).getOrNull(w.episode)
    }


    fun positionMs(play: TvBoxRef): Long? {
        val no = play.no
        val w = (if (no != null) find(play) else entries.firstOrNull { it.item == play.item.routeId }) ?: return null
        if (w.positionMs <= RESUME_MIN_MS) return null
        val hit = if (no != null) {
            episodeNoOf(w) == no
        } else {
            w.src == null && w.line == (play.line ?: 0) && w.episode == (play.episode ?: 0)
        }
        return if (hit) w.positionMs else null
    }


    fun lastLine(item: TvBoxRef): Int? = entries.firstOrNull { it.item == item.routeId }?.takeIf { it.src == null }?.line

    fun of(item: TvBoxRef): TvBoxWatch? = find(item)





    fun recent(sub: String, n: Int = 20): List<TvBoxWatch> {
        val all = entries
        recentMemo?.let { m -> if (m.first === all && m.second == "$sub|$n") return m.third }
        val out = ArrayList<TvBoxWatch>()
        val keys = ArrayList<String>()
        for (w in all) {
            if (w.sub != sub) continue
            val k = tvboxTitleKey(w.name)
            val same = keys.indices.any { i ->
                keys[i] == k || (keys[i].isNotEmpty() && tvboxAnchorTitle(w.name, keys[i]) != null) || (k.isNotEmpty() && tvboxAnchorTitle(out[i].name, k) != null)
            }
            if (same) continue
            out += w
            keys += k
            if (out.size >= n) break
        }
        recentMemo = Triple(all, "$sub|$n", out)
        return out
    }

    private var recentMemo: Triple<List<TvBoxWatch>, String, List<TvBoxWatch>>? = null

    fun remove(item: String) {
        val (gone, rest) = entries.partition { it.item == item }
        noteRemoved(gone.flatMap { w -> listOfNotNull(w.item, w.src, nameMark(w.sub, w.name)) + w.sources.map { it.routeId } })
        entries = rest
        save()
    }


    fun removeAll() {
        noteRemoved(listOf(ALL))
        entries = emptyList()
        save()
    }


    fun lockOf(work: TvBoxRef): TvBoxLineKey? = locks[work.item.routeId]


    fun setLock(work: TvBoxRef, key: TvBoxLineKey?) {
        val id = work.item.routeId
        val rest = locks - id
        locks = if (key == null) rest else (rest + (id to key)).entries.toList().takeLast(MAX).associate { it.key to it.value }
        val obj = buildJsonObject {
            for ((k, v) in locks) put(k, buildJsonObject { put("s", v.source); put("l", v.line) })
        }
        local?.set(LOCK_KEY, obj.toString())
    }

    private fun save() {
        local?.set(KEY, write(entries))
    }

    internal fun write(list: List<TvBoxWatch>): String = list.joinToString(",", "[", "]") { it.json }

    internal fun read(raw: String?): List<TvBoxWatch> {
        if (raw.isNullOrBlank()) return emptyList()
        val all = runCatching { Json.parseToJsonElement(raw) as JsonArray }.getOrNull() ?: return emptyList()

        return all.mapNotNull { e -> runCatching { readOne(e.jsonObject) }.getOrNull() }
    }

    private fun readOne(o: JsonObject): TvBoxWatch? {
        val item = o["i"]?.jsonPrimitive?.content ?: return null

        if (isLive(TvBoxRef.parse(item))) return null
        val sub = o["u"]?.jsonPrimitive?.content ?: return null

        val (no, episodeName) = tvboxSettledEpisode(o["no"]?.jsonPrimitive?.intOrNull, o["en"]?.jsonPrimitive?.content?.let(::tvboxFileTitle))
        return TvBoxWatch(
            item = item,
            sub = sub,
            name = o["n"]?.jsonPrimitive?.content ?: return null,
            pic = o["p"]?.jsonPrimitive?.content,
            episodeName = episodeName,
            line = o["l"]?.jsonPrimitive?.intOrNull ?: 0,
            episode = o["e"]?.jsonPrimitive?.intOrNull ?: 0,
            positionMs = o["ms"]?.jsonPrimitive?.longOrNull ?: 0,
            at = o["at"]?.jsonPrimitive?.longOrNull ?: 0,
            no = no,
            src = o["src"]?.jsonPrimitive?.content,
            durationMs = o["d"]?.jsonPrimitive?.longOrNull,
            done = o["f"]?.jsonPrimitive?.intOrNull == 1,
            sources = (o["s"] as? JsonArray).orEmpty().mapNotNull { e ->
                val r = e.jsonArray.map { it.jsonPrimitive.content }
                if (r.size < 2) null else TvBoxRef(r.getOrElse(2) { sub }, r[0], r[1])
            },
            smooth = o["ok"]?.jsonPrimitive?.booleanOrNull,
        )
    }

    internal fun readLocks(raw: String?): Map<String, TvBoxLineKey> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            (Json.parseToJsonElement(raw) as JsonObject).mapNotNull { (k, v) ->
                val o = v.jsonObject
                val s = o["s"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val l = o["l"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                k to TvBoxLineKey(s, l)
            }.toMap()
        }.getOrDefault(emptyMap())
    }
}
