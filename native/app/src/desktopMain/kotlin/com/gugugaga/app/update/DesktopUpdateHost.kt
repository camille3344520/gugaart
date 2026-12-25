package com.gugugaga.app.update

import java.io.File















class DesktopUpdateHost(
    private val updateDir: File,

    private val appExe: () -> File?,

    private val onQuit: () -> Unit,
    private val pid: Long = ProcessHandle.current().pid(),
) : UpdateHost {
    override val assetKey: String = "windows-msi"
    override val rangeSource: RangeSource = HttpRangeSource()

    override suspend fun createTarget(asset: ReleaseAsset): DownloadTarget? {
        if (!updateDir.isDirectory && !updateDir.mkdirs()) return null
        val name = asset.path.substringAfterLast('/').takeIf { it.isNotEmpty() } ?: "update.msi"
        updateDir.listFiles()?.forEach { f -> if (f.name != name) f.delete() }
        return FileDownloadTarget(File(updateDir, name))
    }






    override suspend fun discardDownloaded() {
        updateDir.listFiles()?.forEach { f -> if (f.name != RESULT_NAME) f.delete() }
    }


    override fun canInstall(): Boolean = true


    override fun requestInstallPermission(): Boolean = true

    override suspend fun install(asset: ReleaseAsset, target: DownloadTarget): InstallOutcome {
        val msi = (target as? FileDownloadTarget)?.file
        if (msi == null || !msi.isFile || msi.length() <= 0) return InstallOutcome.Failed("下载的文件不见了，请重试")
        if (!msi.extension.equals("msi", ignoreCase = true)) return InstallOutcome.Failed("更新包不是 MSI，无法安装")
        val cmd = try {
            writeScript()
        } catch (e: Exception) {
            return InstallOutcome.Failed("无法写入安装脚本：" + (e.message ?: "磁盘错误"))
        }
        return try {



            val exe = appExe()?.takeIf { it.isFile && it.exists() }?.absolutePath.orEmpty()
            ProcessBuilder(applyUpdateCommand(cmd.absolutePath, msi.absolutePath, exe))
                .redirectErrorStream(true)
                .start()

            onQuit()
            InstallOutcome.Started
        } catch (e: Exception) {
            InstallOutcome.Failed("无法启动安装程序：" + (e.message ?: "系统拒绝"))
        }
    }









    fun readLastResultAndClear(): String? {
        val f = File(updateDir, RESULT_NAME)
        if (!f.isFile) return null
        val text = try {
            f.readText().trim()
        } catch (_: Exception) {
            null
        } finally {
            f.delete()
        }
        return lastResultMessage(text?.toIntOrNull())
    }


    private fun writeScript(): File {
        updateDir.mkdirs()
        val f = File(updateDir, SCRIPT_NAME)
        f.writeText(applyUpdateScript(pid, RESULT_NAME), Charsets.US_ASCII)
        return f
    }

    companion object {
        const val SCRIPT_NAME = "apply-update.cmd"


        const val RESULT_NAME = "last-update-result.txt"






        fun launcherExe(): File? {
            val self = try {
                ProcessHandle.current().info().command().orElse(null)
            } catch (_: Exception) {
                null
            }
            if (self != null && self.endsWith(".exe", ignoreCase = true) && !self.endsWith("java.exe", ignoreCase = true) && !self.endsWith("javaw.exe", ignoreCase = true)) {
                val file = File(self)
                if (file.isFile && file.exists()) {
                    return file
                }
            }
            val resources = System.getProperty("compose.application.resources.dir") ?: return null

            val install = File(resources).parentFile?.parentFile ?: return null
            val file = install.listFiles { f -> f.isFile && f.extension.equals("exe", ignoreCase = true) }?.firstOrNull()
            return file?.takeIf { it.isFile && it.exists() }
        }
    }
}
















internal fun applyUpdateCommand(cmdPath: String, msiPath: String, exePath: String): List<String> =
    listOf("cmd.exe", "/c", "start", "", "/min", "cmd.exe", "/d", "/c", "call", cmdPath, msiPath, exePath)










internal fun applyUpdateScript(pid: Long, resultFileName: String): String {
    val lines = listOf(
        "@echo off",
        "rem GuguGaga in-app update: written by the app, deletes itself at the end.",
        "rem No path is written into this file: it is US-ASCII, so a path with a Chinese user name would become '?' and msiexec",
        "rem would not find the MSI. The paths come in as arguments instead:",
        "rem   argument 1 = the MSI, argument 2 = the app exe (empty in a 'gradlew :desktopApp:run' session: install only, no restart).",
        "setlocal",
        "set \"msi=%~1\"",
        "set \"exe=%~2\"",
        "rem The result file goes NEXT TO the MSI, so this line needs no path either (it reuses the MSI's own drive and folder).",
        "set \"result=%~dp1$resultFileName\"",
        "set n=0",
        ":wait",
        "tasklist /FI \"PID eq $pid\" 2>nul | find \"$pid\" >nul",
        "if errorlevel 1 goto run",
        "ping -n 2 127.0.0.1 >nul",
        "set /a n+=1",
        "if %n% gtr 120 goto run",
        "goto wait",
        ":run",
        "msiexec /i \"%msi%\" /passive /norestart",
        "rem Hand the exit code to the restarted app (0 and 3010 mean installed; the app shows a Chinese line for anything else).",
        "set code=%errorlevel%",
        ">\"%result%\" echo %code%",
        "if not \"%exe%\"==\"\" if exist \"%exe%\" (start \"\" \"%exe%\" & goto done)",
        "if exist \"%LOCALAPPDATA%\\Programs\\GuguGaga\\GuguGaga.exe\" (start \"\" \"%LOCALAPPDATA%\\Programs\\GuguGaga\\GuguGaga.exe\" & goto done)",
        "if exist \"%ProgramFiles%\\GuguGaga\\GuguGaga.exe\" (start \"\" \"%ProgramFiles%\\GuguGaga\\GuguGaga.exe\" & goto done)",
        "if exist \"%ProgramFiles(x86)%\\GuguGaga\\GuguGaga.exe\" (start \"\" \"%ProgramFiles(x86)%\\GuguGaga\\GuguGaga.exe\" & goto done)",
        ":done",
        "del \"%~f0\" >nul 2>&1",
    )
    return lines.joinToString("\r\n") + "\r\n"
}






internal fun lastResultMessage(code: Int?): String? = when {
    code == null -> null
    code == 0 || code == 3010 -> null
    else -> "上次更新安装失败（msiexec 返回 $code）"
}
