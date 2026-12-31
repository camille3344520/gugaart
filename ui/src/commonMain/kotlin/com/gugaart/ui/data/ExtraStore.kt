package com.gugaart.ui.data

import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.platform.MemoryLocalStore
import kotlin.concurrent.Volatile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject


enum class ExtraState {

    Missing,


    Readable,


    Unreadable,
}


fun extraStateOf(exists: Boolean, text: String?): ExtraState = when {
    !exists -> ExtraState.Missing
    text == null -> ExtraState.Unreadable
    else -> try {
        if (Json.parseToJsonElement(text) is JsonObject) ExtraState.Readable else ExtraState.Unreadable
    } catch (_: Exception) {
        ExtraState.Unreadable
    }
}




interface ExtraPlace {

    fun store(): LocalStore
    fun state(): ExtraState


    fun bytes(): Long?


    fun clear()


    val openFolder: (() -> Unit)? get() = null
}








object ExtraStore : LocalStore {
    @Volatile
    private var store: LocalStore = MemoryLocalStore()


    @Volatile
    var place: ExtraPlace? = null
        private set


    @Volatile
    var state: ExtraState = ExtraState.Readable
        private set

    fun install(store: LocalStore) {
        place = null
        state = ExtraState.Readable
        this.store = store
    }

    fun install(place: ExtraPlace) {
        state = place.state()
        this.place = place
        store = place.store()
    }


    fun clearAll() {
        val p = place
        if (p == null) {
            for (e in EXTRA_ENTRIES) store.remove(e.key)
        } else {
            p.clear()
            store = p.store()
        }
        state = ExtraState.Missing
    }

    override fun get(key: String): String? = store.get(key)
    override fun set(key: String, value: String) = store.set(key, value)
    override fun remove(key: String) = store.remove(key)
}


class ExtraEntry(val key: String, val label: String)


val EXTRA_ENTRIES: List<ExtraEntry> = listOf(
    ExtraEntry(Privacy.KEY, "私密内容的选择"),

    ExtraEntry(com.gugaart.ui.servers.StoredJellyfinHosts.KEY, "Jellyfin 服务器的识别结果"),
    ExtraEntry(com.gugaart.ui.player.HandMarkMemory.KEY, "手动标记的片头片尾"),
    ExtraEntry(Albums.KEY, "我的专辑"),
)


fun extraSummary(state: ExtraState, has: List<String>, bytes: Long?): String = when {
    state == ExtraState.Unreadable -> "无法读取"
    has.isEmpty() -> "无数据"
    else -> has.joinToString("、") + (bytes?.let { " · " + sizeText(it) } ?: "")
}

private fun sizeText(bytes: Long): String = if (bytes < 1024 * 1024) "${((bytes + 1023) / 1024).coerceAtLeast(1)} KB" else "${(bytes + 512 * 1024) / (1024 * 1024)} MB"
