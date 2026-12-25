package com.gugugaga.app.player

import com.gugugaga.core.EngineId
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.MediaStream
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.describeAudioTrack
import com.gugugaga.core.describeSubtitleStream








data class TrackOption(

    val index: Int?,
    val label: String,
    val selected: Boolean,

    val badge: String? = null,
)


data class SubtitleSwitchPlan(val reload: Boolean, val engineId: String? = null) {
    companion object {
        val Reload = SubtitleSwitchPlan(reload = true)
    }
}


data class InitialSelection(val audio: String? = null, val subtitleSet: Boolean = false, val subtitle: String? = null)

object Tracks {
    fun audioStreamsOf(source: MediaSourceInfo?): List<MediaStream> = source?.mediaStreams.orEmpty().filter { it.type == "Audio" }

    fun subtitleStreamsOf(source: MediaSourceInfo?): List<MediaStream> = source?.mediaStreams.orEmpty().filter { it.type == "Subtitle" }

    fun audioOptions(source: MediaSourceInfo?, selected: Int?): List<TrackOption> {
        val list = audioStreamsOf(source)
        val eff = selected ?: source?.defaultAudioStreamIndex ?: list.firstOrNull { it.isDefault == true }?.index ?: list.firstOrNull()?.index
        return list.map { TrackOption(it.index, describeAudioTrack(it), it.index == eff) }
    }






    fun subtitleOptions(source: MediaSourceInfo?, resolved: ResolvedPlayback?, selected: Int?, engineSubtitles: List<PlayerTrack> = emptyList()): List<TrackOption> =
        subtitleOptions(source, resolved?.subtitleDelivery?.method, resolved?.subtitleDelivery?.index, selected, engineSubtitles)

    fun subtitleOptions(source: MediaSourceInfo?, deliveryMethod: String?, deliveryIndex: Int?, selected: Int?, engineSubtitles: List<PlayerTrack> = emptyList()): List<TrackOption> {
        val burned = if (deliveryMethod == "Encode") deliveryIndex else null
        val streams = subtitleStreamsOf(source)


        val engineEmbedded = engineSubtitles.filter { !it.external }
        val useEngine = streams.isEmpty() && engineEmbedded.isNotEmpty()
        val eff = if (selected == -1) null else selected ?: (if (useEngine) engineChineseIndex(engineEmbedded) else defaultChineseSubtitleIndex(source))
        val opts = ArrayList<TrackOption>()
        opts += TrackOption(null, "关闭", eff == null)
        if (useEngine) {
            engineEmbedded.forEachIndexed { i, t -> opts += TrackOption(i, t.label.ifEmpty { "未命名" }, i == eff) }
        } else {
            for (s in streams) {
                opts += TrackOption(s.index, describeSubtitleStream(s), s.index == eff, if (burned != null && burned == s.index) "烧录" else null)
            }
        }
        return opts
    }


    private fun engineChineseIndex(tracks: List<PlayerTrack>): Int? {
        val i = tracks.indexOfFirst { t ->
            val lang = t.lang?.lowercase()?.trim() ?: ""
            val title = t.label.lowercase()
            lang in CHINESE_SUB_LANGS || lang.startsWith("zh") ||
                title.contains("中") || title.contains("简") || title.contains("繁") ||
                title.contains("chs") || title.contains("cht") || title.contains("chinese")
        }
        return i.takeIf { it >= 0 }
    }


    fun engineAudioId(source: MediaSourceInfo?, embyIndex: Int): String? {
        val n = audioStreamsOf(source).indexOfFirst { it.index == embyIndex }
        return if (n < 0) null else "a:$n"
    }






    fun engineSubtitleId(source: MediaSourceInfo?, mode: PlaybackMode?, externalIndices: List<Int>, engine: EngineId, embyIndex: Int): String? {
        val ext = externalIndices.indexOf(embyIndex)
        if (engine != EngineId.Web) {
            val subs = subtitleStreamsOf(source)

            if (subs.isEmpty() && mode != PlaybackMode.Transcode && embyIndex >= 0) return "s:$embyIndex"
            val stream = subs.firstOrNull { it.index == embyIndex }
            if (stream != null && stream.isExternal != true) {
                val n = subs.filter { it.isExternal != true }.indexOfFirst { it.index == embyIndex }
                if (n >= 0 && mode != PlaybackMode.Transcode) return "s:$n"
            }
        }
        return if (ext >= 0) "x:$ext" else null
    }

