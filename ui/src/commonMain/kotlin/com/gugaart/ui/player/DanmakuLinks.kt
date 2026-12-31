package com.gugaart.ui.player

import androidx.compose.runtime.snapshotFlow
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.core.DanmakuMatchInput
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import com.gugugaga.core.encodeURIComponent
import com.gugugaga.core.platformHttpClient
import com.gugugaga.danmaku.DanmakuItem
import com.gugugaga.danmaku.match.ParseCommentsOptions
import com.gugugaga.danmaku.match.RawComment
import com.gugugaga.danmaku.match.parseComments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject







private val LINK = Regex("""https?://[^\s"'<>，。、；！？（）【】「」《》]+""", RegexOption.IGNORE_CASE)


private const val MAX_LINKS = 100


fun danmakuLinks(text: String): List<String> = LINK.findAll(text)
    .map { it.value.trimEnd('.', ',', ';', ')', ']') }
    .filter { '.' in it.substringAfter("://").substringBefore('/') }
    .take(MAX_LINKS)
    .toList()


internal fun danmakuLinkUrl(base: String, link: String): String =
    "${base.trim().trimEnd('/')}/comment?url=${encodeURIComponent(link)}&format=json"


internal fun parseLinkComments(body: String): List<DanmakuItem>? {
    val o = try {
        Json.parseToJsonElement(body) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return null
    val raw = o["comments"] as? JsonArray ?: return null
    return parseComments(raw.map { RawComment.fromJson(it) ?: RawComment() }, ParseCommentsOptions(idPrefix = "link")).items
}


internal fun danmakuLinkLine(count: Int, later: Int): String =
    "按链接加载 · $count 条" + if (later > 0) " · 后续 $later 集播放时加载" else ""

private val linkTransport: Transport by lazy { KtorTransport(platformHttpClient()) }


internal class DanmakuLinkSession(

    val server: suspend () -> String,
    val userAgent: String?,
    val input: suspend (String) -> DanmakuMatchInput,

    val localKey: (String) -> String?,
    val log: (String) -> Unit,
    val scope: CoroutineScope,

    val playing: () -> String?,
    val transport: () -> Transport = { DanmakuLinks.transportOverride ?: linkTransport },
)

object DanmakuLinks {
    internal var session: DanmakuLinkSession? = null


    internal var transportOverride: Transport? = null

    private class Loaded(val items: List<DanmakuItem>, val later: Int)


    private val loaded = LinkedHashMap<String, Loaded>()


    private val planned = HashMap<String, String>()

    private const val KEEP = 12
    private const val TIMEOUT_MS = 60_000L

    private fun key(s: DanmakuLinkSession, itemId: String) = s.localKey(itemId) ?: itemId


    fun holds(itemId: String?): Boolean {
        val s = session ?: return false
        return itemId != null && key(s, itemId) in loaded
    }


    fun drop(itemId: String?) {
        val s = session ?: return
        if (itemId == null) return
        loaded.remove(key(s, itemId))
        DanmakuSeasonGuard.inputOf(itemId)?.let { slotOf(s, itemId, it) }?.let { planned.remove(it) }
    }


    suspend fun load(d: PlayerDanmaku, itemId: String, links: List<String>): String? {
        val s = session ?: return "播放器尚未就绪"
        val first = links.firstOrNull() ?: return null

        return s.scope.async {
            val (items, error) = fetch(s, first)
            if (items == null) return@async error
            val later = plan(s, itemId, links.drop(1))
            keep(s, itemId, items, later)
            if (s.playing() == itemId) show(d, itemId, items, later)
            null
        }.await()
    }





    suspend fun before(d: PlayerDanmaku, itemId: String, auto: Boolean): Boolean {
        val s = session ?: return false
        loaded[key(s, itemId)]?.let {
            show(d, itemId, it.items, it.later)
            return true
        }
        if (!auto || planned.isEmpty()) return false
        val slot = slot(s, itemId) ?: return false
        val link = planned[slot] ?: return false
        DanmakuFinder.note(itemId, "正在按链接加载…")
        val (items, _) = fetch(s, link)

        if (s.playing() != itemId) return true
        if (items == null || planned[slot] != link) {
            DanmakuFinder.note(itemId, null)
            return false
        }
        planned.remove(slot)
        keep(s, itemId, items, 0)
        show(d, itemId, items, 0)
        return true
    }


    suspend fun hold(d: PlayerDanmaku, itemId: String) {
        snapshotFlow { d.items }.collect { now ->
            val s = session ?: return@collect
            val mine = loaded[key(s, itemId)] ?: return@collect
            if (now !== mine.items && s.playing() == itemId) d.loadItems(mine.items)
        }
    }

    private fun keep(s: DanmakuLinkSession, itemId: String, items: List<DanmakuItem>, later: Int) {
        val k = key(s, itemId)
        loaded.remove(k)
        loaded[k] = Loaded(items, later)
        while (loaded.size > KEEP) loaded.remove(loaded.keys.first())
    }

    private fun show(d: PlayerDanmaku, itemId: String, items: List<DanmakuItem>, later: Int) {
        DanmakuFinder.takeOver(itemId, danmakuLinkLine(items.size, later))
        DanmakuSeasonGuard.userChose = itemId
        DanmakuSeasonGuard.trust(itemId)
        d.loadItems(items)
    }


    private suspend fun plan(s: DanmakuLinkSession, itemId: String, rest: List<String>): Int {
        if (rest.isEmpty()) return 0
        val input = inputOf(s, itemId) ?: return 0
        val episode = input.episodeNumber ?: return 0
        if (input.kind != "episode") return 0
        rest.forEachIndexed { i, link -> slotOf(s, itemId, input, episode + i + 1)?.let { planned[it] = link } }
        return rest.size
    }

    private suspend fun inputOf(s: DanmakuLinkSession, itemId: String): DanmakuMatchInput? = try {
        s.input(itemId)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun slot(s: DanmakuLinkSession, itemId: String): String? = inputOf(s, itemId)?.let { slotOf(s, itemId, it) }

    private fun slotOf(s: DanmakuLinkSession, itemId: String, input: DanmakuMatchInput, episode: Int? = input.episodeNumber): String? {
        if (input.kind != "episode" || episode == null) return null
        return "${key(s, itemId).substringBefore(':')}|${input.title}|${input.seasonNumber ?: 1}|$episode"
    }


    private suspend fun fetch(s: DanmakuLinkSession, link: String): Pair<List<DanmakuItem>?, String?> {
        val res = try {
            val base = s.server()
            if (base.isBlank()) return null to "未配置弹幕服务器"
            val headers = buildMap {
                put("Accept", "application/json")
                s.userAgent?.let { put("User-Agent", it) }
            }
            withTimeoutOrNull(TIMEOUT_MS) { s.transport().execute(TransportRequest(danmakuLinkUrl(base, link), "GET", headers, timeoutMs = TIMEOUT_MS)) }
                ?: return null to "弹幕服务器响应超时"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            s.log("弹幕：按链接加载没成（${e::class.simpleName}）")
            return null to "连不上弹幕服务器"
        }
        if (res.status !in 200..299) {
            s.log("弹幕：按链接加载没成（HTTP ${res.status}）")
            return null to "弹幕服务器返回 HTTP ${res.status}"
        }
        val items = parseLinkComments(res.text) ?: return null to "弹幕服务器的回复无法识别"
        if (items.isEmpty()) return null to "这个链接没有取到弹幕"
        s.log("弹幕：按链接加载 ${items.size} 条")
        return items to null
    }


    fun reset() {
        session = null
        loaded.clear()
        planned.clear()
        transportOverride = null
    }
}
