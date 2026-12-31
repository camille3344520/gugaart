package com.gugaart.ui.backup

import com.gugugaga.core.StoredLine
import com.gugugaga.core.assembleUrl
import com.gugugaga.core.lineFromBaseUrl
import com.gugugaga.core.addressFromBaseUrl
import com.gugaart.ui.servers.mergedLines
import androidx.compose.runtime.staticCompositionLocalOf
import com.gugaart.ui.danmaku.DanmakuServers
import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.data.GugaSettingsStore
import com.gugugaga.app.AppGraph
import com.gugugaga.core.KeyValueStore
import com.gugugaga.core.StoredServer
import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import com.gugugaga.core.isSameAddress
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi













const val BACKUP_FILE_NAME = "gugaart-backup.json"
const val BACKUP_VERSION = 1

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }


private fun serverEntry(s: StoredServer, lines: List<StoredLine>): JsonObject {
    val raw = json.encodeToJsonElement(StoredServer.serializer(), s) as JsonObject
    val out = LinkedHashMap<String, JsonElement>()
    for ((k, v) in raw) if (k !in setOf("accounts", "headers", "activeUserId", "lastUsedAt")) out[k] = v
    out["userNames"] = buildJsonArray { s.accounts.map { it.userName }.distinct().forEach { add(JsonPrimitive(it)) } }

    if (lines.isNotEmpty()) out["lines"] = buildJsonArray {
        lines.forEach { l -> add(buildJsonObject { put("url", assembleUrl(l.address)); put("name", l.remark) }) }
    }
    return JsonObject(out)
}


fun backupJson(
    settings: JsonObject,
    prefs: String?,
    servers: List<StoredServer>,
    danmakuServers: List<String>,
    tmdbToken: String,
    createdAt: String,
    platform: String,
    lines: Map<String, List<StoredLine>> = emptyMap(),
): String = buildJsonObject {
    put("app", "gugaart")
    put("kind", "config")
    put("version", BACKUP_VERSION)
    put("createdAt", createdAt)
    put("platform", platform)
    put("settings", settings)

    put("prefs", JsonObject(GugaPrefs.parseObject(prefs).orEmpty() - setOf("libraries", "backStepSec", "pauseBackSec")))
    put("servers", JsonArray(servers.map { serverEntry(it, lines[it.id].orEmpty()) }))
    put("danmakuServers", buildJsonArray { danmakuServers.forEach { add(JsonPrimitive(it)) } })
    put("tmdbToken", tmdbToken)
}.toString()


class ParsedBackup(
    val settings: JsonObject,
    val prefs: JsonObject,
    val servers: List<Pair<StoredServer, List<String>>>,
    val danmakuServers: List<String>,
    val tmdbToken: String?,
    val createdAt: String?,
    val platform: String?,

    val lines: Map<String, List<StoredLine>> = emptyMap(),
)


enum class BackupError(val text: String) {
    NotBackup("不是有效的 gugaart 备份文件"),
    TooNew("备份由较新版本创建，请先更新应用"),
    Unreadable("备份文件读取失败"),
}


