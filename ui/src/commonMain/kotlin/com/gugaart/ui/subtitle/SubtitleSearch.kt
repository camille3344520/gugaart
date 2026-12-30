package com.gugaart.ui.subtitle

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.player.DanmakuSeasonFacts
import com.gugaart.ui.servers.isJellyfin
import com.gugaart.ui.servers.jellyfinStreamHeaders
import com.gugaart.ui.servers.jellyfinUrl
import com.gugugaga.app.model.isStrmSource
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.EmbyException
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.RequestOptions
import com.gugugaga.core.RetryMode
import com.gugugaga.core.encodeURIComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull








data class ReadPlan(val url: String, val headers: Map<String, String>, val viaEmby: Boolean) {
    override fun toString(): String = "ReadPlan(viaEmby=$viaEmby)"
}


data class SubtitleTarget(
    val itemId: String,
    val mediaSourceId: String?,

    val title: String,

    val fileName: String,

    val nameQuery: String,
    val runtimeMs: Long?,

    val size: Long?,
    val read: ReadPlan?,

    val externalBefore: Map<Int, String?>,

    val isStrm: Boolean = false,

    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,

    val name: String? = null,

    val altQuery: String? = null,

    val seriesId: String? = null,
) {
    override fun toString(): String = "SubtitleTarget(item=$itemId, source=$mediaSourceId, read=$read)"





    val shooterName: String get() = if (nameQuery == codeOf(fileName)) fileName else nameQuery

    companion object {
        private val VIDEO_EXT = Regex("""\.(mkv|mp4|m4v|avi|ts|m2ts|mov|wmv|flv|webm|rmvb|iso|mpg|mpeg|vob|strm)$""", RegexOption.IGNORE_CASE)


        fun baseName(path: String?): String? {
            val p = path?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val noQuery = p.substringBefore('?').substringBefore('#')
            val last = noQuery.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
            return percentDecode(last).takeIf { it.isNotBlank() }
        }

        private fun percentDecode(s: String): String {
            if ('%' !in s) return s
            val out = ArrayList<Byte>(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '%' && i + 2 < s.length) {
                    val v = s.substring(i + 1, i + 3).toIntOrNull(16)
                    if (v != null) {
                        out += v.toByte()
                        i += 3
                        continue
                    }
                }
                for (b in c.toString().encodeToByteArray()) out += b
                i++
            }
            return out.toByteArray().decodeToString()
        }


        fun titleOf(item: BaseItemDto): String = if (item.type == "Episode") listOfNotNull(
            item.seriesName,
            item.indexNumber?.let { "第 $it 集" },
            item.name.takeIf { it.isNotBlank() },
        ).joinToString(" · ") else listOfNotNull(item.name, item.productionYear?.let { "($it)" }).joinToString(" ")



        fun fileNameLooksMeaningful(fileName: String?, item: BaseItemDto): Boolean {
            val trimmed = fileName?.trim().orEmpty()
            val base = trimmed.substringBeforeLast('.', trimmed).trim()

            if (base.length < (if (base.any(::isCjkChar)) 2 else 4)) return false
            if (base.all { it in '0'..'9' }) return false
            if (HASH_NAME.matches(base)) return false
            val tokens = base.split(NAME_SPLIT).filter { it.isNotEmpty() }
            if (tokens.isEmpty() || tokens.all { it.lowercase() in GENERIC_FILE_WORDS }) return false
            val hasSeparator = base.any { it !in 'A'..'Z' && it !in 'a'..'z' && it !in '0'..'9' && !isCjkChar(it) }
            if (!hasSeparator && base.length <= 12) {
                val names = listOfNotNull(item.name, item.seriesName).flatMap { it.split(NAME_SPLIT).filter { t -> t.isNotEmpty() } }
                val lower = base.lowercase()
                if (names.none { it.lowercase() == lower || it.contains(base) || base.contains(it) }) return false
            }
            return true
        }


        fun metadataNameQuery(item: BaseItemDto): String = if (item.type == "Episode" && item.seriesName != null) {
            "${item.seriesName} S${(item.parentIndexNumber ?: 1).toString().padStart(2, '0')}E${(item.indexNumber ?: 1).toString().padStart(2, '0')}"
        } else listOfNotNull(item.name.takeIf { it.isNotBlank() }, item.productionYear?.takeIf { it > 0 }?.toString()).joinToString(" ")






        fun altNameQueryOf(item: BaseItemDto): String? {
            val series = item.seriesName
            return when {
                item.type == "Episode" && series != null && series.any(::isCjkChar) -> "$series 第${item.indexNumber ?: 1}集"
                item.type != "Episode" -> item.productionYear?.takeIf { it > 0 }?.let { item.name.takeIf { n -> n.isNotBlank() } }
                else -> null
            }
        }






        fun nameQueryOf(item: BaseItemDto, fileName: String?): String {

            if (com.gugaart.ui.tvbox.TvBoxRef.isTvBox(item.id)) return metadataNameQuery(item)

            fileName?.let(::codeOf)?.let { return it }
            if (fileName != null && VIDEO_EXT.containsMatchIn(fileName) && fileNameLooksMeaningful(fileName, item) && fileNameNamesEpisode(fileName, item)) return fileName
            return metadataNameQuery(item)
        }




        fun fileNameNamesEpisode(fileName: String, item: BaseItemDto): Boolean {
            if (item.type != "Episode") return true
            val parts = parseName(fileName)
            val episode = item.indexNumber ?: return true
            val season = item.parentIndexNumber ?: 1
            return parts.episode == episode && (parts.season == season || (parts.season == null && season <= 1))
        }





        fun of(item: BaseItemDto, source: MediaSourceInfo?, client: EmbyClient?, strmTarget: String? = null, remoteHeaders: Map<String, String>? = null): SubtitleTarget {
            val tvbox = com.gugaart.ui.tvbox.TvBoxRef.isTvBox(item.id)
            val remote = strmTarget ?: source?.path?.takeIf { source.isRemote == true || source.protocol.equals("Http", ignoreCase = true) }?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            val fileName = if (tvbox) nameQueryOf(item, null) else baseName(remote ?: source?.path) ?: nameQueryOf(item, null)
            val read = when {

                source == null || tvbox -> null
                remote != null -> ReadPlan(remote, remoteHeaders ?: source.requiredHttpHeaders, viaEmby = false)

                client != null && !client.accessToken.isNullOrEmpty() -> ReadPlan(
                    client.jellyfinUrl(client.http.url("/Videos/${encodeURIComponent(item.id)}/stream", mapOf("Static" to "true", "MediaSourceId" to source.id))),
                    client.jellyfinStreamHeaders(),
                    viaEmby = true,
                )
                else -> null
            }
            return SubtitleTarget(
                itemId = item.id,
                mediaSourceId = source?.id,
                title = titleOf(item),
                fileName = fileName,
                nameQuery = nameQueryOf(item, fileName),

                runtimeMs = ((source?.runTimeTicks ?: item.runTimeTicks)?.div(10_000))?.takeIf { it > 0 } ?: com.gugaart.ui.tvbox.TvBoxPlaying.durationMs(item.id),
                size = source?.size,
                read = read,
                externalBefore = externalSubtitles(source),
                isStrm = strmTarget != null || (source != null && isStrmSource(source)),
                season = item.parentIndexNumber.takeIf { item.type == "Episode" },
                episode = item.indexNumber.takeIf { item.type == "Episode" },
                year = item.productionYear?.takeIf { it > 0 },
                name = (if (item.type == "Episode") item.seriesName ?: item.name else item.name).takeIf { it.isNotBlank() },
                altQuery = altNameQueryOf(item),
                seriesId = item.seriesId?.takeIf { item.type == "Episode" && it.isNotEmpty() },
            )
        }

        fun externalSubtitles(source: MediaSourceInfo?): Map<Int, String?> =
            source?.mediaStreams.orEmpty().filter { it.type == "Subtitle" && it.isExternal == true }.associate { it.index to it.path }
    }
}


