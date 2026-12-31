package com.gugaart.ui.data

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.search.SearchIndexStore
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.EmbyJson
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.QueryResult
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull











@Immutable
data class PrivateAccount(val libraries: Set<String> = emptySet(), val items: Set<String> = emptySet()) {
    val empty: Boolean get() = libraries.isEmpty() && items.isEmpty()
}





@Immutable
data class PrivateChoice(
    val accounts: Map<String, PrivateAccount> = emptyMap(),
    val same: Set<String> = emptySet(),

    val servers: Set<String> = emptySet(),
    val subs: Set<String> = emptySet(),
) {
    val empty: Boolean get() = same.isEmpty() && servers.isEmpty() && subs.isEmpty() && accounts.values.all { it.empty }

    fun of(account: String): PrivateAccount = accounts[account] ?: PrivateAccount()

    fun with(account: String, a: PrivateAccount): PrivateChoice = copy(accounts = if (a.empty) accounts - account else accounts + (account to a))


    fun json(): JsonObject = buildJsonObject {
        put(
            "accounts",
            buildJsonObject {
                for ((k, a) in accounts) if (!a.empty) put(k, buildJsonObject { put("libraries", ids(a.libraries)); put("items", ids(a.items)) })
            },
        )
        put("same", ids(same))
        if (servers.isNotEmpty()) put("servers", ids(servers))
        if (subs.isNotEmpty()) put("subs", ids(subs))
    }

    companion object {
        private fun ids(s: Set<String>) = JsonArray(s.sorted().map { JsonPrimitive(it) })


        fun parse(raw: String): PrivateChoice? = try {
            of(Json.parseToJsonElement(raw))
        } catch (_: Exception) {
            null
        }

        fun of(e: kotlinx.serialization.json.JsonElement?): PrivateChoice? {
            val o = e as? JsonObject ?: return null
            fun set(e: Any?): Set<String>? {
                if (e == null) return emptySet()
                val a = e as? JsonArray ?: return null
                return a.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull?.takeIf { s -> s.isNotEmpty() } ?: return null }.toSet()
            }
            val accounts = LinkedHashMap<String, PrivateAccount>()
            val listed = o["accounts"]
            if (listed != null) for ((k, v) in listed as? JsonObject ?: return null) {
                val a = v as? JsonObject ?: return null
                accounts[k] = PrivateAccount(set(a["libraries"]) ?: return null, set(a["items"]) ?: return null)
            }
            return PrivateChoice(accounts, set(o["same"]) ?: return null, set(o["servers"]) ?: return null, set(o["subs"]) ?: return null)
        }
    }
}


class PrivateUnreadable : Exception(PRIVATE_UNREADABLE)

const val PRIVATE_UNREADABLE = "私密设置无法读取"


private val SAME_IDS = listOf("tmdb", "imdb")


fun sameKeys(series: Boolean, providerIds: Map<String, String?>): Set<String> = SAME_IDS.mapNotNull { k ->
    val v = providerIds.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && '/' !in it }
    v?.let { "${if (series) "tv" else "movie"}/$k/$it" }
}.toSet()

object Privacy {

    const val KEY = "gugaart.private.v1"


    private var revision by mutableIntStateOf(0)

    @Volatile
    var serial: Int = 0
        private set





    @Volatile
    var light: Boolean = false
        private set


    @Volatile
    private var heavy = 0


    fun turn(): Int = revision


    fun lightSince(turn: Int): Boolean = heavy <= turn

    private class Read(val raw: String?, val state: ExtraState, val choice: PrivateChoice?)

    @Volatile
    private var last: Read? = null


    private data class Mine(val account: String, val own: PrivateAccount, val same: Set<String>)

    private val filters = MutableStateFlow<Map<Mine, PrivateFilter>>(emptyMap())


    fun choice(): PrivateChoice? {
        val raw = ExtraStore.get(KEY)
        val state = ExtraStore.state
        last?.let { if (it.raw == raw && it.state == state) return it.choice }
        val c = when {
            raw != null -> PrivateChoice.parse(raw)
            state == ExtraState.Unreadable -> null
            else -> PrivateChoice()
        }
        last = Read(raw, state, c)
        return c
    }

