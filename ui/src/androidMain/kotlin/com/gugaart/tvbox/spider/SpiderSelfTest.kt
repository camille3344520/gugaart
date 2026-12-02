package com.gugaart.tvbox.spider

import android.content.Context
import android.util.Log
import com.gugaart.tvbox.SpiderJarSource
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxConfigLoader
import com.gugaart.tvbox.TvBoxLoad
import com.gugaart.tvbox.TvBoxSiteKind
import com.gugaart.tvbox.TvBoxSources
import com.gugaart.tvbox.TvBoxSpiderException
import com.gugaart.tvbox.TvBoxSpiders
import com.gugaart.tvbox.TvVod
import com.gugaart.tvbox.defaultTvBoxHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/*
 * 只在 debug 包里用的爬虫自测（docs/tvbox-spider.md §8）：
 *   am start -n <包名>/com.gugaart.android.MainActivity --es gugaart.spiderTest <订阅文件>
 *       [--es gugaart.spiderSites key1,key2 | '*' | '#10-19'] [--es gugaart.spiderKeyword 词]
 * 订阅文件：绝对路径，或应用 files/ 下的相对路径（run-as 写进去）。按订阅读站点，经真的那条路（TvBoxSources.of → 主进程客户端 →
 * :spider）对每个站跑 init → home →（第一个分类）category → search → 第一条 detail → 第一集 player（+ 取播放地址的头 1 KB），
 * 结果写进 logcat（标签 GugaSpiderTest，每站一行 ROW，制表符分隔）和 files/spider-report.tsv（每站跑完追加一行）。
 * 不给站点 = 前 6 个 jar 站点；`*` = 全部；`#a-b` = 第 a 到 b 个 jar 站点（从 0 数，含两头）。
 * 会把爬虫开关打开（这是 debug 包）。地址只打主机名打码后的前缀。
 */
object SpiderSelfTest {
    private const val TAG = "GugaSpiderTest"
    private const val DEFAULT_KEYWORD = "西游记"
    private val COLUMNS = listOf("key", "api", "init", "home", "category", "search", "detail", "player", "fetch")

    fun run(context: Context, scope: CoroutineScope, path: String, sites: String?, keyword: String?) {
        scope.launch(Dispatchers.IO) {
            try {
                runInner(context, path, sites, keyword)
            } catch (t: Throwable) {
                Log.e(TAG, "self test crashed: $t", t)
            }
            Log.i(TAG, "DONE")
        }
    }

