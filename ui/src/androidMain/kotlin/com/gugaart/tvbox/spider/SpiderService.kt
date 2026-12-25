package com.gugaart.tvbox.spider

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.util.Log
import com.gugaart.tvbox.SpiderReply
import java.io.File
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit






class SpiderService : Service() {
    private lateinit var thread: HandlerThread
    private lateinit var messenger: Messenger
    private val clients = java.util.concurrent.CopyOnWriteArraySet<Messenger>()


    private val pool = ThreadPoolExecutor(0, 24, 60, TimeUnit.SECONDS, SynchronousQueue()) { r ->
        Thread(r, "gugaart-spider-call").apply { isDaemon = true }
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "spider process up pid=${Process.myPid()}")
        SpiderRuntime.init(application)
        SpiderActivityHost.onDialogChanged = { open -> broadcastDialog(open) }
        thread = HandlerThread("gugaart-spider-ipc").apply { start() }
        messenger = Messenger(Handler(thread.looper) { msg -> onMessage(msg); true })
    }

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        SpiderActivityHost.onDialogChanged = null
        SpiderRuntime.shutdown()
        thread.quitSafely()
        pool.shutdownNow()
        super.onDestroy()
    }

    private fun broadcastDialog(open: Boolean) {
        for (c in clients) {
            try {
                c.send(Message.obtain(null, SpiderIpc.MSG_DIALOG).apply {
                    data = Bundle().apply { putBoolean(SpiderIpc.KEY_OPEN, open) }
                })
            } catch (_: Exception) {
                clients.remove(c)
            }
        }
    }

    private fun onMessage(msg: Message) {
        val replyTo = msg.replyTo ?: return
        clients.add(replyTo)
        when (msg.what) {
            SpiderIpc.MSG_HELLO -> send(replyTo, SpiderIpc.MSG_HELLO, Bundle().apply {
                putInt(SpiderIpc.KEY_PID, Process.myPid())
                putBoolean(SpiderIpc.KEY_OPEN, SpiderActivityHost.isDialogOpen)
            })
            SpiderIpc.MSG_CALL -> {
                val id = msg.data.getLong(SpiderIpc.KEY_ID)
                val text = msg.data.getString(SpiderIpc.KEY_CALL).orEmpty()
                try {
                    pool.execute { reply(replyTo, id, SpiderRuntime.handle(text)) }
                } catch (_: RejectedExecutionException) {
                    reply(replyTo, id, SpiderReply.failure("爬虫进程忙", SpiderActivityHost.isDialogOpen))
                }
            }
        }
    }

    private fun reply(to: Messenger, id: Long, reply: SpiderReply) {
        val text = reply.encode()
        val b = Bundle().apply { putLong(SpiderIpc.KEY_ID, id) }
        if (text.length > SpiderIpc.INLINE_LIMIT) {
            val dir = SpiderIpc.spillDir(this)
            val f = File(dir, "r-${Process.myPid()}-$id.json")
            f.writeText(text)
            b.putString(SpiderIpc.KEY_FILE, f.absolutePath)
        } else {
            b.putString(SpiderIpc.KEY_REPLY, text)
        }
        send(to, SpiderIpc.MSG_REPLY, b)
    }

    private fun send(to: Messenger, what: Int, data: Bundle) {
        try {
            to.send(Message.obtain(null, what).apply { this.data = data })
        } catch (e: Exception) {
            Log.w(TAG, "reply lost: ${e.message}")
        }
    }

    private companion object {
        const val TAG = "GugaSpider"
    }
}

object SpiderIpc {
    const val MSG_CALL = 1
    const val MSG_REPLY = 2
    const val MSG_HELLO = 3
    const val MSG_DIALOG = 4
    const val KEY_ID = "id"
    const val KEY_CALL = "call"
    const val KEY_REPLY = "reply"
    const val KEY_FILE = "file"
    const val KEY_PID = "pid"
    const val KEY_OPEN = "open"


    const val INLINE_LIMIT = 200_000

    fun spillDir(context: android.content.Context): File = File(context.cacheDir, "spider-ipc").apply { mkdirs() }
}
