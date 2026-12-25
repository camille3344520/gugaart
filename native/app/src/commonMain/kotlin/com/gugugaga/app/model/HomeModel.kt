package com.gugugaga.app.model

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.DurationStyle
import com.gugugaga.core.formatRuntime
import com.gugugaga.core.ticksToMs










val HOME_SECTION_IDS: List<String> = listOf("resume", "libraries", "nextup", "latestMovies", "latestSeries", "latest", "random", "favorites")

val HOME_SECTION_LABELS: Map<String, String> = mapOf(
    "resume" to "继续观看",
    "libraries" to "媒体库",
    "nextup" to "下一集",
    "latestMovies" to "最新电影",
    "latestSeries" to "最新剧集",
    "latest" to "最近添加",
    "random" to "为你推荐",
    "favorites" to "收藏",
)





fun normalizeHomeSections(sections: List<String>): List<String> {
    val out = ArrayList<String>()
    for (s in sections) if (s in HOME_SECTION_IDS && s !in out) out.add(s)
    HOME_SECTION_IDS.forEachIndexed { i, id ->
        if (id in out) return@forEachIndexed
        var at = 0
        for (j in i - 1 downTo 0) {
            val k = out.indexOf(HOME_SECTION_IDS[j])
            if (k >= 0) {
                at = k + 1
                break
            }
        }
        out.add(at, id)
    }
    return out
}


fun isHomeSectionHidden(hidden: List<String>, id: String, viewId: String? = null): Boolean {
    if (id in hidden) return true
    return id == "latest" && viewId != null && "latest:$viewId" in hidden
}

data class LatestSpec(val includeItemTypes: List<String>? = null)






fun latestSpecFor(view: BaseItemDto): LatestSpec? = when (view.collectionType) {
    "movies" -> LatestSpec(listOf("Movie"))

    "tvshows", "homevideos", "musicvideos" -> LatestSpec()
    else -> null
}

data class HomeShelfSpec(

    val key: String,
    val section: String,
    val title: String,
    val variant: MediaCardVariant,
    val view: BaseItemDto? = null,
)


fun buildHomeShelves(order: List<String>, hidden: List<String>, views: List<BaseItemDto>?): List<HomeShelfSpec> {
    val out = ArrayList<HomeShelfSpec>()
    fun count(type: String) = (views ?: emptyList()).count { it.collectionType == type }
    fun visible(id: String) = id in order && !isHomeSectionHidden(hidden, id)

    val globalMovies = visible("latestMovies") && count("movies") > 0
    val globalSeries = visible("latestSeries") && count("tvshows") > 0

    fun redundant(v: BaseItemDto) = (globalMovies && v.collectionType == "movies" && count("movies") == 1) || (globalSeries && v.collectionType == "tvshows" && count("tvshows") == 1)
    for (section in order) {
        if (isHomeSectionHidden(hidden, section)) continue
        val label = HOME_SECTION_LABELS.getValue(section)
        when (section) {
            "resume", "nextup", "favorites", "random" -> out.add(HomeShelfSpec(section, section, label, MediaCardVariant.Wide))
            "libraries" -> if ((views?.size ?: 0) > 0) out.add(HomeShelfSpec("libraries", section, label, MediaCardVariant.Wide))
            "latestMovies" -> if (globalMovies) out.add(HomeShelfSpec("latestMovies", section, label, MediaCardVariant.Wide))
            "latestSeries" -> if (globalSeries) out.add(HomeShelfSpec("latestSeries", section, label, MediaCardVariant.Wide))
            else -> for (view in views ?: emptyList()) {
                if (latestSpecFor(view) == null || isHomeSectionHidden(hidden, "latest", view.id) || redundant(view)) continue
                out.add(HomeShelfSpec("latest:${view.id}", section, "${HOME_SECTION_LABELS.getValue("latest")} · ${view.name}", MediaCardVariant.Wide, view))
            }
        }
    }
    return out
}


fun greeting(hour: Int, name: String): String {
    val part = if (hour < 5) "夜深了" else if (hour < 11) "早上好" else if (hour < 14) "中午好" else if (hour < 18) "下午好" else "晚上好"
    return "$part，$name"
}


