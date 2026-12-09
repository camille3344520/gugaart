package com.gugaart.ui.screens.home

import com.gugaart.ui.data.GugaPrefs
import com.gugugaga.ds.theme.UiMode

/*
 * 首页栏目（2026-12-08，CapyPlayer 借鉴清单第 4 项「首页栏目：显示 / 隐藏和排序」）：画报首页自己的这几栏
 * （1.5.1 删掉的「首页板块」列的是上游的栏，画报首页不读；P0-1 审计建议「换成画报自己的栏」）。
 * 封面那一叠不在里面。每一端只排它有的栏：手机没有「最近添加」「媒体库」两栏，电视没有「最近添加」。
 * 顺序没改过 = 这一端原来的顺序；改过的顺序三端共用，某一端没有的栏跳过，没排进去的栏插回它默认的位置。全是纯函数，有单测。
 */
object HomeRows {
    const val RESUME = "resume"
    const val LATEST = "latest"
    const val LIBS = "libs"

    private val SHELVES = ShelfKind.entries.map { it.name.lowercase() }

    /** 栏的名字（设置页用）。 */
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

    /** 这一端的栏按 [stored] 排（null = [defaults] 原样）；[stored] 里没有的栏插回默认位置（跟在默认顺序里它前面那一栏后面）。 */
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

    /** 首页实际排出来的栏（顺序 + 去掉隐藏的）。 */
    fun shown(prefs: GugaPrefs, defaults: List<String>): List<String> = order(prefs.homeRowOrder, defaults).filter { it !in prefs.homeHidden }

    /** [id] 那一栏往前（-1）/ 往后（+1）挪一位后要存下的顺序（这一端的栏）；挪不动 = 原样。 */
    fun moved(prefs: GugaPrefs, defaults: List<String>, id: String, delta: Int): List<String> {
        val cur = order(prefs.homeRowOrder, defaults)
        val i = cur.indexOf(id)
        val j = i + delta
        if (i < 0 || j !in cur.indices) return cur
        return cur.toMutableList().also { it[i] = it[j]; it[j] = id }
    }
}