fun parseBackup(text: String): Result<ParsedBackup> {
    val o = try {
        Json.parseToJsonElement(text) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return Result.failure(BackupException(BackupError.Unreadable))
    fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
    if (str("app") != "gugaart" || str("kind") != "config") return Result.failure(BackupException(BackupError.NotBackup))
    if (((o["version"] as? JsonPrimitive)?.intOrNull ?: 0) > BACKUP_VERSION) return Result.failure(BackupException(BackupError.TooNew))
    val lines = LinkedHashMap<String, List<StoredLine>>()
    val servers = (o["servers"] as? JsonArray).orEmpty().mapNotNull { e ->
        val so = e as? JsonObject ?: return@mapNotNull null
        val names = (so["userNames"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        val clean = JsonObject(so.filterKeys { it != "userNames" && it != "lines" })
        val backups = (so["lines"] as? JsonArray).orEmpty().mapNotNull { l ->
            val lo = l as? JsonObject ?: return@mapNotNull null
            lineFromBaseUrl((lo["url"] as? JsonPrimitive)?.contentOrNull.orEmpty(), (lo["name"] as? JsonPrimitive)?.contentOrNull.orEmpty())
        }
        (so["id"] as? JsonPrimitive)?.contentOrNull?.let { if (backups.isNotEmpty()) lines[it] = backups }
        try {
            json.decodeFromJsonElement(StoredServer.serializer(), clean).copy(accounts = emptyList(), headers = null, activeUserId = null) to names
        } catch (_: Exception) {
            null
        }
    }
    return Result.success(
        ParsedBackup(
            settings = o["settings"] as? JsonObject ?: JsonObject(emptyMap()),
            prefs = o["prefs"] as? JsonObject ?: JsonObject(emptyMap()),
            servers = servers,
            danmakuServers = (o["danmakuServers"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } },
            tmdbToken = str("tmdbToken"),
            createdAt = str("createdAt"),
            platform = str("platform"),
            lines = lines,
        ),
    )
}

class BackupException(val error: BackupError) : Exception(error.text)


data class RestoreSummary(val sections: Int, val serversAdded: Int, val serversKept: Int, val danmakuServers: Int, val tmdb: Boolean) {
    val text: String get() = buildList {
        add("设置已恢复")
        if (danmakuServers > 0) add("弹幕服务器 $danmakuServers 台")
        if (tmdb) add("TMDB 令牌")
        if (serversAdded > 0) add("新增 $serversAdded 台媒体服务器 · 需重新登录")
        if (serversKept > 0) add("$serversKept 台已存在")
    }.joinToString(" · ")
}


suspend fun makeBackup(g: AppGraph, platform: String, createdAt: String): String {
    val secrets = g.secrets.load()
    DanmakuServers.bind(g.deps.secure, g.deps.debug.defaultSecrets?.danmakuApiUrl)
    return backupJson(
        settings = g.settings.value,
        prefs = g.deps.local.get(GugaSettingsStore.KEY),
        servers = g.session.saved().servers,
        danmakuServers = DanmakuServers.load().map { it.url },
        tmdbToken = secrets.tmdbToken,
        createdAt = createdAt,
        platform = platform,
        lines = g.session.saved().servers.associate { it.id to g.session.lines.load(it.id) },
    )
}


suspend fun restoreBackup(g: AppGraph, prefsStore: GugaSettingsStore, backup: ParsedBackup): RestoreSummary {

    for ((section, v) in backup.settings) if (v is JsonObject) g.settings.patch(section, v)

    if (backup.prefs.isNotEmpty()) prefsStore.update { cur ->
        GugaPrefs.parse(backup.prefs.toString()).copy(appLock = cur.appLock, appLockAfterMin = cur.appLockAfterMin, appLockBio = cur.appLockBio, libraries = cur.libraries, backStepSec = cur.backStepSec, pauseBackSec = cur.pauseBackSec)
    }

    DanmakuServers.bind(g.deps.secure, g.deps.debug.defaultSecrets?.danmakuApiUrl)
    if (backup.danmakuServers.isNotEmpty()) DanmakuServers.save(backup.danmakuServers)
    val tmdb = backup.tmdbToken?.takeIf { it.isNotBlank() }
    if (tmdb != null) g.secrets.save(tmdbToken = tmdb)
    g.secrets.load()

    val existing = g.session.saved().servers
    var added = 0
    var kept = 0
    for ((s, _) in backup.servers) {
        val same = existing.firstOrNull { isSameAddress(it.address, s.address) }
        val incoming = backup.lines[s.id].orEmpty()
        if (same != null) {
            kept++

            if (incoming.isNotEmpty()) {
                val main = addressFromBaseUrl(same.address.baseUrl)
                g.session.lines.save(same.id, mergedLines(main, g.session.lines.load(same.id), incoming))
            }
            continue
        }
        val id = if (existing.any { it.id == s.id }) "${s.id}-restored" else s.id
        g.session.store.saveServer(s.copy(id = id))
        if (incoming.isNotEmpty()) g.session.lines.save(id, incoming)
        added++
    }
    return RestoreSummary(backup.settings.size, added, kept, backup.danmakuServers.size, tmdb != null)
}




class BackupFileHost(
    val save: suspend (suggestedName: String, text: String) -> Boolean,
    val open: suspend () -> String?,
)

val LocalBackupFiles = staticCompositionLocalOf<BackupFileHost?> { null }




data class WebDavConfig(val url: String, val user: String, val password: String) {

    val fileUrl: String get() = url.trim().let { if (it.endsWith(".json", ignoreCase = true)) it else it.trimEnd('/') + "/" + BACKUP_FILE_NAME }

    val complete: Boolean get() = url.isNotBlank()

    companion object {
        const val KEY = "gugaart.webdav.v1"

        fun parse(raw: String?): WebDavConfig? {
            val o = GugaPrefs.parseObject(raw) ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            return WebDavConfig(s("url"), s("user"), s("password"))
        }

        suspend fun load(secure: KeyValueStore): WebDavConfig = parse(secure.get(KEY)) ?: WebDavConfig("", "", "")

        suspend fun save(secure: KeyValueStore, c: WebDavConfig) {
            secure.set(KEY, buildJsonObject { put("url", c.url.trim()); put("user", c.user.trim()); put("password", c.password) }.toString())
        }
    }
}


fun webDavFailure(status: Int?): String = when (status) {
    null -> "无法连接 WebDAV 服务器"
    401, 403 -> "用户名或密码错误（HTTP $status）"
    404 -> "未找到备份（HTTP 404）"
    405, 409 -> "文件夹不存在或无写入权限（HTTP $status）"
    507 -> "WebDAV 空间不足（HTTP 507）"
    else -> "WebDAV 服务器返回错误（HTTP $status）"
}


class WebDavClient(private val transport: Transport) {
    @OptIn(ExperimentalEncodingApi::class)
    private fun headers(c: WebDavConfig, extra: Map<String, String> = emptyMap()): Map<String, String> = buildMap {
        if (c.user.isNotEmpty() || c.password.isNotEmpty()) put("Authorization", "Basic " + Base64.encode("${c.user}:${c.password}".encodeToByteArray()))
        putAll(extra)
    }


    suspend fun upload(c: WebDavConfig, text: String): String? = call {
        val r = transport.execute(TransportRequest(c.fileUrl, "PUT", headers(c, mapOf("Content-Type" to "application/json; charset=utf-8")), text, 30_000))
        if (r.status in 200..299) null else webDavFailure(r.status)
    }


    suspend fun download(c: WebDavConfig): Result<String> = try {
        val r = transport.execute(TransportRequest(c.fileUrl, "GET", headers(c), null, 30_000))
        if (r.status in 200..299) Result.success(r.text) else Result.failure(Exception(webDavFailure(r.status)))
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        Result.failure(Exception(webDavFailure(null)))
    }


    suspend fun test(c: WebDavConfig): String? = call {
        val folder = c.fileUrl.substringBeforeLast('/') + "/"
        val r = transport.execute(TransportRequest(folder, "PROPFIND", headers(c, mapOf("Depth" to "0", "Content-Type" to "application/xml")), "", 15_000))
        if (r.status in 200..299 || r.status == 207) null else webDavFailure(r.status)
    }

    private suspend fun call(block: suspend () -> String?): String? = try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        webDavFailure(null)
    }
}
