package com.gugugaga.desktop.mpv

import java.io.File


data class MpvLocation(val path: String, val source: Source) {
    enum class Source { Settings, Bundled, Path, Common }
}


interface MpvLocateEnv {

    val bundledPath: String?
    fun isExecutable(p: String): Boolean
    fun findInPath(exeName: String): String?
    fun commonPaths(): List<String>
}


fun locateMpv(userPath: String?, env: MpvLocateEnv): MpvLocation? {
    if (!userPath.isNullOrBlank() && env.isExecutable(userPath)) return MpvLocation(userPath, MpvLocation.Source.Settings)
    env.bundledPath?.let { if (env.isExecutable(it)) return MpvLocation(it, MpvLocation.Source.Bundled) }
    env.findInPath("mpv.exe")?.let { return MpvLocation(it, MpvLocation.Source.Path) }
    for (p in env.commonPaths()) if (env.isExecutable(p)) return MpvLocation(p, MpvLocation.Source.Common)
    return null
}

fun commonMpvPaths(env: Map<String, String> = System.getenv()): List<String> {
    val pf = env["ProgramFiles"] ?: "C:\\Program Files"
    val pf86 = env["ProgramFiles(x86)"] ?: "C:\\Program Files (x86)"
    val local = env["LOCALAPPDATA"].orEmpty()
    val home = env["USERPROFILE"].orEmpty()
    return listOfNotNull(
        "$pf\\mpv\\mpv.exe",
        "$pf86\\mpv\\mpv.exe",
        local.takeIf { it.isNotEmpty() }?.let { "$it\\Programs\\mpv\\mpv.exe" },
        home.takeIf { it.isNotEmpty() }?.let { "$it\\scoop\\apps\\mpv\\current\\mpv.exe" },
        env["ChocolateyInstall"]?.let { "$it\\bin\\mpv.exe" },
    )
}








fun bundledMpvPath(): String? {
    System.getProperty("gugu.mpv.bundled")?.takeIf { it.isNotBlank() }?.let { return it }

    System.getenv("GUGU_MPV")?.takeIf { it.isNotBlank() }?.let { return it }
    System.getProperty("compose.application.resources.dir")?.let { dir ->
        val f = File(dir, "mpv/mpv.exe")
        if (f.isFile) return f.path
    }
    var d: File? = File(System.getProperty("user.dir")).absoluteFile
    while (d != null) {
        val f = File(d, "apps/desktop/resources/mpv/mpv.exe")
        if (f.isFile) return f.path
        d = d.parentFile
    }
    return null
}

object DefaultMpvLocateEnv : MpvLocateEnv {
    override val bundledPath: String? by lazy { bundledMpvPath() }
    override fun isExecutable(p: String): Boolean = File(p).let { it.isFile && it.canExecute() }
    override fun findInPath(exeName: String): String? =
        System.getenv("PATH").orEmpty().split(File.pathSeparatorChar).filter { it.isNotBlank() }
            .map { File(it.trim('"'), exeName) }.firstOrNull { it.isFile }?.path
    override fun commonPaths(): List<String> = commonMpvPaths()
}


fun mpvVersion(mpvPath: String): String? = runCatching {
    val pb = ProcessBuilder(mpvPath, "--no-config", "--version").redirectErrorStream(true)
    cleanChildEnvInPlace(pb.environment())
    val p = pb.start()
    val out = p.inputStream.bufferedReader().readText()
    p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
    if (p.isAlive) p.destroyForcibly()
    Regex("^mpv\\s+(\\S+)", RegexOption.MULTILINE).find(out)?.groupValues?.get(1)
}.getOrNull()
