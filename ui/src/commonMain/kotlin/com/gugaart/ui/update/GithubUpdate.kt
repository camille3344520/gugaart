package com.gugaart.ui.update

import com.gugugaga.app.update.DownloadTarget
import com.gugugaga.app.update.InstallOutcome
import com.gugugaga.app.update.RangeSource
import com.gugugaga.app.update.ReleaseAsset
import com.gugugaga.app.update.UpdateConfig
import com.gugugaga.app.update.UpdateHost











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




    fun wrap(host: UpdateHost): UpdateHost = object : UpdateHost by host {

        override val rangeSource: RangeSource = RangeSource { url, from, to ->
            val primary = rewrite(url)
            UpdateMirrors.firstOk(listOf(primary) + UpdateMirrors.alternates(primary), UpdateMirrors.DOWNLOAD_ATTEMPT_MS, { it.ok }) { u ->
                host.rangeSource.get(u, from, to)
            }
        }

        override fun setInstallListener(listener: ((InstallOutcome) -> Unit)?) {
            UpdateStall.listen(listener)
            host.setInstallListener(listener?.let { l -> { outcome: InstallOutcome -> UpdateStall.answered(); l(outcome) } })
        }

        override suspend fun install(asset: ReleaseAsset, target: DownloadTarget): InstallOutcome {
            UpdateStall.answered()
            val r = host.install(asset, target)
            if (r is InstallOutcome.Started) UpdateStall.handedOver(com.gugaart.ui.screens.update.UpdateNudge.nowMs())
            return r
        }
    }
}
