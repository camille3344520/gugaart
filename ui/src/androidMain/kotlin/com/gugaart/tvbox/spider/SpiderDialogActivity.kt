package com.gugaart.tvbox.spider

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.view.inspector.WindowInspector
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger













object SpiderActivityHost {
    private const val TAG = "GugaSpider"
    const val DEFAULT_RELEASE_DELAY_MS = 1_500L
    const val EXTENDED_RELEASE_DELAY_MS = 5_000L

    @Volatile
    private var current: WeakReference<Activity>? = null

    @Volatile
    private var resumed: WeakReference<Activity>? = null

    @Volatile
    private var latch: CountDownLatch? = null
    private var app: Application? = null
    private val holders = AtomicInteger()
    private val main by lazy { Handler(Looper.getMainLooper()) }

    @Volatile
    private var releaseAfterUptimeMs: Long = 0L

    @Volatile
    var isDialogOpen: Boolean = false
        private set

    @Volatile
    var onDialogChanged: ((Boolean) -> Unit)? = null


    val held: Boolean get() = holders.get() > 0

    val releaseAfterMs: Long get() = releaseAfterUptimeMs

    fun install(application: Application) {
        if (app != null) return
        app = application
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) {
                current = WeakReference(a)
            }

            override fun onActivityResumed(a: Activity) {
                current = WeakReference(a)
                resumed = WeakReference(a)
                latch?.countDown()
            }

            override fun onActivityPaused(a: Activity) {
                if (resumed?.get() === a) resumed = null
            }

            override fun onActivityDestroyed(a: Activity) {
                if (current?.get() === a) current = null
                if (resumed?.get() === a) resumed = null
                if (alive(current) == null) setDialogOpen(false)
            }

            override fun onActivityStarted(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        })
    }

    private fun alive(ref: WeakReference<Activity>?): Activity? = ref?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    internal fun setDialogOpen(open: Boolean) {
        if (isDialogOpen == open) return
        isDialogOpen = open
        Log.i(TAG, "spider dialog state -> open=$open")
        onDialogChanged?.invoke(open)
    }

    internal fun refreshDialogState(activity: Activity?): Boolean {
        val open = hasDialogWindow(activity)
        setDialogOpen(open)
        return open
    }


    internal fun hasDialogWindow(activity: Activity?): Boolean {
        val selfDecor = activity?.window?.decorView
        val views = globalWindowViews() ?: return activity?.let { !it.isFinishing && !it.isDestroyed && !it.hasWindowFocus() } ?: false
        return views.any { v ->
            v !== selfDecor &&
                v.visibility == View.VISIBLE &&
                (v.parent != null || v.isAttachedToWindow) &&
                (v.layoutParams as? WindowManager.LayoutParams)?.type != WindowManager.LayoutParams.TYPE_TOAST
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun globalWindowViews(): List<View>? = runCatching {
        if (Build.VERSION.SDK_INT >= 29) {
            WindowInspector.getGlobalWindowViews()
        } else {
            val wmg = Class.forName("android.view.WindowManagerGlobal")
            val instance = wmg.getMethod("getInstance").invoke(null) ?: return null
            val f = wmg.getDeclaredField("mViews").apply { isAccessible = true }
            (f.get(instance) as? List<View>)?.toList()
        }
    }.getOrNull()


    fun activity(wait: Boolean): Activity? {
        alive(current)?.let { return it }
        if (!wait) return null
        return launchAndWait()
    }


    private fun launchAndWait(): Activity? {
        val a = app ?: return null
        if (Looper.myLooper() == Looper.getMainLooper()) return null
        val l = CountDownLatch(1).also { latch = it }
        val started = runCatching {
            a.startActivity(Intent(a, SpiderDialogActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (started) l.await(3, TimeUnit.SECONDS)
        latch = null
        return alive(resumed) ?: alive(current)
    }


    fun <T> holding(
        graceMs: (T?) -> Long = { DEFAULT_RELEASE_DELAY_MS },
        block: () -> T,
    ): T {
        holders.incrementAndGet()
        main.removeCallbacks(releaser)
        var result: T? = null
        var threw = false
        try {
            if (alive(resumed) == null) launchAndWait()
            return block().also { result = it }
        } catch (t: Throwable) {
            threw = true
            throw t
        } finally {
            val delay = if (threw) EXTENDED_RELEASE_DELAY_MS else graceMs(result).coerceAtLeast(300L)
            if (holders.decrementAndGet() == 0) {
                releaseAfterUptimeMs = SystemClock.uptimeMillis() + delay
                main.removeCallbacks(releaser)
                main.postDelayed(releaser, delay)
            }
        }
    }

    private val releaser = Runnable { if (!held) (alive(current) as? SpiderDialogActivity)?.releaseIfIdle() }

    fun finishAll() {
        setDialogOpen(false)
        current?.get()?.let { act -> main.post { act.finish() } }
    }
}

class SpiderDialogActivity : Activity() {
    private var sawDialog = false
    private val handler = Handler(Looper.getMainLooper())

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            val dlg = SpiderActivityHost.refreshDialogState(this@SpiderDialogActivity)
            if (dlg) {
                sawDialog = true
            } else if (sawDialog && !SpiderActivityHost.held && SystemClock.uptimeMillis() >= SpiderActivityHost.releaseAfterMs) {


                sawDialog = false
                handler.removeCallbacks(closeCheck)
                handler.postDelayed(closeCheck, DIALOG_SWAP_GRACE_MS)
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    private val closeCheck = Runnable {
        if (isFinishing || isDestroyed) return@Runnable
        val dlg = SpiderActivityHost.refreshDialogState(this)
        if (!SpiderActivityHost.held && !dlg && SystemClock.uptimeMillis() >= SpiderActivityHost.releaseAfterMs) {
            Log.i(TAG, "finishing SpiderDialogActivity after dialog closed")
            finish()
        }
    }

    private val idleCheck = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            val dlg = SpiderActivityHost.refreshDialogState(this@SpiderDialogActivity)
            if (SpiderActivityHost.held || dlg || SystemClock.uptimeMillis() < SpiderActivityHost.releaseAfterMs) {
                handler.postDelayed(this, IDLE_MS)
            } else {
                Log.i(TAG, "idleCheck finishing SpiderDialogActivity (no dialog, not held)")
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(TAG, "SpiderDialogActivity created")
        handler.postDelayed(pollRunnable, POLL_MS)
        handler.postDelayed(idleCheck, IDLE_MS)
    }


    fun releaseIfIdle() {
        val dlg = SpiderActivityHost.refreshDialogState(this)
        if (!SpiderActivityHost.held && !dlg && SystemClock.uptimeMillis() >= SpiderActivityHost.releaseAfterMs) {
            Log.i(TAG, "releaseIfIdle finishing SpiderDialogActivity")
            finish()
        } else {
            Log.i(TAG, "releaseIfIdle kept alive (held=${SpiderActivityHost.held}, dlg=$dlg)")
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        val dlg = SpiderActivityHost.refreshDialogState(this)
        if (dlg) sawDialog = true
        if (hasFocus && sawDialog && !dlg && !SpiderActivityHost.held) {
            handler.removeCallbacks(closeCheck)
            handler.postDelayed(closeCheck, DIALOG_SWAP_GRACE_MS)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        SpiderActivityHost.setDialogOpen(false)
        Log.i(TAG, "SpiderDialogActivity destroyed")
        super.onDestroy()
    }

    private companion object {
        const val TAG = "GugaSpider"
        const val POLL_MS = 250L
        const val DIALOG_SWAP_GRACE_MS = 450L
        const val IDLE_MS = 10_000L
    }
}