fun uniqueById(items: List<BaseItemDto>): List<BaseItemDto> {
    val seen = HashSet<String>()
    val out = ArrayList<BaseItemDto>()
    for (it in items) if (seen.add(it.id)) out.add(it)
    return out
}



enum class HeroSource { Resume, Latest }


data class HeroEntry(

    val key: String,
    val item: BaseItemDto,
    val source: HeroSource,
)

const val HERO_MAX = 5

private val HERO_TYPES = setOf("Movie", "Series", "Episode", "BoxSet")


fun heroSubjectId(item: BaseItemDto): String = if (item.type == "Episode" && !item.seriesId.isNullOrEmpty()) item.seriesId!! else item.id





fun buildHeroEntries(resume: List<BaseItemDto>, latest: List<BaseItemDto>, rng: Rng, max: Int = HERO_MAX): List<HeroEntry> {
    val seen = HashSet<String>()
    val pool = ArrayList<HeroEntry>()
    fun add(items: List<BaseItemDto>, source: HeroSource) {
        for (item in items) {
            if (item.type == null || item.type !in HERO_TYPES || coverRef(item) == null) continue
            val key = heroSubjectId(item)
            if (!seen.add(key)) continue
            pool.add(HeroEntry(key, item, source))
        }
    }
    add(resume, HeroSource.Resume)
    add(latest, HeroSource.Latest)
    return shuffle(pool, rng).take(max)
}

fun heroTitle(item: BaseItemDto): String = (if (item.type == "Episode") item.seriesName else null)?.takeIf { it.isNotEmpty() } ?: item.name.ifEmpty { "未命名" }


fun hasWideArt(item: BaseItemDto): Boolean =
    item.backdropImageTags.firstOrNull().orEmpty().isNotEmpty() || (!item.parentBackdropItemId.isNullOrEmpty() && item.parentBackdropImageTags.firstOrNull().orEmpty().isNotEmpty())







enum class HeroLayout { Portrait, Wide, Poster }


fun heroArtSource(entries: List<HeroEntry>, index: Int): BaseItemDto? {
    val n = entries.size
    fun at(i: Int) = if (n > 0) entries[((i % n) + n) % n].item else null
    val own = at(index) ?: return null
    if (hasWideArt(own)) return own
    for (step in 1 until n) {
        for (j in listOf(index - step, index + step)) {
            val it = at(j)
            if (it != null && hasWideArt(it)) return it
        }
    }
    return null
}


fun heroCoverItem(entries: List<HeroEntry>): BaseItemDto? = entries.firstOrNull()?.item


fun heroLayoutFor(landscape: Boolean, hasWideArt: Boolean): HeroLayout = if (!landscape) HeroLayout.Portrait else if (hasWideArt) HeroLayout.Wide else HeroLayout.Poster

private val HERO_TYPE_LABEL = mapOf("Movie" to "电影", "Series" to "剧集", "Episode" to "剧集", "BoxSet" to "合集")


fun heroKicker(entry: HeroEntry): String = "${if (entry.source == HeroSource.Resume) "继续观看" else "最近添加"} · ${HERO_TYPE_LABEL[entry.item.type ?: ""] ?: "影片"}"

enum class HeroChipTone { Solid, Plain, Gold }

data class HeroChip(val label: String, val tone: HeroChipTone)

private fun fixed1(d: Double): String = jsToFixed(d, 1)


fun heroChips(subject: BaseItemDto): List<HeroChip> {
    val chips = ArrayList<HeroChip>()
    subject.productionYear?.takeIf { it != 0 }?.let { chips.add(HeroChip(it.toString(), HeroChipTone.Solid)) }
    val genres = subject.genres.take(2).joinToString(" / ")
    if (genres.isNotEmpty()) chips.add(HeroChip(genres, HeroChipTone.Plain))
    val cr = subject.communityRating
    if (cr != null && cr > 0) chips.add(HeroChip(fixed1(cr), HeroChipTone.Gold))
    val cc = subject.childCount
    if (subject.type == "Series" && cc != null && cc != 0) chips.add(HeroChip("$cc 季", HeroChipTone.Plain))
    val rt = subject.runTimeTicks
    if (subject.type == "Movie" && rt != null && rt != 0L) chips.add(HeroChip(formatRuntime(rt, DurationStyle.Zh), HeroChipTone.Plain))
    if (subject.type == "BoxSet" && cc != null && cc != 0) chips.add(HeroChip("$cc 部", HeroChipTone.Plain))
    val quality = qualityBadges(subject).joinToString(" ")
    if (quality.isNotEmpty()) chips.add(HeroChip(quality, HeroChipTone.Plain))
    return chips
}