sealed interface SourceState {
    data object Idle : SourceState
    data object Busy : SourceState
    data class Done(val count: Int) : SourceState


    data class Off(val why: String) : SourceState
    data class Failed(val why: String) : SourceState
}


sealed interface PrintState {
    data object Idle : PrintState
    data object Busy : PrintState
    data class Got(val prints: FilePrints) : PrintState
    data class Missing(val why: String) : PrintState
}


sealed interface ApplyState {

    val key: String


    data class Working(override val key: String, val step: String) : ApplyState
    data class Done(override val key: String, val note: String) : ApplyState






    data class Failed(override val key: String, val why: String, val upload: UploadFail? = null, val danmaku: Boolean = false) : ApplyState
}


enum class UploadFail {

    Exists,


    Denied,


    Other,
}


enum class HitAction(val label: String) {

    ServerSave("保存到服务器"),


    Upload("保存到服务器"),
    Retry("重试"),


    Local("仅本次播放"),


    PlayLoad("播放并加载"),
}





fun hitActionsOf(hit: SubtitleHit, inPlayer: Boolean, canUpload: Boolean, apply: ApplyState?): List<HitAction> {
    if (hit.toEmby) return listOf(HitAction.ServerSave)

    if ((apply as? ApplyState.Failed)?.takeIf { it.key == hit.key }?.danmaku == true) return emptyList()
    val local = if (inPlayer) HitAction.Local else HitAction.PlayLoad
    if (!canUpload) return listOf(local)
    val failed = (apply as? ApplyState.Failed)?.takeIf { it.key == hit.key }?.upload
    return when (failed) {
        UploadFail.Exists, UploadFail.Denied -> listOf(local)
        UploadFail.Other -> listOf(HitAction.Retry, local)
        null -> listOf(HitAction.Upload, local)
    }
}






