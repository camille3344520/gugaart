package com.gugaart.ui.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.core.currentTimeMillis
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put









data class TvBoxFavorite(

    val item: String,
    val sub: String,
    val name: String,
    val pic: String?,
    val year: Int?,
    val at: Long,

    val sources: List<TvBoxRef> = emptyList(),
) {
    internal val key: String by lazy(LazyThreadSafetyMode.PUBLICATION) { tvboxWorkKey(name) }
}


internal fun tvboxWorkKey(name: String): String {
    val f = tvboxTitleFacts(name)
    val k = tvboxTitleKey(f.title)
    return if (k.isEmpty()) "" else "$k#${f.season}"
}

object TvBoxFavorites {
    internal const val KEY = "gugaart.tvbox.favorites.v1"
    private const val MAX = 500


    private const val PIC_MAX = 1_000

    private var local: LocalStore? = null

    var entries: List<TvBoxFavorite> by mutableStateOf(emptyList())
        private set

    fun bind(store: LocalStore) {
        if (local != null) return
        local = store
        entries = read(store.get(KEY))
    }


    internal fun clear() {
        entries = emptyList()
        local = null
    }


    fun canKeep(ref: TvBoxRef): Boolean = !ref.site.startsWith(LIVE_SITE) && PanPlace.parse(ref.site) == null

    fun has(ref: TvBoxRef): Boolean = canKeep(ref) && entries.isNotEmpty() && find(ref).isNotEmpty()


    fun set(ref: TvBoxRef, on: Boolean, now: Long = currentTimeMillis()): Boolean {
        if (!canKeep(ref)) return false
        val old = find(ref)
        if (!on) {
            if (old.isNotEmpty()) save(entries - old.toSet())
            return true
        }
        if (old.isNotEmpty()) return true
        val work = ref.item
        val name = nameOf(work) ?: return false
        val pic = (TvBoxDetails.get(work)?.pic ?: TvBoxHistory.of(work)?.pic)?.takeIf { it.isNotBlank() && it.length <= PIC_MAX && !it.startsWith("data:", ignoreCase = true) }
        val sources = TvBoxAlternatives.of(work).map { it.item }.filter { it != work && TvBoxHistory.storable(it) }.distinct().take(TvBoxWorks.MAX_ALTS)
        save((listOf(TvBoxFavorite(work.routeId, work.sub, name, pic, yearOf(work, name), now, sources)) + entries).take(MAX))
        return true
    }


    internal fun sourcesOf(item: TvBoxRef): List<TvBoxRef> {
        val work = item.item
        val id = work.routeId
        val f = entries.firstOrNull { it.item == id } ?: entries.firstOrNull { work in it.sources } ?: return emptyList()
        return (listOfNotNull(TvBoxRef.parse(f.item)) + f.sources).filter { it != work }.distinct().take(TvBoxWorks.MAX_ALTS)
    }


    private fun find(ref: TvBoxRef): List<TvBoxFavorite> {
        val work = ref.item
        val id = work.routeId
        val known = TvBoxAlternatives.of(work).mapTo(HashSet()) { it.item.routeId }
        val name = nameOf(work)
        val key = name?.let(::tvboxWorkKey).orEmpty()
        val year = name?.let { yearOf(work, it) }
        return entries.filter { e ->
            e.item == id || work in e.sources || e.item in known ||
                e.sub == work.sub && key.isNotEmpty() && e.key == key && (year == null || e.year == null || year - e.year in -1..1)
        }
    }


    internal fun nameOf(work: TvBoxRef): String? {
        TvBoxDetails.titleOf(work)?.let { return it }
        TvBoxIdentities.of(work)?.let { id -> return id.shown }
        return listOf(TvBoxHistory.of(work)?.name, TvBoxDetails.get(work)?.name, TvBoxDetails.knownName(work)).firstOrNull { !it.isNullOrBlank() }?.trim()
    }

    internal fun yearOf(work: TvBoxRef, name: String): Int? =
        TvBoxIdentities.of(work)?.year ?: tvboxYear(TvBoxDetails.get(work)?.year) ?: tvboxTitleFacts(name).year

    private fun save(list: List<TvBoxFavorite>) {
        entries = list
        local?.set(KEY, write(list))
    }

    internal fun write(list: List<TvBoxFavorite>): String = buildJsonArray {
        for (f in list) add(buildJsonObject {
            put("i", f.item); put("u", f.sub); put("n", f.name)
            f.pic?.let { put("p", it) }
            f.year?.let { put("y", it) }
            put("at", f.at)
            if (f.sources.isNotEmpty()) put("s", buildJsonArray {
                for (r in f.sources) add(buildJsonArray { add(r.site); add(r.vod); if (r.sub != f.sub) add(r.sub) })
            })
        })
    }.toString()


    internal fun read(raw: String?): List<TvBoxFavorite> {
        if (raw.isNullOrBlank()) return emptyList()
        val all = runCatching { Json.parseToJsonElement(raw) as JsonArray }.getOrNull() ?: return emptyList()
        return all.mapNotNull { e -> runCatching { readOne(e.jsonObject) }.getOrNull() }
    }

    private fun readOne(o: JsonObject): TvBoxFavorite? {
        val item = o["i"]?.jsonPrimitive?.content ?: return null
        val sub = o["u"]?.jsonPrimitive?.content ?: return null
        if (TvBoxRef.parse(item) == null) return null
        return TvBoxFavorite(
            item = item,
            sub = sub,
            name = o["n"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return null,
            pic = o["p"]?.jsonPrimitive?.content,
            year = o["y"]?.jsonPrimitive?.intOrNull,
            at = o["at"]?.jsonPrimitive?.longOrNull ?: 0,
            sources = (o["s"] as? JsonArray).orEmpty().mapNotNull { e ->
                val r = e.jsonArray.map { it.jsonPrimitive.content }
                if (r.size < 2) null else TvBoxRef(r.getOrElse(2) { sub }, r[0], r[1])
            },
        )
    }
}
