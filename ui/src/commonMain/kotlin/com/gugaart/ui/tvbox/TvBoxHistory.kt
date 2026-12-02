package com.gugaart.ui.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugugaga.app.platform.LocalStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/*
 * TVBox 的观看记录（只在本机）：一部片一条，记最后看的那一集 / 位置。首页「接着看」、详情页「接着看第 N 集」、播放器续播都读它。
 * 最多 200 条，旧的挤掉。
 *
 * 2026-12-02 起按「这部片 + 第几集」记（[TvBoxWatch.no]，合成选集的集号，TvBoxEpisodes.kt）：换了线路 / 换了站，位置照样接得上；
 * 实际放的来源和线路另记（[TvBoxWatch.src] / [TvBoxWatch.line]，「和上一集同一条线路」用）。
 * 旧记录没有集号：按它记的线路 / 第几个在详情里算出集号（[TvBoxHistory.episodeNoOf]），读得出来，不丢。
 *
 * 同一个存储里还放着各部片锁定的线路（详情页「线路」那一格，默认自动）。
 */

data class TvBoxWatch(
    /** 这部片的详情页 id（[TvBoxRef.routeId]，不带线路 / 集）。 */
    val item: String,
    val sub: String,
    val name: String,
    val pic: String?,
    val episodeName: String?,
    /** 实际放的线路 / 这条线路里的第几个（[src] 那个来源里的）。 */
    val line: Int,
    val episode: Int,
    val positionMs: Long,
    val at: Long,
    /** 合成选集里的集号；旧记录（2026-12-02 之前）= null。 */
    val no: Int? = null,
    /** 实际放的来源（详情页那一级的 routeId）；就是这部片自己 = null。 */
    val src: String? = null,
) {
    /** 接着看去哪：新记录 = 第 [no] 集（线路自动挑）；旧记录 = 原来那条线路的那一个。 */
    val playRef: TvBoxRef? get() = TvBoxRef.parse(item)?.let { r -> if (no != null) r.episodeNo(no) else r.play(line, episode) }

    /** 上一次放的那条线路。 */
    val lineKey: TvBoxLineKey get() = TvBoxLineKey(src ?: item, line)
}

object TvBoxHistory {
    private const val KEY = "gugaart.tvbox.history.v1"
    private const val LOCK_KEY = "gugaart.tvbox.lock.v1"
    private const val MAX = 200

    private var local: LocalStore? = null

    var entries: List<TvBoxWatch> by mutableStateOf(emptyList())
        private set

    /** 锁定的线路：这部片的详情页 id → 那条线路。没有 = 自动。 */
    var locks: Map<String, TvBoxLineKey> by mutableStateOf(emptyMap())
        private set

    fun bind(store: LocalStore) {
        if (local != null) return
        local = store
        entries = read(store.get(KEY))
        locks = readLocks(store.get(LOCK_KEY))
    }

    /** 测试隔离：清空内存与绑定（TvBoxHub.reset 时调，避免上一个测试的「接着看」漏进来）。 */
    internal fun clear() {
        entries = emptyList()
        locks = emptyMap()
        local = null
    }

    fun record(ref: TvBoxRef, positionMs: Long) {
        val d = TvBoxDetails.get(ref)
        val itemId = ref.item.routeId
        val old = entries.firstOrNull { it.item == itemId }
        val no = ref.no
        val w = if (no != null) {
            // 合成选集的一集：实际放的来源 / 线路在 TvBoxPlaying（preparePlayback 记的）；同一集重记时没有就留旧的
            val now = TvBoxPlaying.of(ref.routeId)
            val same = old?.no == no
            val list = TvBoxWorks.list(ref.item)
            TvBoxWatch(
                item = itemId,
                sub = ref.sub,
                name = d?.let { TvBoxDetails.displayTitle(ref.item, it) } ?: old?.name ?: "",
                pic = d?.pic ?: old?.pic,
                episodeName = if (list.episodes.size > 1) list.episode(no)?.label ?: "第 $no 集" else null,
                line = now?.line ?: old?.line?.takeIf { same } ?: 0,
                episode = now?.index ?: old?.episode?.takeIf { same } ?: 0,
                positionMs = positionMs.coerceAtLeast(0),
                at = com.gugugaga.core.currentTimeMillis(),
                no = no,
                src = if (now != null) now.source.item.routeId.takeIf { it != itemId } else old?.src?.takeIf { same },
            )
        } else {
            val line = ref.line ?: 0
            val ep = ref.episode ?: 0
            TvBoxWatch(
                item = itemId,
                sub = ref.sub,
                name = d?.let { TvBoxDetails.displayTitle(ref.item, it) } ?: old?.name ?: "",
                pic = d?.pic ?: old?.pic,
                episodeName = d?.lines?.getOrNull(line)?.episodes?.getOrNull(ep)?.name?.takeIf { (d.lines.getOrNull(line)?.episodes?.size ?: 0) > 1 },
                line = line,
                episode = ep,
                positionMs = positionMs.coerceAtLeast(0),
                at = com.gugugaga.core.currentTimeMillis(),
            )
        }
        if (w.name.isEmpty()) return
        // 一部片一条（12-02 首页「接着看」谷雨三张、宝珠两张）：同一部片别的站的那条（登记的别的来源、或者同名）让给这一条
        val alts = TvBoxAlternatives.of(ref.item).mapTo(HashSet()) { it.item.routeId }
        val key = tvboxTitleKey(w.name)
        entries = (listOf(w) + entries.filterNot { it.item == itemId || (it.sub == w.sub && (it.item in alts || key.isNotEmpty() && tvboxTitleKey(it.name) == key)) }).take(MAX)
        save()
    }

