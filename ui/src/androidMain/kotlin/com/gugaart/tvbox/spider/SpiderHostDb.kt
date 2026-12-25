package com.gugaart.tvbox.spider

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log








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
