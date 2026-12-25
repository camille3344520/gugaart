package com.gugaart.desktop.mac.accept

import com.gugaart.ui.update.updater
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlinx.coroutines.runBlocking






internal object AcceptRows {
    private fun onMock(c: Ctx): Boolean {
        val base = runCatching { c.client().address.baseUrl }.getOrNull().orEmpty()
        return base.startsWith("http://127.0.0.1:") || base.startsWith("http://localhost:")
    }

    private fun quiet(c: Ctx) {
        c.graph.updater.dismiss()
        repeat(3) {
            c.d.ui {
                com.gugaart.ui.screens.me.RankBoard.news = null
                com.gugaart.ui.screens.me.RankBoard.special = null
            }
            Thread.sleep(250)
        }
    }


    private fun AcceptDriver.Tree.top(tag: String): AcceptDriver.Node? = nodes.lastOrNull { it.tag == tag }



    fun rows(c: Ctx) {
        if (!onMock(c)) return c.skip("rows", "横排", "不是 Mock：加 --mock 再跑")
        val d = c.d
        quiet(c)
        val (w, h) = d.ui { d.window.width.toDouble() to d.window.height.toDouble() }

        d.wheel(w / 2, h / 2, -30)
        d.waitFor(15_000) { d.tree().has("cover-ticks") }
        Thread.sleep(1_500)
        val home = d.shot("rows-home", "首页")

        val next = d.tree().let { t -> t.top("cover-ticks")?.let(t::descendants)?.firstOrNull { "下一部" in it.desc } }
        if (next == null) c.check("cover-next", "首页「下一部」箭头", Verdict.Fail, "找不到箭头", values = mapOf("页面上有" to d.tree().nodes.mapNotNull { it.tag }.distinct().take(60).joinToString(" ")), shots = listOf(home))
        else {
            d.click(next)
            val mid = (1..3).map { d.shot("rows-cover-turn-$it", "封面翻的半路上 $it") }
            Thread.sleep(1_200)
            c.human("cover-next", "首页点「下一部」：翻过去不闪、不露黑", "看 rows-cover-turn-*", shots = listOf(home) + mid + d.shot("rows-cover-turned", "翻完了"))
        }
        if (reveal(c, "desktop-resume-row", w, h)) row(c, "resume", "续看那一排", "desktop-resume-row", "desktop-resume-card", "desk-resume")
        else c.check("resume", "续看那一排", Verdict.Fail, "滚遍首页也没找到这一排", values = mapOf("页面上有" to d.tree().nodes.mapNotNull { it.tag }.distinct().take(60).joinToString(" ")))

        val movie = runCatching {
            runBlocking {
                val list = c.client().getItems(LibraryQuery(includeItemTypes = listOf("Movie"), recursive = true, limit = 40)).items
                list.asSequence().map { m -> runBlocking { c.client().getItem(m.id) } }.firstOrNull { it.people.size >= 12 && it.backdropImageTags.size >= 3 }
                    ?: list.map { c.client().getItem(it.id) }.maxByOrNull { it.people.size }
            }
        }.getOrNull()
        if (movie == null) return c.skip("cast", "演职人员那一排", "Mock 里找不到电影")
        c.nav(Route.Item(movie.id), 2_500)
        d.shot("rows-detail", "详情页第一屏")
        for ((id, title, rowTag, cardTag, arrow) in listOf(
            Quint("cast", "演职人员那一排", "d-cast", "d-cast-card", "d-cast"),
            Quint("stills", "剧照那一排", "detail-stills", "still-", "d-stills"),
        )) {
            if (!reveal(c, rowTag, w, h)) { c.skip(id, title, "这一部没有这一排（《${movie.name}》）", shots = listOf(d.shot("rows-$id-none", title))); continue }
            row(c, id, title, rowTag, cardTag, arrow)
        }
        c.back(1_500)
        d.shot("rows-home-again", "从详情页返回首页")
    }


    private fun reveal(c: Ctx, tag: String, w: Double, h: Double): Boolean {
        val d = c.d
        repeat(40) {
            val b = d.tree().top(tag)?.bounds
            if (b != null && b.bottom < h - 20 && b.y > 60) {
                Thread.sleep(700)
                return true
            }
            d.wheel(w / 2, h / 2, if (b != null && b.y <= 60) -2 else 3)
        }
        return false
    }

    private data class Quint(val a: String, val b: String, val c: String, val d: String, val e: String)


