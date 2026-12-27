package com.gugaart.ui.tvbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.TvBoxQuality
import com.gugaart.tvbox.TvBoxSite


















@Immutable
internal data class TvBoxLineNow(val key: TvBoxLineKey, val quality: String? = null)


internal enum class TvBoxLineKind {

    Auto,


    Site,


    Line,


    All,


    Shares,


    Share,


    Heading,
    ;


    val choice: Boolean get() = this == Auto || this == Site || this == Line
}


@Immutable
internal data class TvBoxLineRow(
    val id: String,
    val kind: TvBoxLineKind,
    val name: String,

    val note: String = "",

    val key: TvBoxLineKey? = null,

    val selected: Boolean = false,
    val playing: Boolean = false,

    val dead: Boolean = false,

    val missing: Boolean = false,

    val keep: String = "",

    val vias: List<String> = emptyList(),
) {
    val focusable: Boolean get() = kind != TvBoxLineKind.Heading
}


@Immutable
internal data class TvBoxLineTable(

    val rows: List<TvBoxLineRow>,

    val all: List<TvBoxLineRow>,

    val shares: List<TvBoxLineRow>,
    val siteCount: Int,
    val lineCount: Int,

    val direct: Boolean,

    internal val order: List<Pair<String, List<TvBoxLineKey>>>,
) {

    val sites: List<TvBoxLineRow> get() = rows.filter { it.kind == TvBoxLineKind.Site }


    internal fun rowLike(row: TvBoxLineRow): TvBoxLineRow? {
        val key = row.key ?: return null
        rows.firstOrNull { it.focusable && it.key == key }?.let { return it }
        if (shares.any { it.key == key }) return rows.firstOrNull { it.kind == TvBoxLineKind.Shares }
        val site = order.firstOrNull { key in it.second }?.first ?: return null
        return rows.firstOrNull { it.id == "site:$site" }
    }

    companion object {
        val EMPTY = TvBoxLineTable(emptyList(), emptyList(), emptyList(), 0, 0, direct = false, order = emptyList())
    }
}


private const val DIRECT_SITES = 2

private class LineFact(val key: TvBoxLineKey, val site: String, val siteName: String, val flag: String, val cand: TvBoxCandidate, val missing: Boolean, val via: String = VIA_DIRECT) {

    val subs: String? by lazy(LazyThreadSafetyMode.NONE) { tvboxChineseSubs(flag, cand.name.takeIf { !missing })?.let { if (it) "中字" else "无字幕" } }
}

private fun siteIdOf(ref: TvBoxRef): String = ref.sub + "|" + ref.site











