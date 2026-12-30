package com.gugaart.ui.search

import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.data.peopleListed
import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.titleOf
import com.gugugaga.app.platform.BlobCache
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.NamedListOptions
import com.gugugaga.core.QueryResult
import com.gugugaga.core.currentTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put












object SearchIndexStore {

    var disk: BlobCache? = null


    var perf: ((String) -> Unit)? = null

    const val PAGE = 2000

    const val DISK_MAX_ENTRIES = 6
    const val DISK_MAX_BYTES = 96L shl 20
    const val STALE_MS = 10 * 60 * 1000L
    const val FULL_MS = 24 * 60 * 60 * 1000L
    private const val PROBE = 50
    private const val FORMAT = 1


    var now: () -> Long = { currentTimeMillis() }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private val locks = HashMap<String, Mutex>()

    @kotlin.concurrent.Volatile
    private var mem: Map<String, Snapshot> = emptyMap()
    private val refreshing = HashSet<String>()


    class Snapshot internal constructor(
        val account: String,
        val titles: List<Title>,
        val episodes: List<Title>,
        val people: List<Person>,
        val engine: LibraryEngine,
        internal val raw: Raw,
    ) {
        val savedAt: Long get() = raw.savedAt
    }





    internal class Raw(
        val savedAt: Long,
        val fullAt: Long,
        val titles: List<BaseItemDto>,
        val episodes: List<BaseItemDto>,
        val people: List<BaseItemDto>,
        val cut: List<Int> = listOf(0, 0, 0),
        val mark: String = "",
    )


    fun accountOf(client: EmbyClient): String = "${client.session?.serverId ?: client.address.baseUrl}/${client.userId.orEmpty()}"


    fun ready(client: EmbyClient): Boolean = mem[accountOf(client)] != null


    fun peek(client: EmbyClient): Snapshot? = mem[accountOf(client)]


    private var others: Map<String, Snapshot> = emptyMap()





    suspend fun cachedOnly(client: EmbyClient): Snapshot? {
        val account = accountOf(client)
        mem[account]?.let { return it }
        others[account]?.let { return it }
        val gate = lock.withLock { locks.getOrPut(account) { Mutex() } }
        val serial = Privacy.serial
        val snap = gate.withLock { readDisk(client, account) } ?: return null
        if (serial != Privacy.serial) return null
        val m = LinkedHashMap(others)
        m[account] = snap
        while (m.size > DISK_MAX_ENTRIES) m.remove(m.keys.first())
        others = m
        return snap
    }


    suspend fun get(client: EmbyClient): Snapshot {
        val account = accountOf(client)
        val gate = lock.withLock { locks.getOrPut(account) { Mutex() } }
        val snap = gate.withLock {
            mem[account] ?: (readDisk(client, account) ?: fetchAll(client).let { raw -> build(client, account, raw).also { writeDisk(account, raw) } }).also { remember(client, it) }
        }
        if (now() - snap.savedAt > STALE_MS) refreshLater(client, account, gate)
        return snap
    }


    private suspend fun remember(client: EmbyClient, s: Snapshot) = lock.withLock {
        if (s.raw.mark != Privacy.markOf(client)) return@withLock
        val m = LinkedHashMap(mem)
        m.remove(s.account)
        m[s.account] = s
        while (m.size > 2) m.remove(m.keys.first())
        mem = m
    }


    fun clearMemory() {
        mem = emptyMap()
        others = emptyMap()
    }


