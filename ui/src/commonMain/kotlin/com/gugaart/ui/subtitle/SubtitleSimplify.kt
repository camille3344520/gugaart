package com.gugaart.ui.subtitle

import com.gugaart.ui.player.PlaySession

/*
 * 字幕面板「转成简体」（2.2）：取正在用的这条字幕的文字——本次加载的本机字幕直接拿；Emby 的（外挂 / 内封的文字字幕）
 * 走它给的字幕地址——转成简体，当一条「仅本次」的本机字幕加进来并选上（[LocalSubtitles]，同搜到的字幕）。
 * 图形字幕（PGS / VobSub）没有文字，转不了。
 */

/** 要转的那条字幕在哪儿。 */
sealed interface SimplifySource {
    data class Local(val sub: LocalSubtitle) : SimplifySource
    data class Remote(val url: String, val format: SubFormat, val headers: Map<String, String>) : SimplifySource
}

/** 正在用的字幕能不能转、从哪儿取。null = 没选字幕 / 图形字幕 / 不认识的格式。纯函数，有单测。 */
fun simplifySource(
    subtitleIndex: Int?,
    external: List<com.gugugaga.core.ExternalSubtitleTrack>,
    local: (Int) -> LocalSubtitle?,
    /** 内封的文字字幕：Emby 抽出来的地址（[embeddedUrl]）；null = 不是 / 取不到。 */
    embedded: (Int) -> SimplifySource.Remote? = { null },
): SimplifySource? {
    val idx = subtitleIndex ?: return null
    local(idx)?.let { return SimplifySource.Local(it) }
    val t = external.firstOrNull { it.index == idx } ?: return embedded(idx)
    val format = SubFormat.of(t.format) ?: if (t.format.isNullOrBlank() || t.format.equals("subrip", true)) SubFormat.Srt else return null
    return SimplifySource.Remote(t.url, format, emptyMap())
}

/**
 * 内封在片子里的一条文字字幕：Emby 能把它抽成 srt / ass（`/Videos/{id}/{片源}/Subtitles/{n}/0/Stream.srt`）。
 * 图形字幕、不是字幕的流 → null。[url] 给出 Emby 的地址（带 api_key）。纯函数，有单测。
 */
fun embeddedSimplifySource(source: com.gugugaga.core.MediaSourceInfo?, index: Int, url: (mediaSourceId: String, format: String) -> String?): SimplifySource.Remote? {
    val src = source ?: return null
    val s = src.mediaStreams.orEmpty().firstOrNull { it.index == index && it.type == "Subtitle" } ?: return null
    if (s.isTextSubtitleStream == false || com.gugugaga.core.isImageSubtitleCodec(s.codec)) return null
    val format = if (s.codec?.lowercase() in setOf("ass", "ssa")) SubFormat.Ass else SubFormat.Srt
    val u = url(src.id ?: return null, format.ext) ?: return null
    return SimplifySource.Remote(u, format, emptyMap())
}

object SubtitleSimplify {
    /** 测试缝。 */
    var netFactory: () -> SubtitleNet = { KtorSubtitleNet() }

    internal fun sourceOf(play: PlaySession, client: com.gugugaga.core.EmbyClient?): SimplifySource? {
        val snap = play.controller.snapshot.value
        val r = snap.resolved
        // 内封的只认本台（别台的条目没有它的客户端）
        val home = client?.takeIf { play.controller.currentClient === play.homeClient }
        return simplifySource(snap.subtitleIndex, r?.externalSubtitles.orEmpty(), LocalSubtitles::find) { idx ->
            embeddedSimplifySource(r?.mediaSource, idx) { msid, ext -> home?.subtitleUrl(snap.itemId, msid, idx, ext) }
        }
    }

    /** 字幕面板里这一行出不出现。 */
    fun available(play: PlaySession, client: com.gugugaga.core.EmbyClient?): Boolean = sourceOf(play, client) != null

    /** 正在用的这条字幕的文字：（文字, 格式, 它在面板里叫什么）或者一句为什么拿不到。 */
    internal sealed interface Current {
        data class Ok(val text: String, val format: SubFormat, val label: String) : Current
        data class No(val why: String) : Current
    }

    internal suspend fun current(play: PlaySession, client: com.gugugaga.core.EmbyClient?): Current {
        val snap = play.controller.snapshot.value
        val src = sourceOf(play, client) ?: return Current.No("这条字幕没有文字")
        val label = (snap.subtitles.firstOrNull { it.index == snap.subtitleIndex }?.label ?: "字幕").removeSuffix(" · 仅本次")
        return when (src) {
            is SimplifySource.Local -> Current.Ok(src.sub.text, src.sub.format, label)
            is SimplifySource.Remote -> {
                val r = netFactory().getBytes(src.url, src.headers)
                if (!r.ok) return Current.No("取不到字幕文字")
                when (val d = SubtitleText.decode(r.bytes, src.format, r.contentType)) {
                    is DecodedSubtitle.Ok -> Current.Ok(d.text, src.format, label)
                    is DecodedSubtitle.Bad -> Current.No("字幕文字读不出来")
                }
            }
        }
    }

    /** 转、加载、选上；返回要在画面上说的一句话。 */
    suspend fun run(play: PlaySession, client: com.gugugaga.core.EmbyClient?): String {
        val snap = play.controller.snapshot.value
        val cur = current(play, client)
        if (cur is Current.No) return if (cur.why == "这条字幕没有文字") "这条字幕转不了" else cur.why
        val (text, format, label) = cur as Current.Ok
        if (ChineseConvert.changedChars(text) == 0) return "已经是简体"
        val out = ChineseConvert.subtitle(text, format)
        val sub = LocalSubtitles.add(snap.itemId, out, format, "$label · 简体 · 仅本次", "chi")
        if (LocalSubtitles.urlOf(sub) == null) return "加载失败"
        SubtitleSearchBoard.select(play, snap.itemId, sub.index, "转成简体")
        return "已转成简体 · 仅本次"
    }
}
