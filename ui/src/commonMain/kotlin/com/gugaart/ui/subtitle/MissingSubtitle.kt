package com.gugaart.ui.subtitle

import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.data.GugaSettingsStore
import com.gugaart.ui.player.SubtitleMemory
import com.gugaart.ui.player.dialogueIsChinese
import com.gugaart.ui.tvbox.TitleWords
import com.gugaart.ui.tvbox.TvBoxIdentities
import com.gugaart.ui.tvbox.TvBoxPlaying
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.tvboxFactsNow
import com.gugaart.ui.tvbox.tvboxKnownItem
import com.gugaart.ui.tvbox.tvboxWordsKey
import com.gugugaga.app.AppGraph
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ExternalSubtitleTrack
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.ResolvedPlayback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeMark
import kotlin.time.TimeSource














internal data class MissingFacts(

    val names: List<String> = emptyList(),

    val chinese: Boolean = false,

    val siteLine: Boolean = false,
    val live: Boolean = false,

    val burned: Boolean = false,
)

private val RAW = Regex("生肉|无字幕|无中字|未加字幕")
private val BURNED = Regex("(?i)中字|中文字幕|双语字幕|中英字幕|中英双语|双字|内嵌|硬字幕|硬中|熟肉|国语版|国语配音|国配|中配|普通话|简[体中日英]|繁[体中日英]|(?<![a-z])(?:chs|cht|jpsc|jptc)(?![a-z])")


internal fun missingSkipWhy(f: MissingFacts): String? = when {
    f.live -> "直播"
    f.chinese -> "中文对白"
    f.burned -> "画面里已经有字幕"
    f.names.any { RAW.containsMatchIn(it) } -> null
    f.names.any { BURNED.containsMatchIn(it) } -> "画面里已经有字幕"
    f.siteLine -> "网站线路，画面里一般有字幕"
    else -> null
}


internal fun sequelConflict(title: String?, candidate: String): Boolean {
    val t = title?.trim()?.takeIf { it.length >= 2 } ?: return false
    val at = candidate.indexOf(t, ignoreCase = true).takeIf { it >= 0 } ?: return false
    return SEQUEL.containsMatchIn(candidate.substring(at + t.length))
}

private val SEQUEL = Regex("^[ ._-]?(?:[2-9](?![0-9]|[ ._-]?[pPkK](?![a-z])|\\.[0-9](?![0-9]))|(?:II|III|IV|VI?|VI{2,3})(?![A-Za-z])|第?[二三四五六七八九](?:部|$|[ ._-]))")


private const val FIT_MIN_MS = 5 * 60_000L





internal fun subtitleFits(cues: List<Cue>, durationMs: Long?): Boolean {
    val d = durationMs?.takeIf { it >= FIT_MIN_MS } ?: return true
    if (cues.size < 10) return false

    val ends = cues.map { it.endMs }.sorted()
    val last = ends[((ends.size - 1) * 0.98).toInt()]
    return last <= d + 90_000 && last >= d * 55 / 100
}


internal class MissingFound(val hit: SubtitleHit, val score: SmartScore, val text: String, val format: SubFormat, val session: SubtitleSearchSession) {
    val cues: List<Cue> by lazy { SubtitleCues.parse(text, format) }
}


private const val MAX_TRIES = 6





