package com.gugugaga.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject





private fun isHttpUrl(s: String?): Boolean = !s.isNullOrEmpty() && Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(s)


fun absolutizeServerUrl(apiBase: String, url: String): String {
    if (Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(url)) return url

    val path = if (url.startsWith("/emby/")) url.substring("/emby".length) else url
    return joinUrl(apiBase, path)
}

fun absolutizeServerUrl(ctx: UrlContext, url: String): String = absolutizeServerUrl(ctx.apiBase, url)

private class SplitUrl(val base: String, val pairs: List<String>, val hash: String)

private fun splitUrl(url: String): SplitUrl {
    val hashAt = url.indexOf('#')
    val hash = if (hashAt >= 0) url.substring(hashAt) else ""
    val noHash = if (hashAt >= 0) url.substring(0, hashAt) else url
    val q = noHash.indexOf('?')
    if (q < 0) return SplitUrl(noHash, emptyList(), hash)
    return SplitUrl(noHash.substring(0, q), noHash.substring(q + 1).split('&').filter { it.isNotEmpty() }, hash)
}

private fun keyOf(pair: String): String = decodeURIComponentLenient(pair.substringBefore('=').replace('+', ' ')).lowercase()


fun setQueryParams(url: String, params: Map<String, Any?>): String {
    val (base, pairs, hash) = splitUrl(url).let { Triple(it.base, it.pairs, it.hash) }
    var out: List<String> = pairs
    for ((k, v) in params) {
        val lower = k.lowercase()
        out = out.filter { keyOf(it) != lower }
        val s = when (v) {
            null -> null
            is Boolean -> v.toString()
            is Double -> jsNumberToString(v)
            else -> v.toString()
        }
        if (!s.isNullOrEmpty()) out = out + "${encodeURIComponent(k)}=${encodeURIComponent(s)}"
    }
    return "$base${if (out.isNotEmpty()) "?${out.joinToString("&")}" else ""}$hash"
}

fun getQueryParam(url: String, name: String): String? {
    val lower = name.lowercase()
    for (p in splitUrl(url).pairs) {
        if (keyOf(p) == lower) {
            val raw = p.substring(p.indexOf('=') + 1)
            return decodeURIComponentOrNull(raw.replace('+', ' ')) ?: raw
        }
    }
    return null
}


fun ensureApiKey(url: String, token: String?): String {
    if (token.isNullOrEmpty()) return url
    if (getQueryParam(url, "api_key") != null || getQueryParam(url, "X-Emby-Token") != null) return url
    return setQueryParams(url, mapOf("api_key" to token))
}






fun buildStaticStreamUrl(
    ctx: UrlContext,
    itemId: String,
    source: MediaSourceInfo,
    playSessionId: String? = null,

    useExtension: Boolean = false,
): String {
    val ext = if (useExtension && !source.container.isNullOrEmpty()) ".${source.container.split(',')[0]}" else ""
    val q = linkedMapOf<String, Any?>(
        "Static" to true,
        "MediaSourceId" to source.id,
        "DeviceId" to ctx.deviceId,
        "PlaySessionId" to playSessionId,
        "LiveStreamId" to source.liveStreamId,
        "Tag" to source.eTag,
        "api_key" to ctx.token,
    )
    return "${joinUrl(ctx.apiBase, "/Videos/${seg(itemId)}/stream$ext")}?${buildQueryString(q)}"
}


fun buildDirectStreamUrl(
    ctx: UrlContext,
    itemId: String,
    source: MediaSourceInfo,
    playSessionId: String? = null,
    audioStreamIndex: Int? = null,
): String {
    val container = (source.container ?: "mkv").split(',')[0]
    val q = linkedMapOf<String, Any?>(
        "MediaSourceId" to source.id,
        "DeviceId" to ctx.deviceId,
        "PlaySessionId" to playSessionId,
        "LiveStreamId" to source.liveStreamId,
        "AudioStreamIndex" to audioStreamIndex,
        "EnableAutoStreamCopy" to true,
        "Tag" to source.eTag,
        "api_key" to ctx.token,
    )
    return "${joinUrl(ctx.apiBase, "/Videos/${seg(itemId)}/stream.$container")}?${buildQueryString(q)}"
}

data class HlsUrlOptions(
    val playSessionId: String? = null,
    val videoCodecs: List<String>? = null,
    val audioCodecs: List<String>? = null,
    val audioStreamIndex: Int? = null,
    val subtitleStreamIndex: Int? = null,

    val subtitleMethod: String? = null,

    val maxBitrate: Long? = null,
    val maxAudioChannels: Int? = null,
    val maxWidth: Int? = null,
    val maxHeight: Int? = null,

    val segmentContainer: String? = null,
    val transcodeReasons: List<String>? = null,
)