    fun forget() {
        val known = mem.keys + others.keys + Privacy.accounts()
        clearMemory()
        val d = disk ?: return
        scope.launch {
            for (a in known) try {
                d.remove(key(a))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
    }


    internal fun seed(client: EmbyClient, titles: List<Title>, episodes: List<Title>, people: List<Person>) {
        val account = accountOf(client)
        val engine = LibraryEngine(titles, episodes, people)
        DocMemo.seedPeople(people, engine.personDocs)
        val snap = Snapshot(account, titles, episodes, people, engine, Raw(now(), now(), emptyList(), emptyList(), emptyList()))
        mem = mem + (account to snap)
    }

    private fun refreshLater(client: EmbyClient, account: String, gate: Mutex) {
        scope.launch {
            if (!lock.withLock { refreshing.add(account) }) return@launch
            try {
                val old = mem[account] ?: return@launch
                val raw = refresh(client, old.raw)
                if (raw !== old.raw) {
                    val s = build(client, account, raw)
                    gate.withLock { remember(client, s) }
                } else {
                    gate.withLock { mem[account]?.let { remember(client, Snapshot(it.account, it.titles, it.episodes, it.people, it.engine, Raw(now(), it.raw.fullAt, it.raw.titles, it.raw.episodes, it.raw.people, it.raw.cut, it.raw.mark))) } }
                }
                mem[account]?.let { writeDisk(account, it.raw) }
            } catch (_: Exception) {

            } finally {
                lock.withLock { refreshing.remove(account) }
            }
        }
    }




    private val TITLE_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "Overview", "CommunityRating", "OriginalTitle", "SortName", "DateCreated"))
    private val EPISODE_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "DateCreated"))
    internal val TITLE_TYPES = listOf("Movie", "Series", "BoxSet", "Video")
    private val EPISODE_TYPES = listOf("Episode")

    private enum class Group { Titles, Episodes, People }

    private suspend fun page(client: EmbyClient, g: Group, start: Int, limit: Int, newest: Boolean): QueryResult<BaseItemDto> = when (g) {
        Group.People -> client.getPersons(
            NamedListOptions(startIndex = start.takeIf { it > 0 }, limit = limit, sortBy = if (newest) "DateCreated" else "SortName", sortOrder = if (newest) "Descending" else "Ascending"),
        )
        else -> client.getItems(
            LibraryQuery(
                includeItemTypes = if (g == Group.Titles) TITLE_TYPES else EPISODE_TYPES,
                recursive = true,
                sortBy = listOf(if (newest) "DateCreated" else "SortName"),
                sortOrder = if (newest) "Descending" else "Ascending",
                startIndex = start.takeIf { it > 0 },
                limit = limit,
            ),
            if (g == Group.Titles) TITLE_FIELDS else EPISODE_FIELDS,
        )
    }


    private suspend fun fetchGroup(client: EmbyClient, g: Group): Pair<List<BaseItemDto>, Int> {
        if (g == Group.People && !client.peopleListed()) return emptyList<BaseItemDto>() to 0
        val out = ArrayList<BaseItemDto>()
        var total = 0
        while (true) {
            val r = page(client, g, out.size, PAGE, newest = false)
            total = maxOf(total, r.totalRecordCount)
            if (r.items.isEmpty()) break
            out += r.items
            if (r.items.size < PAGE || out.size >= total) break
        }
        val all = out.filter { it.id.isNotEmpty() && it.name.isNotBlank() }.distinctBy { it.id }
        val open = if (g == Group.People) all else client.publicOnly(all)
        return open to all.size - open.size
    }

    private suspend fun fetchAll(client: EmbyClient): Raw = kotlinx.coroutines.coroutineScope {
        val t0 = now()
        val mark = Privacy.markOf(client)

        val titlesD = async { fetchGroup(client, Group.Titles) }
        val episodesD = async { fetchGroup(client, Group.Episodes) }

        val peopleD = async {
            try {
                fetchGroup(client, Group.People)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList<BaseItemDto>() to 0
            }
        }
        val (titles, cutTitles) = titlesD.await()
        val (episodes, cutEpisodes) = episodesD.await()
        val (people, cutPeople) = peopleD.await()
        val t = now()
        perf?.invoke("index fetch titles=${titles.size} episodes=${episodes.size} people=${people.size} in ${t - t0} ms")
        Raw(t, t, titles, episodes, people, listOf(cutTitles, cutEpisodes, cutPeople), mark)
    }


    internal suspend fun refresh(client: EmbyClient, old: Raw): Raw {
        val t0 = now()
        if (now() - old.fullAt > FULL_MS) return fetchAll(client).also { perf?.invoke("index refresh full in ${now() - t0} ms") }
        var changed = false
        val mark = Privacy.markOf(client)
        if (mark != old.mark) return fetchAll(client)
        val cut = old.cut.toMutableList()
        suspend fun group(g: Group, had: List<BaseItemDto>): List<BaseItemDto> {
            if (g == Group.People && !client.peopleListed()) return had
            val probe = page(client, g, 0, PROBE, newest = true)
            val seen = if (g == Group.People) probe.items else client.publicOnly(probe.items)

            val have = if (g == Group.People) had else had.filter { Privacy.hides(client, it.id, it.seriesId) != true }
            if (have.size != had.size) {
                changed = true
                cut[g.ordinal] += had.size - have.size
            }
            val ids = have.mapTo(HashSet(have.size)) { it.id }
            val fresh = seen.filter { it.id.isNotEmpty() && it.id !in ids }
            val total = probe.totalRecordCount - cut[g.ordinal]
            return when {
                total == have.size && fresh.isEmpty() -> have
                fresh.isNotEmpty() && fresh.size < PROBE && total == have.size + fresh.size -> {
                    changed = true
                    have + fresh.filter { it.name.isNotBlank() }
                }
                else -> {
                    changed = true
                    fetchGroup(client, g).also { cut[g.ordinal] = it.second }.first
                }
            }
        }
        val titles = group(Group.Titles, old.titles)
        val episodes = group(Group.Episodes, old.episodes)
        val people = try {
            group(Group.People, old.people)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            old.people
        }
        val out = if (!changed) old else Raw(now(), old.fullAt, titles, episodes, people, cut, mark)
        perf?.invoke("index refresh changed=$changed in ${now() - t0} ms")
        return out
    }


    private suspend fun build(client: EmbyClient, account: String, raw: Raw): Snapshot = withContext(Dispatchers.Default) {
        val t0 = now()
        val titles = raw.titles.map { client.titleOf(it) }
        val episodes = raw.episodes.map { client.titleOf(it) }
        val people = raw.people.map { Person(it.id, it.name.trim(), photo = client.personImage(it.id, it.imageTags["Primary"], ImageUrlOptions(maxWidth = 360))) }
        val engine = LibraryEngine(titles, episodes, people)
        DocMemo.seedPeople(people, engine.personDocs)
        perf?.invoke("index build titles=${titles.size} episodes=${episodes.size} people=${people.size} in ${now() - t0} ms")
        Snapshot(account, titles, episodes, people, engine, raw)
    }



    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = false
        isLenient = true
        coerceInputValues = true
    }
    private val listSer = ListSerializer(BaseItemDto.serializer())

    private fun key(account: String) = "search-index/v$FORMAT/$account"

    internal fun encode(raw: Raw): ByteArray = buildJsonObject {
        put("v", FORMAT)
        put("savedAt", raw.savedAt)
        put("fullAt", raw.fullAt)
        put("titles", json.encodeToJsonElement(listSer, raw.titles))
        put("episodes", json.encodeToJsonElement(listSer, raw.episodes))
        put("people", json.encodeToJsonElement(listSer, raw.people))
        if (raw.mark.isNotEmpty()) {
            put("mark", raw.mark)
            put("cut", raw.cut.joinToString(","))
        }
    }.toString().encodeToByteArray()

    internal fun decode(bytes: ByteArray): Raw? = try {
        val o = json.parseToJsonElement(bytes.decodeToString()).jsonObject
        if ((o["v"] as? JsonPrimitive)?.content != FORMAT.toString()) null
        else Raw(
            o["savedAt"]!!.jsonPrimitive.long,
            o["fullAt"]!!.jsonPrimitive.long,
            json.decodeFromJsonElement(listSer, o["titles"]!!.jsonArray),
            json.decodeFromJsonElement(listSer, o["episodes"]!!.jsonArray),
            json.decodeFromJsonElement(listSer, o["people"]!!.jsonArray),
            (o["cut"] as? JsonPrimitive)?.content?.split(',')?.map { it.toInt() }?.takeIf { it.size == 3 } ?: listOf(0, 0, 0),
            (o["mark"] as? JsonPrimitive)?.content.orEmpty(),
        )
    } catch (_: Exception) {
        null
    }

    private suspend fun readDisk(client: EmbyClient, account: String): Snapshot? {
        val d = disk ?: return null
        val t0 = now()
        val bytes = try {
            d.get(key(account))
        } catch (_: Exception) {
            null
        } ?: return null
        val raw = withContext(Dispatchers.Default) { decode(bytes) }?.takeIf { it.mark == Privacy.markOf(client) } ?: return null
        perf?.invoke("index disk-read ${bytes.size} bytes in ${now() - t0} ms")
        return build(client, account, raw)
    }

    private suspend fun writeDisk(account: String, raw: Raw) {
        val d = disk ?: return
        try {
            d.put(key(account), withContext(Dispatchers.Default) { encode(raw) })
        } catch (_: Exception) {

        }
    }
}