internal suspend fun findMissingSubtitle(
    target: SubtitleTarget,
    net: SubtitleNet,
    langs: List<String>,
    aliases: (suspend () -> List<String>)?,
    durationMs: Long? = null,
    skip: Set<String> = emptySet(),
    stillWanted: () -> Boolean = { true },
    onSession: (SubtitleSearchSession) -> Unit = {},
): MissingFound? {
    val s = SubtitleSearchSession(target, null, net, online = true, subtitleLangs = langs, aliasSource = aliases)
    onSession(s)
    s.run(previewResults = false)
    val tried = HashSet(skip)
    var asked = false
    var left = MAX_TRIES
    var english: MissingFound? = null
    while (left > 0 && stillWanted()) {
        val best = missingSubtitlePick(s.smartHits, s.smartFile(), tried)
        if (best == null) {
            if (asked) break
            asked = true
            if (!s.searchOtherNames()) break
            continue
        }
        tried += best.hit.key
        left--
        val got = try {
            s.fetchText(best.hit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

            continue
        }
        val found = MissingFound(best.hit, best.score, got.first, got.second, s)
        if (!subtitleFits(found.cues, durationMs)) continue
        when (subtitleScriptOf(found.cues)) {
            SubScript.Foreign -> continue
            SubScript.English -> if (english == null) english = MissingFound(best.hit.copy(lang = SubLang.English), best.score, got.first, got.second, s)
            else -> {
                s.apply = null
                return found
            }
        }
    }
    s.apply = null
    return english
}


internal class AheadSubtitle(val found: MissingFound, val track: LocalSubtitle) {

    val quietIndex: Int get() = -track.index
}




class SubtitleAhead internal constructor(private val scope: CoroutineScope, private val find: suspend (String) -> MissingFound?) {
    private val jobs = LinkedHashMap<String, Deferred<AheadSubtitle?>>()
    private val began = HashMap<String, TimeMark>()

    fun start(id: String) {
        if (id in jobs) return
        began[id] = TimeSource.Monotonic.markNow()
        jobs[id] = kept[id]?.takeIf { LocalSubtitles.find(it.track.index)?.itemId == id }?.let { CompletableDeferred(it) } ?: scope.async {
            val f = try {
                find(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: return@async null
            val t = LocalSubtitles.add(id, f.text, f.format, SubtitleAutoBest.autoLocalLabel(f.hit), localLang(f.hit), quiet = true)
            if (LocalSubtitles.urlOf(t) == null) null else AheadSubtitle(f, t).also {
                kept[id] = it
                while (kept.size > LocalSubtitles.MAX) kept.remove(kept.keys.first())
            }
        }
        while (jobs.size > KEEP) jobs.keys.first().let { old ->
            jobs.remove(old)?.cancel()
            began.remove(old)
        }
    }


    internal suspend fun awaitUntil(id: String, totalMs: Long): AheadSubtitle? = await(id, totalMs - (began[id]?.elapsedNow()?.inWholeMilliseconds ?: 0))


    internal suspend fun await(id: String, maxMs: Long): AheadSubtitle? {
        val j = jobs[id] ?: return null
        if (maxMs <= 0 || j.isCompleted) return now(id)
        withTimeoutOrNull(maxMs) { j.join() }
        return now(id)
    }


    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun now(id: String): AheadSubtitle? {
        val j = jobs[id]?.takeIf { it.isCompleted && !it.isCancelled } ?: return null
        return if (j.getCompletionExceptionOrNull() == null) j.getCompleted() else null
    }

    companion object {

        var off = false

        private const val KEEP = 4


        private val kept = LinkedHashMap<String, AheadSubtitle>()
    }
}

internal fun localLang(hit: SubtitleHit): String = if (hit.lang == SubLang.English) "eng" else "chi"


fun quietSubtitles(r: ResolvedPlayback?): List<ExternalSubtitleTrack> = r?.externalSubtitles.orEmpty().filter { it.index <= -LocalSubtitles.BASE_INDEX }


internal fun missingAllowed(g: AppGraph, item: BaseItemDto): Boolean =
    missingSubtitleEligible(GugaPrefs.parse(g.deps.local.get(GugaSettingsStore.KEY)), hasTracks = false, manuallyChosen = false) &&
        SubtitleMemory(g.deps.local).get(item.seriesId ?: item.id)?.off != true


internal suspend fun findAhead(g: AppGraph, client: PlayerClient, emby: EmbyClient?, itemId: String): MissingFound? {
    if (!missingSubtitleEligible(GugaPrefs.parse(g.deps.local.get(GugaSettingsStore.KEY)), hasTracks = false, manuallyChosen = false)) return null
    val tvbox = TvBoxRef.isTvBox(itemId)
    val item = if (tvbox) tvboxKnownItem(client, itemId) else (if (emby == null) null else g.queries.cachedItem(itemId)?.takeIf { it.mediaSources.isNotEmpty() }) ?: client.getItem(itemId)
    if (item.type != "Movie" && item.type != "Episode") return null

    if (item.mediaSources.any { s -> s.mediaStreams.any { it.type.equals("Subtitle", true) } }) return null
    if (!missingAllowed(g, item)) return null
    val source = item.mediaSources.firstOrNull()
    prepareFacts(g, item, source)
    if (missingSkipWhy(missingFactsNow(g, item, source)) != null) return null
    return findMissingSubtitle(

        SubtitleTarget.of(item, source, if (tvbox) null else emby).copy(read = null), SubtitleSearchBoard.net(), SubtitleSearchBoard.langs(g), missingAliases(g, item),
        durationMs = (source?.runTimeTicks ?: item.runTimeTicks)?.div(10_000)?.takeIf { it > 0 } ?: TvBoxPlaying.durationMs(itemId),
    )
}


private fun ownerOf(g: AppGraph, item: BaseItemDto): BaseItemDto =
    item.seriesId?.takeIf { item.type == "Episode" && it.isNotEmpty() }?.let { g.queries.cachedItem(it) } ?: item

private fun wordsKey(g: AppGraph, item: BaseItemDto): Pair<String, Int>? =
    if (TvBoxRef.isTvBox(item.id)) tvboxWordsKey(item)

    else ownerOf(g, item).takeIf { it.type != "Episode" }?.let { o -> o.providerIds["Tmdb"]?.toIntOrNull()?.let { (if (o.type == "Series") "tv" else "movie") to it } }


private suspend fun prepareFacts(g: AppGraph, item: BaseItemDto, source: MediaSourceInfo?) {
    TvBoxIdentities.bind(g)
    val key = wordsKey(g, item) ?: return
    if (TvBoxIdentities.wordsNow(key.first, key.second)?.language != null) return
    if (!TvBoxRef.isTvBox(item.id) && (audioLanguage(source) != null || ownerOf(g, item).productionLocations.isNotEmpty())) return
    withTimeoutOrNull(3_000) { TvBoxIdentities.words(key.first, key.second) }
}


internal fun missingAliases(g: AppGraph, item: BaseItemDto): suspend () -> List<String> = {
    val key = wordsKey(g, item)
    val owner = ownerOf(g, item)
    val own = if (item.type == "Episode") item.seriesName else item.name
    val tmdb = key?.let { withTimeoutOrNull(6_000) { TvBoxIdentities.words(it.first, it.second) } }?.names.orEmpty()
    val names = (tmdb + listOfNotNull(owner.originalTitle.takeIf { owner.type != "Episode" })).map { it.trim() }.filter { it.isNotEmpty() && it != own }.distinct()
    names.ifEmpty { SubtitleSearchBoard.aliasesFor(g, item)?.invoke().orEmpty() }
}


internal fun missingFactsNow(g: AppGraph, item: BaseItemDto, source: MediaSourceInfo?): MissingFacts {
    val words = wordsKey(g, item)?.let { TvBoxIdentities.wordsNow(it.first, it.second) }
    val facts = if (TvBoxRef.isTvBox(item.id)) tvboxFactsNow(item, words) else embyMissingFacts(ownerOf(g, item), source, words)
    return if (BurnedIn.has(item, source)) facts.copy(burned = true) else facts
}

private fun audioLanguage(source: MediaSourceInfo?): String? {
    val audio = source?.mediaStreams.orEmpty().filter { it.type.equals("Audio", true) }
    return (audio.firstOrNull { it.isDefault == true } ?: audio.firstOrNull())?.language?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "und" && it != "unknown" }
}


internal fun embyMissingFacts(owner: BaseItemDto, source: MediaSourceInfo?, words: TitleWords?): MissingFacts {
    val lang = audioLanguage(source)
    return MissingFacts(
        names = listOfNotNull(SubtitleTarget.baseName(source?.path), source?.name),
        chinese = when {
            lang != null -> dialogueIsChinese(lang, emptyList())
            words?.language != null -> words.chinese

            else -> owner.productionLocations.isNotEmpty() && owner.productionLocations.all { dialogueIsChinese(null, listOf(it)) }
        },
    )
}
