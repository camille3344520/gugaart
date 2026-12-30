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











data class TvBoxRef(

    val sub: String,

    val site: String,

    val vod: String,
    val line: Int? = null,
    val episode: Int? = null,

    val no: Int? = null,
) {
    val routeId: String get() = encode(this)


    val item: TvBoxRef get() = if (line == null && episode == null && no == null) this else copy(line = null, episode = null, no = null)


    fun play(line: Int, episode: Int): TvBoxRef = copy(line = line, episode = episode, no = null)


    fun episodeNo(n: Int): TvBoxRef = copy(line = null, episode = null, no = n)

    companion object {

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


internal fun MutableCollection<String>.forgetWorks(gone: (TvBoxRef) -> Boolean) {
    removeAll { id -> TvBoxRef.parse(id)?.let(gone) == true }
}
