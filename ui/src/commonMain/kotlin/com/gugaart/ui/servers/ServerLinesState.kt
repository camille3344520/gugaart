package com.gugaart.ui.servers

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.components.AppTip
import com.gugaart.ui.screens.login.addressPlan
import com.gugugaga.app.session.ServerPatch
import com.gugugaga.app.session.SessionManager
import com.gugugaga.core.EmbyHttp
import com.gugugaga.core.NO_RETRY
import com.gugugaga.core.PublicSystemInfo
import com.gugugaga.core.ServerAddress
import com.gugugaga.core.ServerProbeResult
import com.gugugaga.core.StoredLine
import com.gugugaga.core.StoredServer
import com.gugugaga.core.Transport
import com.gugugaga.core.addressFromBaseUrl
import com.gugugaga.core.assembleUrl
import com.gugugaga.core.buildEmbyHeaders
import com.gugugaga.core.identityForServer
import com.gugugaga.core.lineFromBaseUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.time.TimeSource


data class LineAnswer(val info: PublicSystemInfo, val ms: Int, val prefix: String)





internal suspend fun askLine(session: SessionManager, transport: Transport, server: StoredServer, base: String, prefer: String, timeoutMs: Long = 4000): LineAnswer? {
    for (prefix in listOf(prefer, "", "/emby").distinct()) {
        val http = EmbyHttp(
            transport = transport,
            apiBase = base.trimEnd('/') + prefix,
            headers = { buildEmbyHeaders(identityForServer(session.identity, server)) },
            timeoutMs = timeoutMs,
            retry = NO_RETRY,
        )
        val mark = TimeSource.Monotonic.markNow()
        try {
            val info = http.get<PublicSystemInfo>("/System/Info/Public")
            return LineAnswer(info, mark.elapsedNow().inWholeMilliseconds.toInt().coerceAtLeast(0), prefix)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }
    return null
}


internal suspend fun probeLine(session: SessionManager, url: String): ServerProbeResult? = try {
    session.testServer(url)
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}


private fun otherServer(server: StoredServer, id: String): Boolean = !server.serverId.isNullOrBlank() && id.isNotBlank() && server.serverId != id





internal suspend fun moveToReachableLine(session: SessionManager, transport: Transport, serverId: String) {
    val server = session.store.getServer(serverId) ?: return
    val lines = session.lines.load(serverId)
    if (lines.isEmpty()) return
    if (askLine(session, transport, server, server.address.baseUrl, server.address.apiPrefix) != null) return
    for ((i, line) in lines.withIndex()) {
        val answer = askLine(session, transport, server, assembleUrl(line.address), server.address.apiPrefix) ?: continue
        if (otherServer(server, answer.info.id)) continue
        val probe = probeLine(session, assembleUrl(line.address)) ?: continue
        session.updateServer(serverId, ServerPatch(address = probe.address, lines = linesAfterPromote(addressFromBaseUrl(server.address.baseUrl), lines, i)))
        return
    }
}


data class LineRow(val index: Int, val name: String, val shown: String, val inUse: Boolean, val state: PingState)


enum class LineStep { List, Add, Rename }




@Stable
class ServerLinesState(private val session: SessionManager, private val transport: Transport, private val scope: CoroutineScope) {
    private var server by mutableStateOf<StoredServer?>(null)
    var lines by mutableStateOf<List<StoredLine>>(emptyList())
        private set
    private val pings = mutableStateMapOf<String, PingState>()


    var opened by mutableStateOf<Int?>(null)
    var step by mutableStateOf(LineStep.List)
        private set
    var draft by mutableStateOf("")
    var draftName by mutableStateOf("")


    var note by mutableStateOf<String?>(null)
        private set


    var ask by mutableStateOf<String?>(null)
        private set
    private var asked: StoredLine? = null
    var busy by mutableStateOf(false)
        private set

    val count: Int get() = lines.size


    fun open(serverId: String) {
        if (server?.id != serverId) {
            server = null
            lines = emptyList()
        }
        opened = null
        step = LineStep.List
        note = null
        ask = null
        scope.launch {
            server = session.store.getServer(serverId)
            lines = session.lines.load(serverId)
        }
    }


    private var saving: Job? = null

    private suspend fun reload(id: String) {
        server = session.store.getServer(id)
        lines = session.lines.load(id)
    }


    fun ping() {
        scope.launch {
            val id = server?.id ?: return@launch
            saving?.join()
            reload(id)
            val s = server ?: return@launch
            coroutineScope {
                (listOf(s.address.baseUrl) + lines.map { assembleUrl(it.address) }).forEach { base ->
                    async {
                        val key = lineKey(base)
                        pings[key] = PingState.Checking
                        val a = askLine(session, transport, s, base, s.address.apiPrefix)
                        pings[key] = if (a == null || otherServer(s, a.info.id)) PingState.Offline else PingState.Online(a.ms)
                    }
                }
            }
        }
    }


    val signedIn: Boolean get() = session.session.value?.serverId == server?.id && server != null

    fun rows(): List<LineRow> {
        val s = server ?: return emptyList()
        val using = session.session.value?.takeIf { it.serverId == s.id }?.let { lineKey(it.serverUrl) }
        fun row(i: Int, name: String, parts: com.gugugaga.core.AddressParts): LineRow {
            val key = lineKey(parts)
            return LineRow(i, name, lineShown(parts), key == using, pings[key] ?: PingState.Unknown)
        }
        return listOf(row(0, "主地址", addressFromBaseUrl(s.address.baseUrl))) +
            lines.mapIndexed { i, l -> row(i + 1, l.remark.ifEmpty { "线路 ${i + 2}" }, l.address) }
    }

    fun toggle(index: Int) {
        opened = if (opened == index) null else index
        note = null
    }

    fun startAdd() {
        step = LineStep.Add
        draft = ""
        draftName = ""
        opened = null
        note = null
        ask = null
    }

    fun startRename(index: Int) {
        val l = lines.getOrNull(index - 1) ?: return
        draftName = l.remark
        step = LineStep.Rename
        note = null
    }

    fun back() {
        step = LineStep.List
        ask = null
        note = null
    }

    fun saveName() {
        val s = server ?: return
        val i = (opened ?: return) - 1
        if (i !in lines.indices) return
        val next = lines.toMutableList()
        next[i] = next[i].copy(remark = draftName.trim().ifEmpty { nextLineName(next) })
        back()
        save(s.id, next)
    }

    fun move(index: Int, delta: Int) {
        val s = server ?: return
        val next = movedLines(lines, index - 1, delta)
        if (next === lines) return
        opened = index + delta
        save(s.id, next)
    }

    fun delete(index: Int) {
        val s = server ?: return
        if (index !in 1..lines.size) return
        opened = null
        save(s.id, lines.filterIndexed { i, _ -> i != index - 1 })
    }

    private fun save(id: String, next: List<StoredLine>) {
        lines = next
        val before = saving
        saving = scope.launch {
            before?.join()
            try {
                session.updateServer(id, ServerPatch(lines = next))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                note = "保存失败"
                reload(id)
            }
        }
    }


    fun add() {
        val s = server ?: return
        if (busy) return
        val plan = addressPlan(draft) ?: return
        if (plan.error != null) {
            note = plan.error
            return
        }
        ask = null
        note = "检测中…"
        busy = true
        scope.launch {
            try {
                var probe: ServerProbeResult? = null
                for (u in plan.urls) {
                    probe = probeLine(session, u)
                    if (probe != null) break
                }
                val name = draftName.trim().ifEmpty { nextLineName(lines) }
                val line = lineFromBaseUrl(probe?.address?.baseUrl ?: plan.urls.first(), name) ?: run {
                    note = "地址无法识别"
                    return@launch
                }
                val problem = addProblem(addressFromBaseUrl(s.address.baseUrl), lines, line.address)
                if (problem != null) {
                    note = problem
                    return@launch
                }
                val id = probe?.info?.id.orEmpty()
                when {
                    probe != null && otherServer(s, id) -> note = "这个地址是另一台服务器"
                    probe == null -> confirm(line, "暂时无法连接，仍然保存？")
                    s.serverId.isNullOrBlank() || id.isBlank() -> confirm(line, "无法确认是否为同一台服务器，仍然保存？")
                    else -> {
                        commit(line)
                        saving?.join()
                    }
                }
            } finally {
                busy = false
            }
        }
    }

    private fun confirm(line: StoredLine, question: String) {
        note = null
        asked = line
        ask = question
    }

    fun addAnyway() {
        val line = asked ?: return
        if (ask == null) return
        commit(line)
    }

    private fun commit(line: StoredLine) {
        val s = server ?: return
        ask = null
        asked = null
        note = null
        step = LineStep.List
        save(s.id, lines + line)
        ping()
    }





    fun use(index: Int) {
        val s = server ?: return
        if (busy) return
        busy = true
        note = "正在切换…"
        scope.launch {
            try {
                val row = rows().getOrNull(index) ?: return@launch
                val line = lines.getOrNull(index - 1)
                val base = if (line == null) s.address.baseUrl else assembleUrl(line.address)
                val answer = askLine(session, transport, s, base, s.address.apiPrefix)
                if (answer == null) {
                    note = "无法连接"
                    return@launch
                }
                if (otherServer(s, answer.info.id)) {
                    note = "这个地址是另一台服务器"
                    return@launch
                }
                val address: ServerAddress = if (line == null) s.address else probeLine(session, base)?.address ?: ServerAddress(base, answer.prefix)
                val before = lines
                val after = if (line == null) before else linesAfterPromote(addressFromBaseUrl(s.address.baseUrl), before, index - 1)
                val current = session.session.value?.takeIf { it.serverId == s.id }
                session.updateServer(s.id, ServerPatch(address = address, lines = after))
                if (current != null) {
                    try {
                        session.switchAccount(s.id, current.userId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        session.updateServer(s.id, ServerPatch(address = s.address, lines = before))
                        note = "切换失败"
                        return@launch
                    }
                    AppTip.show("已切换到线路：" + row.name)
                }
                note = null
                opened = null
                reload(s.id)
                ping()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                note = "切换失败"
            } finally {
                busy = false
            }
        }
    }
}
