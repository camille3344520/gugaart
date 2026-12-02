package com.gugaart.tvbox.spider

import android.app.Application
import android.util.Log
import com.github.catvod.crawler.Spider
import com.gugaart.tvbox.SpiderCall
import com.gugaart.tvbox.SpiderJarRef
import com.gugaart.tvbox.SpiderMethod
import com.gugaart.tvbox.SpiderReply
import com.gugaart.tvbox.SpiderSpec
import com.gugaart.tvbox.parseCatVodJson
import com.gugaart.tvbox.spiderClassName
import com.gugaart.tvbox.str
import dalvik.system.DexClassLoader
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/*
 * :spider 进程里的爬虫运行时（docs/tvbox-spider.md §3）。只在这个进程里存在：
 *  - 下载 spider 包（有 md5 就核对，按 md5 缓存在 files/tvbox-spider/）、只读后用 DexClassLoader 载入
 *    （父加载器 = 应用的类加载器：jar 里的 Guard 要的 com.github.catvod.crawler.Spider、okhttp 等从宿主拿）；
 *  - 先调 jar 的 `com.github.catvod.spider.Init.init(Context)`，再按 `csp_<Name>` 建 `com.github.catvod.spider.<Name>`，
 *    `init(context, ext)`；
 *  - 本地代理：[SpiderProxyServer]，转给 jar 的 `com.github.catvod.spider.Proxy.proxy(Map)`。
 * 这里**不**碰我们的设置 / 会话 / 安全存储：进程里没有 AppGraph，信封里也没有凭据。
 */
object SpiderRuntime {
    private const val TAG = "GugaSpider"
    private lateinit var app: Application
    private var proxy: SpiderProxyServer? = null

    private class LoadedJar(val key: String, val loader: DexClassLoader, val proxyMethod: Method?)

    private val jars = ConcurrentHashMap<String, LoadedJar>()
    private val jarLocks = ConcurrentHashMap<String, Any>()
    private val spiders = ConcurrentHashMap<String, Spider>()
    private val spiderLocks = ConcurrentHashMap<String, Any>()

    @Volatile
    private var recentJar: String? = null