object SubtitleManagerPlugin {

    const val ID = "944151cb7308487b80233e5c352bc545"
    const val UPLOAD = "/SubtitleManager/Upload"


    val NAMES = setOf("subtitle manager", "字幕管理器", "字幕マネージャー", "자막 관리자")
}


fun subtitleUploadAvailable(plugins: kotlinx.serialization.json.JsonElement?, policy: JsonObject?): Boolean {
    val admin = (policy?.get("IsAdministrator") as? JsonPrimitive)?.booleanOrNull == true
    if (!admin) return false
    val list = plugins as? kotlinx.serialization.json.JsonArray ?: return false
    return list.any { p ->
        val o = p as? JsonObject ?: return@any false
        val id = (o["Id"] as? JsonPrimitive)?.content?.replace("-", "")?.lowercase()
        val name = (o["Name"] as? JsonPrimitive)?.content?.trim()?.lowercase()
        id == SubtitleManagerPlugin.ID || name in SubtitleManagerPlugin.NAMES
    }
}


sealed interface UploadAnswer {
    data object Ok : UploadAnswer
    data object Exists : UploadAnswer
    data class Failed(val message: String) : UploadAnswer
}

fun uploadAnswerOf(body: String): UploadAnswer {
    if (body.isBlank()) return UploadAnswer.Ok
    val o = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return UploadAnswer.Failed(body.take(120))
    if ((o["Success"] as? JsonPrimitive)?.booleanOrNull == true) return UploadAnswer.Ok
    val msg = (o["Message"] as? JsonPrimitive)?.content.orEmpty()
    return if ("already exists" in msg.lowercase()) UploadAnswer.Exists else UploadAnswer.Failed(msg)
}


fun uploadLanguageOf(lang: SubLang): String = when (lang) {
    SubLang.English -> "eng"
    SubLang.Japanese -> "jpn"
    SubLang.Korean -> "kor"
    else -> "chi"
}


class SubtitleUploadException(val fail: UploadFail, message: String) : Exception(message)


fun serverDownloadAllowed(policy: JsonObject?): Boolean? {
    if (policy == null) return null
    val admin = (policy["IsAdministrator"] as? JsonPrimitive)?.booleanOrNull
    val dl = (policy["EnableSubtitleDownloading"] as? JsonPrimitive)?.booleanOrNull

    return dl == true || admin == true || dl == null
}


fun newExternalIndex(before: Map<Int, String?>, after: Map<Int, String?>): Int? {
    val oldPaths = before.values.filterNotNull().toSet()
    val byPath = after.filter { (_, p) -> p != null && p !in oldPaths }.keys
    if (byPath.isNotEmpty()) return byPath.max()
    return after.keys.filter { it !in before.keys }.maxOrNull()
}




