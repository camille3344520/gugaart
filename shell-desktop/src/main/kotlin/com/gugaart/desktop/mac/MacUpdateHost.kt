package com.gugaart.desktop.mac

import com.gugugaga.app.update.DesktopUpdateHost
import com.gugugaga.app.update.DownloadTarget
import com.gugugaga.app.update.InstallOutcome
import com.gugugaga.app.update.RangeSource
import com.gugugaga.app.update.ReleaseAsset
import com.gugugaga.app.update.UpdateHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File










internal class MacUpdateHost(
    private val updateDir: File,
    private val onQuit: () -> Unit,
    private val launch: (List<String>) -> Unit = { cmd ->
        ProcessBuilder(cmd).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    },
) : UpdateHost {
    private val files = DesktopUpdateHost(updateDir, appExe = { null }, onQuit = {})

    override val assetKey: String = ASSET_KEY
    override val rangeSource: RangeSource get() = files.rangeSource

    override suspend fun createTarget(asset: ReleaseAsset): DownloadTarget? = files.createTarget(asset)


    override fun canInstall(): Boolean = true

    override fun requestInstallPermission(): Boolean = true

    override suspend fun install(asset: ReleaseAsset, target: DownloadTarget): InstallOutcome {
        val dmg = File(target.path)
        val exists = withContext(Dispatchers.IO) { dmg.isFile && dmg.length() > 0 }
        if (!exists) return InstallOutcome.Failed("下载的文件不见了，请重试")
        if (!dmg.extension.equals("dmg", ignoreCase = true)) return InstallOutcome.Failed("更新包不是 .dmg，无法打开")
        try {
            withContext(Dispatchers.IO) { launch(openCommand(dmg)) }
        } catch (e: Exception) {
            return InstallOutcome.Failed("无法打开安装包：" + (e.message ?: "系统拒绝"))
        }

        onQuit()
        return InstallOutcome.Started
    }


    override suspend fun discardDownloaded() {
        withContext(Dispatchers.IO) { updateDir.listFiles()?.forEach { it.delete() } }
    }

    companion object {
        const val ASSET_KEY = "macos-dmg"


        fun openCommand(dmg: File): List<String> = listOf("open", dmg.absolutePath)


        fun defaultDir(home: String = System.getProperty("user.home")): File = File(home, "Library/Caches/GugaArt/update")
    }
}