fun buildHlsUrl(ctx: UrlContext, itemId: String, source: MediaSourceInfo, o: HlsUrlOptions = HlsUrlOptions()): String {
    val audioBitrate = 192_000L
    val videoBitrate = if (o.maxBitrate != null && o.maxBitrate > audioBitrate) o.maxBitrate - audioBitrate else null
    val q = linkedMapOf<String, Any?>(
        "DeviceId" to ctx.deviceId,
        "MediaSourceId" to source.id,
        "PlaySessionId" to o.playSessionId,
        "LiveStreamId" to source.liveStreamId,
        "VideoCodec" to (o.videoCodecs?.takeIf { it.isNotEmpty() }?.joinToString(",") ?: "h264"),
        "AudioCodec" to (o.audioCodecs?.takeIf { it.isNotEmpty() }?.joinToString(",") ?: "aac"),
        "AudioStreamIndex" to o.audioStreamIndex,
        "SubtitleStreamIndex" to o.subtitleStreamIndex,
        "SubtitleMethod" to if (o.subtitleStreamIndex != null) o.subtitleMethod else null,
        "VideoBitRate" to videoBitrate,
        "AudioBitRate" to if (videoBitrate != null && videoBitrate != 0L) audioBitrate else null,
        "MaxAudioChannels" to o.maxAudioChannels,
        "MaxWidth" to o.maxWidth,
        "MaxHeight" to o.maxHeight,
        "SegmentContainer" to (o.segmentContainer ?: "ts"),
        "MinSegments" to 1,
        "BreakOnNonKeyFrames" to true,
        "TranscodeReasons" to o.transcodeReasons?.takeIf { it.isNotEmpty() }?.joinToString(","),
        "Tag" to source.eTag,
        "api_key" to ctx.token,
    )
    return "${joinUrl(ctx.apiBase, "/Videos/${seg(itemId)}/master.m3u8")}?${buildQueryString(q)}"
}


fun buildSubtitleUrl(
    ctx: UrlContext,
    itemId: String,
    mediaSourceId: String,
    streamIndex: Int,
    format: String,
    startPositionTicks: Long = 0,
): String {
    val path = "/Videos/${seg(itemId)}/${seg(mediaSourceId)}/Subtitles/$streamIndex/$startPositionTicks/Stream.$format"
    return "${joinUrl(ctx.apiBase, path)}${if (!ctx.token.isNullOrEmpty()) "?${buildQueryString(mapOf("api_key" to ctx.token))}" else ""}"
}





data class PlaybackInfoOptions(
    val deviceProfile: DeviceProfile,
    val mediaSourceId: String? = null,
    val audioStreamIndex: Int? = null,

    val subtitleStreamIndex: Int? = null,
    val startTimeTicks: Long? = null,
    val maxStreamingBitrate: Long? = null,
    val maxAudioChannels: Int? = null,
    val enableDirectPlay: Boolean? = null,
    val enableDirectStream: Boolean? = null,
    val enableTranscoding: Boolean? = null,
    val allowVideoStreamCopy: Boolean? = null,
    val allowAudioStreamCopy: Boolean? = null,

    val isPlayback: Boolean = true,
    val autoOpenLiveStream: Boolean = true,
    val timeoutMs: Long? = null,
)

private fun scalarJson(v: Any): JsonElement = when (v) {
    is Boolean -> JsonPrimitive(v)
    is Int -> JsonPrimitive(v)
    is Long -> JsonPrimitive(v)
    is Double -> JsonPrimitive(v)
    else -> JsonPrimitive(v.toString())
}





suspend fun fetchPlaybackInfo(http: EmbyHttp, userId: String, itemId: String, o: PlaybackInfoOptions): PlaybackInfoResponse {
    val scalars = linkedMapOf<String, Any?>(
        "UserId" to userId,
        "StartTimeTicks" to o.startTimeTicks,
        "IsPlayback" to o.isPlayback,
        "AutoOpenLiveStream" to o.autoOpenLiveStream,
        "MaxStreamingBitrate" to (o.maxStreamingBitrate ?: o.deviceProfile.maxStreamingBitrate),
        "MaxAudioChannels" to o.maxAudioChannels,
        "MediaSourceId" to o.mediaSourceId,
        "AudioStreamIndex" to o.audioStreamIndex,
        "SubtitleStreamIndex" to o.subtitleStreamIndex,
        "EnableDirectPlay" to o.enableDirectPlay,
        "EnableDirectStream" to o.enableDirectStream,
        "EnableTranscoding" to o.enableTranscoding,
        "AllowVideoStreamCopy" to o.allowVideoStreamCopy,
        "AllowAudioStreamCopy" to o.allowAudioStreamCopy,
    )
    val body = buildJsonObject {
        put("DeviceProfile", EmbyJson.encodeToJsonElement(DeviceProfile.serializer(), o.deviceProfile))
        for ((k, v) in scalars) if (v != null) put(k, scalarJson(v))
    }
    val res = http.request(
        "POST",
        "/Items/${seg(itemId)}/PlaybackInfo",
        RequestOptions(
            query = scalars,
            jsonBody = body,
            timeoutMs = o.timeoutMs ?: 30_000,

            retry = RetryMode.Always,
        ),
    )
    val root = try {
        EmbyJson.parseToJsonElement(res.text)
    } catch (_: Exception) {
        null
    }
    if (root !is JsonObject || root["MediaSources"] !is JsonArray) {
        throw EmbyException(EmbyException.Kind.Parse, "PlaybackInfo response has no MediaSources")
    }
    return http.decode(res, PlaybackInfoResponse.serializer())
}





