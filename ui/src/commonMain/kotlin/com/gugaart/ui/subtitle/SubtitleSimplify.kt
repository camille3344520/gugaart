package com.gugaart.ui.subtitle

import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.servers.jellyfinUrl








sealed interface SimplifySource {
    data class Local(val sub: LocalSubtitle) : SimplifySource
    data class Remote(val url: String, val format: SubFormat, val headers: Map<String, String>) : SimplifySource
}


fun simplifySource(
    subtitleIndex: Int?,
    external: List<com.gugugaga.core.ExternalSubtitleTrack>,
    local: (Int) -> LocalSubtitle?,

    embedded: (Int) -> SimplifySource.Remote? = { null },
): SimplifySource? {
    val idx = subtitleIndex ?: return null
    local(idx)?.let { return SimplifySource.Local(it) }
    val t = external.firstOrNull { it.index == idx } ?: return embedded(idx)
    val format = SubFormat.of(t.format) ?: if (t.format.isNullOrBlank() || t.format.equals("subrip", true)) SubFormat.Srt else return null
    return SimplifySource.Remote(t.url, format, emptyMap())
}





fun embeddedSimplifySource(source: com.gugugaga.core.MediaSourceInfo?, index: Int, url: (mediaSourceId: String, format: String) -> String?): SimplifySource.Remote? {
    val src = source ?: return null
    val s = src.mediaStreams.orEmpty().firstOrNull { it.index == index && it.type == "Subtitle" } ?: return null
    if (s.isTextSubtitleStream == false || com.gugugaga.core.isImageSubtitleCodec(s.codec)) return null
    val format = if (s.codec?.lowercase() in setOf("ass", "ssa")) SubFormat.Ass else SubFormat.Srt
    val u = url(src.id ?: return null, format.ext) ?: return null
    return SimplifySource.Remote(u, format, emptyMap())
}

object SubtitleSimplify {

    var netFactory: () -> SubtitleNet = { KtorSubtitleNet() }

    internal fun sourceOf(play: PlaySession, client: com.gugugaga.core.EmbyClient?): SimplifySource? {
        val snap = play.controller.snapshot.value
        val r = snap.resolved

        val home = client?.takeIf { play.controller.currentClient === play.homeClient }
        return simplifySource(snap.subtitleIndex, r?.externalSubtitles.orEmpty(), LocalSubtitles::find) { idx ->
            embeddedSimplifySource(r?.mediaSource, idx) { msid, ext -> home?.let { c -> c.jellyfinUrl(c.subtitleUrl(snap.itemId, msid, idx, ext)) } }
        }
    }


    fun available(play: PlaySession, client: com.gugugaga.core.EmbyClient?): Boolean = sourceOf(play, client) != null


    internal sealed interface Current {
        data class Ok(val text: String, val format: SubFormat, val label: String) : Current
        data class No(val why: String) : Current
    }

    internal suspend fun current(play: PlaySession, client: com.gugugaga.core.EmbyClient?): Current {
        val snap = play.controller.snapshot.value
        val src = sourceOf(play, client) ?: return Current.No("此字幕不含文本")
        val label = (snap.subtitles.firstOrNull { it.index == snap.subtitleIndex }?.label ?: snap.subtitleIndex?.let(LocalSubtitles::find)?.label ?: "字幕").removeSuffix(" · 仅本次")
        return when (src) {
            is SimplifySource.Local -> Current.Ok(src.sub.text, src.sub.format, label)
            is SimplifySource.Remote -> {
                val r = netFactory().getBytes(src.url, src.headers)
                if (!r.ok) return Current.No("无法获取字幕文本")
                when (val d = SubtitleText.decode(r.bytes, src.format, r.contentType)) {
                    is DecodedSubtitle.Ok -> Current.Ok(d.text, src.format, label)
                    is DecodedSubtitle.Bad -> Current.No("无法解析字幕文本")
                }
            }
        }
    }


    suspend fun run(play: PlaySession, client: com.gugugaga.core.EmbyClient?): String {
        val snap = play.controller.snapshot.value
        val cur = current(play, client)
        if (cur is Current.No) return if (cur.why == "此字幕不含文本") "无法转换此字幕" else cur.why
        val (text, format, label) = cur as Current.Ok
        if (ChineseConvert.changedChars(text) == 0) return "已是简体"
        val out = ChineseConvert.subtitle(text, format)
        val sub = LocalSubtitles.add(snap.itemId, out, format, "$label · 简体 · 仅本次", "chi")
        if (LocalSubtitles.urlOf(sub) == null) return "加载失败"
        SubtitleSearchBoard.select(play, snap.itemId, sub.index, "简体字幕")
        return "已转换为简体 · 仅本次"
    }
}
