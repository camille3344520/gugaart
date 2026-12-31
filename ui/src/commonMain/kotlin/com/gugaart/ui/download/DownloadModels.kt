package com.gugaart.ui.download

import com.gugaart.ui.data.Sha256
import com.gugugaga.core.MediaSourceInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.math.roundToInt








enum class DlStatus(val id: String) {
    Queued("queued"),
    Done("done"),
    Failed("failed");

    companion object {
        fun of(id: String?): DlStatus = entries.firstOrNull { it.id == id } ?: Queued
    }
}





data class DownloadEntry(
    val key: String,
    val serverId: String,
    val userId: String,
    val itemId: String,
    val kind: String,
    val name: String,
    val seriesId: String? = null,
    val seriesName: String? = null,
    val seasonNo: Int? = null,
    val episodeNo: Int? = null,
    val mediaSourceId: String? = null,
    val fileName: String,

    val total: Long = 0,

    val done: Long = 0,
    val status: DlStatus = DlStatus.Queued,

    val error: String? = null,
    val addedAt: Long = 0,

    val positionTicks: Long? = null,
    val itemJson: String = "",

    val private: Boolean = false,

    val paused: Boolean = false,

    val restarted: Boolean = false,

    val playedAt: Long = 0,

    val subs: List<DownloadSub> = emptyList(),
) {

    val subsMissing: Boolean get() = status == DlStatus.Done && subs.any { !it.ok }


    val fraction: Float get() = if (total > 0) (done.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f


    val displayName: String get() = if (kind == "Episode") seriesName ?: name else name


    val episodeLine: String?
        get() = if (kind != "Episode") null else listOfNotNull(
            seasonNo?.let { if (it == 0) "特别篇" else "第 $it 季" },
            episodeNo?.let { "第 $it 集" },
        ).joinToString(" ").let { head ->
            when {
                head.isEmpty() -> name
                name.isBlank() || name.trim() == "第 $episodeNo 集" || name.trim() == "第${episodeNo}集" -> head
                else -> "$head · $name"
            }
        }


    val fullName: String
        get() = if (kind == "Episode" && episodeNo != null) "${seriesName ?: name} 第 $episodeNo 集" else displayName


    val shownName: String get() = if (private) PRIVATE_NAME else displayName

    fun encode(): JsonObject = buildJsonObject {
        put("key", key)
        put("serverId", serverId)
        put("userId", userId)
        put("itemId", itemId)
        put("kind", kind)
        put("name", name)
        seriesId?.let { put("seriesId", it) }
        seriesName?.let { put("seriesName", it) }
        seasonNo?.let { put("seasonNo", it) }
        episodeNo?.let { put("episodeNo", it) }
        mediaSourceId?.let { put("mediaSourceId", it) }
        put("fileName", fileName)
        put("total", total)
        put("done", done)
        put("status", status.id)
        error?.let { put("error", it) }
        put("addedAt", addedAt)
        positionTicks?.let { put("positionTicks", it) }
        put("item", itemJson)
        if (private) put("private", true)
        if (paused) put("paused", true)
        if (restarted) put("restarted", true)
        if (playedAt > 0) put("playedAt", playedAt)
        if (subs.isNotEmpty()) put("subs", buildJsonArray { subs.forEach { add(it.encode()) } })
    }

    companion object {
        fun keyOf(serverId: String, userId: String, itemId: String): String = "$serverId|$userId|$itemId"

        fun parse(o: JsonObject): DownloadEntry? {
            fun s(k: String): String? = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            fun l(k: String): Long? = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
            fun i(k: String): Int? = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
            val serverId = s("serverId") ?: return null
            val userId = s("userId") ?: return null
            val itemId = s("itemId") ?: return null
            val fileName = s("fileName")?.takeIf { safeFileName(it) } ?: return null
            return DownloadEntry(
                key = keyOf(serverId, userId, itemId),
                serverId = serverId,
                userId = userId,
                itemId = itemId,
                kind = s("kind") ?: "Movie",
                name = s("name") ?: "",
                seriesId = s("seriesId"),
                seriesName = s("seriesName"),
                seasonNo = i("seasonNo"),
                episodeNo = i("episodeNo"),
                mediaSourceId = s("mediaSourceId"),
                fileName = fileName,
                total = l("total")?.coerceAtLeast(0) ?: 0,
                done = l("done")?.coerceAtLeast(0) ?: 0,
                status = DlStatus.of(s("status")),
                error = s("error"),
                addedAt = l("addedAt") ?: 0,
                positionTicks = l("positionTicks"),
                itemJson = s("item") ?: "",
                private = (o["private"] as? JsonPrimitive)?.content == "true",
                paused = (o["paused"] as? JsonPrimitive)?.content == "true",
                restarted = (o["restarted"] as? JsonPrimitive)?.content == "true",
                playedAt = l("playedAt") ?: 0,
                subs = (o["subs"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(DownloadSub::parse) }.orEmpty(),
            )
        }
    }
}


data class DownloadSub(val index: Int, val file: String, val format: String, val label: String, val lang: String? = null, val ok: Boolean = false) {
    fun encode(): JsonObject = buildJsonObject {
        put("index", index)
        put("file", file)
        put("format", format)
        put("label", label)
        lang?.let { put("lang", it) }
        if (ok) put("ok", true)
    }

    companion object {
        fun parse(o: JsonObject): DownloadSub? {
            fun s(k: String): String? = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val index = (o["index"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return null
            val file = s("file")?.takeIf { safeFileName(it) } ?: return null
            return DownloadSub(index, file, s("format") ?: "srt", s("label") ?: "", s("lang"), (o["ok"] as? JsonPrimitive)?.content == "true")
        }
    }
}


fun subFileName(videoName: String, streamIndex: Int, format: String): String = "${videoName.substringBefore('.')}.s$streamIndex.$format"


fun externalTextSubs(source: MediaSourceInfo?, videoName: String): List<DownloadSub> =
    source?.mediaStreams.orEmpty()
        .filter { it.type == "Subtitle" && it.isExternal == true && it.isTextSubtitleStream != false && it.codec?.lowercase() !in PICTURE_SUBS }
        .filter { it.index in 0..999 }
        .map {
            val format = when (it.codec?.lowercase()) {
                "ass" -> "ass"
                "ssa" -> "ssa"
                else -> "srt"
            }
            DownloadSub(it.index, subFileName(videoName, it.index, format), format, it.displayTitle ?: it.title ?: it.language ?: "外挂字幕", it.language)
        }

private val PICTURE_SUBS = setOf("pgs", "pgssub", "hdmv_pgs_subtitle", "dvdsub", "dvd_subtitle", "dvbsub", "dvb_subtitle", "vobsub", "idx", "sub")


const val PRIVATE_NAME = "私密内容"


fun fileNameFor(key: String, container: String?): String {
    val ext = container?.lowercase()?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() && it.length <= 5 && it.all { c -> c in 'a'..'z' || c in '0'..'9' } } ?: "bin"
    return Sha256.hex(key.encodeToByteArray()).take(24) + "." + ext
}


internal fun safeFileName(name: String): Boolean =
    name.isNotEmpty() && name.length <= 40 && name.all { it in 'a'..'z' || it in '0'..'9' || it == '.' } && !name.startsWith(".")


fun partNameOf(fileName: String): String = "$fileName.part"

const val INDEX_FILE = "index.json"


object DownloadIndex {
    fun encode(entries: List<DownloadEntry>): String = buildJsonObject {
        put("v", 1)
        put("entries", buildJsonArray { entries.forEach { add(it.encode()) } })
    }.toString()

    fun parse(raw: String?): List<DownloadEntry> = try {
        val o = raw?.takeIf { it.isNotBlank() }?.let { Json.parseToJsonElement(it).jsonObject } ?: return emptyList()
        (o["entries"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(DownloadEntry::parse) }.orEmpty().distinctBy { it.key }
    } catch (_: Exception) {
        emptyList()
    }
}




fun downloadLabel(row: DownloadRow?): String = when {
    row == null -> "下载"
    row.entry.status == DlStatus.Done -> "已下载"
    row.entry.status == DlStatus.Failed -> "重试"
    row.entry.paused -> "已暂停"
    row.waiting == Waiting.Wifi -> "等待 Wi-Fi"
    row.waiting == Waiting.Network -> "等待网络"
    row.running && row.entry.total > 0 -> "${percentOf(row.entry)}%"
    row.running -> sizeLabel(row.entry.done) ?: "0%"
    else -> "排队中"
}


fun percentOf(e: DownloadEntry): Int {
    if (e.total <= 0) return 0
    val p = (e.done.toDouble() * 100 / e.total).roundToInt().coerceIn(0, 100)
    return if (p == 100 && e.done < e.total) 99 else p
}


fun sizeLabel(bytes: Long): String? {
    if (bytes <= 0) return null
    val mb = bytes / (1024.0 * 1024)
    val gb = mb / 1024
    return when {
        gb >= 1 -> "${(gb * 100).roundToInt() / 100.0} GB"
        mb >= 10 -> "${mb.roundToInt()} MB"
        else -> "${(mb * 10).roundToInt().coerceAtLeast(1) / 10.0} MB"
    }
}


fun seasonDownloadTitle(seasonNo: Int?, count: Int): String {
    val season = when (seasonNo) {
        null -> "本季"
        0 -> "特别篇"
        else -> "第 $seasonNo 季"
    }
    return "下载$season，共 $count 集？"
}


fun seasonDownloadLink(missing: Int, total: Int): String = if (total > 0 && missing == 0) "本季已下载" else "下载本季"


fun downloadsHint(entries: List<DownloadEntry>): String {
    if (entries.isEmpty()) return "暂无"
    val size = sizeLabel(entries.sumOf { if (it.status == DlStatus.Done) maxOf(it.total, it.done) else it.done })
    return listOfNotNull("${entries.size} 项", size).joinToString(" · ")
}