    private fun row(c: Ctx, id: String, title: String, rowTag: String, cardTag: String, arrow: String) {
        val d = c.d
        val w = d.ui { d.window.width.toDouble() }
        fun cards() = d.tree().let { t -> t.top(rowTag)?.let(t::descendants).orEmpty().filter { it.tag?.startsWith(cardTag) == true }.map { it.bounds } }
        val first0 = cards().minOfOrNull { it.x }
        val margin = first0 ?: 0.0
        val shots = ArrayList<String?>()
        shots += d.shot("rows-$id-0", title)
        val stops = ArrayList<String>()
        var turns = 0
        while (turns < 12) {
            val n = d.tree().top("$arrow-next") ?: break
            d.click(n)
            turns++

            val path = ArrayList<Double>()
            repeat(20) {
                path += cards().minOf { it.x }
                if (path.size < 4 || path.takeLast(3).distinct().size > 1) Thread.sleep(150)
            }
            stops += path.distinct().joinToString("→") { "%.0f".format(it) }
            shots += d.shot("rows-$id-$turns", "$title：往右第 $turns 下")
        }
        val last = cards().maxOfOrNull { it.right }
        val gone = d.tree().top("$arrow-next") == null
        c.expect(
            "$id-end", "$title：往右翻到头，最后一张整张在页边以内，箭头没了",
            gone && last != null && last <= w - margin + 3,
            values = mapOf("翻了几下" to turns, "每下第一张停在" to stops.joinToString(" "), "最后一张右边" to last?.let { "%.1f".format(it) }, "右页边" to "%.1f".format(w - margin)),
            shots = shots,
        )
        var back = 0
        while (back < 14) {
            val n = d.tree().top("$arrow-prev") ?: break
            d.click(n)
            back++
            Thread.sleep(900)
        }
        val firstBack = cards().minOfOrNull { it.x }
        c.expect("$id-start", "$title：往左翻回第一张", firstBack != null && first0 != null && kotlin.math.abs(firstBack - first0) <= 2, values = mapOf("翻了几下" to back, "第一张" to "$first0 → $firstBack"))

        val b = cards().firstOrNull() ?: return
        d.swipe(b.cx, b.cy, steps = 24, delta = 0.8)
        Thread.sleep(700)
        val slid = cards().minOfOrNull { it.x }
        val moved = if (slid != null && firstBack != null) firstBack - slid else 0.0
        if (turns == 0) c.skip("$id-trackpad", "$title：触控板横滑", "这一排一屏就放完了，没有可滑的")
        else c.expect("$id-trackpad", "$title：触控板横滑能滑动", moved > 20, values = mapOf("滑了（点）" to "%.0f".format(moved)), shots = listOf(d.shot("rows-$id-trackpad", "$title：触控板滑过以后")))
        d.swipe(b.cx, b.cy, steps = 40, delta = -1.5)
        Thread.sleep(500)
    }



    private fun fits(e: BaseItemDto): Boolean {
        val st = e.mediaSources?.firstOrNull()?.mediaStreams.orEmpty()
        return st.firstOrNull { it.type == "Video" }?.codec == "h264" && st.any { it.type == "Subtitle" && it.isExternal != true && it.codec != "pgssub" }
    }

    fun nextSub(c: Ctx) {
        if (!onMock(c)) return c.skip("next-sub", "换集后字幕还在", "不是 Mock：加 --mock 再跑")
        val d = c.d
        quiet(c)
        val eps = runBlocking {
            val shows = c.client().getItems(LibraryQuery(includeItemTypes = listOf("Series"), recursive = true, limit = 60)).items
            for (s in shows) {
                val list = runCatching { c.client().getEpisodes(s.id, season = 1, limit = 8, o = ItemsRequestOptions(fields = listOf("MediaSources", "MediaStreams"))).items }.getOrNull().orEmpty()
                for (i in 0..list.size - 3) if ((i..i + 2).all { fits(list[it]) }) return@runBlocking list.subList(i, i + 3)
            }
            emptyList()
        }
        if (eps.size < 3) return c.check("next-sub", "换集后字幕还在", Verdict.Fail, "Mock 里找不到连着三集自带文字字幕的 h264 剧集")
        c.nav(Route.Item(eps[0].id), 2_000)
        d.shot("next-detail", "详情页")
        c.nav(Route.Play(eps[0].id), 300)
        val opening = (1..3).map { d.shot("next-opening-$it", "刚按下播放 $it") }
        if (c.awaitFirstFrame(System.currentTimeMillis()) == null) return c.check("next-sub", "换集后字幕还在", Verdict.Fail, "第一集没出首帧：${c.controller?.snapshot?.value?.error}", shots = opening)
        for (n in 0..2) {
            val change = ArrayList<String?>()
            if (n > 0) {
                d.ui { c.controller?.playNext() }
                repeat(4) { change += d.shot("next-ep${n + 1}-in-${it + 1}", "换到第 ${n + 1} 集的路上") }
                val shown = d.waitFor(20_000) { c.controller?.snapshot?.value?.let { it.itemId == eps[n].id && it.framedItemId == it.itemId && it.phase == PlayPhase.Ready } == true }
                if (!shown) { c.check("next-sub-${n + 1}", "第 ${n + 1} 集字幕在放", Verdict.Fail, "没换过去：${c.controller?.snapshot?.value?.let { "${it.itemId} ${it.phase} ${it.error}" }}", shots = change); break }
            }
            val seen = ArrayList<String>()
            repeat(22) {
                val v = "${c.mpv("sid")}/${c.controller?.snapshot?.value?.subtitleIndex}"
                if (seen.lastOrNull() != v) seen += v
                Thread.sleep(400)
            }
            val sid = c.mpv("sid")
            val sh = d.shot("next-ep${n + 1}", "第 ${n + 1} 集：字幕在画面上")
            c.expect(
                "next-sub-${n + 1}", "第 ${n + 1} 集：字幕在放（内核 sid ≠ no，界面也选着）",
                sid != null && sid != "no" && c.controller?.snapshot?.value?.subtitleIndex != null,
                values = mapOf("内核 sid / 界面选的" to seen.joinToString(" → ")), shots = (if (n == 0) opening else change) + sh,
            )
        }
        c.back(400)
        val out = listOf(d.shot("next-back-1", "刚按返回"), d.shot("next-back-2", "刚按返回 2"))
        Thread.sleep(1_500)
        c.expect("next-back", "返回到了详情页", c.route is Route.Item, values = mapOf("路由" to c.path), shots = out + d.shot("next-back-3", "返回以后"))
    }
}
