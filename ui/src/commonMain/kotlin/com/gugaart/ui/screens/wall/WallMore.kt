package com.gugaart.ui.screens.wall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.Title
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlinx.coroutines.CancellationException







private val REGION_NAMES: Map<String, String> = buildMap {
    fun add(name: String, vararg others: String) {
        put(name.lowercase(), name)
        for (o in others) put(o.lowercase(), name)
    }
    add("中国大陆", "中国", "中国内地", "内地", "大陆", "china", "cn", "mainland china", "people's republic of china")
    add("中国香港", "香港", "hong kong", "hk")
    add("中国台湾", "台湾", "taiwan", "tw")
    add("美国", "united states of america", "united states", "usa", "us")
    add("英国", "united kingdom", "uk", "gb", "great britain")
    add("日本", "japan", "jp")
    add("韩国", "south korea", "korea", "kr", "korea, republic of", "republic of korea")
    add("法国", "france", "fr")
    add("德国", "germany", "de", "west germany")
    add("意大利", "italy", "it")
    add("西班牙", "spain", "es")
    add("加拿大", "canada", "ca")
    add("澳大利亚", "australia", "au")
    add("印度", "india", "in")
    add("泰国", "thailand", "th")
    add("俄罗斯", "russia", "ru", "russian federation", "苏联", "soviet union")
}


fun regionName(raw: String): String = raw.trim().let { REGION_NAMES[it.lowercase()] ?: it }


fun regionOptions(titles: List<Title>, limit: Int = 8): List<String> =
    titles.flatMap { it.regions }.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(limit).map { it.key }


const val UHD_LABEL = "4K"

private const val UHD_PAGE = 600

private val BARE = ItemsRequestOptions(fields = emptyList(), enableImages = false, enableUserData = false)




suspend fun loadUhdIds(client: EmbyClient, libraryId: String): Set<String>? {
    val base = LibraryQuery(parentId = libraryId, includeItemTypes = listOf("Movie"), recursive = true)
    val all = client.getItems(base.copy(limit = 0), BARE).totalRecordCount
    val out = HashSet<String>()
    var start = 0
    while (true) {
        val r = client.getItems(base.copy(quality = listOf("4K"), limit = UHD_PAGE, startIndex = start.takeIf { it > 0 }), BARE)
        if (start == 0 && r.totalRecordCount >= all) return null
        r.items.forEach { out += it.id }
        start += r.items.size
        if (r.items.size < UHD_PAGE || start >= r.totalRecordCount) break
    }
    return out.ifEmpty { null }
}


class Uhd(val ids: Set<String>?)


@Composable
fun rememberUhd(library: LibraryEntry?, wanted: Boolean): Uhd? {
    val session by LocalGraph.current.session.session.collectAsState()
    val client = session?.client
    var got by remember(client, library?.id) { mutableStateOf<Uhd?>(null) }
    val ask = wanted && library?.kind == "movies" && client != null
    LaunchedEffect(client, library?.id, ask) {
        if (!ask || got != null) return@LaunchedEffect
        got = try {
            Uhd(loadUhdIds(client!!, library!!.id))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    return got
}