private val LANG_ALIASES: Map<String, String> = mapOf(
    "chi" to "zh", "zho" to "zh", "chs" to "zh", "cht" to "zh", "cmn" to "zh", "yue" to "zh", "zh" to "zh", "zh-cn" to "zh", "zh-tw" to "zh",
    "zh-hk" to "zh", "zh-hans" to "zh", "zh-hant" to "zh", "cn" to "zh",
    "eng" to "en", "en" to "en", "en-us" to "en", "en-gb" to "en",
    "jpn" to "ja", "ja" to "ja", "jp" to "ja",
    "kor" to "ko", "ko" to "ko",
    "fre" to "fr", "fra" to "fr", "fr" to "fr",
    "ger" to "de", "deu" to "de", "de" to "de",
    "spa" to "es", "es" to "es",
    "rus" to "ru", "ru" to "ru",
    "ita" to "it", "it" to "it",
    "por" to "pt", "pt" to "pt",
    "tha" to "th", "th" to "th",
    "vie" to "vi", "vi" to "vi",
    "und" to "", "unk" to "",
)

fun normalizeLanguage(code: String?): String {
    val c = jsTrim(code ?: "").lowercase().replace('_', '-')
    if (c.isEmpty()) return ""
    return LANG_ALIASES[c] ?: LANG_ALIASES[c.split('-')[0]] ?: c.split('-')[0]
}

enum class ChineseVariant { Hans, Hant }

private val HANS_RE = Regex("简|chs(?![A-Za-z0-9_])|simplified|gb2312|(?<![A-Za-z0-9_])gb(?![A-Za-z0-9_])")
private val HANT_RE = Regex("繁|cht(?![A-Za-z0-9_])|traditional|big5")
private val HAN_RANGE = Regex("[\\u4E00-\\u9FFF]")
private val COMMENTARY_RE = Regex("commentary|评论|解说", RegexOption.IGNORE_CASE)


fun chineseVariantOf(stream: MediaStream): ChineseVariant? {
    val lang = (stream.language ?: "").lowercase()
    val text = "${stream.title ?: ""} ${stream.displayTitle ?: ""}".lowercase()
    if (lang == "chs" || lang == "zh-cn" || lang == "zh-hans" || HANS_RE.containsMatchIn(text)) return ChineseVariant.Hans
    if (lang == "cht" || lang == "zh-tw" || lang == "zh-hk" || lang == "zh-hant" || HANT_RE.containsMatchIn(text)) return ChineseVariant.Hant
    return null
}


fun languageScore(stream: MediaStream, preferred: String): Int {
    val want = jsTrim(preferred).lowercase().replace('_', '-')
    if (want.isEmpty()) return 0
    val wantBase = normalizeLanguage(want)
    val lang = normalizeLanguage(stream.language).ifEmpty { normalizeLanguage(stream.displayLanguage) }
    val titleHint = "${stream.title ?: ""} ${stream.displayTitle ?: ""}"
    val langOk = lang == wantBase || (wantBase == "zh" && HAN_RANGE.containsMatchIn("${stream.displayLanguage ?: ""}$titleHint") && lang.isEmpty())
    if (!langOk) return 0
    if (wantBase == "zh" && (want.endsWith("hans") || want.endsWith("hant") || want == "chs" || want == "cht" || want == "zh-cn" || want == "zh-tw")) {
        val wantVariant = if (want.endsWith("hant") || want == "cht" || want == "zh-tw") ChineseVariant.Hant else ChineseVariant.Hans
        val variant = chineseVariantOf(stream)
        if (variant == wantVariant) return 2
        if (variant == null) return 1
        return 0
    }
    return 1
}





@Serializable
enum class SubtitleMode {

    @SerialName("default")
    Default,

    @SerialName("always")
    Always,


    @SerialName("smart")
    Smart,

    @SerialName("onlyForced")
    OnlyForced,

