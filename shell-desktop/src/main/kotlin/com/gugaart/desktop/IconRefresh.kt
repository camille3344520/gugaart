package com.gugaart.desktop

import java.io.File
import java.util.concurrent.TimeUnit












internal object IconRefresh {
    private const val MARK = "icon-refreshed.txt"


    fun due(markText: String?, version: String): Boolean = markText?.trim() != version


    fun iconFileName(version: String): String = "gugaart-" + version.replace(Regex("[^0-9A-Za-z._-]"), "_") + ".ico"

    fun runOnce(dataDir: File, version: String, dev: Boolean) {
        if (dev || !System.getProperty("os.name").orEmpty().startsWith("Windows")) return
        val mark = File(dataDir, MARK)
        val before = runCatching { mark.readText() }.getOrNull()
        if (!due(before, version)) return

        Thread({
            val ico = runCatching { writeIcon(dataDir, version) }.getOrNull()
            val exe = ProcessHandle.current().info().command().orElse(null)
            if (ico != null && exe != null && exe.endsWith(".exe", ignoreCase = true) && !exe.endsWith("java.exe", ignoreCase = true) && !exe.endsWith("javaw.exe", ignoreCase = true)) {
                runCatching { repointShortcuts(exe, ico) }
            }
            val refresh = File(System.getenv("SystemRoot") ?: "C:\\Windows", "System32\\ie4uinit.exe")
            val started = runCatching {
                if (refresh.isFile) ProcessBuilder(refresh.path, "-show").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
                true
            }.getOrDefault(false)
            if (started) runCatching {
                dataDir.mkdirs()
                mark.writeText(version)
            }
        }, "gugaart-icon-refresh").apply { isDaemon = true }.start()
    }


    private fun writeIcon(dataDir: File, version: String): File? {
        val dir = File(dataDir, "icons").apply { mkdirs() }
        val name = iconFileName(version)
        dir.listFiles()?.forEach { if (it.name != name && it.name.startsWith("gugaart-") && it.name.endsWith(".ico")) it.delete() }
        val out = File(dir, name)
        val bytes = IconRefresh::class.java.getResourceAsStream("/gugaart/icon.ico")?.use { it.readBytes() } ?: return null
        out.writeBytes(bytes)
        return out
    }


    private fun repointShortcuts(exe: String, ico: File) {
        val script = """
            ${'$'}ws = New-Object -ComObject WScript.Shell
            ${'$'}dirs = @([Environment]::GetFolderPath('Desktop'), [Environment]::GetFolderPath('Programs'), [Environment]::GetFolderPath('CommonDesktopDirectory'), [Environment]::GetFolderPath('CommonPrograms'))
            foreach (${'$'}d in ${'$'}dirs) {
              if (-not ${'$'}d) { continue }
              Get-ChildItem -LiteralPath ${'$'}d -Recurse -Filter *.lnk -ErrorAction SilentlyContinue | ForEach-Object {
                try {
                  ${'$'}s = ${'$'}ws.CreateShortcut(${'$'}_.FullName)
                  if (${'$'}s.TargetPath -ieq ${'$'}env:GUGA_EXE) { ${'$'}s.IconLocation = ${'$'}env:GUGA_ICO + ',0'; ${'$'}s.Save() }
                } catch {}
              }
            }
        """.trimIndent()
        val pb = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", script)
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD)
        pb.environment()["GUGA_EXE"] = exe
        pb.environment()["GUGA_ICO"] = ico.absolutePath
        pb.start().waitFor(30, TimeUnit.SECONDS)
    }
}
