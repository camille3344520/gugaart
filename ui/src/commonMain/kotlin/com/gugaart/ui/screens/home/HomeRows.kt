package com.gugaart.ui.screens.home

import com.gugaart.ui.data.GugaPrefs
import com.gugugaga.ds.theme.UiMode







object HomeRows {
    const val RESUME = "resume"
    const val LATEST = "latest"
    const val LIBS = "libs"

    private val SHELVES = ShelfKind.entries.map { it.name.lowercase() }


    val LABELS: Map<String, String> = linkedMapOf(RESUME to "继续观看", LATEST to "最近添加", LIBS to "媒体库") +
        ShelfKind.entries.associate { it.name.lowercase() to it.label }

    val PHONE: List<String> = listOf(RESUME) + SHELVES
    val TV: List<String> = listOf(RESUME) + SHELVES + LIBS
    val DESKTOP: List<String> = listOf(RESUME, LATEST, LIBS) + SHELVES

    fun defaults(mode: UiMode): List<String> = when (mode) {
        UiMode.Phone -> PHONE
        UiMode.Tv -> TV
        UiMode.Desktop -> DESKTOP
    }


    fun order(stored: List<String>?, defaults: List<String>): List<String> {
        if (stored == null) return defaults
        val out = stored.filter { it in defaults }.distinct().toMutableList()
        defaults.forEachIndexed { i, id ->
            if (id in out) return@forEachIndexed
            val before = defaults.subList(0, i).lastOrNull { it in out }
            out.add(if (before == null) 0 else out.indexOf(before) + 1, id)
        }
        return out
    }


    fun shown(prefs: GugaPrefs, defaults: List<String>): List<String> = order(prefs.homeRowOrder, defaults).filter { it !in prefs.homeHidden }


    fun moved(prefs: GugaPrefs, defaults: List<String>, id: String, delta: Int): List<String> {
        val cur = order(prefs.homeRowOrder, defaults)
        val i = cur.indexOf(id)
        val j = i + delta
        if (i < 0 || j !in cur.indices) return cur
        return cur.toMutableList().also { it[i] = it[j]; it[j] = id }
    }
}