internal fun buildTvBoxLineTable(
    origins: List<TvBoxOrigin>,
    list: TvBoxEpisodeList,
    status: Map<SpiderPan, Boolean>?,
    episode: Int? = null,
    lock: TvBoxLineKey? = null,
    now: TvBoxLineNow? = null,
    last: TvBoxLineKey? = now?.key,
    more: Boolean = false,
    bad: Set<TvBoxLineKey> = emptySet(),
    dropping: Set<TvBoxLineKey> = emptySet(),
    siteName: (String) -> String = { it },
    lineName: (String) -> String = { it },
    siteOf: (TvBoxRef) -> TvBoxSite? = { null },
    previous: TvBoxLineTable? = null,
): TvBoxLineTable {
    val byRoute = origins.associateBy { it.ref.item.routeId }
    val here = HashMap<TvBoxLineKey, TvBoxCandidate>()
    if (episode != null) for (c in list.episode(episode)?.candidates.orEmpty()) here.getOrPut(c.key) { c }
    val facts = LinkedHashMap<TvBoxLineKey, LineFact>()
    val shared = ArrayList<TvBoxLineChoice>()

    val drives = HashMap<String, Boolean>()
    fun drive(site: String, l: TvBoxLineChoice): Boolean = drives.getOrPut(site) {
        siteOf(l.source)?.let { tvboxSearchRole(it) == TvBoxSearchRole.Netdisk } == true ||
            list.lines.any { o -> siteIdOf(o.source) == site && (o.share != null || byRoute[o.key.source]?.detail?.lines?.getOrNull(o.line).let { SpiderPan.detect(it?.flag, it?.episodes?.firstOrNull()?.url) } != null) }
    }
    for ((i, l) in list.lines.withIndex()) {
        if (l.share != null) {
            shared += l
            continue
        }

        if (l.count <= 0) continue
        val origin = byRoute[l.key.source]
        val line = origin?.detail?.lines?.getOrNull(l.line)
        val flag = (line?.flag ?: l.label).trim()
        val site = siteIdOf(l.source)
        val cand = here[l.key] ?: TvBoxCandidate(
            source = l.source, line = l.line, index = 0, flag = flag, name = "", url = "", tier = l.tier,
            pan = SpiderPan.detect(flag, line?.episodes?.firstOrNull()?.url), order = i,
        )
        facts[l.key] = LineFact(
            l.key, site, siteName(origin?.siteName.orEmpty().trim()).trim(), lineName(flag).trim().ifEmpty { flag.ifEmpty { "线路 ${l.line + 1}" } },
            cand, missing = episode != null && l.key !in here,
            via = tvboxVia(cand.pan, flag, line?.episodes?.firstOrNull()?.url, siteOf(l.source)?.kind, drive(site, l)),
        )
    }


    val playing = now?.takeIf { it.key in facts && (it.key !in bad || !it.quality.isNullOrBlank()) }
    val broken = if (playing != null) bad - playing.key else bad

    val ranked = facts.values.partition { !it.missing }.let { (have, not) -> rank(have, status, last, broken) + rank(not, status, last, broken) }
    val old = previous?.takeIf { it.order.isNotEmpty() }
    val bySite = LinkedHashMap<String, MutableList<LineFact>>()
    for (f in ranked) bySite.getOrPut(f.site) { ArrayList() } += f
    val order = keepOrder(old?.order?.map { it.first }.orEmpty(), bySite.keys.toList()).map { site ->
        val had = old?.order?.firstOrNull { it.first == site }?.second.orEmpty()
        site to keepOrder(had, bySite.getValue(site).map { it.key })
    }
    val names = apart(order.map { (site, _) -> bySite.getValue(site).first().siteName })

    val lineNames = HashMap<TvBoxLineKey, String>()
    for ((_, keys) in order) keys.zip(apart(keys.map { facts.getValue(it).flag })).toMap(lineNames)
    val direct = order.size in 1..DIRECT_SITES && !more

    val locked = lock?.takeIf { it in facts }
    fun quality(f: LineFact): String? = now?.quality?.takeIf { now.key == f.key && it.isNotBlank() } ?: TvBoxQuality.label(f.cand.tier)
    fun dead(f: LineFact): Boolean = f.missing || f.key in broken

    fun note(f: LineFact, line: Boolean = false): String {
        val slow = f.key in dropping
        val tier = if (line && TvBoxQuality.tier(f.flag) != 1) null else quality(f)
        return when {
            f.key in broken -> "无法播放"
            f.key == playing?.key -> if (slow) "当前 · 掉帧" else listOfNotNull("当前", quality(f)).joinToString(" · ")
            f.missing -> "暂无本集"
            f.cand.pan != null && status?.get(f.cand.pan) == false -> "需登录" + tvboxPanShort(f.cand.pan)
            slow -> listOfNotNull("掉帧", f.subs, tier).joinToString(" · ")
            else -> listOfNotNull(f.subs, tier).joinToString(" · ")
        }
    }

    fun lineRow(f: LineFact) = TvBoxLineRow(
        "line:${f.key.source}|${f.key.line}", TvBoxLineKind.Line, lineNames.getValue(f.key), note(f, line = true), f.key,
        selected = f.key == locked, playing = f.key == playing?.key, dead = dead(f), missing = f.missing, vias = listOf(f.via),
    )

    val all = ArrayList<TvBoxLineRow>()
    for ((i, o) in order.withIndex()) {
        all += TvBoxLineRow("head:${o.first}", TvBoxLineKind.Heading, names[i], "${o.second.size} 条")
        for (k in o.second) all += lineRow(facts.getValue(k))
    }

    val rows = ArrayList<TvBoxLineRow>()
    rows += autoRow(ranked, order.map { it.first }.zip(names).toMap(), locked, playing, status, broken, ::quality)
    if (direct) {
        rows += all
    } else {
        for ((i, o) in order.withIndex()) {

            val f = playing?.key?.let(facts::get)?.takeIf { it.site == o.first }
                ?: locked?.let(facts::get)?.takeIf { it.site == o.first }
                ?: bySite.getValue(o.first).first()
            rows += TvBoxLineRow(
                "site:${o.first}", TvBoxLineKind.Site, names[i], note(f), f.key,
                selected = locked != null && facts.getValue(locked).site == o.first,
                playing = f.key == playing?.key, dead = dead(f), missing = f.missing,

                vias = (listOf(f.via) + bySite.getValue(o.first).filter { !it.missing }.map { it.via }).distinct(),
            )
        }
        if (facts.size > order.size) rows += TvBoxLineRow("all", TvBoxLineKind.All, "全部线路", "${facts.size} 条 ›")
    }
    val shareNames = apart(shared.map { l ->
        val site = siteName(byRoute[l.key.source]?.siteName.orEmpty().trim()).trim()
        lineName(l.share?.flag.orEmpty().trim()).trim().ifEmpty { site.ifEmpty { "分享" } }
    })
    val shareRows = shared.mapIndexed { i, l ->
        val pan = l.share?.pan?.let(::tvboxPanShort)
        TvBoxLineRow("share:${l.key.source}|${l.key.line}", TvBoxLineKind.Share, shareNames[i], "打开目录", l.key, vias = listOf(pan ?: tvboxVia(null, l.share?.flag.orEmpty(), l.share?.url, null, driveSite = true)))
    }
    if (shareRows.size == 1) rows += shareRows else if (shareRows.size > 1) rows += TvBoxLineRow("shares", TvBoxLineKind.Shares, "网盘分享", "${shareRows.size} 条 ›")

    return TvBoxLineTable(rows, all, if (shareRows.size > 1) shareRows else emptyList(), order.size, facts.size, direct, order)
}