    val unreadable: Boolean get() = revision >= 0 && choice() == null


    val any: Boolean get() = revision >= 0 && choice()?.empty != true


    fun privateServer(serverId: String): Boolean = any && choice()?.servers?.contains(serverId) == true

    fun privateServer(client: EmbyClient): Boolean = client.session?.serverId?.let { privateServer(it) } == true

    fun privateSub(subId: String): Boolean = any && choice()?.subs?.contains(subId) == true

    fun setServer(serverId: String, private: Boolean) {
        val c = choice() ?: return
        put(c.copy(servers = if (private) c.servers + serverId else c.servers - serverId), light = true)
    }

    fun setSub(subId: String, private: Boolean) {
        val c = choice() ?: return
        put(c.copy(subs = if (private) c.subs + subId else c.subs - subId), light = true)
    }


    fun stamp(): String = if (any) "~p$revision" else ""


    fun filter(client: EmbyClient): PrivateFilter? {
        val c = choice() ?: throw PrivateUnreadable()
        if (c.empty) return null
        val account = SearchIndexStore.accountOf(client)
        val mine = c.of(account)
        if (mine.empty && c.same.isEmpty()) return null
        val key = Mine(account, mine, c.same)
        while (true) {
            val now = filters.value
            now[key]?.let { return it }
            val f = PrivateFilter(mine, c.same)
            if (filters.compareAndSet(now, now + (key to f))) return f
        }
    }


    fun hides(client: EmbyClient?, id: String, seriesId: String? = null): Boolean? {
        if (!any) return false
        val c = client ?: return null
        val f = try {
            filter(c)
        } catch (_: PrivateUnreadable) {
            return null
        } ?: return false
        return f.hides(id, seriesId)
    }


    suspend fun settle(client: EmbyClient, id: String): Boolean {
        val f = filter(client) ?: return false
        return f.hides(id, null) ?: f.settleItem(client, client.getItemShared(id))
    }


    suspend fun settledSecret(client: EmbyClient, id: String): Boolean = try {
        privateServer(client) || settle(client, id)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        true
    }


    fun accounts(): Set<String> = choice()?.accounts?.keys.orEmpty()


    fun markOf(client: EmbyClient): String {
        val c = choice() ?: throw PrivateUnreadable()
        val account = SearchIndexStore.accountOf(client)
        val mine = c.of(account)
        if (mine.empty && c.same.isEmpty()) return ""
        return Sha256.hex(PrivateChoice(mapOf(account to mine), c.same).json().toString().encodeToByteArray()).take(16)
    }





    fun storedVerdict(account: String, id: String, seriesId: String?): Boolean? {
        val c = choice() ?: return null
        val mine = c.of(account)
        return when {
            account.substringBefore('/') in c.servers -> true
            id in mine.items || seriesId != null && seriesId in mine.items -> true
            mine.libraries.isEmpty() && c.same.isEmpty() -> false
            else -> null
        }
    }


    fun single(client: EmbyClient, id: String): Boolean = try {
        filter(client)?.single(id) == true
    } catch (_: PrivateUnreadable) {
        false
    }


    fun hidesLibrary(client: EmbyClient?, id: String): Boolean? = when {
        !any -> false
        client == null -> null
        else -> try {
            filter(client)?.isPrivateLibrary(id) ?: false
        } catch (_: PrivateUnreadable) {
            null
        }
    }




    fun setLibrary(client: EmbyClient, id: String, private: Boolean) = edit(client, light = !private) { a -> a.copy(libraries = if (private) a.libraries + id else a.libraries - id) }


    fun hide(client: EmbyClient, id: String, same: Set<String> = emptySet()) = edit(client, light = true, { it + same }) { a -> a.copy(items = a.items + id) }


    fun show(client: EmbyClient, id: String, same: Set<String> = emptySet()) = edit(client, light = true, { it - same }) { a -> a.copy(items = a.items - id) }

