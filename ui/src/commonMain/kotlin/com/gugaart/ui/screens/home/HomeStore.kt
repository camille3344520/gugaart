package com.gugaart.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.titleOf
import com.gugugaga.app.platform.BlobCache
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put












internal data class HomeRaw(
    val resume: List<BaseItemDto> = emptyList(),
    val resumeTotal: Int = 0,

    val libraries: List<LibraryEntry> = emptyList(),

    val latest: Map<String, List<BaseItemDto>> = emptyMap(),
    val covers: List<BaseItemDto> = emptyList(),
    val picks: Map<String, CoverPick> = emptyMap(),

    val mark: String = "",
) {

    fun without(id: String, resumeOnly: Boolean): HomeRaw {
        fun List<BaseItemDto>.less() = filter { it.id != id && (resumeOnly || it.seriesId != id) }
        val kept = resume.less()
        return copy(
            resume = kept,
            resumeTotal = (resumeTotal - (resume.size - kept.size)).coerceAtLeast(kept.size),
            latest = if (resumeOnly) latest else latest.mapValues { it.value.less() },
            covers = covers.less(),
        )
    }
}

object HomeStore {

    var disk: BlobCache? = null

    const val DISK_MAX_ENTRIES = 12
    const val DISK_MAX_BYTES = 8L shl 20
    private const val FORMAT = 1
    private const val ACCOUNTS = "home/v$FORMAT/accounts"


    private const val SETTLE_MS = 2_000L


