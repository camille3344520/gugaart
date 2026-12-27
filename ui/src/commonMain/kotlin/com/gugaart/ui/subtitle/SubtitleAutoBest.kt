package com.gugaart.ui.subtitle

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.player.SubTrack
import com.gugaart.ui.player.chineseKindOf
import com.gugaart.ui.player.isChineseLanguage
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.MediaStream
import kotlinx.coroutines.CancellationException















internal fun missingSubtitleEligible(
    prefs: com.gugaart.ui.data.GugaPrefs,
    hasTracks: Boolean,
    manuallyChosen: Boolean,
): Boolean = prefs.subtitleAutoDownload && prefs.subtitleOnline &&
    prefs.subtitleDefault != com.gugaart.ui.data.SubtitleDefault.Off && !hasTracks && !manuallyChosen


internal fun missingSubtitlePick(hits: List<ScoredHit>, file: SmartFile, skip: Set<String> = emptySet()): ScoredHit? {
    val usable = hits.filter { it.score.passes && !it.hit.toEmby && !it.hit.url.isNullOrBlank() && it.hit.key !in skip && it.hit.lang != SubLang.Japanese && it.hit.lang != SubLang.Korean }
    usable.firstOrNull { it.score.isExactHash }?.let { return it }
    val titles = listOfNotNull(file.name?.let { parseName(it).titleTokens }, file.parts.titleTokens) + file.altTitles
    return usable.firstOrNull { candidate ->
        val parts = parseName(candidate.hit.name)
        val year = file.effYear
        when {
            year != null && parts.year != null && year != parts.year -> false
            file.effCode != null -> parts.code == file.effCode

            offByLength(candidate.hit.durationMs, file.runtimeMs) -> false
            file.effEpisode == null && sequelConflict(file.name, candidate.hit.name) -> false
            file.effEpisode == null && parts.episode != null -> false
            else -> titles.any { it.isNotEmpty() && parts.titleTokens.containsAll(it) }
        }
    }
}

private fun offByLength(subtitle: Long?, film: Long?): Boolean =
    subtitle != null && film != null && film > 0 && kotlin.math.abs(subtitle - film) > film * 15 / 100


enum class AutoBestAction {

    Off,


    HasChinese,


    NoBest,


    Offer,


    Load,
}







fun autoBestAction(enabled: Boolean, hasChineseSubtitle: Boolean, best: ScoredHit?, offerWhenOff: Boolean = false): AutoBestAction = when {
    !enabled && !offerWhenOff -> AutoBestAction.Off
    hasChineseSubtitle -> AutoBestAction.HasChinese
    best == null -> AutoBestAction.NoBest
    best.score.isExactHash -> if (enabled && !best.hit.toEmby) AutoBestAction.Load else AutoBestAction.Offer
    enabled -> AutoBestAction.Offer
    else -> AutoBestAction.NoBest
}





fun hasChineseSubtitle(streams: List<MediaStream>, locals: List<LocalSubtitle> = emptyList()): Boolean =
    streams.any {
        it.type == "Subtitle" && chineseKindOf(SubTrack(it.index, it.language, it.title ?: it.displayTitle, it.isExternal == true)) != null
    } || locals.any {
        isChineseLanguage(it.lang) || chineseKindOf(SubTrack(it.index, it.lang, it.label, external = true)) != null
    }


sealed interface AutoBestState {
    data object Idle : AutoBestState


    data object Searching : AutoBestState


    data class Found(val hit: SubtitleHit, val score: SmartScore, val note: String) : AutoBestState





    data class Loaded(val hit: SubtitleHit, val score: SmartScore, val index: Int?, val toEmby: Boolean, val note: String) : AutoBestState


    data class Burned(val hit: SubtitleHit, val index: Int) : AutoBestState


    data class NoChinese(val better: Boolean) : AutoBestState


    data class Skipped(val why: String) : AutoBestState

    data class Failed(val hit: SubtitleHit?, val why: String) : AutoBestState
}





@Stable
object SubtitleAutoBest {
    var state: AutoBestState by mutableStateOf<AutoBestState>(AutoBestState.Idle)
        private set


    var itemId: String? by mutableStateOf(null)
        private set


    var session: SubtitleSearchSession? by mutableStateOf(null)
        private set


    private var round = 0


    internal var cues: List<Cue> = emptyList()
        private set

    fun reset() {
        round++
        state = AutoBestState.Idle
        itemId = null
        session = null
        cues = emptyList()
    }


    internal fun burned() {
        val st = state as? AutoBestState.Loaded ?: return
        round++
        state = AutoBestState.Burned(st.hit, st.index ?: return)
    }


    internal fun show(item: String, found: MissingFound, index: Int?) {
        round++
        itemId = item
        session = found.session
        cues = found.cues
        state = if (index != null) AutoBestState.Loaded(found.hit, found.score, index, false, loadedNote(found.hit))
        else AutoBestState.Found(found.hit, found.score, foundNote(ScoredHit(found.hit, found.score)))
    }

    internal fun noChinese(item: String, better: Boolean) {
        round++
        itemId = item
        state = AutoBestState.NoChinese(better)
    }

    private fun loadedNote(hit: SubtitleHit): String = "已自动加载：${hit.name} · 仅本次"


    internal fun preview(item: String, s: AutoBestState, search: SubtitleSearchSession? = null) {
        round++
        itemId = item
        session = search
        state = s
    }