    @SerialName("none")
    None,
}





@Serializable
data class PlaybackPrefs(
    val itemId: String,
    val engine: EngineId,

    val mediaSourceId: String? = null,
    val audioStreamIndex: Int? = null,
    val subtitleStreamIndex: Int? = null,
    val preferredAudioLanguages: List<String>? = null,
    val preferredSubtitleLanguages: List<String>? = null,
    val subtitleMode: SubtitleMode = SubtitleMode.Default,

    val startTimeTicks: Long? = null,

    val maxBitrate: Long? = null,

    val forceTranscode: Boolean = false,

    val directOnly: Boolean = false,

    val deviceProfile: DeviceProfile? = null,

    val subtitleFormat: String? = null,

    val preferStrmTarget: Boolean = true,





    val remoteDirectWithoutReason: Boolean = false,

    val switchesAudioTracks: Boolean = false,
)

fun pickMediaSource(sources: List<MediaSourceInfo>, mediaSourceId: String? = null): MediaSourceInfo? {
    if (!mediaSourceId.isNullOrEmpty()) {
        sources.firstOrNull { it.id == mediaSourceId }?.let { return it }
    }
    return sources.firstOrNull()
}











fun isUnprobedStrmFastPath(item: BaseItemDto, prefs: PlaybackPrefs): Boolean {
    val source = strmSourceDecidableFromRecord(item, prefs) ?: return false


    if (listOf(source.path, source.name, item.name, item.path).any { n -> n != null && HDR_NAME.containsMatchIn(n) }) return false
    return source.mediaStreams.none { it.type == "Video" }
}










fun isAnalysedStrmFromRecord(item: BaseItemDto, prefs: PlaybackPrefs): Boolean {
    val source = strmSourceDecidableFromRecord(item, prefs) ?: return false
    return source.mediaStreams.any { it.type == "Video" }
}


private fun strmSourceDecidableFromRecord(item: BaseItemDto, prefs: PlaybackPrefs): MediaSourceInfo? {
    if (prefs.engine == EngineId.Web || prefs.forceTranscode || !prefs.remoteDirectWithoutReason || !prefs.preferStrmTarget) return null
    if (prefs.audioStreamIndex != null) return null
    if (prefs.subtitleStreamIndex != null && prefs.subtitleStreamIndex != -1) return null
    val source = pickMediaSource(item.mediaSources, prefs.mediaSourceId) ?: return null
    if (!isRemoteSource(source) || !isHttpUrl(source.path)) return null
    if (!source.transcodeReasons.isNullOrEmpty()) return null
    return source
}


private val HDR_NAME = Regex("""(?i)(^|[^a-z0-9])(dv|dovi|dolby[ ._-]?vision|hdr(10)?\+?|hlg)([^a-z0-9]|$)""")


fun isRemoteSource(source: MediaSourceInfo): Boolean {
    if (source.isRemote == true) return true
    if (!source.protocol.isNullOrEmpty() && source.protocol != "File") return true
    val p = source.path ?: ""
    return Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(p) && !Regex("^file:", RegexOption.IGNORE_CASE).containsMatchIn(p)
}

fun selectAudioStream(source: MediaSourceInfo, audioStreamIndex: Int? = null, preferredAudioLanguages: List<String>? = null): MediaStream? {
    val audios = source.mediaStreams.filter { it.type == "Audio" }
    if (audios.isEmpty()) return null
    if (audioStreamIndex != null) audios.firstOrNull { it.index == audioStreamIndex }?.let { return it }
    for (lang in preferredAudioLanguages ?: emptyList()) {
        var best: MediaStream? = null
        var bestScore = 0.0
        for (a in audios) {
            val s = languageScore(a, lang)

            val penalty = if (COMMENTARY_RE.containsMatchIn("${a.title ?: ""} ${a.displayTitle ?: ""}")) 0.5 else 0.0
            val score = s - penalty + (if (a.isDefault == true) 0.1 else 0.0)
            if (s > 0 && score > bestScore) {
                best = a
                bestScore = score
            }
        }
        if (best != null) return best
    }
    if (source.defaultAudioStreamIndex != null) audios.firstOrNull { it.index == source.defaultAudioStreamIndex }?.let { return it }
    return audios.firstOrNull { it.isDefault == true } ?: audios[0]
}