    private fun edit(client: EmbyClient, light: Boolean, same: (Set<String>) -> Set<String> = { it }, change: (PrivateAccount) -> PrivateAccount) {
        val c = choice() ?: return
        val account = SearchIndexStore.accountOf(client)
        put(c.with(account, change(c.of(account))).let { it.copy(same = same(it.same)) }, light)
    }



    fun reset() {
        if (ExtraStore.state == ExtraState.Unreadable) ExtraStore.clearAll() else ExtraStore.remove(KEY)
        changed(light = true)
    }

    private fun put(c: PrivateChoice, light: Boolean) {
        if (c == choice()) return
        if (c.empty) ExtraStore.remove(KEY) else ExtraStore.set(KEY, c.json().toString())
        changed(light)
    }


    fun changed(light: Boolean = false) {
        last = null
        filters.value = emptyMap()
        this.light = light
        serial++

        if (!light) heavy = revision + 1
        revision++
        PrivateTraces.drop()
    }


    internal fun resetForTest() {
        ExtraStore.remove(KEY)
        last = null
        filters.value = emptyMap()
        light = false
        serial++
        revision++
    }
}








class PrivateFilter(private val mine: PrivateAccount, private val same: Set<String>) {

    private class Mark(val type: String?, val rated: Boolean, val library: Boolean)


    private class Shelf(val types: List<String>, val total: Int)





    private class Known(val ids: Map<String, Mark>, val keys: Set<String>, val shelves: Map<String, Shelf>, val deaf: Boolean, val from: TimeMark, val checked: TimeMark, val at: Long)

    @Volatile
    private var known: Known? = null


    private val cleared = MutableStateFlow<Set<String>>(emptySet())


    private val episodes = MutableStateFlow<Map<String, Boolean>>(emptyMap())


    private val people = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val lock = Mutex()

    fun isPrivateLibrary(id: String?): Boolean = id != null && id in mine.libraries


    fun hides(id: String, seriesId: String?): Boolean? {
        val ids = known?.ids
        return when {
            id in mine.items || id in mine.libraries || (seriesId != null && seriesId in mine.items) -> true
            ids != null && (id in ids || (seriesId != null && seriesId in ids)) -> true
            (seriesId ?: id) in cleared.value -> false
            else -> episodes.value[id]
        }
    }


    suspend fun listed(person: String, ask: suspend () -> Boolean): Boolean = people.value[person] ?: ask().also { a -> people.update { it + (person to a) } }


    fun single(id: String): Boolean = known?.ids?.get(id)?.let { !it.library } ?: (id in mine.items)


    suspend fun singles(client: EmbyClient): List<String> = (fresh() ?: read(client, null)).ids.filterValues { !it.library }.keys.toList()


    suspend fun secret(client: EmbyClient, items: List<BaseItemDto>): List<BaseItemDto> {
        settle(client, items.mapNotNull(::owner))
        return items.filter { hides(it.id, it.seriesId) == true }
    }


    suspend fun count(client: EmbyClient, types: Collection<String>, rated: Boolean): Int = (fresh() ?: read(client, null)).ids.values.count { it.type in types && (it.rated || !rated) }


    suspend fun keys(client: EmbyClient): Set<String> = same + (fresh() ?: read(client, null)).keys


    suspend fun settleItem(client: EmbyClient, item: BaseItemDto): Boolean {
        if (item.type == "Person") return false
        val owner = owner(item) ?: return true
        val secret = owner !in settle(client, listOf(owner)) || hides(item.id, item.seriesId) == true
        if (owner != item.id) episodes.update { it + (item.id to secret) }
        return secret
    }


    suspend fun keep(client: EmbyClient, items: List<BaseItemDto>, library: String?): List<BaseItemDto> {
        if (items.isEmpty() || isPrivateLibrary(library)) return items
        if (library != null) {
            val ids = (fresh() ?: read(client, null)).ids
            return items.filter { it.id !in ids && it.id !in mine.items && (it.seriesId == null || it.seriesId !in ids && it.seriesId !in mine.items) }
        }
        val open = settle(client, items.mapNotNull(::owner))
        return items.filter { i -> owner(i)?.let { it in open && hides(i.id, i.seriesId) != true } ?: false }
    }





