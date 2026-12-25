package com.gugaart.ui.download

import com.gugugaga.core.EmbyClient
import com.gugugaga.core.PlayMethod
import com.gugugaga.core.PlaybackProgressInfo
import com.gugugaga.core.PlaybackStopInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put








const val REPORTS_FILE = "reports.json"


data class PendingReport(
    val serverId: String,
    val userId: String,
    val itemId: String,
    val mediaSourceId: String?,
    val positionTicks: Long,
    val paused: Boolean,
    val stopped: Boolean,
    val session: String,
    val at: Long,
) {
    fun encode(): JsonObject = buildJsonObject {
        put("serverId", serverId)
        put("userId", userId)
        put("itemId", itemId)
        mediaSourceId?.let { put("mediaSourceId", it) }
        put("positionTicks", positionTicks)
        put("paused", paused)
        put("stopped", stopped)
        put("session", session)
        put("at", at)
    }

    companion object {
        fun parse(o: JsonObject): PendingReport? {
            fun s(k: String): String? = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            fun l(k: String): Long? = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
            fun b(k: String): Boolean? = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
            return PendingReport(
                serverId = s("serverId") ?: return null,
                userId = s("userId") ?: return null,
                itemId = s("itemId") ?: return null,
                mediaSourceId = s("mediaSourceId"),
                positionTicks = l("positionTicks")?.coerceAtLeast(0) ?: return null,
                paused = b("paused") ?: false,
                stopped = b("stopped") ?: false,
                session = s("session") ?: "",
                at = l("at") ?: 0,
            )
        }
    }
}


object ReportLog {

    fun progress(log: List<PendingReport>, r: PendingReport): List<PendingReport> {
        if (log.any { it.session == r.session && it.stopped }) return log
        val last = log.lastOrNull()
        return if (last != null && last.session == r.session && !last.stopped) log.dropLast(1) + r else log + r
    }


    fun stop(log: List<PendingReport>, r: PendingReport): List<PendingReport> =
        if (log.any { it.session == r.session && it.stopped }) log else log + r.copy(stopped = true)





    fun closeOpen(log: List<PendingReport>, except: String?): List<PendingReport> {
        val closed = log.filter { it.stopped }.map { it.session }.toSet()
        val out = ArrayList<PendingReport>(log.size + 2)
        for (r in log) {
            out += r
            if (!r.stopped && r.session != except && r.session !in closed) out += r.copy(stopped = true)
        }
        return out
    }





    suspend fun flush(log: List<PendingReport>, serverId: String, userId: String, send: suspend (PendingReport) -> Unit): List<PendingReport> {
        val left = ArrayList<PendingReport>()
        var blocked = false
        for (r in log) {
            if (blocked || r.serverId != serverId || r.userId != userId) {
                left += r
                continue
            }
            try {
                send(r)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                blocked = true
                left += r
            }
        }
        return left
    }

    fun encode(log: List<PendingReport>): String = buildJsonObject {
        put("v", 1)
        put("reports", buildJsonArray { log.forEach { add(it.encode()) } })
    }.toString()

    fun parse(raw: String?): List<PendingReport> = try {
        val o = raw?.takeIf { it.isNotBlank() }?.let { Json.parseToJsonElement(it).jsonObject } ?: return emptyList()
        (o["reports"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(PendingReport::parse) }.orEmpty()
    } catch (_: Exception) {
        emptyList()
    }
}


suspend fun EmbyClient.sendPending(r: PendingReport) {
    if (r.stopped) {
        reportPlaybackStopped(PlaybackStopInfo(itemId = r.itemId, mediaSourceId = r.mediaSourceId, positionTicks = r.positionTicks))
    } else {
        reportPlaybackProgress(
            PlaybackProgressInfo(
                itemId = r.itemId,
                mediaSourceId = r.mediaSourceId,
                positionTicks = r.positionTicks,
                isPaused = r.paused,
                canSeek = true,
                playMethod = PlayMethod.DirectPlay,
                eventName = "TimeUpdate",
            ),
        )
    }
}