@Stable
class SubtitleSearchSession(
    val target: SubtitleTarget,
    private val client: EmbyClient?,
    private val net: SubtitleNet,
    val online: Boolean,

    val subtitleLangs: List<String> = SmartMatch.DEFAULT_LANGS,

    private val aliasSource: (suspend () -> List<String>)? = null,
) {
    var lang by mutableStateOf(SearchLang.Chinese)
    var query by mutableStateOf(target.nameQuery)
    var server: SourceState by mutableStateOf(SourceState.Idle)
        private set
    var thunder: SourceState by mutableStateOf(SourceState.Idle)
        private set
    var shooter: SourceState by mutableStateOf(SourceState.Idle)
        private set
    var print: PrintState by mutableStateOf(PrintState.Idle)
        private set
    var hits: List<SubtitleHit> by mutableStateOf(emptyList())
        private set

    var smartHits: List<ScoredHit> by mutableStateOf(emptyList())
        private set


    var best: ScoredHit? by mutableStateOf(null)
        private set
    private var applyState: ApplyState? by mutableStateOf(null)
    var apply: ApplyState?
        get() = applyState
        internal set(value) {
            applyState = value

            if (labelled != null && value?.key != labelled) {
                labelled = null
                publish()
            }
        }


    private var danmakuUrls: Set<String> = emptySet()


    private var cleanUrls: Set<String> = emptySet()


    private var screening: Set<String> = emptySet()


    private var labelled: String? = null


    var canUpload: Boolean by mutableStateOf(false)
        internal set
    private var uploadChecked = false

    private var serverHits: List<SubtitleHit> = emptyList()
    private var thunderHits: List<SubtitleHit> = emptyList()
    private var shooterHits: List<SubtitleHit> = emptyList()
    private var serverAllowed: Boolean? = null


    val searching: Boolean get() = listOf(server, thunder, shooter).any { it == SourceState.Busy || it == SourceState.Idle } || print == PrintState.Busy


    private fun isDanmaku(h: SubtitleHit): Boolean = h.url != null && h.url in danmakuUrls







    private fun suspected(h: SubtitleHit): Boolean {
        if (!DanmakuSniff.nameLooksLikeDanmaku(h.name)) return false
        if (h.url != null && h.url in cleanUrls) return false
        if (h.source == SubSource.Server) {
            val key = nameKey(h.name)
            if ((thunderHits + shooterHits).any { it.url != null && it.url in cleanUrls && nameKey(it.name) == key }) return false
        }
        return true
    }


    private fun nameKey(name: String): String = name.filterNot { it.isWhitespace() }.lowercase()

    private fun publish() {
        val all = serverHits + shooterHits + thunderHits
        val kept = all.filterNot { isDanmaku(it) || suspected(it) }

        val shown = all.filter { (!isDanmaku(it) && !suspected(it)) || it.key == labelled }
        hits = rankHits(shown, target.runtimeMs)

        smartHits = SmartMatch.rank(kept, smartFile())
        best = smartHits.firstOrNull { it.score.passes && it.hit.url !in screening }

        if (thunder is SourceState.Done) thunder = SourceState.Done(thunderHits.count { !isDanmaku(it) && !suspected(it) })
        if (shooter is SourceState.Done) shooter = SourceState.Done(shooterHits.count { !isDanmaku(it) && !suspected(it) })
        if (server is SourceState.Done) server = SourceState.Done(serverHits.count { !isDanmaku(it) && !suspected(it) })
    }


    private var lastSeason: Int? = null
    private var seasonEpisodes: Int? = null


    private var aliases: List<String> = emptyList()


    fun smartFile(): SmartFile = SmartFile.of(target, subtitleLangs, query, lastSeason, seasonEpisodes, aliases)


    private suspend fun loadAliases() {
        val src = aliasSource ?: return
        if (aliases.isNotEmpty()) return
        val got = try {
            src()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (got.isEmpty()) return
        aliases = got
        publish()
    }


    private suspend fun loadSeasons() {
        val c = client ?: return
        val sid = target.seriesId ?: return
        if (target.season == null || lastSeason != null) return
        val list = DanmakuSeasonFacts.seasons(c, sid) ?: return
        lastSeason = list.mapNotNull { it.indexNumber }.filter { it > 0 }.maxOrNull()
        seasonEpisodes = list.firstOrNull { it.indexNumber == target.season }?.childCount
    }


    fun scoreOf(hit: SubtitleHit): SmartScore =
        smartHits.firstOrNull { it.hit.key == hit.key }?.score ?: SmartMatch.score(hit, smartFile())


    suspend fun run(previewResults: Boolean = true) = coroutineScope {
        serverHits = emptyList()
        thunderHits = emptyList()
        shooterHits = emptyList()
        screening = emptySet()
        loadSeasons()
        publish()
        server = SourceState.Busy
        if (online) {
            thunder = SourceState.Busy
            shooter = SourceState.Busy
        }
        val al = async { loadAliases() }
        val s = async { searchServer() }
        val up = async { checkUpload() }
        if (online) {
            val prints = if (print is PrintState.Got) (print as PrintState.Got).prints else fingerprint()
            val t = async { searchThunder(prints?.thunderCid, previewResults) }
            val sh = async { searchShooter(prints?.shooterHash) }
            t.await()
            sh.await()
        } else {
            thunder = SourceState.Off("在线字幕已关闭")
            shooter = SourceState.Off("在线字幕已关闭")
        }
        s.await()
        up.await()
        al.await()
    }


    private suspend fun checkUpload() {
        if (uploadChecked || !online) return
        val c = client?.takeIf { !it.isJellyfin } ?: return
        val uid = c.userId ?: return
        uploadChecked = true
        canUpload = try {
            val policy = (c.getJson("/Users/${encodeURIComponent(uid)}") as? JsonObject)?.get("Policy") as? JsonObject
            if ((policy?.get("IsAdministrator") as? JsonPrimitive)?.booleanOrNull != true) false
            else subtitleUploadAvailable(c.getJson("/Plugins"), policy)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }






    suspend fun uploadToServer(hit: SubtitleHit, pollMs: Long = 1_500, attempts: Int = 10): Int? {
        val c = client ?: throw IllegalStateException("未登录")
        val (text, format) = fetchText(hit)
        apply = ApplyState.Working(hit.key, "保存到服务器…")
        val answer = try {
            val res = c.http.request(
                "POST",
                SubtitleManagerPlugin.UPLOAD,
                RequestOptions(
                    query = mapOf("ItemId" to target.itemId, "Language" to uploadLanguageOf(hit.lang), "Format" to format.ext, "IsForced" to "false"),
                    textBody = text,
                    headers = mapOf("Content-Type" to "text/plain; charset=utf-8"),
                    timeoutMs = 60_000,
                    retry = RetryMode.Never,
                ),
            )
            uploadAnswerOf(res.text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: EmbyException) {
            throw if (e.status == 401 || e.status == 403) SubtitleUploadException(UploadFail.Denied, "权限不足") else SubtitleUploadException(UploadFail.Other, "保存失败")
        }
        when (answer) {
            UploadAnswer.Ok -> {}
            UploadAnswer.Exists -> throw SubtitleUploadException(UploadFail.Exists, "服务器已有此字幕")
            is UploadAnswer.Failed -> throw SubtitleUploadException(UploadFail.Other, "保存失败")
        }
        apply = ApplyState.Working(hit.key, "等待服务器刷新…")
        return awaitNewExternal(c, pollMs, attempts)
    }


    private suspend fun awaitNewExternal(c: EmbyClient, pollMs: Long, attempts: Int): Int? {
        val ms = target.mediaSourceId
        repeat(attempts) { n ->
            if (n > 0) delay(pollMs)
            val after = try {
                val item = c.getItem(target.itemId)
                SubtitleTarget.externalSubtitles(item.mediaSources.firstOrNull { it.id == ms } ?: item.mediaSources.firstOrNull())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (after != null) newExternalIndex(target.externalBefore, after)?.let { return it }
        }
        return null
    }


    internal suspend fun searchOtherNames(): Boolean = coroutineScope {
        if (!online || lang != SearchLang.Chinese) return@coroutineScope false
        val names = aliases.filter { n -> n.any { it in 'a'..'z' || it in 'A'..'Z' } }.ifEmpty { aliases }.take(2)
        if (names.isEmpty()) return@coroutineScope false
        val more = names.map { n -> async { net.getText(SubtitleProviders.thunderUrl(otherNameQuery(n, target))) } }.awaitAll()
            .filter { it.ok }.flatMap { SubtitleProviders.parseThunder(it.text, null) }
        thunderHits = (thunderHits + more).distinctBy { it.key }
        publish()
        true
    }


    suspend fun runName() {
        if (!online) return
        val prints = (print as? PrintState.Got)?.prints
        searchThunder(prints?.thunderCid)
    }

    private suspend fun fingerprint(): FilePrints? {
        val plan = target.read
        if (plan == null) {
            print = PrintState.Missing("无文件指纹，仅按文件名匹配")
            return null
        }
        print = PrintState.Busy
        val spans = SpanReader(net, plan)
        val got = withTimeoutOrNull(20_000) { Fingerprint.compute(target.size) { span -> spans.read(span) } }
        print = if (got != null) PrintState.Got(got) else PrintState.Missing("无文件指纹，仅按文件名匹配")
        return got
    }

    private suspend fun searchServer() {
        val c = client
        val ms = target.mediaSourceId
        if (c == null || ms == null) {
            server = SourceState.Off("未登录")
            return
        }
        server = SourceState.Busy
        if (serverAllowed == null) serverAllowed = try {
            val uid = c.userId
            if (uid == null) null else serverDownloadAllowed((c.getJson("/Users/${encodeURIComponent(uid)}") as? JsonObject)?.get("Policy") as? JsonObject)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (serverAllowed == false) {
            server = SourceState.Off("账号没有「允许下载字幕」权限")
            return
        }
        server = try {
            val res = c.http.request(
                "GET",
                "/Items/${encodeURIComponent(target.itemId)}/RemoteSearch/Subtitles/${lang.emby}",
                RequestOptions(query = mapOf("MediaSourceId" to ms), timeoutMs = 45_000),
            )
            serverHits = SubtitleProviders.parseEmbyRemote(res.text, lang)
            publish()
            SourceState.Done(serverHits.count { !isDanmaku(it) && !suspected(it) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: EmbyException) {
            when (e.status) {
                401, 403 -> SourceState.Off("账号没有搜索字幕的权限")
                404 -> SourceState.Off("不支持字幕搜索")
                else -> SourceState.Failed("无响应（${e.status ?: "网络"}）")
            }
        } catch (_: Exception) {
            SourceState.Failed("无响应")
        }
    }

    private suspend fun searchThunder(cid: String?, previewResults: Boolean = true) {
        if (lang != SearchLang.Chinese) {
            thunder = SourceState.Off("迅雷仅提供中文字幕")
            thunderHits = emptyList()
            publish()
            return
        }
        val q = query.trim().ifEmpty { target.nameQuery }
        thunder = SourceState.Busy
        var r = net.getText(SubtitleProviders.thunderUrl(q))
        var hits = if (r.ok) SubtitleProviders.parseThunder(r.text, cid) else emptyList()


        val alt = target.altQuery
        if (r.ok && alt != null && alt != q && q == target.nameQuery && (hits.isEmpty() || !namesThisEpisode(hits))) {
            val r2 = net.getText(SubtitleProviders.thunderUrl(alt))
            if (r2.ok) {

                val more = SubtitleProviders.parseThunder(r2.text, cid).filterNot { conflictsWithThisEpisode(it) }
                if (hits.isEmpty()) r = r2
                hits = (hits + more).distinctBy { it.key }
            }
        }
        if (!r.ok) {
            thunder = SourceState.Failed(r.failed ?: "返回 ${r.status}")
            return
        }
        thunderHits = hits

        if (!previewResults) {
            thunder = SourceState.Done(hits.size)
            publish()
            return
        }

        screening = screenTargets(hits).mapNotNull { it.url }.toSet()
        publish()
        screen(hits)
        thunder = SourceState.Done(thunderHits.count { !isDanmaku(it) && !suspected(it) })
    }





    private fun screenTargets(hits: List<SubtitleHit>): List<SubtitleHit> {
        val ranked = SmartMatch.rank(hits, smartFile()).map { it.hit }.filter { it.url != null && it.subFormat != null }
        val top = ranked.take(SCREEN_TAKE)
        val named = ranked.filter { it !in top && DanmakuSniff.nameLooksLikeDanmaku(it.name) }.take(SCREEN_SUSPECTS)
        return top + named
    }





    private suspend fun screen(hits: List<SubtitleHit>) {
        val targets = screenTargets(hits)

        for (h in hits) {
            val url = h.url ?: continue
            when (DanmakuCache.get(url)?.isDanmaku) {
                true -> danmakuUrls = danmakuUrls + url
                false -> cleanUrls = cleanUrls + url
                null -> {}
            }
        }
        val gate = Semaphore(SCREEN_PARALLEL)
        val verdicts = coroutineScope {
            targets.map { h ->
                async {
                    val url = h.url!!
                    url to (DanmakuCache.get(url) ?: gate.withPermit { screenOne(url, h.subFormat!!) }?.also { DanmakuCache.put(url, it) })
                }
            }.awaitAll()
        }
        for ((url, v) in verdicts) when (v?.isDanmaku) {
            true -> danmakuUrls = danmakuUrls + url
            false -> cleanUrls = cleanUrls + url
            null -> {}
        }
        screening = emptySet()
        publish()
    }

    private suspend fun screenOne(url: String, format: SubFormat): DanmakuVerdict? {
        val r = withTimeoutOrNull(SCREEN_TIMEOUT_MS) { net.getBytesCapped(url, SCREEN_MAX_BYTES, SCREEN_TIMEOUT_MS) } ?: return null
        if (!r.ok) return null
        val d = SubtitleText.decode(r.bytes, format, r.contentType) as? DecodedSubtitle.Ok ?: return null
        return DanmakuSniff.judge(d.text, format)
    }






    private fun namesThisEpisode(hits: List<SubtitleHit>): Boolean {
        if (target.episode == null) return true
        val file = smartFile()
        return hits.count { SmartMatch.score(it, file).pinned } >= EPISODE_HITS
    }


    private fun conflictsWithThisEpisode(h: SubtitleHit): Boolean {
        val p = parseName(h.name)
        return (p.season != null && target.season != null && p.season != target.season) ||
            (p.episode != null && target.episode != null && p.episode != target.episode)
    }

    private suspend fun searchShooter(hash: String?) {
        shooter = SourceState.Busy

        val r = net.postForm(SubtitleProviders.SHOOTER_API, SubtitleProviders.shooterForm(hash, target.shooterName, lang))
        shooter = if (r.ok) {
            shooterHits = SubtitleProviders.parseShooter(r.text, target.shooterName, lang, hashSent = !hash.isNullOrEmpty())
            publish()
            SourceState.Done(shooterHits.count { !isDanmaku(it) && !suspected(it) })
        } else SourceState.Failed(r.failed ?: "返回 ${r.status}")
    }




    suspend fun downloadToEmby(hit: SubtitleHit, pollMs: Long = 1_500, attempts: Int = 10): Int? {
        val c = client ?: throw IllegalStateException("未登录")
        val ms = target.mediaSourceId ?: throw IllegalStateException("无片源信息")
        val id = hit.serverId ?: throw IllegalStateException("非服务器字幕")
        apply = ApplyState.Working(hit.key, "保存到服务器…")
        c.http.send(
            "POST",
            "/Items/${encodeURIComponent(target.itemId)}/RemoteSearch/Subtitles/${encodeURIComponent(id)}",
            RequestOptions(query = mapOf("MediaSourceId" to ms), timeoutMs = 60_000, retry = RetryMode.Never),
        )
        apply = ApplyState.Working(hit.key, "等待服务器刷新…")
        repeat(attempts) { n ->
            if (n > 0) delay(pollMs)
            val after = try {
                val item = c.getItem(target.itemId)
                SubtitleTarget.externalSubtitles(item.mediaSources.firstOrNull { it.id == ms } ?: item.mediaSources.firstOrNull())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (after != null) newExternalIndex(target.externalBefore, after)?.let { return it }
        }
        return null
    }






    suspend fun fetchAll(hit: SubtitleHit): List<ArchiveSub> {
        val url = hit.url ?: throw SubtitleFetchException("无下载地址")
        val format = hit.subFormat
        if (format == null && hit.format != ARCHIVE_ZIP) throw SubtitleFetchException("不支持的字幕格式")
        apply = ApplyState.Working(hit.key, "下载中…")
        val r = net.getBytes(url)
        if (!r.ok) throw SubtitleFetchException(r.failed?.let { "下载失败：$it" } ?: "下载失败（${r.status}）")
        if (format == null || SubtitleArchive.isZip(r.bytes) || SubtitleArchive.unsupportedKind(r.bytes) != null) {
            val subs = try {
                SubtitleArchive.subtitles(r.bytes)
            } catch (e: ArchiveException) {
                throw SubtitleFetchException(e.message ?: "无法解压压缩包")
            }
            return SubtitleArchive.rank(subs, target.season, target.episode)
        }
        return listOf(ArchiveSub(hit.name, decodeChecked(hit, url, r, format), format))
    }

    suspend fun fetchText(hit: SubtitleHit): Pair<String, SubFormat> {
        val best = fetchAll(hit).first()
        return best.text to best.format
    }

    private fun decodeChecked(hit: SubtitleHit, url: String, r: NetBytes, format: SubFormat): String {
        val text = when (val d = SubtitleText.decode(r.bytes, format, r.contentType)) {
            is DecodedSubtitle.Ok -> d.text
            is DecodedSubtitle.Bad -> throw SubtitleFetchException(d.why)
        }

        val v = DanmakuSniff.judge(text, format)
        DanmakuCache.put(url, v)
        if (v.isDanmaku) {
            markDanmaku(hit)
            throw DanmakuFileException(v)
        }
        return text
    }


    private fun markDanmaku(hit: SubtitleHit) {
        val url = hit.url ?: return
        danmakuUrls = danmakuUrls + url
        cleanUrls = cleanUrls - url
        labelled = hit.key
        publish()
    }
}


internal fun otherNameQuery(name: String, t: SubtitleTarget): String {
    val e = t.episode ?: return listOfNotNull(name, t.year?.toString()).joinToString(" ")
    return "$name S${(t.season ?: 1).toString().padStart(2, '0')}E${e.toString().padStart(2, '0')}"
}

open class SubtitleFetchException(message: String) : Exception(message)


class DanmakuFileException(val verdict: DanmakuVerdict) : SubtitleFetchException(DANMAKU_LABEL)


private const val EPISODE_HITS = 3


const val SCREEN_TAKE = 12


const val SCREEN_SUSPECTS = 8


const val SCREEN_PARALLEL = 3


const val SCREEN_TIMEOUT_MS = 10_000L


const val SCREEN_MAX_BYTES = 2L shl 20


internal fun hostOf(url: String): String {
    val i = url.indexOf("://")
    if (i < 0) return ""
    val rest = url.substring(i + 3)
    return url.substring(0, i).lowercase() + "://" + rest.substringBefore('/').substringBefore('?').lowercase()
}


internal fun resolveLocation(base: String, loc: String): String = when {
    loc.startsWith("http://") || loc.startsWith("https://") -> loc
    loc.startsWith("//") -> base.substringBefore("://") + ":" + loc
    loc.startsWith("/") -> hostOf(base) + loc
    else -> base.substringBeforeLast('/') + "/" + loc
}


private val HASH_NAME = Regex("^[0-9a-fA-F]{8,}$")


private val NAME_SPLIT = Regex("[^A-Za-z0-9" + '\u4e00' + "-" + '\u9fff' + "]+")


private val GENERIC_FILE_WORDS = setOf("stream", "video", "play", "playlist", "index", "master", "download", "media", "file", "movie", "film", "tmp", "temp", "out", "output", "default", "main")

private fun isCjkChar(c: Char): Boolean = c >= '\u4e00' && c <= '\u9fff'
