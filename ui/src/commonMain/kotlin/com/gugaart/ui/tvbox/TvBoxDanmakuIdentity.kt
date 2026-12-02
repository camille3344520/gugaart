package com.gugaart.ui.tvbox

import com.gugaart.tvbox.TvVodDetail
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.DanmakuMatchInput
import com.gugugaga.core.SeriesSeasonFacts
import com.gugugaga.core.toDanmakuMatchInput
import com.gugugaga.core.withSeasonFacts

/*
 * TVBox 条目的弹幕匹配输入（2026-12-02，主理人真机：《宝珠》没有弹幕）。
 *
 * Emby 的一集给匹配器的不只是片名 / 季 / 集：还有「剧」那一层——剧的首播年（TMDB 按「片名 + 年」搜身份，搜到了才有 TMDB 的集数）、
 * 每季多少集（26 集的剧和 72 集的同名短剧就靠它分开；`EmbyClient.getDanmakuMatchInputWithSeasons`）。
 * TVBox 只有一个拼出来的条目，`toDanmakuMatchInput(item)` 不带剧那一层 → 剧的年份、这一季的集数都是空的：TMDB 只按片名搜，
 * 同名的作品分不开。这里用站点详情补上：
 *  - 季 1：剧的年份 = 站点年份（[tvboxYear]，"0" / 空不算，再从片名取）；这一季的集数 = 备注写明的总集数（[tvboxTotalEpisodes]），
 *    否则这条线路的正片集数（[tvboxRegularCount]，少于 2 集不给）。
 *  - 季 > 1（片名里写「第二季」）：站点的年份是这一季的，不当剧的年份；也不给集数（只知道一季的集数，匹配器「多季合并条目」的判断会错）。
 *  - 电影：照旧。
 * TMDB 编号不在这里查：匹配器拿到「片名 + 年」自己搜 TMDB（带缓存、带把握判断），这边再查一遍只是重复。
 */

/**
 * 播放器的弹幕匹配输入（TVBox 条目）。PlaySession 的 TVBox 分支用它代替 `toDanmakuMatchInput(client.getItem(id))`：
 * 条目照样从 [client]（TvBoxPlayerClient）取，站点详情用它刚读过、记在 [TvBoxDetails] 里的那份（不再问站点）。
 */
suspend fun tvboxDanmakuMatchInput(client: PlayerClient, itemId: String): DanmakuMatchInput {
    val item = client.getItem(itemId)
    val ref = TvBoxRef.parse(itemId) ?: return toDanmakuMatchInput(item)
    val d = TvBoxDetails.get(ref) ?: return toDanmakuMatchInput(item)
    // 合成选集的一集：这一季的集数 = 合成选集的正片集数（各条线路、各个来源对齐之后的）
    if (ref.no != null) return tvboxDanmakuInput(item, d, 0, regular = TvBoxWorks.listAsync(ref.item).episodes.size.takeIf { it > 0 })
    val line = (ref.line ?: 0).coerceIn(0, (d.lines.size - 1).coerceAtLeast(0))
    return tvboxDanmakuInput(item, d, line)
}

/**
 * [tvboxDanmakuMatchInput] 的纯函数部分：[item] 是 TvBoxPlayerClient 拼的条目，[d] / [line] 是它来自的详情和线路；
 * [regular] = 已经数好的正片集数（合成选集），不给就数 [line] 那条线路的。有单测。
 */
internal fun tvboxDanmakuInput(item: BaseItemDto, d: TvVodDetail?, line: Int, regular: Int? = null): DanmakuMatchInput {
    if (item.type != "Episode" || d == null) return toDanmakuMatchInput(item)
    val season = item.parentIndexNumber ?: 1
    if (season != 1) return toDanmakuMatchInput(item)
    val year = item.productionYear?.takeIf { it in 1900..2100 }
    val names = d.lines.getOrNull(line)?.episodes.orEmpty().map { it.name }
    val count = tvboxTotalEpisodes(d.remarks) ?: (regular ?: tvboxRegularCount(names)).takeIf { it >= 2 }
    // 「剧」这一层：只带片名、年份、分类（toDanmakuMatchInput 从它取剧的年份 / 类型）
    val series = BaseItemDto(
        id = item.seriesId.orEmpty(),
        name = item.seriesName ?: item.name,
        type = "Series",
        productionYear = year,
        genres = item.genres,
    )
    return toDanmakuMatchInput(item, series).withSeasonFacts(
        SeriesSeasonFacts(
            episodes = count?.let { mapOf(1 to it) }.orEmpty(),
            years = year?.let { mapOf(1 to it) }.orEmpty(),
        ),
    )
}
