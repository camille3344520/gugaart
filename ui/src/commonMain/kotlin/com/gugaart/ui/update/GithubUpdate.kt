package com.gugaart.ui.update

import com.gugugaga.app.update.DownloadTarget
import com.gugugaga.app.update.InstallOutcome
import com.gugugaga.app.update.RangeSource
import com.gugugaga.app.update.ReleaseAsset
import com.gugugaga.app.update.UpdateConfig
import com.gugugaga.app.update.UpdateHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock











object GithubUpdate {
    const val REPO = "camille3344520/gugaart"


    const val BASE = "https://raw.githubusercontent.com/$REPO/main/update"


    const val PUBLIC_KEY = "AF7oGsfylss5L+8wo5Hccd9jrMclhzLt9+K9TnYQv4c="

    private const val FILES = "$BASE/v1/files/"


    fun rewrite(url: String): String =
        if (url.startsWith(FILES)) "https://github.com/$REPO/releases/download/" + url.removePrefix(FILES).trimStart('/') else url


    fun androidAssetKey(tv: Boolean, tvbox: Boolean): String = when {
        tv && tvbox -> "android-tv-tvbox"
        tv -> "android-tv"
        tvbox -> "android-mobile-tvbox"
        else -> "android-mobile"
    }


    fun config(versionName: String, versionCode: Int, assetKey: String): UpdateConfig = UpdateConfig(
        baseUrl = BASE,
        publicKeyB64 = PUBLIC_KEY,
        channel = "stable",
        assetKey = assetKey,
        versionName = versionName,
        versionCode = versionCode,
    )







    fun wrap(host: UpdateHost, assetKey: String = host.assetKey): UpdateHost = object : UpdateHost by host {
        override val assetKey: String = assetKey

        private val lines = DownloadLines()


        override val rangeSource: RangeSource = RangeSource { url, from, to ->
            lines.get(rewrite(url), from, to) { u -> host.rangeSource.get(u, from, to) }
        }

        override suspend fun createTarget(asset: ReleaseAsset): DownloadTarget? = OneDownload.take(host, asset)

        override fun setInstallListener(listener: ((InstallOutcome) -> Unit)?) {
            UpdateStall.listen(listener)
            host.setInstallListener(listener?.let { l -> { outcome: InstallOutcome -> UpdateStall.answered(); l(outcome) } })
        }

        override suspend fun install(asset: ReleaseAsset, target: DownloadTarget): InstallOutcome {
            UpdateStall.answered()
            val r = host.install(asset, OneDownload.plain(target))
            if (r is InstallOutcome.Started) UpdateStall.handedOver(com.gugaart.ui.screens.update.UpdateNudge.nowMs())
            return r
        }
    }
}







internal object OneDownload {
    private val lock = Mutex()
    private var turn = 0

    suspend fun take(host: UpdateHost, asset: ReleaseAsset): DownloadTarget? = lock.withLock {
        host.createTarget(asset)?.let { Mine(it, ++turn) }
    }


    fun plain(target: DownloadTarget): DownloadTarget = (target as? Mine)?.inner ?: target

    private class Mine(val inner: DownloadTarget, private val at: Int) : DownloadTarget by inner {
        override suspend fun append(bytes: ByteArray) = write { inner.append(bytes) }

        override suspend fun truncate(size: Long) = write { inner.truncate(size) }

        private suspend fun write(block: suspend () -> Unit) = lock.withLock {
            if (at != turn) throw CancellationException("another download writes this file now")
            block()
        }
    }
}