    suspend fun settle(client: EmbyClient, owners: Collection<String>): Set<String> {
        val asked = TimeSource.Monotonic.markNow()
        val old = fresh() == null
        val was = owners.associateWith { if (old) null else hides(it, null) }
        val open = was.filterValues { it == null }.keys
        val ids: Map<String, Mark> = if (open.isEmpty()) emptyMap() else read(client, asked).ids
        if (open.isNotEmpty()) cleared.update { it + open.filter { o -> o !in ids } }
        return was.filter { (o, hidden) -> if (hidden == null) o !in ids else !hidden }.keys
    }

    private fun fresh(): Known? = known?.takeIf { it.from.elapsedNow() < STALE }


    private suspend fun read(client: EmbyClient, after: TimeMark?): Known = lock.withLock {
        val now = fresh()
        if (now != null && (after == null || now.checked.elapsedNow() <= after.elapsedNow())) return@withLock now
        (now?.let { update(client, it) } ?: whole(client).also {
            episodes.value = emptyMap()
            people.value = emptyMap()
        }).also { known = it }
    }


    private class Sum(val ids: MutableMap<String, Mark> = LinkedHashMap(), val keys: MutableSet<String> = HashSet()) {
        fun add(i: BaseItemDto, library: Boolean) {
            ids[i.id] = Mark(i.type, (i.communityRating ?: 0.0) >= 0.1, library || ids[i.id]?.library == true)
            if (i.type == "Movie" || i.type == "Series") keys += sameKeys(i.type == "Series", i.providerIds)
        }
    }


    private suspend fun whole(client: EmbyClient): Known {
        val from = TimeSource.Monotonic.markNow()
        val at = Clock.System.now().toEpochMilliseconds()
        val sum = Sum()
        val shelves = LinkedHashMap<String, Shelf>()
        if (mine.libraries.isNotEmpty()) {

            val views = client.getViewList().associateTo(HashMap()) { it.id to it.collectionType }
            val away = mine.libraries.filter { it !in views }
            for (i in client.getItemsByIds(away, BARE)) if (i.id in away) views[i.id] = i.collectionType
            for (lib in mine.libraries) if (lib in views) {

                val types = if (views[lib] == "boxsets") listOf("BoxSet") else TYPES
                shelves[lib] = Shelf(types, all(client, lib, types) { sum.add(it, library = true) })
            }
        }
        for (chunk in mine.items.chunked(CHUNK)) {
            for (id in chunk) if (id !in sum.ids) sum.ids[id] = Mark(null, rated = false, library = false)
            client.getItemsByIds(chunk, BARE).forEach { sum.add(it, library = false) }
        }
        val deaf = copies(client) { sum.add(it, library = false) }
        return Known(sum.ids, sum.keys, shelves, deaf, from, from, at)
    }





    private suspend fun update(client: EmbyClient, k: Known): Known? = coroutineScope {
        val from = TimeSource.Monotonic.markNow()
        val at = Clock.System.now().toEpochMilliseconds()
        val since = Instant.fromEpochSeconds((k.at - OVERLAP.inWholeMilliseconds) / 1000).toString()
        val asked = k.shelves.map { (lib, s) ->
            val saved = async { savedSince(client, lib, s.types, since) }
            val total = async { client.getItems(LibraryQuery(parentId = lib, includeItemTypes = s.types, recursive = true, limit = 1), BARE).totalRecordCount }
            Triple(lib, saved, total)
        }
        val sum = Sum(LinkedHashMap(k.ids), HashSet(k.keys))
        val shelves = LinkedHashMap<String, Shelf>()
        var whole = true
        for ((lib, saved, total) in asked) {
            val s = k.shelves.getValue(lib)
            val r = saved.await()
            val now = total.await()
            val new = r.items.distinctBy { it.id }.count { sum.ids[it.id]?.library != true }
            if (r.totalRecordCount > r.items.size || now != s.total + new) whole = false
            r.items.forEach { sum.add(it, library = true) }
            shelves[lib] = Shelf(s.types, now)
        }
        if (!whole) return@coroutineScope null
        if (!k.deaf) copies(client) { sum.add(it, library = false) }
        else for (type in sameTypes()) {
            val r = savedSince(client, null, listOf(type), since)
            if (r.totalRecordCount > r.items.size) return@coroutineScope null
            r.items.forEach { if (it.isCopy(type)) sum.add(it, library = false) }
        }
        Known(sum.ids, sum.keys, shelves, k.deaf, k.from, from, at)
    }