    suspend fun consider(
        target: SubtitleTarget,
        client: EmbyClient?,
        net: SubtitleNet,
        online: Boolean,
        enabled: Boolean,
        langs: List<String> = SmartMatch.DEFAULT_LANGS,
        hasChinese: Boolean = false,
        select: (suspend (Int) -> Unit)? = null,

        offerWhenOff: Boolean = false,

        aliases: (suspend () -> List<String>)? = null,
        downloadMissing: Boolean = false,
        stillWanted: () -> Boolean = { true },

        durationMs: Long? = null,
        skip: Set<String> = emptySet(),
    ): AutoBestState {
        val mine = ++round
        itemId = target.itemId
        session = null
        cues = emptyList()
        if (downloadMissing && !online) return publish(AutoBestState.Skipped("在线字幕已关闭"), mine)
        if (!enabled && !offerWhenOff && !downloadMissing) return publish(AutoBestState.Skipped("自动加载已关闭"), mine)
        if (hasChinese) return publish(AutoBestState.Skipped("已有中文字幕"), mine)
        publish(AutoBestState.Searching, mine)
        if (downloadMissing) return missing(target, net, langs, aliases, select, mine, stillWanted, durationMs, skip)
        val s = SubtitleSearchSession(target, client, net, online, langs, aliases)
        session = s
        try {
            s.run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return publish(AutoBestState.Failed(null, "搜索失败：" + (e.message ?: e::class.simpleName.orEmpty())), mine)
        }

        repeat(DANMAKU_RETRIES + 1) {
            if (mine != round || !stillWanted()) return publish(AutoBestState.Skipped("已切换片源或手动选择字幕"), mine)
            val best = s.best
                ?: return publish(AutoBestState.Skipped("没有匹配的字幕"), mine)
            when (autoBestAction(enabled, hasChinese, best, offerWhenOff)) {
                AutoBestAction.Offer -> return publish(AutoBestState.Found(best.hit, best.score, foundNote(best)), mine)
                AutoBestAction.Load -> {
                    if (mine != round) return state
                    try {
                        return load(s, best, select, mine, stillWanted)
                    } catch (_: DanmakuFileException) {

                    }
                }
                else -> return publish(AutoBestState.Skipped("没有精确匹配的字幕"), mine)
            }
        }
        return publish(AutoBestState.Skipped("没有匹配的字幕"), mine)
    }


    private suspend fun missing(
        target: SubtitleTarget, net: SubtitleNet, langs: List<String>, aliases: (suspend () -> List<String>)?, select: (suspend (Int) -> Unit)?,
        mine: Int, stillWanted: () -> Boolean, durationMs: Long?, skip: Set<String>,
    ): AutoBestState {
        val wanted = { mine == round && stillWanted() }
        val found = try {
            findMissingSubtitle(target, net, langs, aliases, durationMs, skip, wanted) { if (mine == round) session = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return publish(AutoBestState.Failed(null, "搜索失败：" + (e.message ?: e::class.simpleName.orEmpty())), mine)
        }
        if (!wanted()) return publish(AutoBestState.Skipped("已切换片源或手动选择字幕"), mine)
        if (found == null) return publish(AutoBestState.Skipped("没有匹配的字幕"), mine)
        val sub = LocalSubtitles.add(target.itemId, found.text, found.format, autoLocalLabel(found.hit), localLang(found.hit))
        if (LocalSubtitles.urlOf(sub) == null) return publish(AutoBestState.Failed(found.hit, "加载失败"), mine)
        select?.invoke(sub.index)
        return publish(AutoBestState.Loaded(found.hit, found.score, sub.index, false, loadedNote(found.hit)), mine)
    }


    private const val DANMAKU_RETRIES = 2


    private suspend fun load(s: SubtitleSearchSession, best: ScoredHit, select: (suspend (Int) -> Unit)?, mine: Int, stillWanted: () -> Boolean): AutoBestState {
        val hit = best.hit

        if (hit.toEmby) return publish(AutoBestState.Found(hit, best.score, foundNote(best)), mine)
        return try {
            val (text, format) = s.fetchText(hit)
            if (mine != round || !stillWanted()) return publish(AutoBestState.Skipped("已切换片源或手动选择字幕"), mine)
            val sub = LocalSubtitles.add(s.target.itemId, text, format, autoLocalLabel(hit), localLang(hit))
            if (LocalSubtitles.urlOf(sub) == null) {
                return publish(AutoBestState.Failed(hit, "加载失败"), mine)
            }
            if (mine == round) select?.invoke(sub.index)
            publish(AutoBestState.Loaded(hit, best.score, sub.index, false, loadedNote(hit)), mine)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DanmakuFileException) {
            throw e
        } catch (e: SubtitleFetchException) {
            publish(AutoBestState.Failed(hit, e.message ?: "下载失败"), mine)
        } catch (e: Exception) {
            publish(AutoBestState.Failed(hit, "加载失败：" + (e.message ?: e::class.simpleName.orEmpty())), mine)
        }
    }


    private fun publish(s: AutoBestState, mine: Int): AutoBestState {
        if (mine == round) state = s
        return s
    }


    private fun foundNote(best: ScoredHit): String =
        (if (best.score.isExactHash) "找到精确匹配的字幕" else "找到匹配的字幕") + "：" + best.hit.name


    fun autoLocalLabel(hit: SubtitleHit): String = "在线字幕 · ${hit.lang.short} · ${hit.source.label} · 仅本次"
}