private fun rank(facts: List<LineFact>, status: Map<SpiderPan, Boolean>?, last: TvBoxLineKey?, bad: Set<TvBoxLineKey>): List<LineFact> {


    val lastAt = facts.indexOfFirst { it.key == last }
    val cands = facts.mapIndexed { i, f -> f.cand.copy(order = if (i == lastAt) -1 else i) }
    fun at(c: TvBoxCandidate): Int = if (c.order < 0) lastAt else c.order
    return tvboxRankCandidates(cands, status, isBad = { facts[at(it)].key in bad }).map { facts[at(it)] }
}


private fun autoRow(
    ranked: List<LineFact>,
    names: Map<String, String>,
    locked: TvBoxLineKey?,
    playing: TvBoxLineNow?,
    status: Map<SpiderPan, Boolean>?,
    bad: Set<TvBoxLineKey>,
    quality: (LineFact) -> String?,
): TvBoxLineRow {
    val f = (if (locked == null) ranked.firstOrNull { it.key == playing?.key } else null) ?: ranked.firstOrNull { !it.missing }
    var keep = ""
    val note = when {
        f == null -> ""
        f.key in bad -> "无法播放"
        f.cand.pan != null && f.key != playing?.key && status?.get(f.cand.pan) == false -> "需登录" + tvboxPanShort(f.cand.pan)
        else -> {

            keep = listOfNotNull(if (f.via == VIA_JS) VIA_DIRECT else f.via, quality(f)).joinToString(" ")
            listOfNotNull("当前".takeIf { locked == null }, names[f.site], keep.ifEmpty { null }).joinToString(" ")
        }
    }
    return TvBoxLineRow("auto", TvBoxLineKind.Auto, "自动", note, selected = locked == null, keep = keep, vias = listOfNotNull(f?.via))
}


private fun <T> keepOrder(had: List<T>, now: List<T>): List<T> {
    if (had.isEmpty()) return now
    val live = now.toHashSet()
    val kept = had.filter { it in live }
    val seen = kept.toHashSet()
    return kept + now.filter { it !in seen }
}


private fun apart(raw: List<String>): List<String> {
    val seen = HashMap<String, Int>()
    return raw.mapIndexed { i, n ->
        if (n.isEmpty()) return@mapIndexed "来源 ${i + 1}"
        val k = (seen[n] ?: 0) + 1
        seen[n] = k
        if (k == 1) n else "$n $k"
    }
}





@Composable
internal fun rememberTvBoxLineTable(
    st: TvBoxWorkState,
    episode: Int? = null,
    now: TvBoxLineNow? = null,
    dropping: Set<TvBoxLineKey> = emptySet(),
    siteName: (String) -> String = Same,
    lineName: (String) -> String = Same,
): TvBoxLineTable {
    val lock = TvBoxHistory.lockOf(st.work)
    val last = now?.key ?: TvBoxHistory.of(st.work)?.lineKey
    val table = remember(st) { arrayOfNulls<TvBoxLineTable>(1) }
    return remember(st, st.list, st.origins, st.status, st.fetching, episode, now, lock, last, dropping, siteName, lineName) {

        val bad = if (episode == null) emptySet() else st.list.lines.filter { TvBoxLineHealth.isBad(st.work, episode, it.source, it.line) }.mapTo(HashSet()) { it.key }
        buildTvBoxLineTable(
            st.origins, st.list, st.status, episode, lock, now, last, more = st.fetching, bad = bad, dropping = dropping,
            siteName = siteName, lineName = lineName, siteOf = TvBoxWorks::siteOf, previous = table[0],
        ).also { table[0] = it }
    }
}

private val Same: (String) -> String = { it }