    private suspend fun savedSince(client: EmbyClient, library: String?, types: List<String>, since: String): QueryResult<BaseItemDto> = EmbyJson.decodeFromJsonElement(
        QueryResult.serializer(BaseItemDto.serializer()),
        client.getJson(
            "/Users/${client.requireUserId()}/Items",
            mapOf(
                "ParentId" to library, "Recursive" to true, "IncludeItemTypes" to types.joinToString(","), "MinDateLastSaved" to since,
                "Fields" to "ProviderIds,CommunityRating", "EnableImages" to false, "EnableUserData" to false, "Limit" to PAGE,
            ),
        ),
    )





    private suspend fun all(client: EmbyClient, library: String?, types: List<String>, add: (BaseItemDto) -> Unit): Int {
        var total = 0
        repeat(2) {
            val got = HashSet<String>()
            var start = 0
            while (true) {
                val r = client.getItems(
                    LibraryQuery(parentId = library, includeItemTypes = types, recursive = true, sortBy = listOf("DateCreated", "SortName"), sortOrder = "Ascending", limit = PAGE, startIndex = start.takeIf { it > 0 }),
                    BARE,
                )
                total = r.totalRecordCount
                for (i in r.items) {
                    got += i.id
                    add(i)
                }
                start += r.items.size
                if (r.items.isEmpty() || start >= total) break
            }
            if (got.size >= total) return total
        }
        return total
    }

    private fun sameTypes(): List<String> = listOfNotNull("Movie".takeIf { same.any { it.startsWith("movie/") } }, "Series".takeIf { same.any { it.startsWith("tv/") } })

    private fun BaseItemDto.isCopy(type: String): Boolean = this.type == type && sameKeys(type == "Series", providerIds).any { it in same }





    private suspend fun copies(client: EmbyClient, add: (BaseItemDto) -> Unit): Boolean {
        var deaf = false
        for (type in sameTypes()) {
            val prefix = if (type == "Series") "tv" else "movie"
            for (chunk in same.filter { it.startsWith("$prefix/") }.chunked(CHUNK)) {
                val el = client.getJson(
                    "/Users/${client.requireUserId()}/Items",
                    mapOf(
                        "Recursive" to true, "IncludeItemTypes" to type, "Fields" to "ProviderIds,CommunityRating", "EnableImages" to false, "EnableUserData" to false,
                        "AnyProviderIdEquals" to chunk.joinToString(",") { it.substringAfter('/').replace('/', '.') }, "Limit" to PAGE,
                    ),
                )
                val got = EmbyJson.decodeFromJsonElement(QueryResult.serializer(BaseItemDto.serializer()), el).items
                if (got.any { !it.isCopy(type) }) {
                    deaf = true
                    all(client, null, listOf(type)) { if (it.isCopy(type)) add(it) }
                    break
                }
                got.forEach(add)
            }
        }
        return deaf
    }

    companion object {
        private val STALE = 30.minutes


        private val OVERLAP = 10.minutes
        private const val PAGE = 1000
        private const val CHUNK = 40
        private val TYPES = listOf("Movie", "Series", "Video", "MusicVideo", "BoxSet")
        internal val BARE = ItemsRequestOptions(fields = listOf("ProviderIds", "CommunityRating"), enableImages = false, enableUserData = false)


        private fun owner(i: BaseItemDto): String? = when (i.type) {
            "Episode", "Season" -> i.seriesId?.takeIf { it.isNotEmpty() }
            "Movie", "Series", "Video", "MusicVideo", "BoxSet" -> i.id
            else -> null
        }
    }
}




