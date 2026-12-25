package com.gugaart.ui.tvbox

import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.TvBoxSiteKind
import com.gugaart.tvbox.TvPlayLine
import com.gugaart.tvbox.TvVodDetail
import com.gugaart.ui.player.dialogueIsChinese
import com.gugaart.ui.subtitle.MissingFacts
import com.gugugaga.core.BaseItemDto







private val CHINESE_TYPES = Regex("国产|内地|大陆|华语|国语|粤语|港台|港剧|台剧|台湾|香港|国漫|国创")


internal fun tvboxWordsKey(item: BaseItemDto): Pair<String, Int>? =
    TvBoxRef.parse(item.id)?.let(TvBoxIdentities::lookOf)?.takeIf { (it.kind == "tv") == (item.type == "Episode") }?.let { it.kind to it.tmdbId }


internal fun tvboxFactsNow(item: BaseItemDto, words: TitleWords?): MissingFacts {
    val ref = TvBoxRef.parse(item.id) ?: return MissingFacts()
    if (ref.site.startsWith(LIVE_SITE)) return MissingFacts(live = true)
    val now = TvBoxPlaying.of(item.id)
    val at = now?.source ?: ref
    val d = TvBoxDetails.get(at) ?: TvBoxDetails.get(ref)
    val line = now?.let { n -> d?.lines?.getOrNull(n.line) }
    val site = TvBoxWorks.siteOf(at)
    return tvboxMissingFacts(
        TvBoxDetails.get(ref) ?: d, line, now?.index?.let { i -> line?.episodes?.getOrNull(i) }?.name, words,
        ownDrive = PanPlace.parse(at.site) != null,
        driveSite = site?.let { tvboxSearchRole(it) == TvBoxSearchRole.Netdisk } == true,
        lines = d?.lines.orEmpty(), kind = site?.kind,
    )
}


internal fun tvboxMissingFacts(
    d: TvVodDetail?, line: TvPlayLine?, episode: String?, words: TitleWords?,
    ownDrive: Boolean, driveSite: Boolean, lines: List<TvPlayLine>, kind: TvBoxSiteKind?,
): MissingFacts {
    fun pan(l: TvPlayLine) = l.episodes.firstOrNull()?.url.let { SpiderPan.detect(l.flag, it) }
    val drives = driveSite || lines.any { pan(it) != null }
    fun direct(l: TvPlayLine): Boolean = tvboxVia(pan(l), l.flag, l.episodes.firstOrNull()?.url, kind, drives).let { it == VIA_DIRECT || it == VIA_JS }
    val area = d?.area.orEmpty().split('/', ',', '，', '、', ' ').firstOrNull { it.isNotBlank() }
    return MissingFacts(
        names = listOfNotNull(line?.flag, episode),
        chinese = when {
            words?.language != null -> words.chinese
            area != null -> dialogueIsChinese(null, listOf(area)) || CHINESE_TYPES.containsMatchIn(area)
            else -> CHINESE_TYPES.containsMatchIn(d?.typeName.orEmpty())
        },
        siteLine = !ownDrive && (if (line != null) direct(line) else lines.isNotEmpty() && lines.all(::direct)),
    )
}
