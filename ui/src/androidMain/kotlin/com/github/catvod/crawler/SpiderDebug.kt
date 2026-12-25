package com.github.catvod.crawler

import android.util.Log

/** 签名按 FongMi TV 的 catvod 模块（GPL-3.0）的公开签名写；实现是本项目自己的。 */
object SpiderDebug {
    private const val TAG = "GugaSpiderJar"
    private const val MAX = 4000

    @JvmStatic
    fun log(th: Throwable?) {
        if (th != null) Log.w(TAG, th.toString(), th)
    }

    @JvmStatic
    fun log(msg: String?) {
        if (!msg.isNullOrEmpty()) Log.d(TAG, trim(msg))
    }

    @JvmStatic
    fun log(tag: String?, msg: String?, vararg args: Any?) {
        if (msg.isNullOrEmpty()) return
        val text = if (args.isNotEmpty()) runCatching { String.format(msg, *args) }.getOrDefault(msg) else msg
        Log.d(tag ?: TAG, trim(text))
    }

    private fun trim(s: String) = if (s.length <= MAX) s else s.substring(0, MAX) + " [${s.length} chars]"
}
