package com.gugugaga.app.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import java.io.File








class AndroidUpdateHost(
    context: Context,
    private val tv: Boolean,
    private val logTag: String = "GuguApp",
) : UpdateHost {




    private val context: Context = context.applicationContext ?: context
    override val assetKey: String = if (tv) "android-tv" else "android-mobile"
    override val rangeSource: RangeSource = HttpRangeSource()


    private var installListener: ((InstallOutcome) -> Unit)? = null

    override fun setInstallListener(listener: ((InstallOutcome) -> Unit)?) {
        installListener = listener
    }

    override suspend fun createTarget(asset: ReleaseAsset): DownloadTarget? {
        val dir = File(context.cacheDir, "update")
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val name = asset.path.substringAfterLast('/').takeIf { it.isNotEmpty() } ?: "update.apk"

        dir.listFiles()?.forEach { f -> if (f.name != name) f.delete() }
        return FileDownloadTarget(File(dir, name))
    }


    override suspend fun discardDownloaded() {
        File(context.cacheDir, "update").listFiles()?.forEach { it.delete() }
    }

    override fun canInstall(): Boolean = try {
        context.packageManager.canRequestPackageInstalls()
    } catch (_: Exception) {
        false
    }





    override fun requestInstallPermission(): Boolean = try {
        val pkg = Uri.parse("package:${context.packageName}")
        val candidates = listOf(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg),
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
            Intent(Settings.ACTION_SECURITY_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg),
        )
        var opened = false
        for (intent in candidates) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                opened = true
                Log.i(logTag, "[update] install-permission screen: ${intent.action}")
                break
            } catch (e: Exception) {
                Log.w(logTag, "[update] cannot open ${intent.action}: ${e.message}")
            }
        }
        if (!opened) Log.w(logTag, "[update] no install-permission screen on this device")
        opened
    } catch (e: Exception) {
        Log.w(logTag, "[update] requestInstallPermission failed: ${e.message}")
        false
    }

    override suspend fun install(asset: ReleaseAsset, target: DownloadTarget): InstallOutcome {
        val file = (target as? FileDownloadTarget)?.file
        if (file == null || !file.isFile || file.length() <= 0) return InstallOutcome.Failed("下载的文件不见了，请重试")
        return try {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(context.packageName)
            val sessionId = installer.createSession(params)
            val action = "${context.packageName}.UPDATE_STATUS.$sessionId"
            registerStatusReceiver(sessionId, action)
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val intent = Intent(action).setPackage(context.packageName)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                session.commit(PendingIntent.getBroadcast(context, sessionId, intent, flags).intentSender)
            }
            InstallOutcome.Started
        } catch (e: SecurityException) {
            InstallOutcome.NeedsPermission
        } catch (e: Exception) {
            Log.w(logTag, "[update] install session failed: ${e.message}")
            InstallOutcome.Failed("安装失败：" + (e.message ?: "系统拒绝了安装会话"))
        }
    }











    private fun registerStatusReceiver(sessionId: Int, action: String) {
        val filter = IntentFilter(action)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                val status = intent?.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE) ?: PackageInstaller.STATUS_FAILURE
                val why = intent?.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                when (val step = installStatusStep(status, why)) {
                    InstallStep.KeepWaiting ->

                        Log.i(logTag, "[update] install status $status: nothing to do, still listening")
                    InstallStep.ShowConfirmation -> {
                        @Suppress("DEPRECATION")
                        val confirm = intent?.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                        if (confirm != null) try {
                            context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            Log.i(logTag, "[update] install confirmation shown")
                        } catch (e: Exception) {
                            Log.w(logTag, "[update] cannot show the install confirmation: ${e.message}")
                        }

                    }
                    is InstallStep.Done -> {

                        try {
                            context.unregisterReceiver(this)
                        } catch (_: Exception) {

                        }
                        val outcome = step.outcome
                        if (outcome == null) {
                            Log.i(logTag, "[update] package installed")
                        } else {
                            Log.w(logTag, "[update] install failed ($status): $why")

                            if (outcome is InstallOutcome.Failed) Toast.makeText(context, outcome.message, Toast.LENGTH_LONG).show()
                            installListener?.invoke(outcome)
                        }
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(receiver, filter)
        Log.i(logTag, "[update] session $sessionId committed")
    }
}