    internal var wait: suspend (Long) -> Unit = { delay(it) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private var work: Job? = null

    private val memory = MutableStateFlow<Map<String, HomeRaw>>(emptyMap())


    private val written = HashMap<String, Int>()


    private class Drop(val account: String, val id: String, val resumeOnly: Boolean)

    @kotlin.concurrent.Volatile
    private var drops: List<Drop> = emptyList()


    internal val mark: Int get() = drops.size


    var reading: Boolean by mutableStateOf(false)
        private set

    private val _ahead = MutableStateFlow<Pair<String, List<Title>>?>(null)


    internal val ahead: StateFlow<Pair<String, List<Title>>?> = _ahead.asStateFlow()

    fun accountOf(client: EmbyClient): String = "${client.session?.serverId ?: client.address.baseUrl}/${client.userId.orEmpty()}"

    private fun key(account: String) = "home/v$FORMAT/$account"


    internal suspend fun last(client: EmbyClient, mark: String = Privacy.markOf(client)): HomeRaw? {
        val d = disk ?: return null
        val account = accountOf(client)
        memory.value[account]?.let { if (it.mark == mark) return it.public(client) }
        reading = true
        try {

            val raw = withContext(Dispatchers.Default) { d.get(key(account))?.let(::decode) }?.takeIf { it.mark == mark }?.public(client) ?: return null

            if (mark != Privacy.markOf(client)) return null
            memory.update { it + (account to raw) }
            return raw
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        } finally {
            reading = false
        }
    }


    private fun HomeRaw.public(client: EmbyClient): HomeRaw {
        if (!Privacy.any) return this
        fun List<BaseItemDto>.open() = filter { Privacy.hides(client, it.id, it.seriesId) != true }
        val kept = resume.open()
        return copy(
            resume = kept,
            resumeTotal = (resumeTotal - (resume.size - kept.size)).coerceAtLeast(kept.size),
            libraries = libraries.filter { Privacy.hidesLibrary(client, it.id) == false },
            latest = latest.mapValues { it.value.open() },
            covers = covers.open(),
        )
    }


    internal fun forget() {
        work?.cancel()
        work = null
        memory.value = emptyMap()
        _ahead.value = null
        val d = disk ?: return
        scope.launch {
            try {
                lock.withLock {
                    for (a in known(d)) d.remove(key(a))
                    d.remove(ACCOUNTS)
                    written.clear()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
    }


    internal fun spent(client: EmbyClient) {
        val account = accountOf(client)
        memory.update { all -> all[account]?.let { all + (account to it.copy(covers = emptyList(), picks = emptyMap())) } ?: all }
    }


    internal fun wantsWave(client: EmbyClient): Boolean = disk != null && memory.value[accountOf(client)]?.covers.isNullOrEmpty()





    internal fun keep(client: EmbyClient, raw: HomeRaw, extra: List<BaseItemDto>, since: Int = mark) {

        if (disk == null || raw.mark != Privacy.markOf(client)) return
        val account = accountOf(client)
        val less = drops.drop(since).filter { it.account == account }.fold(raw.public(client)) { r, d -> r.without(d.id, d.resumeOnly) }
        memory.update { all -> all + (account to all[account]?.takeIf { it.mark == less.mark }.let { less.copy(covers = it?.covers.orEmpty(), picks = it?.picks.orEmpty()) }) }
        work?.cancel()
        work = scope.launch {
            wait(SETTLE_MS)
            try {

                val (covers, picks) = nextWave(client, memory.value[account] ?: return@launch, extra)

                val dropped = drops.mapTo(HashSet()) { it.id }
                memory.update { all -> all[account]?.let { all + (account to it.copy(covers = covers.filter { c -> c.id !in dropped }, picks = picks)) } ?: all }
                val ready = memory.value[account] ?: return@launch
                write(account)
                _ahead.value = account to CoverBackdrops.dress(client, ready.covers.map { client.titleOf(it) }, ready.picks)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
    }

    private suspend fun nextWave(client: EmbyClient, now: HomeRaw, extra: List<BaseItemDto>): Pair<List<BaseItemDto>, Map<String, CoverPick>> {
        val byId = (now.covers + extra + now.latest.values.flatten() + now.resume).filter { Privacy.hides(client, it.id, it.seriesId) != true }.associateBy { it.id }
        val titles = byId.mapValues { client.titleOf(it.value) }
        fun of(list: List<BaseItemDto>) = list.mapNotNull { titles[it.id] }
        val wave = CoverDeck.ahead(of(now.covers), of(now.resume), of(now.latest.values.flatten()) + of(extra).filter { it.art.poster != null })
        val keys = wave.mapTo(HashSet(), ::coverKey)
        val picks = now.picks.filterKeys { it in keys }
        return wave.mapNotNull { byId[it.id] } to picks + CoverBackdrops.choose(client, wave.filter { coverKey(it) !in picks })
    }


    fun drop(client: EmbyClient, id: String, resumeOnly: Boolean = false) {
        val account = accountOf(client)
        drops = drops + Drop(account, id, resumeOnly)
        memory.update { all -> all[account]?.let { all + (account to it.without(id, resumeOnly)) } ?: all }

        if (disk != null && account in memory.value) scope.launch { write(account) }
    }


    suspend fun keepOnly(accounts: Set<String>) {
        memory.update { all -> all.filterKeys { it in accounts } }
        if (_ahead.value?.first !in accounts) _ahead.value = null
        val d = disk ?: return
        try {
            lock.withLock {
                val known = known(d)
                val gone = known - accounts
                for (a in gone) {
                    d.remove(key(a))
                    written.remove(a)
                }
                if (gone.isNotEmpty()) d.put(ACCOUNTS, (known - gone).joinToString("\n").encodeToByteArray())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }

    private suspend fun known(d: BlobCache): Set<String> = d.get(ACCOUNTS)?.decodeToString()?.split('\n')?.filterTo(LinkedHashSet()) { it.isNotEmpty() }.orEmpty()


    private suspend fun write(account: String) {
        val d = disk ?: return
        try {
            lock.withLock {

                val bytes = encode(memory.value[account] ?: return)
                if (written[account] == bytes.contentHashCode()) return
                val known = known(d)
                if (account !in known) d.put(ACCOUNTS, (known + account).joinToString("\n").encodeToByteArray())
                d.put(key(account), bytes)
                written[account] = bytes.contentHashCode()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }


    internal fun restart() {
        work?.cancel()
        work = null
        memory.value = emptyMap()
        written.clear()
        drops = emptyList()
        _ahead.value = null
        reading = false
    }



    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = false
        isLenient = true
        coerceInputValues = true
    }
    private val items = ListSerializer(BaseItemDto.serializer())


    private fun bare(item: BaseItemDto) = item.copy(path = null, mediaSources = emptyList(), mediaStreams = emptyList(), externalUrls = emptyList(), remoteTrailers = emptyList())
    private fun entries(list: List<BaseItemDto>) = json.encodeToJsonElement(items, list.map(::bare))

    internal fun encode(raw: HomeRaw): ByteArray = buildJsonObject {
        put("v", FORMAT)
        put("resume", entries(raw.resume))
        put("resumeTotal", raw.resumeTotal)
        put("libraries", JsonArray(raw.libraries.map { l -> buildJsonObject { put("id", l.id); put("name", l.name); put("kind", l.kind); put("titles", l.titles) } }))
        put("latest", JsonObject(raw.latest.mapValues { entries(it.value) }))
        if (raw.mark.isNotEmpty()) put("private", raw.mark)
        put("covers", entries(raw.covers))
        put("picks", JsonObject(raw.picks.mapValues { (_, p) -> buildJsonObject { p.backdrop?.let { put("b", image(it)) }; p.poster?.let { put("p", image(it)) } } }))
    }.toString().encodeToByteArray()

    internal fun decode(bytes: ByteArray): HomeRaw? = try {
        val o = json.parseToJsonElement(bytes.decodeToString()).jsonObject
        if (o.int("v") != FORMAT) null
        else HomeRaw(
            resume = json.decodeFromJsonElement(items, o.getValue("resume")),
            resumeTotal = o.int("resumeTotal") ?: 0,
            libraries = o.getValue("libraries").jsonArray.map { e -> e.jsonObject.let { LibraryEntry(it.text("id")!!, it.text("name").orEmpty(), it.text("kind"), it.int("titles")) } },
            latest = o.getValue("latest").jsonObject.mapValues { json.decodeFromJsonElement(items, it.value) },
            covers = json.decodeFromJsonElement(items, o.getValue("covers")),
            picks = o.getValue("picks").jsonObject.mapValues { (_, e) -> CoverPick(e.jsonObject["b"]?.let(::imageOf), e.jsonObject["p"]?.let(::imageOf)) },
            mark = o.text("private").orEmpty(),
        )
    } catch (_: Exception) {

        null
    }

    private fun image(p: BackdropInfo) = buildJsonObject { put("i", p.index); put("t", p.tag); put("w", p.width); put("h", p.height) }
    private fun imageOf(e: JsonElement) = e.jsonObject.let { BackdropInfo(it.int("i") ?: 0, it.text("t"), it.int("w") ?: 0, it.int("h") ?: 0) }
    private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
}


@Composable
internal fun KeepHomesOfSavedAccounts(graph: com.gugugaga.app.AppGraph) {
    val session = graph.session
    val revision by session.revision.collectAsState()
    LaunchedEffect(session, revision) {

        if (revision == 0) return@LaunchedEffect
        val saved = try {
            session.saved().servers
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@LaunchedEffect
        }
        HomeStore.keepOnly(saved.flatMapTo(HashSet()) { s -> s.accounts.flatMap { a -> listOfNotNull(s.id, s.serverId).map { "$it/${a.userId}" } } })
    }
}


@Composable
internal fun WarmNextCovers(urls: (List<Title>) -> List<String>) {
    val graph = LocalGraph.current
    val session by graph.session.session.collectAsState()
    val next by HomeStore.ahead.collectAsState()
    val mine = next?.takeIf { n -> session?.client?.let(HomeStore::accountOf) == n.first }?.second
    LaunchedEffect(mine) {
        for (u in mine?.let(urls).orEmpty()) graph.images.load(u, com.gugugaga.app.data.ImagePriority.Prefetch)
    }
}
