package com.gugaart.tvbox.spider

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.util.Log
import com.gugaart.tvbox.SpiderCall
import com.gugaart.tvbox.SpiderMethod
import com.gugaart.tvbox.SpiderReply
import com.gugaart.tvbox.SpiderTimeoutGuard
import com.gugaart.tvbox.TvBoxSpiderException
import com.gugaart.tvbox.TvBoxSpiders
import com.gugaart.tvbox.TvBoxSpiderTransport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import com.gugaart.tvbox.awaitSpiderDialogReply
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/*
 * 主进程这边的爬虫客户端（docs/tvbox-spider.md §2）：绑定 :spider 进程里的 [SpiderService]，用 Messenger 发信封。
 *  - 每次调用有超时（调用方给，默认 15 秒）；超时 = 这一次失败。连着超时 [KILL_AFTER_TIMEOUTS] 次（爬虫卡死了）就结束 :spider；
 *  - :spider 崩了 / 被结束 = 正在等的调用全部失败，并且**解绑**：下一次调用重新 bindService（从前台发起，系统立刻重新拉起进程）。
 *    不靠系统自己的重启——崩过两次的进程系统会按「坏进程」处理、退避很久才重启（实测模拟器上 45 秒内都起不来）；
 *  - 每次绑定一个新的 ServiceConnection：旧绑定迟到的断开回调不会把新绑定解掉；
 *  - 主进程里只有信封和字符串，一个 jar 的类都不载入。
 */
class SpiderClient(context: Context) : TvBoxSpiderTransport {
    private val app = context.applicationContext
    private val thread = HandlerThread("gugaart-spider-client").apply { start() }
    private val incoming = Messenger(Handler(thread.looper) { msg -> onMessage(msg); true })
    private val pending = ConcurrentHashMap<Long, CompletableDeferred<SpiderReply>>()
    private val ids = AtomicLong()
    private val timeoutGuard = SpiderTimeoutGuard(KILL_AFTER_TIMEOUTS)
    private val timeoutLock = Any()
    private val lock = Any()
    private var service: Messenger? = null
    /** 当前的绑定（null = 没绑）。 */
    private var connection: Conn? = null
    private var waiters = ArrayList<CompletableDeferred<Messenger>>()

    @Volatile
    private var spiderPid = 0

    @Volatile
    var onDialogChanged: ((Boolean) -> Unit)? = null

    private fun setDialogOpen(open: Boolean) {
        onDialogChanged?.invoke(open)
    }

    private inner class Conn : ServiceConnection {
        private fun current() = synchronized(lock) { connection === this }

        override fun onServiceConnected(name: ComponentName?, binder: IBinder) {
            if (!current()) return
            val m = Messenger(binder)
            runCatching { binder.linkToDeath({ died("爬虫进程退出了") }, 0) }
            runCatching { m.send(Message.obtain(null, SpiderIpc.MSG_HELLO).apply { replyTo = incoming }) }
            val ws = synchronized(lock) {
                service = m
                waiters.also { waiters = ArrayList() }
            }
            ws.forEach { it.complete(m) }
            Log.i(TAG, "connected to :spider")
        }

        override fun onServiceDisconnected(name: ComponentName?) = died("爬虫进程断开了")

        override fun onBindingDied(name: ComponentName?) = died("爬虫进程的绑定失效了")

        override fun onNullBinding(name: ComponentName?) = died("爬虫进程拒绝绑定")

        /** 这个绑定的进程没了：在等的调用失败；解绑（只解自己），有人在等连接就马上重新绑定。 */
        private fun died(why: String) {
            val rebind = synchronized(lock) {
                if (connection !== this) return
                connection = null
                service = null
                runCatching { app.unbindService(this) }
                waiters.isNotEmpty()
            }
            onDied(why)
            if (rebind) runCatching { synchronized(lock) { if (connection == null) bindLocked() } }
        }
    }

    override suspend fun call(call: SpiderCall, timeoutMs: Long): SpiderReply {
        return if (call.method == SpiderMethod.SEARCH) {
            TvBoxSpiders.searchGate.withPermit { callOnce(call, timeoutMs) }
        } else {
            callOnce(call, timeoutMs)
        }
    }

