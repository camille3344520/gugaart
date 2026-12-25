package com.github.catvod.crawler

import android.app.Activity
import android.content.Context
import com.gugaart.tvbox.spider.SpiderActivityHost

/*
 * 方法名、参数和返回类型按 FongMi TV 的 catvod 模块（GPL-3.0，https://github.com/FongMi/TV）的公开签名写；实现是本项目自己的。
 */




abstract class Spider {
    @JvmField
    var siteKey: String? = null

    @Throws(Exception::class)
    open fun init(context: Context?) {
    }

    @Throws(Exception::class)
    open fun init(context: Context?, extend: String?) {
        init(context)
    }

    @Throws(Exception::class)
    open fun homeContent(filter: Boolean): String? = "{\"class\":[]}"

    @Throws(Exception::class)
    open fun homeVideoContent(): String? = "{\"list\":[]}"

    @Throws(Exception::class)
    open fun categoryContent(tid: String?, pg: String?, filter: Boolean, extend: HashMap<String, String>?): String? = "{\"list\":[]}"

    @Throws(Exception::class)
    open fun detailContent(ids: List<String>?): String? = "{\"list\":[]}"

    @Throws(Exception::class)
    open fun searchContent(key: String?, quick: Boolean): String? = searchContent(key, quick, "1")

    @Throws(Exception::class)
    open fun searchContent(key: String?, quick: Boolean, pg: String?): String? = "{\"list\":[]}"

    @Throws(Exception::class)
    open fun playerContent(flag: String?, id: String?, vipFlags: List<String>?): String? = "{}"

    @Throws(Exception::class)
    open fun liveContent(url: String?): String? = ""

    @Throws(Exception::class)
    open fun manualVideoCheck(): Boolean = false

    @Throws(Exception::class)
    open fun isVideoFormat(url: String?): Boolean = false


    @Throws(Exception::class)
    open fun proxyLocal(params: Map<String, String>?): Array<Any?>? = null


    @Throws(Exception::class)
    open fun proxy(params: Map<String, String>?): Array<Any?>? = proxyLocal(params)

    @Throws(Exception::class)
    open fun action(action: String?): String? = "{}"

    open fun destroy() {
    }


    open fun getActivity(): Activity? = SpiderActivityHost.activity(wait = true)


    open fun proxyUrl(): String = com.github.catvod.Proxy.getUrl(true)

    companion object {

        @JvmStatic
        fun safeDns(): okhttp3.Dns = okhttp3.Dns.SYSTEM
    }
}
