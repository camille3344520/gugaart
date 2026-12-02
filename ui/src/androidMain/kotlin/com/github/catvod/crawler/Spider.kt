package com.github.catvod.crawler

import android.app.Activity
import android.content.Context
import com.gugaart.tvbox.spider.SpiderActivityHost

/*
 * TVBox jar 爬虫认的宿主基类（docs/tvbox-spider.md §4）。只在 :spider 进程里被载入的 jar 用到。
 *
 * 方法名 / 参数 / 返回类型照 FongMi TV 的 catvod 模块（GPL-3.0）里 `com.github.catvod.crawler.Spider` 的公开签名——
 * jar 是按那套签名编出来的，差一个字就 NoSuchMethodError；实现是我们自己写的，只保留签名。
 * 参数全写成可空：Kotlin 对非空参数会插空值检查，爬虫传 null 时不该在宿主里炸。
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

    /** 老写法：本地代理（`/proxy?do=…`）。 */
    @Throws(Exception::class)
    open fun proxyLocal(params: Map<String, String>?): Array<Any?>? = null

    /** 新写法（FongMi 2025 起）。 */
    @Throws(Exception::class)
    open fun proxy(params: Map<String, String>?): Array<Any?>? = proxyLocal(params)

    @Throws(Exception::class)
    open fun action(action: String?): String? = "{}"

    open fun destroy() {
    }

    /** 爬虫要弹对话框（网盘扫码）时要一个 Activity：:spider 进程里的透明 Activity（拉不起来 = null）。 */
    open fun getActivity(): Activity? = SpiderActivityHost.activity(wait = true)

    /** 本地代理的地址（`http://127.0.0.1:<端口>/proxy`）。 */
    open fun proxyUrl(): String = com.github.catvod.Proxy.getUrl(true)

    companion object {
        /** 爬虫建 OkHttpClient 时用的 DNS（我们不做 DoH：系统的）。 */
        @JvmStatic
        fun safeDns(): okhttp3.Dns = okhttp3.Dns.SYSTEM
    }
}