    private suspend fun runInner(context: Context, path: String, sitesArg: String?, keyword: String?) {
        val file = File(path).let { if (it.isAbsolute) it else File(context.filesDir, path) }
        val config = when (val l = TvBoxConfigLoader.decode(file.readBytes(), "file://" + file.absolutePath)) {
            is TvBoxLoad.Config -> l.config
            is TvBoxLoad.Depot -> {
                Log.e(TAG, "多仓订阅，自测要单仓：${l.entries.size} 仓")
                return
            }
        }
        if (!TvBoxSpiders.enabled) {
            Log.i(TAG, "debug 自测：打开爬虫开关")
            TvBoxSpiders.setEnabled(true)
        }
        val jarSites = config.sites.filter { it.kind == TvBoxSiteKind.SpiderJar }
        val arg = sitesArg?.trim().orEmpty()
        val picked = when {
            arg.isEmpty() -> jarSites.take(6)
            arg == "*" -> jarSites
            arg.startsWith("#") -> {
                val a = arg.removePrefix("#").substringBefore('-').toIntOrNull() ?: 0
                val b = arg.substringAfter('-', "").toIntOrNull() ?: (jarSites.size - 1)
                jarSites.filterIndexed { i, _ -> i in a..b }
            }
            else -> arg.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                .mapNotNull { w -> jarSites.firstOrNull { it.key == w || it.api == w } }
        }
        val word = keyword?.takeIf { it.isNotBlank() } ?: DEFAULT_KEYWORD
        Log.i(TAG, "subscription: ${config.sites.size} sites, ${jarSites.size} jar sites, testing ${picked.size}: ${picked.map { it.key }}")
        val report = File(context.filesDir, "spider-report.tsv")
        if (!report.exists()) report.writeText(COLUMNS.joinToString("\t") + "\n")
        for ((i, site) in picked.withIndex()) {
            val row = testSite(config, site.key, word)
            val line = row.joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }
            Log.i(TAG, "ROW ${i + 1}/${picked.size}\t$line")
            report.appendText(line + "\n")
        }
    }

    /** 一行：key、api、再每一步一个格子（OK … / ERR 错误第一行 / SKIP 原因 / EMPTY）。 */
    private suspend fun testSite(config: TvBoxConfig, key: String, word: String): List<String> {
        val site = config.sites.first { it.key == key }
        val cells = linkedMapOf<String, String>()
        COLUMNS.drop(2).forEach { cells[it] = "SKIP" }
        val retried = mutableSetOf<String>()
        fun row() = listOf(key, site.api) + cells.map { (k, v) -> if (k in retried) "$v (进程崩过、重试)" else v }
        val source = TvBoxSources.of(site, config, defaultTvBoxHttp())
        if (source == null) {
            cells["init"] = "ERR source=null（没有宿主 / 开关关着 / 没有 spider 地址）"
            return row()
        }

        suspend fun <T> step(name: String, block: suspend () -> T): T? {
            val t0 = System.currentTimeMillis()
            return try {
                val r = try {
                    block()
                } catch (t: TvBoxSpiderException) {
                    // :spider 在这一步中途死了（模拟器的 ARM 翻译跑饭太硬的本地库会崩）：重新拉起后再试一次，格子里记一笔
                    if (t.message?.contains("爬虫进程") != true) throw t
                    Log.w(TAG, "$key $name: spider process died, retrying once")
                    retried += name
                    block()
                }
                r.also { Log.i(TAG, "$key $name ok ${System.currentTimeMillis() - t0} ms") }
            } catch (t: Throwable) {
                val first = (t.message ?: "").lineSequence().firstOrNull().orEmpty()
                val msg = "${t.javaClass.simpleName}: $first".take(200)
                Log.w(TAG, "$key $name ERR ${System.currentTimeMillis() - t0} ms $msg")
                cells[name] = "ERR $msg"
                null
            }
        }

        if (source is SpiderJarSource) {
            step("init") { source.load() } ?: return row()
            cells["init"] = "OK"
        } else cells["init"] = "OK (不是 jar 源)"

        var fromHome: TvVod? = null
        var fromCategory: TvVod? = null
        var fromSearch: TvVod? = null
        val home = step("home") { source.home() }
        if (home != null) {
            cells["home"] = "OK cats ${home.categories.size} list ${home.list.size}"
            fromHome = home.list.firstOrNull()
        }
        val cat = home?.categories?.firstOrNull()
        if (cat != null) {
            val page = step("category") { source.category(cat.id, 1, emptyMap()) }
            if (page != null) {
                cells["category"] = "OK ${page.list.size} [${cat.name.take(8)}]"
                fromCategory = page.list.firstOrNull()
            }
        } else if (home != null) cells["category"] = "SKIP 没有分类"

        if (site.searchable) {
            val s = step("search") { source.search(word, quick = false, page = 1) }
            if (s != null) {
                cells["search"] = "OK ${s.list.size}"
                fromSearch = s.list.firstOrNull()
            }
        } else cells["search"] = "SKIP searchable=0"

        // 搜到的第一条优先，没有再用分类 / 首页的第一条
        var vod = fromSearch ?: fromCategory ?: fromHome
        if (vod == null) {
            cells["detail"] = "SKIP 没有条目"
            return row()
        }
        // vod_tag = folder：当分类打开（FongMi 的约定），取里面第一条，最多进 3 层
        var folders = 0
        while (vod != null && vod.isFolder && folders < 3) {
            val folder = vod
            folders++
            vod = step("detail") { source.category(folder.id, 1, emptyMap()) }?.list?.firstOrNull()
        }
        if (vod == null) {
            if (cells["detail"] == "SKIP") cells["detail"] = "EMPTY 文件夹是空的"
            return row()
        }
        val via = if (folders > 0) " 经${folders}层文件夹" else ""
        val target = vod
        val d = step("detail") { source.detail(target.id) }
        if (d == null) {
            if (cells["detail"] == "SKIP") cells["detail"] = "EMPTY$via"
            return row()
        }
        cells["detail"] = "OK lines ${d.lines.size} eps ${d.lines.sumOf { it.episodes.size }} [${target.name.take(10)}]$via"
        val line = d.lines.firstOrNull()
        val ep = line?.episodes?.firstOrNull()
        if (line == null || ep == null) {
            cells["player"] = "SKIP 没有剧集"
            return row()
        }
        val p = step("player") { source.play(line.flag, ep.url) }
        if (p != null) {
            cells["player"] = if (p.url.isEmpty()) {
                "EMPTY msg=${p.message?.take(80) ?: "-"} [${line.flag.take(8)}]"
            } else {
                "OK ${mask(p.url)} parse=${p.needParse} jx=${p.jx} hdr ${p.headers.size} [${line.flag.take(8)}]"
            }
            cells["fetch"] = if (p.url.startsWith("http", ignoreCase = true) && !p.needParse) probe(p.url, p.headers) else "SKIP"
        }
        return row()
    }

    /** 播放地址：真的取前 1 KB 看看（本地代理的、直链的都取）。 */
    private fun probe(url: String, headers: Map<String, String>): String = try {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 15_000
            setRequestProperty("Range", "bytes=0-1023")
            for ((k, v) in headers) setRequestProperty(k, v)
        }
        try {
            val code = c.responseCode
            val buf = ByteArray(1024)
            val n = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readFully(buf) } ?: 0
            val head = String(buf, 0, n.coerceAtMost(7), Charsets.ISO_8859_1)
            val kind = when {
                head.startsWith("#EXTM3U") -> " m3u8"
                n >= 8 && String(buf, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> " mp4"
                n > 0 && buf[0] == 0x47.toByte() -> " ts"
                else -> ""
            }
            "HTTP $code ${c.contentType ?: "-"} $n B$kind"
        } finally {
            c.disconnect()
        }
    } catch (t: Throwable) {
        "ERR ${t.javaClass.simpleName}: ${t.message?.take(120)}"
    }

    private fun java.io.InputStream.readFully(buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val n = read(buf, total, buf.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    /** 日志里只留协议 + 打码的主机 + 路径的头几个字。 */
    private fun mask(url: String): String {
        if (url.isEmpty()) return "(空)"
        val scheme = url.substringBefore("://", "")
        if (scheme.isEmpty()) return url.take(12) + "…"
        val rest = url.substringAfter("://")
        val host = rest.substringBefore('/')
        val shown = if (host.startsWith("127.0.0.1")) host else host.take(3) + "***"
        return "$scheme://$shown/" + rest.substringAfter('/', "").take(12) + "…"
    }
}
