package com.gugaart.ui.tvbox

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/*
 * TVBox 的条目怎么进上游路由：路由模型是上游的（`Route.Item(id)` / `Route.Play(id)`），不能加字段；
 * 和「别台的条目」（data/RemoteBrowse.kt 的 `srv~`）同一个办法——写成一个带前缀的 id，详情页 / 播放器的入口认出来就走 TVBox 那一套。
 * 前缀之后是 base64url(JSON)：站点 key、片子 id 里什么字符都可能有（`/`、`~`、中文），整段编码最省心。
 */

/**
 * 一部片（详情页）；[line] / [episode] 不为 null = 某条线路的第几个（播放器，旧写法：网盘目录、直播、预告花絮还用它）；
 * [no] 不为 null = 这部片合成的选集里的第 [no] 集，线路放的时候自动挑（TvBoxEpisodes.kt，2026-12-02）。
 */
data class TvBoxRef(
    /** 订阅的本地 id（[TvBoxSub.id]）。 */
    val sub: String,
    /** 站点 key；网盘的条目是 `pan:<种类>`。 */
    val site: String,
    /** 站点给的片子 id（vod_id）。 */
    val vod: String,
    val line: Int? = null,
    val episode: Int? = null,
    /** 合成选集里的集号（自动挑线路）；旧的 id 没有这一项 = null。 */
    val no: Int? = null,
) {
    val routeId: String get() = encode(this)

    /** 去掉线路 / 集 = 这部片的详情页。 */
    val item: TvBoxRef get() = if (line == null && episode == null && no == null) this else copy(line = null, episode = null, no = null)

    /** 某条线路的第几个（指定线路）。 */
    fun play(line: Int, episode: Int): TvBoxRef = copy(line = line, episode = episode, no = null)

    /** 合成选集里的第 [n] 集（线路自动挑）。 */
    fun episodeNo(n: Int): TvBoxRef = copy(line = null, episode = null, no = n)

    companion object {
        /** Emby 的条目 id 是十六进制 / 数字，「别台」是 `srv~`，不会以它开头。 */
        const val PREFIX = "tvb~"

        @OptIn(ExperimentalEncodingApi::class)
        private val b64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

        @OptIn(ExperimentalEncodingApi::class)
        fun encode(ref: TvBoxRef): String {
            val o = buildJsonObject {
                put("u", ref.sub)
                put("s", ref.site)
                put("v", ref.vod)
                ref.line?.let { put("l", it) }
                ref.episode?.let { put("e", it) }
                ref.no?.let { put("n", it) }
            }
            return PREFIX + b64.encode(o.toString().encodeToByteArray())
        }

        /** 路由里的 id → TVBox 的条目；不是 = null。纯函数，有单测。 */
        @OptIn(ExperimentalEncodingApi::class)
        fun parse(id: String?): TvBoxRef? {
            if (id == null || !id.startsWith(PREFIX)) return null
            return runCatching {
                val o: JsonObject = Json.parseToJsonElement(b64.decode(id.substring(PREFIX.length)).decodeToString()).jsonObject
                TvBoxRef(
                    sub = o.getValue("u").jsonPrimitive.content,
                    site = o.getValue("s").jsonPrimitive.content,
                    vod = o.getValue("v").jsonPrimitive.content,
                    line = o["l"]?.jsonPrimitive?.intOrNull,
                    episode = o["e"]?.jsonPrimitive?.intOrNull,
                    no = o["n"]?.jsonPrimitive?.intOrNull,
                )
            }.getOrNull()
        }

        fun isTvBox(id: String?): Boolean = id != null && id.startsWith(PREFIX)
    }
}
