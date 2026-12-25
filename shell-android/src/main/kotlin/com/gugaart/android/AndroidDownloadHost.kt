package com.gugaart.android

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import com.gugaart.ui.download.DownloadHost
import com.gugaart.ui.download.DownloadStorage
import com.gugaart.ui.download.FileDownloadStorage
import com.gugaart.ui.download.NetState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.lang.ref.WeakReference









class AndroidDownloadHost(context: Context) : DownloadHost {
    private val app = context.applicationContext


    var activity: WeakReference<Activity>? = null

    override val storage: DownloadStorage = FileDownloadStorage(File(app.filesDir, "downloads"))

    private val cm = app.getSystemService(ConnectivityManager::class.java)
    private val net = MutableStateFlow(read(cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }))
    override val network: StateFlow<NetState> = net

    init {
        runCatching {
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    net.value = read(caps)
                }

                override fun onLost(network: Network) {
                    net.value = NetState(online = false, unmetered = false)
                }

                override fun onUnavailable() {
                    net.value = NetState(online = false, unmetered = false)
                }
            })
        }
    }

    private fun read(caps: NetworkCapabilities?): NetState = if (caps == null) {
        NetState(online = false, unmetered = false)
    } else {
        NetState(
            online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
        )
    }

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val stop = Runnable { runCatching { app.stopService(Intent(app, DownloadService::class.java)) } }

    override fun keepAlive(on: Boolean) {
        main.removeCallbacks(stop)
        if (on) {

            runCatching { app.startForegroundService(Intent(app, DownloadService::class.java)) }
        } else {

            main.postDelayed(stop, STOP_DELAY_MS)
        }
    }

    override fun onUserStart() {
        if (Build.VERSION.SDK_INT < 33) return
        val a = activity?.get() ?: return
        if (a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        runCatching { a.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS) }
    }

    private companion object {
        const val REQUEST_NOTIFICATIONS = 0x6d6c
        const val STOP_DELAY_MS = 3_000L
    }
}