suspend fun EmbyClient.publicOnly(items: List<BaseItemDto>, library: String? = null): List<BaseItemDto> = Privacy.filter(this)?.keep(this, items, library) ?: items


suspend fun EmbyClient.publicMembers(set: String, items: List<BaseItemDto>): List<BaseItemDto> = if (Privacy.hides(this, set) == true) items else publicOnly(items)


fun EmbyClient.publicLibraries(list: List<LibraryEntry>, at: String? = null): List<LibraryEntry> {
    val f = Privacy.filter(this) ?: return list
    val inside = f.isPrivateLibrary(at)
    return list.filter { f.isPrivateLibrary(it.id) == inside }
}



suspend fun EmbyClient.privateOnly(items: List<BaseItemDto>): List<BaseItemDto> = Privacy.filter(this)?.secret(this, items).orEmpty()

fun EmbyClient.privateLibraries(list: List<LibraryEntry>): List<LibraryEntry> = Privacy.filter(this)?.let { f -> list.filter { f.isPrivateLibrary(it.id) } }.orEmpty()


suspend fun EmbyClient.privateSingles(): List<String> = Privacy.filter(this)?.singles(this).orEmpty()


suspend fun EmbyClient.publicTotal(total: Int, types: Collection<String>, rated: Boolean = false): Int = Privacy.filter(this)?.let { (total - it.count(this, types, rated)).coerceAtLeast(0) } ?: total


suspend fun EmbyClient.publicCount(q: LibraryQuery, o: ItemsRequestOptions? = null): Int =
    if (Privacy.filter(this) == null) getItems(q.copy(limit = 1), o).totalRecordCount else publicOnly(getItems(q.copy(limit = COUNT_SCAN), PrivateFilter.BARE).items).size

private const val COUNT_SCAN = 20_000


fun publicRest(r: QueryResult<BaseItemDto>, kept: List<BaseItemDto>): Int = maxOf(r.totalRecordCount - (r.items.size - kept.size), kept.size)


suspend fun EmbyClient.publicPeople(people: List<BaseItemDto>): List<BaseItemDto> {
    val f = Privacy.filter(this)
    if (people.isEmpty() || f == null) return people
    val few = Semaphore(6)
    return coroutineScope {
        people.map { p ->
            async {
                few.withPermit {
                    p.takeIf { f.listed(p.id) { publicOnly(getItems(LibraryQuery(personIds = listOf(p.id), includeItemTypes = listOf("Movie", "Series"), recursive = true, limit = 60), PrivateFilter.BARE).items).isNotEmpty() } }
                }
            }
        }.awaitAll().filterNotNull()
    }
}


suspend fun EmbyClient.privateKeys(): Set<String> = Privacy.filter(this)?.keys(this).orEmpty()


fun EmbyClient.roomFor(limit: Int, wide: Int): Int = if (Privacy.filter(this) == null) limit else wide


fun EmbyClient.peopleListed(): Boolean = Privacy.filter(this) == null


internal fun withoutPrivate(value: Any?, hidden: (Title) -> Boolean): Any? = when (value) {
    is HoldsTitles -> value.without(hidden)
    is Title -> value.takeIf { !hidden(it) }
    is LibraryEntry -> value
    is List<*> -> value.takeIf { l -> l.all { it is Title || it is HoldsTitles || it is LibraryEntry } }?.mapNotNull { withoutPrivate(it, hidden) }
    is Pair<*, *> -> (value.first as? List<*>)?.takeIf { l -> l.all { it is Title } }?.let { l ->
        val kept = l.filterNot { hidden(it as Title) }
        (value.second as? Int)?.let { n -> kept to (n - (l.size - kept.size)).coerceAtLeast(kept.size) }
    }
    else -> null
}


interface HoldsTitles {
    fun without(hidden: (Title) -> Boolean): HoldsTitles?
}
