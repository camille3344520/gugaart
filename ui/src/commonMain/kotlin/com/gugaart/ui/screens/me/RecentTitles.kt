package com.gugaart.ui.screens.me

import com.gugaart.ui.data.GugaPrefs
import com.gugugaga.app.platform.LocalStore
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlin.random.Random










const val CHIP_PICK_FROM = 3


private const val RECENT_KEEP = 10

fun rankKey(level: Int): String = "rank:$level"

fun specialKey(id: String): String = "special:$id"


fun levelOfKey(key: String): Int? = key.removePrefix("rank:").takeIf { key.startsWith("rank:") }?.toIntOrNull()


fun specialOfKey(key: String): String? = key.removePrefix("special:").takeIf { key.startsWith("special:") && Specials.of(it) != null }


fun pickChipTitle(recent: List<String>, random: Random, from: Int = CHIP_PICK_FROM): String? =
    recent.filter { levelOfKey(it) != null || specialOfKey(it) != null }.take(from).takeIf { it.isNotEmpty() }?.random(random)


fun pushRecent(recent: List<String>, gained: List<String>, keep: Int = RECENT_KEEP): List<String> =
    (gained.reversed() + recent).distinct().take(keep)




fun seedRecent(level: Int, owned: Collection<String>): List<String> =
    pushRecent(emptyList(), Specials.ALL.map { it.id }.filter { it in owned }.map(::specialKey) + listOfNotNull(rankKey(level).takeIf { level > 0 }))


class RecentTitleStore(private val local: LocalStore) {
    fun recent(account: String): List<String>? =
        (GugaPrefs.parseObject(local.get(KEY))?.get(account) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }

    fun set(account: String, list: List<String>) {
        val old = GugaPrefs.parseObject(local.get(KEY))
        local.set(KEY, buildJsonObject {
            old?.forEach { (k, v) -> if (k != account) put(k, v) }
            putJsonArray(account) { list.forEach { add(JsonPrimitive(it)) } }
        }.toString())
    }


    fun push(account: String, gained: List<String>): List<String> {
        val next = pushRecent(recent(account).orEmpty(), gained)
        if (gained.isNotEmpty()) set(account, next)
        return next
    }

    companion object {
        const val KEY = "gugaart.titles.recent.v1"
    }
}