fun selectSubtitleStream(
    source: MediaSourceInfo,
    subtitleStreamIndex: Int? = null,
    preferredSubtitleLanguages: List<String>? = null,
    subtitleMode: SubtitleMode = SubtitleMode.Default,
    audio: MediaStream? = null,
): MediaStream? {
    val subs = source.mediaStreams.filter { it.type == "Subtitle" }
    if (subs.isEmpty()) return null
    if (subtitleStreamIndex == -1) return null
    if (subtitleStreamIndex != null) return subs.firstOrNull { it.index == subtitleStreamIndex }

    val langs = preferredSubtitleLanguages ?: emptyList()
    fun byLanguage(candidates: List<MediaStream>): MediaStream? {
        for (lang in langs) {
            var best: MediaStream? = null
            var bestScore = 0.0
            for (s in candidates) {
                val sc = languageScore(s, lang)

                val score = sc + (if (s.isForced == true) 0.0 else 0.3) + (if (s.isTextSubtitleStream == true) 0.1 else 0.0) + (if (s.isDefault == true) 0.05 else 0.0)
                if (sc > 0 && score > bestScore) {
                    best = s
                    bestScore = score
                }
            }
            if (best != null) return best
        }
        return null
    }

    return when (subtitleMode) {
        SubtitleMode.None -> null
        SubtitleMode.Default -> {
            val d = source.defaultSubtitleStreamIndex
            if (d != null && d >= 0) subs.firstOrNull { it.index == d } else null
        }
        SubtitleMode.Always ->
            byLanguage(subs) ?: subs.firstOrNull { it.isDefault == true && it.isForced != true } ?: subs.firstOrNull { it.isForced != true } ?: subs[0]
        SubtitleMode.OnlyForced -> {
            val forced = subs.filter { it.isForced == true }
            val audioLang = normalizeLanguage(audio?.language)
            forced.firstOrNull { normalizeLanguage(it.language) == audioLang } ?: forced.firstOrNull()
        }
        SubtitleMode.Smart -> {

            val audioLang = normalizeLanguage(audio?.language)
            val understood = audioLang != "" && langs.any { normalizeLanguage(it) == audioLang }
            if (understood) {
                subs.filter { it.isForced == true && normalizeLanguage(it.language) == audioLang }.firstOrNull()
            } else {
                byLanguage(subs.filter { it.isForced != true }) ?: byLanguage(subs)
            }
        }
    }
}





@Serializable
enum class PlaybackMode {
    @SerialName("direct")
    Direct,

    @SerialName("remux")
    Remux,

    @SerialName("transcode")
    Transcode,
}

data class ExternalSubtitleTrack(

    val index: Int,
    val url: String,

    val format: String? = null,
    val lang: String? = null,
    val label: String,
    val isForced: Boolean,
    val isDefault: Boolean,
) {
    override fun toString(): String = "ExternalSubtitleTrack(index=$index, format=$format, lang=$lang, label=$label)"
}

data class SubtitleDelivery(

    val index: Int?,







    val method: String,
    val stream: MediaStream? = null,
    val url: String? = null,
    val format: String? = null,

    val dropped: Boolean = false,
) {
    override fun toString(): String = "SubtitleDelivery(index=$index, method=$method, format=$format, dropped=$dropped)"
}


data class ResolvedCandidate(

    val kind: String,
    val url: String,
    val headers: Map<String, String>,
) {

    override fun toString(): String = "ResolvedCandidate(kind=$kind, headers=${headers.keys})"
}

data class ResolvedPlayback(
    val mode: PlaybackMode,

    val playMethod: PlayMethod,

    val url: String,

    val headers: Map<String, String>,
    val itemId: String,
    val mediaSource: MediaSourceInfo,
    val playSessionId: String?,

    val isRemote: Boolean,

    val remoteUrl: String?,

    val remoteHeaders: Map<String, String>?,





    val strmTarget: String?,




    val candidates: List<ResolvedCandidate>,




    val accelerate: Boolean,
    val isHls: Boolean,
    val audioStreamIndex: Int?,

    val subtitleStreamIndex: Int?,
    val subtitleDelivery: SubtitleDelivery,

    val externalSubtitles: List<ExternalSubtitleTrack>,
    val transcodeReasons: List<String>,
    val durationMs: Long,

    val startPositionMs: Long,

    val synthesizedUrl: Boolean,
) {
    override fun toString(): String =
        "ResolvedPlayback(item=$itemId, mode=$mode, hls=$isHls, remote=$isRemote, candidates=${candidates.map { it.kind }}, url=${Redact.url(url)})"
}


data class ResolveContext(val url: UrlContext, val headers: Map<String, String> = emptyMap())

private val SUBTITLE_FORMATS = setOf("srt", "ass", "ssa", "vtt", "sub")

private fun externalFormatFromUrl(url: String?): String? {
    if (url == null) return null
    return Regex("Stream\\.([A-Za-z0-9]+)(?:[?#]|$)").find(url)?.groupValues?.get(1)?.lowercase()
}

private fun toTrackFormat(f: String?): String? = normalizeSubtitleFormat(f).takeIf { it in SUBTITLE_FORMATS }