    /**
     * 这条记录是第几集：新记录直接是 [TvBoxWatch.no]；旧记录按它的线路 / 第几个在详情里算（详情还没读 = null）。
     * [detail] 不给就用缓存里的。
     */
    fun episodeNoOf(w: TvBoxWatch, detail: com.gugaart.tvbox.TvVodDetail? = TvBoxRef.parse(w.item)?.let { TvBoxDetails.get(it) }): Int? {
        w.no?.let { return it }
        val eps = detail?.lines?.getOrNull(w.line)?.episodes ?: return null
        return tvboxLineNumbers(eps).getOrNull(w.episode)
    }

    /** 这一集上次看到哪（毫秒）；不是这一集 / 没看过 = null。合成选集的一集按集号比（换了线路也接得上）。 */
    fun positionMs(play: TvBoxRef): Long? {
        val w = entries.firstOrNull { it.item == play.item.routeId } ?: return null
        if (w.positionMs <= 5_000) return null
        val no = play.no
        val hit = if (no != null) {
            episodeNoOf(w) == no
        } else {
            w.src == null && w.line == (play.line ?: 0) && w.episode == (play.episode ?: 0)
        }
        return if (hit) w.positionMs else null
    }

    /** 上次放的线路（这部片自己的线路；放的是别的站 = null）。旧的选集面板用。 */
    fun lastLine(item: TvBoxRef): Int? = entries.firstOrNull { it.item == item.routeId }?.takeIf { it.src == null }?.line

    fun of(item: TvBoxRef): TvBoxWatch? = entries.firstOrNull { it.item == item.routeId }

    /**
     * 首页「接着看」：一部片一张（12-02 谷雨三张、宝珠两张——之前的版本按站各记一条、名字是分享名）。
     * 同名、或者一个是另一个加上年份 / 清晰度这些（「谷雨 (2026) 4K HQ…」=「谷雨」，[tvboxAnchorTitle]）算同一部，留最近的。
     */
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
        entries = entries.filterNot { it.item == item }
        save()
    }

    /** 这部片锁定的线路；自动 = null。 */
    fun lockOf(work: TvBoxRef): TvBoxLineKey? = locks[work.item.routeId]

    /** 锁定一条线路；[key] = null 回到自动。 */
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

    internal fun write(list: List<TvBoxWatch>): String {
        val arr = buildJsonArray {
            for (w in list) add(buildJsonObject {
                put("i", w.item); put("u", w.sub); put("n", w.name)
                w.pic?.let { put("p", it) }
                w.episodeName?.let { put("en", it) }
                put("l", w.line); put("e", w.episode); put("ms", w.positionMs); put("at", w.at)
                w.no?.let { put("no", it) }
                w.src?.let { put("src", it) }
            })
        }
        return arr.toString()
    }

    internal fun read(raw: String?): List<TvBoxWatch> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            (Json.parseToJsonElement(raw) as JsonArray).mapNotNull { e ->
                val o = e.jsonObject
                TvBoxWatch(
                    item = o["i"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    sub = o["u"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    name = o["n"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    pic = o["p"]?.jsonPrimitive?.content,
                    episodeName = o["en"]?.jsonPrimitive?.content,
                    line = o["l"]?.jsonPrimitive?.intOrNull ?: 0,
                    episode = o["e"]?.jsonPrimitive?.intOrNull ?: 0,
                    positionMs = o["ms"]?.jsonPrimitive?.longOrNull ?: 0,
                    at = o["at"]?.jsonPrimitive?.longOrNull ?: 0,
                    no = o["no"]?.jsonPrimitive?.intOrNull,
                    src = o["src"]?.jsonPrimitive?.content,
                )
            }
        }.getOrDefault(emptyList())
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
