package com.gugaart.tvbox.spider

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log

/*
 * 爬虫按 FongMi TV 的约定读宿主的数据库（docs/tvbox-spider.md §4）：饭太硬的载荷只读打开 `databases/tv`，查
 *   SELECT url FROM Config WHERE type = 0 ORDER BY time DESC LIMIT 1
 * 拿「当前点播订阅的地址」（「点我切源」拿它算相对地址；没有这一行它截字符串越界）。
 * 我们没有 FongMi 的 Room 库，只在 :spider 里维护这一张表的这几列：订阅地址变了就写一行 type = 0。
 * 只放订阅地址（爬虫自己的订阅，不是凭据）；别的表不建——查到没有的表爬虫自己会跳过。
 */
internal object SpiderHostDb {
    private const val TAG = "GugaSpider"
    private const val NAME = "tv"

    @Volatile
    private var written: String? = null

    @Synchronized
    fun ensureConfigUrl(context: Context, url: String?) {
        if (url.isNullOrBlank() || url == written) return
        try {
            val path = context.getDatabasePath(NAME).apply { parentFile?.mkdirs() }
            SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS Config (id INTEGER PRIMARY KEY AUTOINCREMENT, type INTEGER NOT NULL DEFAULT 0, " +
                        "time INTEGER NOT NULL DEFAULT 0, url TEXT, name TEXT, json TEXT, home TEXT, parse TEXT)",
                )
                db.delete("Config", "type = 0 AND url = ?", arrayOf(url))
                db.insert("Config", null, ContentValues().apply {
                    put("type", 0)
                    put("time", System.currentTimeMillis())
                    put("url", url)
                })
            }
            written = url
        } catch (e: Exception) {
            Log.w(TAG, "host db not written: ${e.message}")
        }
    }
}
