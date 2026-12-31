package com.gugaart.ui.data

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.search.SearchIndexStore
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.currentTimeMillis
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put







@Immutable
data class AlbumItem(val account: String, val id: String, val title: String, val year: Int? = null, val series: Boolean = false) {
    val key: String get() = "$account|$id"
}

@Immutable
data class Album(val id: String, val name: String, val items: List<AlbumItem> = emptyList(), val updatedAt: Long = 0L) {
    fun has(item: AlbumItem): Boolean = items.any { it.key == item.key }
}

object Albums {
    const val KEY = "gugaart.albums.v1"
    const val MAX_ALBUMS = 50
    const val MAX_ITEMS = 500
    const val NAME_MAX = 30

    private var revision by mutableIntStateOf(0)

    fun parse(raw: String?): List<Album> = try {
        val list = raw?.takeIf { it.isNotBlank() }?.let { Json.parseToJsonElement(it) as? JsonArray }
        list?.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            val name = o.str("name") ?: return@mapNotNull null
            val items = (o["items"] as? JsonArray)?.mapNotNull { i ->
                val v = i as? JsonObject ?: return@mapNotNull null
                AlbumItem(
                    account = v.str("account") ?: return@mapNotNull null,
                    id = v.str("id") ?: return@mapNotNull null,
                    title = v.str("title").orEmpty(),
                    year = (v["year"] as? JsonPrimitive)?.intOrNull,
                    series = (v["series"] as? JsonPrimitive)?.booleanOrNull == true,
                )
            }.orEmpty()
            Album(id, name, items.distinctBy { it.key }, (o["updatedAt"] as? JsonPrimitive)?.longOrNull ?: 0L)
        }?.distinctBy { it.id }.orEmpty()
    } catch (_: Exception) {
        emptyList()
    }

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }

    fun encode(all: List<Album>): String = buildJsonArray {
        for (a in all) add(
            buildJsonObject {
                put("id", a.id)
                put("name", a.name)
                put("updatedAt", a.updatedAt)
                put(
                    "items",
                    buildJsonArray {
                        for (i in a.items) add(
                            buildJsonObject {
                                put("account", i.account)
                                put("id", i.id)
                                put("title", i.title)
                                i.year?.let { put("year", it) }
                                if (i.series) put("series", true)
                            },
                        )
                    },
                )
            },
        )
    }.toString()


    fun all(): List<Album> = if (revision < 0) emptyList() else parse(ExtraStore.get(KEY))

    fun byId(id: String): Album? = all().firstOrNull { it.id == id }

    private fun save(next: List<Album>) {
        if (next.isEmpty()) ExtraStore.remove(KEY) else ExtraStore.set(KEY, encode(next))
        revision++
    }

    private fun edit(id: String, now: Long, change: (Album) -> Album) {
        val all = all()
        val old = all.firstOrNull { it.id == id } ?: return
        val new = change(old)
        if (new != old) save(all.map { if (it.id == id) new.copy(updatedAt = now) else it })
    }


    fun defaultName(all: List<Album>): String = generateSequence(1) { it + 1 }.map { "专辑 $it" }.first { n -> all.none { it.name == n } }


    fun create(name: String, now: Long = currentTimeMillis()): Album? {
        val all = all()
        if (all.size >= MAX_ALBUMS) return null
        var n = now
        while (all.any { it.id == "a$n" }) n++
        val album = Album("a$n", name.trim().take(NAME_MAX).ifEmpty { defaultName(all) }, updatedAt = now)
        save(all + album)
        return album
    }

    fun rename(id: String, name: String, now: Long = currentTimeMillis()) {
        val n = name.trim().take(NAME_MAX)
        if (n.isNotEmpty()) edit(id, now) { it.copy(name = n) }
    }

    fun delete(id: String) = save(all().filter { it.id != id })


    fun add(id: String, item: AlbumItem, now: Long = currentTimeMillis()): Boolean {
        val album = byId(id) ?: return false
        if (album.has(item)) return true
        if (album.items.size >= MAX_ITEMS) return false
        edit(id, now) { it.copy(items = it.items + item) }
        return true
    }

    fun remove(id: String, key: String, now: Long = currentTimeMillis()) = edit(id, now) { a -> a.copy(items = a.items.filter { it.key != key }) }


    fun move(id: String, key: String, delta: Int, among: List<String>? = null, now: Long = currentTimeMillis()) = edit(id, now) { a ->
        val shown = among ?: a.items.map { it.key }
        val other = shown.getOrNull(shown.indexOf(key) + delta)
        val i = a.items.indexOfFirst { it.key == key }
        val j = a.items.indexOfFirst { it.key == other }
        if (i < 0 || j < 0 || key !in shown) a else a.copy(items = a.items.toMutableList().also { it[i] = a.items[j]; it[j] = a.items[i] })
    }


    fun itemOf(client: EmbyClient, t: Title): AlbumItem? {
        val account = SearchIndexStore.accountOf(client)
        val item = when (t.kind) {
            Kind.Movie -> AlbumItem(account, t.id, t.name, t.year)
            Kind.Series -> AlbumItem(account, t.id, t.name, t.year, series = true)
            Kind.Episode -> t.seriesId?.let { AlbumItem(account, it, t.seriesName ?: t.name, null, series = true) }
            else -> null
        } ?: return null

        return item.takeIf { Privacy.hides(client, t.id, t.seriesId) != true && RemoteRef.parse(item.id) == null }
    }
}