    private suspend fun callOnce(call: SpiderCall, timeoutMs: Long): SpiderReply {
        val id = ids.incrementAndGet()
        val reply = CompletableDeferred<SpiderReply>()
        pending[id] = reply
        try {
            return withTimeout(timeoutMs) {
                val m = connect()
                val msg = Message.obtain(null, SpiderIpc.MSG_CALL).apply {
                    replyTo = incoming
                    data = Bundle().apply {
                        putLong(SpiderIpc.KEY_ID, id)
                        putString(SpiderIpc.KEY_CALL, call.encode())
                    }
                }
                try {
                    m.send(msg)
                } catch (e: Exception) {
                    onDied("发不过去：${e.message}")
                    throw TvBoxSpiderException("爬虫进程已退出", e)
                }
                reply.await().also { synchronized(timeoutLock) { timeoutGuard.onSuccess() } }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            // 饭太硬扫码期间 player 会一直等到用户关窗。保留原来的请求，不能在后台又换一条。
            if ((call.method == SpiderMethod.PLAYER || call.method == SpiderMethod.ACTION) && TvBoxSpiders.isDialogOpen) {
                val result = awaitSpiderDialogReply(reply) { TvBoxSpiders.isDialogOpen }
                if (result != null) {
                    synchronized(timeoutLock) { timeoutGuard.onSuccess() }
                    return result
                }
                throw TvBoxSpiderException("扫码等待超时")
            }
            val shouldKill = synchronized(timeoutLock) { timeoutGuard.onTimeout(call.method) }
            if (shouldKill) {
                Log.w(TAG, "$KILL_AFTER_TIMEOUTS non-search timeouts without recent success: killing :spider")
                killAndFail("爬虫进程超时已重置")
            }
            throw TvBoxSpiderException("爬虫 ${timeoutMs / 1000} 秒没有回答（${call.spec.siteKey} ${call.method}）")
        } finally {
            pending.remove(id)
        }
    }
    private suspend fun connect(): Messenger {
        val wait = synchronized(lock) {
            service?.let { return it }
            if (connection == null) bindLocked()
            CompletableDeferred<Messenger>().also { waiters.add(it) }
        }
        return wait.await()
    }

    /** 持着 [lock] 调。 */
    private fun bindLocked() {
        val c = Conn()
        connection = c
        val ok = runCatching { app.bindService(Intent(app, SpiderService::class.java), c, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
        if (!ok) {
            connection = null
            runCatching { app.unbindService(c) }
            throw TvBoxSpiderException("拉不起爬虫进程（bindService 失败）")
        }
    }

    private fun onMessage(msg: Message) {
        when (msg.what) {
            SpiderIpc.MSG_HELLO -> {
                spiderPid = msg.data.getInt(SpiderIpc.KEY_PID)
                setDialogOpen(msg.data.getBoolean(SpiderIpc.KEY_OPEN, false))
            }
            SpiderIpc.MSG_DIALOG -> setDialogOpen(msg.data.getBoolean(SpiderIpc.KEY_OPEN, false))
            SpiderIpc.MSG_REPLY -> {
                val data = msg.data
                val id = data.getLong(SpiderIpc.KEY_ID)
                val text = data.getString(SpiderIpc.KEY_REPLY) ?: data.getString(SpiderIpc.KEY_FILE)?.let { readSpill(it) }
                val reply = text?.let { runCatching { SpiderReply.decode(it) }.getOrNull() } ?: SpiderReply.failure("爬虫的回答读不出来")
                if (reply.dialogOpen) setDialogOpen(true)
                pending[id]?.complete(reply)
            }
        }
    }
    /** 大回答的文件：只认我们缓存目录下 spider-ipc 里的，读完就删。 */
    private fun readSpill(path: String): String? {
        val dir = SpiderIpc.spillDir(app).canonicalFile
        val f = File(path).canonicalFile
        if (f.parentFile != dir) return null
        return runCatching { f.readText() }.getOrNull().also { f.delete() }
    }

    private fun onDied(why: String) {
        val ws = synchronized(lock) {
            service = null
            waiters.also { waiters = ArrayList() }
        }
        spiderPid = 0
        setDialogOpen(false)
        val err = TvBoxSpiderException(why)
        ws.forEach { it.completeExceptionally(err) }
        val failed = pending.values.toList()
        if (failed.isNotEmpty()) Log.w(TAG, "$why: failing ${failed.size} call(s)")
        failed.forEach { it.completeExceptionally(err) }
    }

    /** 结束 :spider（同一个应用的进程，结束得了）。 */
    private fun killProcessOnly() {
        val pid = spiderPid
        if (pid > 0 && pid != Process.myPid()) Process.killProcess(pid)
        synchronized(timeoutLock) { timeoutGuard.reset() }
    }

    private fun killAndFail(why: String) {
        val c = synchronized(lock) {
            val old = connection
            connection = null
            service = null
            old
        }
        if (c != null) runCatching { app.unbindService(c) }
        killProcessOnly()
        onDied(why)
    }

    /** 设置里关掉：解绑 + 结束进程。 */
    fun stop() {
        setDialogOpen(false)
        val c = synchronized(lock) {
            val old = connection
            connection = null
            service = null
            old
        }
        if (c != null) runCatching { app.unbindService(c) }
        killProcessOnly()
        onDied("爬虫已关闭")
    }

    private companion object {
        const val TAG = "GugaSpider"
        const val KILL_AFTER_TIMEOUTS = 2
    }
}