    @Synchronized
    fun init(application: Application) {
        if (::app.isInitialized) return
        app = application
        SpiderActivityHost.install(application)
        // 载荷自己开的线程抛出没接住的异常：只记日志、只死那一个线程，不拖垮整个 :spider（主线程照旧交给系统）
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            if (t === android.os.Looper.getMainLooper().thread) previous?.uncaughtException(t, e)
            else Log.e(TAG, "uncaught in ${t.name} (thread dropped, process kept): $e", e)
        }
        val server = SpiderProxyServer { params -> proxyInvoke(params) }
        runCatching { server.start() }
            .onSuccess { port ->
                com.github.catvod.Proxy.set(port)
                proxy = server
                Log.i(TAG, "proxy listening on 127.0.0.1:$port")
            }
            .onFailure { Log.w(TAG, "proxy not started: ${it.message}") }
    }

    private fun proxyBase(): String? = proxy?.port?.takeIf { it > 0 }?.let { "http://127.0.0.1:$it/proxy" }

    /** 一次调用（在线程池里跑，可以阻塞）。 */
    fun handle(text: String): SpiderReply {
        val call = try {
            SpiderCall.decode(text)
        } catch (e: Exception) {
            return SpiderReply.failure("信封坏了：${e.message}")
        }
        val started = System.currentTimeMillis()
        return try {
            // 订阅地址按 FongMi 的约定放进宿主数据库（载荷自己去读），要在建 Spider / init 之前
            SpiderHostDb.ensureConfigUrl(app, call.spec.configUrl)
            val spider = spider(call.spec)
            // 详情 / 播放 / 动作：载荷常在这里要 Activity（扫码对话框、嗅探），先备好一个没暂停的（SpiderActivityHost.holding）
            val result = if (call.method in NEEDS_ACTIVITY) {
                SpiderActivityHost.holding(graceMs = { r -> graceDelayFor(call.method, r) }) { dispatch(spider, call) }
            } else {
                dispatch(spider, call)
            }
            Log.i(TAG, "${call.spec.siteKey} ${call.method} ok ${result?.length ?: 0} chars ${System.currentTimeMillis() - started} ms")
            // 排查用：adb shell setprop log.tag.GugaSpider DEBUG 才打结果的开头
            if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "${call.spec.siteKey} ${call.method} -> ${result?.take(600)}")
            SpiderReply.success(result, proxyBase(), SpiderActivityHost.isDialogOpen)
        } catch (t: Throwable) {
            val root = unwrap(t)
            Log.w(TAG, "${call.spec.siteKey} ${call.method} failed: ${root.javaClass.name}: ${root.message}", root)
            SpiderReply.failure(describe(root), SpiderActivityHost.isDialogOpen)
        }
    }

    private fun graceDelayFor(method: String, result: String?): Long = when (method) {
        SpiderMethod.ACTION -> SpiderActivityHost.EXTENDED_RELEASE_DELAY_MS
        SpiderMethod.PLAYER -> {
            val url = runCatching {
                result?.takeIf { it.isNotBlank() }?.let { parseCatVodJson(it).str("url") }
            }.getOrNull()
            if (url.isNullOrBlank()) SpiderActivityHost.EXTENDED_RELEASE_DELAY_MS else 600L
        }
        else -> SpiderActivityHost.DEFAULT_RELEASE_DELAY_MS
    }

    private fun dispatch(spider: Spider, call: SpiderCall): String? {
        val a = call.args
        return when (call.method) {
            SpiderMethod.LOAD -> ""
            SpiderMethod.HOME -> spider.homeContent(a.bool("filter", true))
            SpiderMethod.HOME_VIDEO -> spider.homeVideoContent()
            SpiderMethod.CATEGORY -> spider.categoryContent(
                a.string("tid"), a.string("pg") ?: "1", a.bool("filter", true),
                HashMap((a["extend"] as? JsonObject).orEmpty().mapValues { (it.value as? JsonPrimitive)?.contentOrNull.orEmpty() }),
            )
            SpiderMethod.DETAIL -> spider.detailContent(a.strings("ids"))
            SpiderMethod.SEARCH -> {
                val pg = a.string("pg") ?: "1"
                // 只重写了两个参数版本的老爬虫：第 1 页走两参（基类的两参再转三参，两种爬虫都接得住）
                if (pg == "1") spider.searchContent(a.string("key"), a.bool("quick", false))
                else spider.searchContent(a.string("key"), a.bool("quick", false), pg)
            }
            SpiderMethod.PLAYER -> spider.playerContent(a.string("flag"), a.string("id"), a.strings("vipFlags"))
            SpiderMethod.ACTION -> spider.action(a.string("action"))
            else -> throw IllegalArgumentException("不认识的方法：${call.method}")
        }
    }

    // ---- 载入 ----

    private fun spiderKey(spec: SpiderSpec) = "${spec.jar}|${spec.siteKey}|${spec.api}|${spec.ext.orEmpty()}"

    private fun spider(spec: SpiderSpec): Spider {
        val key = spiderKey(spec)
        spiders[key]?.let { return it }
        synchronized(spiderLocks.computeIfAbsent(key) { Any() }) {
            spiders[key]?.let { return it }
            val className = spiderClassName(spec.api) ?: throw IllegalArgumentException("api 不是 csp_ 爬虫：${spec.api}")
            val jar = jar(spec.jar)
            recentJar = jar.key
            val clz = try {
                jar.loader.loadClass(className)
            } catch (e: ClassNotFoundException) {
                throw IllegalStateException("spider 包里没有 ${spec.api}", e)
            }
            val instance = clz.getDeclaredConstructor().newInstance() as? Spider
                ?: throw IllegalStateException("${spec.api} 不是 Spider（宿主基类对不上）")
            instance.siteKey = spec.siteKey
            instance.init(app, spec.ext ?: "")
            spiders[key] = instance
            return instance
        }
    }

    private fun jar(raw: String): LoadedJar {
        val ref = SpiderJarRef.parse(raw)
        val key = SpiderJarFiles.cacheName(ref)
        jars[key]?.let { return it }
        synchronized(jarLocks.computeIfAbsent(key) { Any() }) {
            jars[key]?.let { return it }
            val file = fetchJar(ref)
            val optDir = File(app.codeCacheDir, "tvbox-spider").apply { mkdirs() }
            val loader = DexClassLoader(file.absolutePath, optDir.absolutePath, null, app.classLoader)
            // jar 自己的初始化（Guard 在这里解出真载荷、载入本地库）
            try {
                val init = loader.loadClass("com.github.catvod.spider.Init")
                init.getMethod("init", android.content.Context::class.java).invoke(null, app)
            } catch (_: ClassNotFoundException) {
            }
            val proxyMethod = runCatching {
                loader.loadClass("com.github.catvod.spider.Proxy").getMethod("proxy", Map::class.java)
            }.getOrNull()
            Log.i(TAG, "jar loaded ${file.name} (${file.length()} bytes) proxy=${proxyMethod != null}")
            return LoadedJar(key, loader, proxyMethod).also { jars[key] = it }
        }
    }

    private fun fetchJar(ref: SpiderJarRef): File {
        val dir = File(app.filesDir, "tvbox-spider").apply { mkdirs() }
        val file = File(dir, SpiderJarFiles.cacheName(ref))
        // 有 md5：文件名就是下载时核对过的 md5（存的是取出来的 jar，图片壳去掉了），直接用；没有 md5：每个进程重新下一次
        if (ref.md5 != null && file.isFile && file.length() > 0) return file
        val raw = try {
            when {
                ref.url.startsWith("http://", true) || ref.url.startsWith("https://", true) -> download(ref.url)
                ref.url.startsWith("file://", true) -> File(ref.url.removePrefix("file://")).readBytes()
                else -> throw IllegalArgumentException("spider 地址不认识：${ref.url.take(40)}")
            }
        } catch (e: Exception) {
            // 下不下来（电视直连 GitHub 常超时，12-02）：上次下好的还在就先用它
            if (file.isFile && file.length() > 0) {
                Log.w(TAG, "spider 包下不下来，用上次的：${e.message}")
                return file
            }
            throw e
        }
        if (!SpiderJarFiles.md5Matches(raw, ref.md5)) {
            throw IllegalStateException("spider 包的 md5 对不上（要 ${ref.md5}，下到 ${SpiderJarFiles.md5Hex(raw)}）")
        }
        if (ref.md5 == null) Log.w(TAG, "spider 包没有 md5，不核对")
        val jarBytes = SpiderJarFiles.extractJar(raw) ?: throw IllegalStateException("下到的不是 jar（${raw.size} 字节）")
        // Android 14 起 DexClassLoader 拒绝可写的文件：写临时文件 → 只读 → 改名
        if (file.exists()) {
            file.setWritable(true)
            file.delete()
        }
        val tmp = File(dir, file.name + ".tmp")
        tmp.writeBytes(jarBytes)
        tmp.setReadOnly()
        if (!tmp.renameTo(file)) throw IllegalStateException("写不进缓存：${file.name}")
        return file
    }

    private fun download(url: String): ByteArray {
        var current = url
        repeat(6) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "okhttp/3.15")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("跳转没有 Location")
                    current = URL(URL(current), loc).toString()
                    return@repeat
                }
                if (code !in 200..299) throw IllegalStateException("下载 spider 包 HTTP $code")
                return conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_JAR_BYTES) throw IllegalStateException("spider 包太大（> ${MAX_JAR_BYTES / 1024 / 1024} MB）")
                    }
                    out.toByteArray()
                }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("跳转太多次")
    }

    private const val MAX_JAR_BYTES = 32 * 1024 * 1024
    private val NEEDS_ACTIVITY = setOf(SpiderMethod.DETAIL, SpiderMethod.PLAYER, SpiderMethod.ACTION)

    // ---- 本地代理 ----

    private fun proxyInvoke(params: Map<String, String>): Array<Any?>? {
        val ordered = jars.values.sortedBy { if (it.key == recentJar) 0 else 1 }
        for (j in ordered) {
            val m = j.proxyMethod ?: continue
            val r = try {
                m.invoke(null, params) as? Array<*>
            } catch (t: Throwable) {
                Log.w(TAG, "proxy ${j.key} failed: ${unwrap(t)}")
                null
            }
            if (r != null) {
                @Suppress("UNCHECKED_CAST")
                return r as Array<Any?>
            }
        }
        return null
    }

    // ---- 小工具 ----

    private fun unwrap(t: Throwable): Throwable {
        var e = t
        while ((e is InvocationTargetException || e is ExceptionInInitializerError) && e.cause != null) e = e.cause!!
        return e
    }

    private fun describe(t: Throwable): String {
        val name = t.javaClass.simpleName
        val msg = t.message?.take(300)
        return if (msg.isNullOrBlank()) name else "$name: $msg"
    }

    private fun JsonObject.string(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.bool(k: String, d: Boolean): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull ?: d
    private fun JsonObject.strings(k: String): List<String> =
        (this[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

    /** 开关关掉 / 进程要退：放掉 Spider。 */
    fun shutdown() {
        for (s in spiders.values) runCatching { s.destroy() }
        spiders.clear()
        SpiderActivityHost.finishAll()
        proxy?.stop()
    }
}