    fun engineSubtitleId(source: MediaSourceInfo?, resolved: ResolvedPlayback?, engine: EngineId, embyIndex: Int): String? =
        engineSubtitleId(source, resolved?.mode, resolved?.externalSubtitles.orEmpty().map { it.index }, engine, embyIndex)


    fun planSubtitleSwitch(source: MediaSourceInfo?, mode: PlaybackMode?, deliveryMethod: String?, externalIndices: List<Int>, engine: EngineId, target: Int?): SubtitleSwitchPlan {
        val burned = deliveryMethod == "Encode" || deliveryMethod == "Hls"
        if (target == null) return if (burned) SubtitleSwitchPlan.Reload else SubtitleSwitchPlan(reload = false, engineId = null)
        if (burned) return SubtitleSwitchPlan.Reload
        val id = engineSubtitleId(source, mode, externalIndices, engine, target)
        return if (id != null) SubtitleSwitchPlan(reload = false, engineId = id) else SubtitleSwitchPlan.Reload
    }

    fun planSubtitleSwitch(source: MediaSourceInfo?, resolved: ResolvedPlayback?, engine: EngineId, target: Int?): SubtitleSwitchPlan =
        planSubtitleSwitch(source, resolved?.mode, resolved?.subtitleDelivery?.method, resolved?.externalSubtitles.orEmpty().map { it.index }, engine, target)

    private val CHINESE_SUB_LANGS = setOf("zh", "chi", "zho", "zh-hans", "zh-hant", "zh-cn", "zh-tw", "chinese", "sc", "tc")

    fun defaultChineseSubtitleIndex(source: MediaSourceInfo?): Int? {
        val subs = subtitleStreamsOf(source)
        if (subs.isEmpty()) return null
        val hasEmbedded = subs.any { it.isExternal != true }
        if (hasEmbedded) return null
        val candidates = subs.filter { it.isExternal == true }.ifEmpty { subs }
        val chinese = candidates.firstOrNull { s ->
            val lang = s.language?.lowercase()?.trim() ?: ""
            val title = (s.title ?: s.displayTitle ?: "").lowercase()
            lang in CHINESE_SUB_LANGS || lang.startsWith("zh") ||
                title.contains("中") || title.contains("简") || title.contains("繁") ||
                title.contains("chs") || title.contains("cht") || title.contains("chinese")
        }
        return chinese?.index ?: candidates.firstOrNull { it.isDefault == true }?.index ?: candidates.firstOrNull()?.index
    }


    fun initialEngineSelection(
        source: MediaSourceInfo?,
        mode: PlaybackMode,
        audioStreamIndex: Int?,
        subtitleStreamIndex: Int?,
        deliveryMethod: String,
        externalIndices: List<Int>,
        engine: EngineId,
    ): InitialSelection {
        var audio: String? = null



        val explicit = engine == EngineId.Exoplayer || audioStreamIndex != source?.defaultAudioStreamIndex
        if (audioStreamIndex != null && explicit && mode != PlaybackMode.Transcode) {
            audio = engineAudioId(source, audioStreamIndex)
        }
        val hasEmbedded = source?.mediaStreams?.any { it.type == "Subtitle" && it.isExternal != true } == true
        val target = when {

            subtitleStreamIndex == -1 -> null
            subtitleStreamIndex != null -> subtitleStreamIndex
            hasEmbedded -> null
            else -> defaultChineseSubtitleIndex(source)
        }
        return when {
            target == null -> InitialSelection(audio, subtitleSet = true, subtitle = null)
            deliveryMethod == "Encode" || deliveryMethod == "Hls" -> InitialSelection(audio, subtitleSet = false)
            deliveryMethod == "None" && subtitleStreamIndex == null && !hasEmbedded && target != null ->
                InitialSelection(audio, subtitleSet = true, subtitle = engineSubtitleId(source, mode, externalIndices, engine, target))
            deliveryMethod == "None" -> InitialSelection(audio, subtitleSet = true, subtitle = null)
            else -> InitialSelection(audio, subtitleSet = true, subtitle = engineSubtitleId(source, mode, externalIndices, engine, target))
        }
    }


    fun initialEngineSelection(source: MediaSourceInfo?, resolved: ResolvedPlayback, engine: EngineId, userOff: Boolean = false): InitialSelection = initialEngineSelection(
        source, resolved.mode, resolved.audioStreamIndex, if (userOff) -1 else resolved.subtitleStreamIndex, resolved.subtitleDelivery.method,
        resolved.externalSubtitles.map { it.index }, engine,
    )
}