const val HERO_META_STAR = "★"






fun heroMetaLine(subject: BaseItemDto, own: BaseItemDto? = null): String {

    val parts = ArrayList<String>()
    (subject.communityRating?.takeIf { it > 0 } ?: own?.communityRating?.takeIf { it > 0 })?.let { parts.add("$HERO_META_STAR ${fixed1(it)}") }
    (subject.productionYear?.takeIf { it > 0 } ?: own?.productionYear?.takeIf { it > 0 })?.let { parts.add(it.toString()) }
    (subject.genres.filter { it.isNotBlank() }.ifEmpty { own?.genres.orEmpty().filter { it.isNotBlank() } }).take(2).joinToString(" / ").takeIf { it.isNotEmpty() }?.let { parts.add(it) }
    (subject.officialRating?.trim()?.takeIf { it.isNotEmpty() } ?: own?.officialRating?.trim()?.takeIf { it.isNotEmpty() })?.let { parts.add(it) }
    return parts.joinToString(" · ")
}

sealed interface HeroAction {
    val label: String
    data class Play(val id: String, val startMs: Long?, override val label: String) : HeroAction
    data class Open(val id: String, override val label: String) : HeroAction
}






fun heroOpenTarget(entry: HeroEntry): String =
    if (entry.item.type == "Episode" && entry.source != HeroSource.Resume) heroSubjectId(entry.item) else entry.item.id


fun heroAction(entry: HeroEntry): HeroAction {
    val item = entry.item
    if (item.type == "Movie" || item.type == "Episode") {
        val pos = item.userData?.playbackPositionTicks
        val resuming = entry.source == HeroSource.Resume && pos != null && pos != 0L && item.userData?.played != true
        val code = if (item.type == "Episode") episodeCode(item) else ""
        val label = "${if (resuming) "继续播放" else "播放"}${if (code.isNotEmpty()) " $code" else ""}"
        return HeroAction.Play(item.id, if (resuming) ticksToMs(pos) else null, label)
    }
    return HeroAction.Open(item.id, "查看详情")
}

data class HeroProgress(

    val title: String,
    val percent: Int,
    val remaining: String? = null,
)


fun heroProgress(entry: HeroEntry): HeroProgress? {
    if (entry.source != HeroSource.Resume) return null
    val p = watchProgress(entry.item) ?: return null
    val texts = cardTexts(entry.item)
    val remaining = remainingText(entry.item)
    return HeroProgress((if (entry.item.type == "Episode") texts.subtitle else texts.title) ?: texts.title, jsRound(p * 100).toInt(), remaining)
}






fun growHeroEntries(current: List<HeroEntry>, resume: List<BaseItemDto>, latest: List<BaseItemDto>, rng: Rng, max: Int = HERO_MAX): List<HeroEntry> {
    val fresh = LinkedHashMap<String, BaseItemDto>()
    for (item in latest + resume) if (item.type != null && item.type in HERO_TYPES) fresh[heroSubjectId(item)] = item
    val kept = current.map { e ->
        val item = fresh[e.key]
        if (item != null && coverRef(item) != null) e.copy(item = item) else e
    }
    if (kept.size >= max) return kept.take(max)
    val have = kept.map { it.key }.toSet()
    val added = buildHeroEntries(resume, latest, rng, Int.MAX_VALUE).filter { it.key !in have }

    val ordered = added.filter { it.source == HeroSource.Resume } + added.filter { it.source == HeroSource.Latest }
    return (kept + ordered).take(max)
}


fun heroPlaceholderHue(seed: String): Int {
    var h = 0L
    for (c in seed) h = (h * 31 + c.code) and 0xFFFFFFFFL
    return (h % 360).toInt()
}