private fun defaultSidecarFormat(stream: MediaStream, prefs: PlaybackPrefs): String {
    if (!prefs.subtitleFormat.isNullOrEmpty()) return prefs.subtitleFormat
    val codec = normalizeSubtitleFormat(stream.codec)
    if (codec == "ass" || codec == "ssa") return codec
    return if (prefs.engine == EngineId.Web) "vtt" else "srt"
}

private val KNOWN_METHODS = setOf("Encode", "Embed", "External", "Hls")








fun resolvePlayback(playbackInfo: PlaybackInfoResponse, prefs: PlaybackPrefs, rctx: ResolveContext): ResolvedPlayback {
    val ctx = rctx.url
    if (!playbackInfo.errorCode.isNullOrEmpty()) {
        throw EmbyException(EmbyException.Kind.Playback, "Playback refused: ${playbackInfo.errorCode}", code = playbackInfo.errorCode)
    }
    val source = pickMediaSource(playbackInfo.mediaSources, prefs.mediaSourceId)
        ?: throw EmbyException(EmbyException.Kind.Playback, "Item has no playable media source", code = "NoCompatibleStream")

    val itemId = prefs.itemId
    val playSessionId = playbackInfo.playSessionId
    val streams = source.mediaStreams
    val audio = selectAudioStream(source, prefs.audioStreamIndex, prefs.preferredAudioLanguages)
    val subtitle = selectSubtitleStream(source, prefs.subtitleStreamIndex, prefs.preferredSubtitleLanguages, prefs.subtitleMode, audio)
    val profile = prefs.deviceProfile ?: buildDeviceProfile(prefs.engine, switchesAudioTracks = prefs.switchesAudioTracks)
    val profiles = profile.subtitleProfiles

    fun methodOf(s: MediaStream): String = s.deliveryMethod?.takeIf { it in KNOWN_METHODS } ?: chooseSubtitleMethod(s, profiles)


    val externalSubtitles = ArrayList<ExternalSubtitleTrack>()
    for (s in streams) {
        if (s.type != "Subtitle" || methodOf(s) != "External") continue
        val format = defaultSidecarFormat(s, prefs)
        val url = if (!s.deliveryUrl.isNullOrEmpty()) {
            ensureApiKey(absolutizeServerUrl(ctx, s.deliveryUrl), ctx.token)
        } else {
            buildSubtitleUrl(ctx, itemId, source.id, s.index, format)
        }
        val trackFormat = toTrackFormat(externalFormatFromUrl(s.deliveryUrl) ?: s.deliveryFormat?.takeIf { it.isNotEmpty() } ?: format)
        externalSubtitles.add(
            ExternalSubtitleTrack(
                index = s.index,
                url = url,
                format = trackFormat,
                lang = s.language?.takeIf { it.isNotEmpty() },
                label = describeSubtitleStream(s),
                isForced = s.isForced == true,
                isDefault = s.isDefault == true,
            ),
        )
    }


    var subMethod: String? = if (subtitle != null) methodOf(subtitle) else null
    var droppedSubtitle = false
    val serverCanTranscode = source.supportsTranscoding != false

    var mode: PlaybackMode = when {
        prefs.forceTranscode -> PlaybackMode.Transcode
        source.supportsDirectPlay == true -> PlaybackMode.Direct
        source.supportsDirectStream == true -> PlaybackMode.Remux
        else -> PlaybackMode.Transcode
    }
    if (prefs.remoteDirectWithoutReason && mode != PlaybackMode.Direct && !prefs.forceTranscode && isRemoteSource(source) &&
        isHttpUrl(source.path) && source.transcodeReasons.isNullOrEmpty()
    ) {
        mode = PlaybackMode.Direct
    }


    val containerSubsSurvive = mode == PlaybackMode.Direct || (mode == PlaybackMode.Remux && (!source.directStreamUrl.isNullOrEmpty() || source.transcodingUrl.isNullOrEmpty()))
    if (subtitle != null && subMethod == "Embed" && !containerSubsSurvive) {
        subMethod = chooseSubtitleMethod(subtitle, profiles.filter { it.method != "Embed" })
    }

    if (subtitle != null && subMethod == "Encode" && mode != PlaybackMode.Transcode) {
        if (serverCanTranscode && !prefs.directOnly) {
            mode = PlaybackMode.Transcode
        } else {
            droppedSubtitle = true
            subMethod = null
        }
    }
    if (mode == PlaybackMode.Transcode && !serverCanTranscode && source.transcodingUrl.isNullOrEmpty()) {
        throw EmbyException(EmbyException.Kind.Playback, "Server cannot transcode this item and the client cannot play it directly", code = "NoCompatibleStream")
    }
    if (prefs.directOnly && mode != PlaybackMode.Direct) {
        throw EmbyException(EmbyException.Kind.Playback, "Direct play is not possible for this item", code = "NoCompatibleStream")
    }


    val audioIndex = audio?.index
    val burnSubtitle: Int? = if (!droppedSubtitle && subtitle != null && subMethod == "Encode") subtitle.index else null
    val url: String
    var synthesizedUrl = false
    var isHls = false

    fun patchStreaming(u: String): String = setQueryParams(
        ensureApiKey(u, ctx.token),
        linkedMapOf(
            "AudioStreamIndex" to audioIndex,
            "SubtitleStreamIndex" to burnSubtitle,
            "SubtitleMethod" to if (burnSubtitle != null) "Encode" else null,
            "PlaySessionId" to (playSessionId ?: getQueryParam(u, "PlaySessionId")),
        ),
    )

    if (mode == PlaybackMode.Direct) {
        val serverUrl = source.directStreamUrl?.takeIf { Regex("[?&]static=true", RegexOption.IGNORE_CASE).containsMatchIn(it) }?.let { absolutizeServerUrl(ctx, it) }
        url = if (serverUrl != null) {
            setQueryParams(ensureApiKey(serverUrl, ctx.token), mapOf("PlaySessionId" to (getQueryParam(serverUrl, "PlaySessionId") ?: playSessionId)))
        } else {
            buildStaticStreamUrl(ctx, itemId, source, playSessionId)
        }
    } else if (mode == PlaybackMode.Remux) {
        if (!source.directStreamUrl.isNullOrEmpty()) {
            url = patchStreaming(absolutizeServerUrl(ctx, source.directStreamUrl))
        } else if (!source.transcodingUrl.isNullOrEmpty()) {
            url = patchStreaming(absolutizeServerUrl(ctx, source.transcodingUrl))
            isHls = true
        } else {
            url = buildDirectStreamUrl(ctx, itemId, source, playSessionId, audioIndex)
            synthesizedUrl = true
        }
    } else if (!source.transcodingUrl.isNullOrEmpty()) {
        url = patchStreaming(absolutizeServerUrl(ctx, source.transcodingUrl))
        isHls = true
    } else {
        val tp = profile.transcodingProfiles.firstOrNull { it.type == "Video" && it.protocol == "hls" }
        url = buildHlsUrl(
            ctx,
            itemId,
            source,
            HlsUrlOptions(
                playSessionId = playSessionId,
                videoCodecs = tp?.videoCodec?.split(','),
                audioCodecs = tp?.audioCodec?.split(','),
                audioStreamIndex = audioIndex,
                subtitleStreamIndex = burnSubtitle,
                subtitleMethod = if (burnSubtitle != null) "Encode" else null,
                maxBitrate = prefs.maxBitrate ?: profile.maxStreamingBitrate,
                maxAudioChannels = tp?.maxAudioChannels?.takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.toInt(),
            ),
        )
        synthesizedUrl = true
        isHls = true
    }
    if (!isHls) isHls = Regex("\\.m3u8(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(url)


    val subtitleDelivery: SubtitleDelivery = if (subtitle == null || droppedSubtitle) {
        SubtitleDelivery(index = null, method = "None", dropped = droppedSubtitle)
    } else {
        val effective: String = if (mode == PlaybackMode.Transcode && subMethod == "Encode") "Encode" else (subMethod ?: "None")
        val track = externalSubtitles.firstOrNull { it.index == subtitle.index }
        SubtitleDelivery(
            index = subtitle.index,
            method = effective,
            stream = subtitle,
            url = if (effective == "External" && track != null) track.url else null,
            format = if (effective == "External" && track != null) track.format else null,
        )
    }

    val isRemote = isRemoteSource(source)
    val remoteUrl = if (isRemote && isHttpUrl(source.path)) source.path else null
    val reasons: List<String> = source.transcodeReasons
        ?: (if (mode != PlaybackMode.Direct) (getQueryParam(url, "TranscodeReasons")?.split(',')?.filter { it.isNotEmpty() } ?: emptyList()) else emptyList())


    val strmTarget = remoteUrl
    val embyHeaders = rctx.headers.toMap()
    val candidates = ArrayList<ResolvedCandidate>()
    if (mode == PlaybackMode.Direct && strmTarget != null && prefs.preferStrmTarget) {
        candidates.add(ResolvedCandidate("strm-target", strmTarget, emptyMap()))
    }
    candidates.add(ResolvedCandidate("emby", url, embyHeaders))

    return ResolvedPlayback(
        mode = mode,
        playMethod = when (mode) {
            PlaybackMode.Direct -> PlayMethod.DirectPlay
            PlaybackMode.Remux -> PlayMethod.DirectStream
            PlaybackMode.Transcode -> PlayMethod.Transcode
        },
        url = url,
        headers = embyHeaders.toMap(),
        itemId = itemId,
        mediaSource = source,
        playSessionId = playSessionId,
        isRemote = isRemote,
        remoteUrl = remoteUrl,
        remoteHeaders = if (isRemote && source.requiredHttpHeaders.isNotEmpty()) source.requiredHttpHeaders.toMap() else null,
        strmTarget = strmTarget,
        candidates = candidates,
        accelerate = mode == PlaybackMode.Direct && isRemote && isHttpUrl(source.path),
        isHls = isHls,
        audioStreamIndex = audioIndex,
        subtitleStreamIndex = subtitleDelivery.index,
        subtitleDelivery = subtitleDelivery,
        externalSubtitles = externalSubtitles,
        transcodeReasons = reasons.toList(),
        durationMs = ticksToMs(source.runTimeTicks),
        startPositionMs = ticksToMs(prefs.startTimeTicks),
        synthesizedUrl = synthesizedUrl,
    )
}


@Serializable
data class PlayerLoadOptions(

    val url: String,
    val headers: Map<String, String>? = null,
    val startMs: Long? = null,
    val title: String? = null,

    val isHls: Boolean? = null,

    val externalSubtitles: List<PlayerExternalSubtitle>? = null,




    val httpProxy: String? = null,
    @kotlinx.serialization.Transient val isHdr: Boolean? = null,
    @kotlinx.serialization.Transient val isDolbyVision: Boolean? = null,

    @kotlinx.serialization.Transient val doviProfile: Int? = null,

    @kotlinx.serialization.Transient val isH264HighBitDepth: Boolean? = null,




    @kotlinx.serialization.Transient val cacheMiB: Int? = null,




    @kotlinx.serialization.Transient val prebufferSec: Int? = null,
) {
    override fun toString(): String = "PlayerLoadOptions(url=${Redact.url(url)}, headers=${headers?.keys}, startMs=$startMs, isHls=$isHls, proxy=${httpProxy != null})"
}


fun playbackCacheBytes(cacheMiB: Int): Pair<String, String> = "${cacheMiB}MiB" to "${maxOf(16, cacheMiB / 2)}MiB"

@Serializable
data class PlayerExternalSubtitle(
    val url: String,
    val lang: String? = null,
    val label: String? = null,
    val format: String? = null,
)







fun toPlayerLoadOptions(r: ResolvedPlayback, title: String? = null, url: String? = null, candidate: ResolvedCandidate? = null): PlayerLoadOptions {
    val headers = candidate?.headers ?: r.headers
    val video = r.mediaSource.mediaStreams.firstOrNull { it.type == "Video" }
    val ext = (video?.extendedVideoType ?: "").lowercase()
    val subType = (video?.extendedVideoSubType ?: "").lowercase()
    val range = (video?.videoRange ?: "").lowercase()
    val isDv = ext.contains("dovi") || ext.contains("dolbyvision") || subType.contains("dovi") || subType.contains("dolby")
    val isHdr = isDv || range.contains("hdr") || ext.contains("hdr") || ext.contains("hlg")
    return PlayerLoadOptions(
        url = url ?: candidate?.url ?: r.url,
        isHls = r.isHls,
        startMs = r.startPositionMs,
        headers = headers.takeIf { it.isNotEmpty() },
        title = title?.takeIf { it.isNotEmpty() },
        externalSubtitles = r.externalSubtitles.takeIf { it.isNotEmpty() }?.map {
            PlayerExternalSubtitle(url = it.url, label = it.label, lang = it.lang, format = it.format)
        },
        isHdr = isHdr.takeIf { it },
        isDolbyVision = isDv.takeIf { it },
        doviProfile = if (isDv) doviProfileOf(video?.extendedVideoSubType) else null,
        isH264HighBitDepth = isH264HighBitDepth(video).takeIf { it },
    )
}

private val H264_HIGH_DEPTH_PROFILE = Regex("""high\s*(10|4:?2:?2|4:?4:?4)""", RegexOption.IGNORE_CASE)






fun isH264HighBitDepth(video: MediaStream?): Boolean {
    val codec = video?.codec?.trim()?.lowercase() ?: return false
    if (codec != "h264" && codec != "avc" && codec != "avc1") return false
    return (video.bitDepth ?: 0) > 8 || H264_HIGH_DEPTH_PROFILE.containsMatchIn(video.profile ?: "")
}

private val DOVI_PROFILE = Regex("""dovi\s*profile\s*(\d+)""", RegexOption.IGNORE_CASE)


fun doviProfileOf(extendedVideoSubType: String?): Int? = DOVI_PROFILE.find(extendedVideoSubType ?: "")?.groupValues?.get(1)?.toIntOrNull()

