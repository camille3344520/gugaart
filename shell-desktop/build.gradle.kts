



import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import org.jetbrains.compose.desktop.application.dsl.TargetFormat








object SafeFs {
    fun deleteTreeNoFollow(root: File) {
        val p = root.toPath()
        if (Files.isSymbolicLink(p)) { Files.delete(p); return }
        if (!Files.exists(p)) return
        Files.walkFileTree(p, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult { Files.delete(file); return FileVisitResult.CONTINUE }
            override fun postVisitDirectory(dir: Path, exc: java.io.IOException?): FileVisitResult { if (exc != null) throw exc; Files.delete(dir); return FileVisitResult.CONTINUE }
        })
    }
}

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

val gugaartVersion = rootProject.extra["gugaartVersion"] as String



val gugaartEdition: String = providers.gradleProperty("gugaart.edition").orNull ?: "standard"
if (gugaartEdition != "standard" && gugaartEdition != "tvbox") throw GradleException("-Pgugaart.edition 只能是 standard 或 tvbox，现在是「$gugaartEdition」")
val tvboxEdition: Boolean = gugaartEdition == "tvbox"



fun traktValue(key: String): String = providers.environmentVariable(key).orNull?.trim()?.takeIf { it.isNotEmpty() }
    ?: rootProject.file(".env").takeIf { it.isFile }?.readLines()?.firstNotNullOfOrNull { line ->
        Regex("""^\s*${Regex.escape(key)}\s*=\s*(.*)$""").find(line)?.groupValues?.get(1)?.trim()?.removeSurrounding("\"")?.takeIf { it.isNotEmpty() }
    }.orEmpty()

val generateBuildInfo = tasks.register("generateBuildInfo") {
    val out = layout.buildDirectory.dir("generated/buildinfo")
    val version = gugaartVersion
    val code = rootProject.extra["gugaartVersionCode"] as Int
    val traktId = traktValue("TRAKT_CLIENT_ID")
    val traktSecret = traktValue("TRAKT_CLIENT_SECRET")
    val tvbox = tvboxEdition
    inputs.property("version", version)
    inputs.property("code", code)
    inputs.property("tvbox", tvbox)
    inputs.property("trakt", (traktId + traktSecret).hashCode())
    outputs.dir(out)
    doLast {
        val f = out.get().file("com/gugaart/desktop/BuildInfo.kt").asFile
        f.parentFile.mkdirs()

        f.writeText("package com.gugaart.desktop\n\ninternal object BuildInfo {\n    const val APP_VERSION = \"$version\"\n    const val VERSION_CODE = $code\n    const val TRAKT_CLIENT_ID = \"$traktId\"\n    const val TRAKT_CLIENT_SECRET = \"$traktSecret\"\n    const val TVBOX = $tvbox\n}\n")
    }
}



val withPlayerApple: Boolean = (gradle.extra.properties["gugaartPlayerApple"] as? Boolean) == true
kotlin {
    sourceSets.main {
        kotlin.srcDir(generateBuildInfo)
        kotlin.srcDir(if (withPlayerApple) "src/macLibmpv/kotlin" else "src/macNoLibmpv/kotlin")
    }
}

dependencies {
    implementation(project(":ui"))

    implementation(project(":player-desktop"))

    if (withPlayerApple) implementation(project(":player-apple"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)

    implementation(libs.jna.platform)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(kotlin("test"))
}






val mpvPath: String? = providers.gradleProperty("gugu.mpv").orNull?.trim()?.takeIf { it.isNotEmpty() }
val mockAccountUrl: String? = providers.gradleProperty("gugaart.mockAccount").orNull?.trim()?.takeIf { it.isNotEmpty() }
if (mockAccountUrl != null) require(Regex("""^https?://[^\s"\\]+$""").matches(mockAccountUrl)) { "-Pgugaart.mockAccount 必须是 http(s) 地址：$mockAccountUrl" }
val packagingBuild: Boolean = gradle.startParameter.taskNames.any { t ->
    val n = t.substringAfterLast(':')
    n.startsWith("package", ignoreCase = true) || n.contains("Distributable", ignoreCase = true) || n == "verifyDesktopPackage"
}
if (packagingBuild && (mockAccountUrl != null || providers.gradleProperty("gugaart.args").isPresent || providers.gradleProperty("gugaart.probe.waitMs").isPresent)) {
    throw GradleException("打包的构建不能带开发开关（-Pgugaart.mockAccount / -Pgugaart.args / -Pgugaart.probe.waitMs）")
}








object MpvOrigin {
    const val PUBLIC = "https://github.com/shinchiro/mpv-winbuild-cmake (build scripts), https://github.com/mpv-player/mpv (source code)"
    val PUBLIC_URL = Regex("""https://(github\.com|gitlab\.com|sourceforge\.net|mpv\.io)/[\w./#+-]*""")
    val LOCAL_PATH = Regex("""(?<![A-Za-z0-9])[A-Za-z]:(\\|/(?!/))|\\|/(Users|home|root)/""")

    fun source(old: Any?): String = (old as? String)?.trim()?.takeIf { PUBLIC_URL.matches(it) } ?: PUBLIC

    fun version(old: Any?): String = (old as? String)?.trim()?.takeIf { it.isNotEmpty() && !LOCAL_PATH.containsMatchIn(it) } ?: "unknown (run mpv.exe --version)"
}

abstract class PrepareMpvTask : DefaultTask() {
    @get:Optional @get:InputDirectory @get:PathSensitive(PathSensitivity.NONE) abstract val sourceDir: DirectoryProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val noticeFile: RegularFileProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun prepare() {
        val resources = File(outputDir.get().asFile, "windows")
        SafeFs.deleteTreeNoFollow(resources)
        val target = File(resources, "mpv").apply { mkdirs() }
        noticeFile.get().asFile.copyTo(File(resources, "NOTICE.md"), overwrite = true)
        if (!sourceDir.isPresent) {


            if (System.getProperty("os.name").startsWith("Mac")) {
                val bundle = linkedMapOf<String, Any?>("files" to emptyList<String>(), "note" to "macOS: mpv not bundled")
                File(target, "BUNDLE.json").writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(bundle)) + "\n")
                logger.lifecycle("mpv 内核：macOS 不随包（用本机安装的 mpv）")
                return
            }
            throw GradleException("找不到 mpv 内核：给 -Pgugu.mpvDir=<有 mpv.exe 的目录>（或环境变量 GUGU_MPV_DIR）。mpv 的 Windows 构建见 https://mpv.io/installation/")
        }
        val src = sourceDir.get().asFile
        val files = mutableListOf<String>()
        fun copyOne(rel: String) {
            val from = File(src, rel)
            if (!from.isFile) return
            from.copyTo(File(target, rel).apply { parentFile.mkdirs() }, overwrite = true)
            files += rel.replace('\\', '/')
        }
        copyOne("mpv.exe")
        src.listFiles { f -> f.isFile && f.extension.equals("dll", ignoreCase = true) }?.sortedBy { it.name }?.forEach { copyOne(it.name) }
        copyOne("mpv/fonts.conf")
        val digest = MessageDigest.getInstance("SHA-256")
        File(target, "mpv.exe").inputStream().use { ins -> val buf = ByteArray(1 shl 20); while (true) { val n = ins.read(buf); if (n < 0) break; digest.update(buf, 0, n) } }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        @Suppress("UNCHECKED_CAST")
        val old = File(src, "BUNDLE.json").takeIf { it.isFile }?.let { runCatching { groovy.json.JsonSlurper().parse(it) as Map<String, Any?> }.getOrNull() }
        val bundle = linkedMapOf<String, Any?>(
            "version" to MpvOrigin.version(old?.get("version")),
            "source" to MpvOrigin.source(old?.get("source")),
            "files" to files,
            "size" to File(target, "mpv.exe").length(),
            "sha256" to sha,
            "note" to "mpv is GPL-2.0-or-later / LGPL-2.1-or-later depending on the build: see ../NOTICE.md",
        )
        File(target, "BUNDLE.json").writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(bundle)) + "\n")
        logger.lifecycle("mpv 内核：${files.size} 个文件（mpv.exe ${File(target, "mpv.exe").length() / 1024 / 1024} MiB）")
    }
}

fun resolveMpvSourceDir(): File? {
    fun hasMpv(d: File?): Boolean = d != null && File(d, "mpv.exe").isFile
    listOf(providers.gradleProperty("gugu.mpvDir").orNull, providers.environmentVariable("GUGU_MPV_DIR").orNull)
        .mapNotNull { it?.trim()?.takeIf { v -> v.isNotEmpty() } }
        .forEach { v -> val d = File(v).absoluteFile; if (hasMpv(d)) return d else throw GradleException("-Pgugu.mpvDir / GUGU_MPV_DIR 指向的目录里没有 mpv.exe") }
    val upstreamNative = (gradle.extra.properties["gugaartNativeDir"] as? File) ?: rootProject.file((findProperty("gugaart.nativeDir") as String?) ?: "native")
    return File(upstreamNative.absoluteFile.parentFile, "apps/desktop/resources/mpv").takeIf { hasMpv(it) }
}

val prepareMpv = tasks.register<PrepareMpvTask>("prepareMpv") {
    group = "distribution"
    description = "把 mpv 内核（mpv.exe + DLL + fonts.conf）和第三方声明复制进安装包的资源目录（不入库）"
    resolveMpvSourceDir()?.let { sourceDir.set(it) }
    noticeFile.set(layout.projectDirectory.file("packaging/NOTICE.md"))
    outputDir.set(layout.buildDirectory.dir("release/appResources"))
}






val isMacBuild: Boolean = System.getProperty("os.name").startsWith("Mac")
if (isMacBuild && tvboxEdition && packagingBuild) throw GradleException("macOS 没有 TVBox 版：在 Mac 上打包不能带 -Pgugaart.edition=tvbox")
val macArch: String = if (System.getProperty("os.arch") in setOf("aarch64", "arm64")) "arm64" else "x86_64"

abstract class PrepareMacResourcesTask : DefaultTask() {
    @get:Optional @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val libmpv: RegularFileProperty
    @get:Input abstract val bundleLib: Property<Boolean>
    @get:Input abstract val source: Property<String>
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val noticeFile: RegularFileProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun prepare() {
        val resources = File(outputDir.get().asFile, "macos")
        SafeFs.deleteTreeNoFollow(resources)
        resources.mkdirs()
        noticeFile.get().asFile.copyTo(File(resources, "NOTICE.md"), overwrite = true)
        if (!bundleLib.get()) {
            logger.lifecycle("libmpv：开发运行不随包（用 -Pgugaart.libmpv / 开发机上的那一份）")
            return
        }
        val lib = libmpv.orNull?.asFile?.takeIf { it.isFile }
            ?: throw GradleException("找不到随包的 libmpv.dylib：给 -Pgugaart.mpvkitDir=<有 <arch>/libmpv.dylib 的目录>（默认 ~/dev/gugu/third_party/mpvkit/1.0.0/macos）。不出没有内核的包")
        val target = File(resources, "libmpv").apply { mkdirs() }
        val copy = File(target, "libmpv.dylib")
        lib.copyTo(copy, overwrite = true)
        val digest = MessageDigest.getInstance("SHA-256")
        copy.inputStream().use { ins -> val buf = ByteArray(1 shl 20); while (true) { val n = ins.read(buf); if (n < 0) break; digest.update(buf, 0, n) } }
        val bundle = linkedMapOf<String, Any?>(
            "file" to "libmpv.dylib",
            "size" to copy.length(),
            "sha256" to digest.digest().joinToString("") { "%02x".format(it) },
            "source" to source.get(),
            "installName" to "@rpath/libmpv.dylib",
            "note" to "MPVKit 1.0.0, GPL build, linked into one dylib by native/player-apple/tools/link-libmpv-macos.sh (upstream): see ../NOTICE.md",
        )
        File(target, "BUNDLE.json").writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(bundle)) + "\n")
        logger.lifecycle("libmpv：随包 ${copy.length() / 1024 / 1024} MiB")
    }
}

val mpvkitDir: File = File(
    providers.gradleProperty("gugaart.mpvkitDir").orNull?.trim()?.takeIf { it.isNotEmpty() }
        ?: "${System.getProperty("user.home")}/dev/gugu/third_party/mpvkit/1.0.0/macos",
)
val prepareMacResources = tasks.register<PrepareMacResourcesTask>("prepareMacResources") {
    group = "distribution"
    description = "macOS：随包的 libmpv.dylib（只在打包时）+ 第三方声明放进 .app 的资源目录（不入库）"
    File(mpvkitDir, "$macArch/libmpv.dylib").takeIf { it.isFile }?.let { libmpv.set(it) }
    bundleLib.set(packagingBuild)
    source.set("MPVKit 1.0.0 (GPL) · $macArch")
    noticeFile.set(layout.projectDirectory.file("packaging/NOTICE.md"))
    outputDir.set(layout.buildDirectory.dir("release/macResources"))
}

compose.desktop {
    application {
        mainClass = "com.gugaart.desktop.MainKt"

        jvmArgs += listOf("-Djava.net.useSystemProxies=true", "-Dfile.encoding=UTF-8")


        if (isMacBuild) jvmArgs += "-Dcompose.interop.blending=true"
        if (!packagingBuild) {



            jvmArgs += listOf("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-Dgugaart.dev=true")
            mpvPath?.let { jvmArgs += "-Dgugu.mpv.bundled=$it" }

            providers.gradleProperty("gugaart.libmpv").orNull?.trim()?.takeIf { it.isNotEmpty() }?.let { jvmArgs += "-Dgugu.apple.libmpv=$it" }
            providers.gradleProperty("gugaart.mpvOpts").orNull?.trim()?.takeIf { it.isNotEmpty() }?.let { jvmArgs += "-Dgugu.mpv.opts=$it" }
            providers.gradleProperty("gugaart.mpvHwdec").orNull?.let { jvmArgs += "-Dgugu.mpv.hwdec=$it" }
            providers.gradleProperty("gugaart.probe.pick").orNull?.let { jvmArgs += "-Dgugaart.probe.pick=$it" }
            providers.gradleProperty("gugaart.probe.start").orNull?.let { jvmArgs += "-Dgugaart.probe.start=$it" }
            providers.gradleProperty("gugaart.probe.keep").orNull?.let { jvmArgs += "-Dgugaart.probe.keep=$it" }
            providers.gradleProperty("gugaart.probe.shots").orNull?.let { jvmArgs += "-Dgugaart.probe.shots=$it" }
            providers.gradleProperty("gugaart.probe.nowPlaying").orNull?.let { jvmArgs += "-Dgugaart.probe.nowPlaying=$it" }
            providers.gradleProperty("gugaart.probe.pauseAt").orNull?.let { jvmArgs += "-Dgugaart.probe.pauseAt=$it" }
            providers.gradleProperty("gugaart.probe.click").orNull?.let { jvmArgs += "-Dgugaart.probe.click=$it" }
            providers.gradleProperty("gugaart.probe.urlFile").orNull?.let { jvmArgs += "-Dgugaart.probe.urlFile=$it" }
            providers.gradleProperty("gugaart.mpvLog").orNull?.trim()?.takeIf { it.isNotEmpty() }?.let { jvmArgs += "-Dgugu.mpv.log=$it" }
            mockAccountUrl?.let { jvmArgs += "-Dgugaart.mockAccount=$it" }
            providers.gradleProperty("gugaart.probe.waitMs").orNull?.let { jvmArgs += "-Dgugaart.probe.waitMs=$it" }
            providers.gradleProperty("gugaart.args").orNull?.split(",")?.filter { it.isNotBlank() }?.let { args += it }
        }
        nativeDistributions {

            targetFormats(if (isMacBuild) TargetFormat.Dmg else TargetFormat.Msi)



            packageName = if (tvboxEdition) "gugaartTVBox" else "gugaart"
            if (tvboxEdition) outputBaseDir.set(layout.buildDirectory.dir("compose/binaries-tvbox"))
            packageVersion = gugaartVersion
            description = if (tvboxEdition) "gugaart TVBox" else "gugaart"
            vendor = "gugaart"
            copyright = "gugaart"

            appResourcesRootDir.set(if (isMacBuild) prepareMacResources.flatMap { it.outputDir } else prepareMpv.flatMap { it.outputDir })

            modules(
                "java.instrument",
                "java.net.http",
                "jdk.management",
                "java.naming",
                "java.management",
                "jdk.crypto.ec",
                "jdk.localedata",
                "jdk.unsupported",
            )


            macOS {
                bundleID = "com.gugugaga.art"
                dockName = "gugaart"
                packageName = "gugaart"
                appCategory = "public.app-category.entertainment"
                minimumSystemVersion = "12.0"
                layout.projectDirectory.file("packaging/icon.icns").asFile.takeIf { it.isFile }?.let { iconFile.set(it) }
                infoPlist {
                    extraKeysRawXml = listOf(
                        "CFBundleDisplayName" to "<string>gugaart</string>",

                        "NSLocalNetworkUsageDescription" to "<string>用于连接局域网中的媒体服务器，以及发现可投屏的电视。</string>",

                        "NSRequiresAquaSystemAppearance" to "<false/>",
                    ).joinToString("\n") { (k, v) -> "  <key>$k</key>\n  $v" }
                }
            }
            windows {
                iconFile.set(layout.projectDirectory.file("packaging/icon.ico"))
                menuGroup = if (tvboxEdition) "gugaart TVBox" else "gugaart"
                shortcut = true
                dirChooser = true
                perUserInstall = true


                upgradeUuid = if (tvboxEdition) "35359b8f-f097-466f-a9b8-ef181b030e5d" else "5e583908-1116-4f56-89e8-567d9df7aa78"
            }
        }
    }
}



tasks.withType<org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask>().configureEach {
    if (!wixToolsetDir.isPresent) {
        val wix = providers.environmentVariable("WIX_PATH").orNull?.takeIf { File(it, "candle.exe").isFile }
        wixToolsetDir.set(if (wix != null) layout.dir(provider { File(wix) }).get() else layout.projectDirectory.dir("packaging/no-wix"))
    }
}



tasks.withType<Test>().configureEach {

    systemProperty("gugaart.edition", gugaartEdition)
    systemProperty("gugaart.macProbe", System.getProperty("gugaart.macProbe", "false"))
    systemProperty("gugaart.keychainTest", providers.gradleProperty("gugaart.keychainTest").orNull ?: "false")
}









abstract class PackageMacDmgTask : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val appDir: DirectoryProperty
    @get:Input abstract val version: Property<String>
    @get:Input abstract val appName: Property<String>
    @get:Input abstract val volumeName: Property<String>
    @get:Internal abstract val workDir: DirectoryProperty
    @get:OutputFile abstract val dmgFile: RegularFileProperty
    @get:OutputFile abstract val reportFile: RegularFileProperty

    private fun run(vararg cmd: String, allowFail: Boolean = false): Pair<Int, String> {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        val code = p.waitFor()
        if (code != 0 && !allowFail) throw GradleException("${cmd.take(3).joinToString(" ")} … 失败（$code）：\n${out.takeLast(2000)}")
        return code to out
    }


    private fun isMachO(f: File): Boolean = runCatching {
        f.inputStream().use { ins ->
            val b = ByteArray(8)
            if (ins.read(b) < 8) return false
            val m = ((b[0].toInt() and 0xff) shl 24) or ((b[1].toInt() and 0xff) shl 16) or ((b[2].toInt() and 0xff) shl 8) or (b[3].toInt() and 0xff)
            val n = ((b[4].toInt() and 0xff) shl 24) or ((b[5].toInt() and 0xff) shl 16) or ((b[6].toInt() and 0xff) shl 8) or (b[7].toInt() and 0xff)
            m == 0xfeedfacf.toInt() || m == 0xcffaedfe.toInt() || m == 0xfeedface.toInt() || m == 0xcefaedfe.toInt() || (m == 0xcafebabe.toInt() && n in 1..19)
        }
    }.getOrDefault(false)


    private fun minosOf(f: File): String? {
        val text = run("otool", "-l", f.path, allowFail = true).second
        val v = Regex("""(?m)^\s*minos\s+([0-9.]+)""").findAll(text).map { it.groupValues[1] }.toList() +
            Regex("""cmd LC_VERSION_MIN_MACOSX[\s\S]*?\n\s*version\s+([0-9.]+)""").findAll(text).map { it.groupValues[1] }.toList()
        return v.maxWithOrNull(compareBy<String>({ it.split('.').getOrNull(0)?.toIntOrNull() ?: 0 }, { it.split('.').getOrNull(1)?.toIntOrNull() ?: 0 }))
    }


    private fun depsOf(f: File): List<String> =
        run("otool", "-L", f.path, allowFail = true).second.lines().drop(1).map { it.trim().substringBefore(" (") }.filter { it.isNotEmpty() }

    private fun idOf(f: File): String? = run("otool", "-D", f.path, allowFail = true).second.lines().drop(1).firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun isForeign(path: String): Boolean = path.startsWith("/opt/homebrew/") || path.startsWith("/usr/local/")





    private fun relocateForeignLibs(app: File): List<String> {
        val lib = File(app, "Contents/runtime/Contents/Home/lib").takeIf { it.isDirectory } ?: return emptyList()
        val machos = app.walkBottomUp().filter { it.isFile && !Files.isSymbolicLink(it.toPath()) && isMachO(it) }.toList()

        val queue = ArrayDeque<Pair<String, File>>()
        machos.flatMap { depsOf(it) }.filter { isForeign(it) }.distinct().forEach { queue.addLast(it to File(it)) }
        val copied = LinkedHashMap<String, File>()
        val byName = HashMap<String, File>()
        while (queue.isNotEmpty()) {
            val (ref, file) = queue.removeFirst()
            if (ref in copied) continue
            val src = file.canonicalFile.takeIf { it.isFile } ?: throw GradleException("运行时引用的 $ref 在这台 Mac 上不存在")
            val dst = byName.getOrPut(File(ref).name) {
                File(lib, File(ref).name).also { d -> src.copyTo(d, overwrite = true); d.setWritable(true, true) }
            }
            copied[ref] = dst

            val rpaths = rpathsOf(src).map { it.replace("@loader_path", src.parent) }
            for (d in depsOf(src)) {
                if (d in copied || File(d).name == dst.name) continue
                val resolved: File? = when {
                    isForeign(d) -> File(d)
                    d.startsWith("@rpath/") -> rpaths.map { File(it, d.removePrefix("@rpath/")) }.firstOrNull { it.isFile }
                    d.startsWith("@loader_path/") -> File(src.parentFile, d.removePrefix("@loader_path/")).takeIf { it.isFile }
                    else -> null
                }
                if (resolved != null && isForeign(resolved.canonicalPath)) queue.addLast(d to resolved)
            }
        }
        val all = machos + byName.values
        for (f in all) {
            val changes = depsOf(f).filter { it in copied }.flatMap { listOf("-change", it, "@loader_path/${copied.getValue(it).name}") }
            val id = idOf(f)
            val newId = if (id != null && (isForeign(id) || f in byName.values)) listOf("-id", "@rpath/${f.name}") else emptyList()

            val dropRpaths = if (f in byName.values) rpathsOf(f).filter { it.startsWith("@loader_path") || isForeign(it) }.flatMap { listOf("-delete_rpath", it) } else emptyList()
            if (changes.isNotEmpty() || newId.isNotEmpty() || dropRpaths.isNotEmpty()) run("install_name_tool", *(newId + changes + dropRpaths).toTypedArray(), f.path)
        }
        if (byName.isNotEmpty()) logger.lifecycle("运行时里依赖 Homebrew 的库随包：${byName.values.joinToString { it.name }}")
        return byName.values.map { it.name }
    }


    private fun rpathsOf(f: File): List<String> =
        Regex("""cmd LC_RPATH\s+cmdsize \d+\s+path (\S+)""").findAll(run("otool", "-l", f.path, allowFail = true).second).map { it.groupValues[1] }.toList()

    @TaskAction
    fun pack() {
        val src = appDir.get().asFile.listFiles { f -> f.name.endsWith(".app") }?.singleOrNull()
            ?: throw GradleException("createDistributable 没有出 .app：${appDir.get().asFile}")
        val work = workDir.get().asFile
        SafeFs.deleteTreeNoFollow(work)
        val stage = File(work, "stage").apply { mkdirs() }
        val app = File(stage, "${appName.get()}.app")
        run("ditto", src.path, app.path)




        val bundled = relocateForeignLibs(app)


        File(app, "Contents/app/resources/libmpv/libmpv.dylib").takeIf { it.isFile }?.let { run("strip", "-S", it.path) }

        val machos = app.walkBottomUp().filter { it.isFile && !Files.isSymbolicLink(it.toPath()) && isMachO(it) }.toList()
        val foreign = machos.flatMap { f -> (depsOf(f) + rpathsOf(f)).filter { isForeign(it) }.map { "${f.relativeTo(app)} → $it" } }
        if (foreign.isNotEmpty()) throw GradleException("包里还有引用本机 Homebrew 的 Mach-O：\n" + foreign.take(20).joinToString("\n"))
        val minos = machos.mapNotNull { minosOf(it) }.maxWithOrNull(compareBy<String>({ it.split('.').getOrNull(0)?.toIntOrNull() ?: 0 }, { it.split('.').getOrNull(1)?.toIntOrNull() ?: 0 })) ?: "12.0"
        val plist = File(app, "Contents/Info.plist")
        run("plutil", "-replace", "LSMinimumSystemVersion", "-string", minos, plist.path)


        machos.sortedByDescending { it.path.count { c -> c == '/' } }.forEach { f ->
            run("codesign", "--force", "--sign", "-", "--timestamp=none", f.path)
        }

        File(app, "Contents/app/resources/libmpv/BUNDLE.json").takeIf { it.isFile }?.let { bj ->
            @Suppress("UNCHECKED_CAST")
            val m = (groovy.json.JsonSlurper().parse(bj) as Map<String, Any?>).toMutableMap()
            val lib = File(bj.parentFile, "libmpv.dylib")
            val d = MessageDigest.getInstance("SHA-256")
            lib.inputStream().use { ins -> val buf = ByteArray(1 shl 20); while (true) { val n = ins.read(buf); if (n < 0) break; d.update(buf, 0, n) } }
            m["sha256Signed"] = d.digest().joinToString("") { "%02x".format(it) }
            m["sizeSigned"] = lib.length()
            bj.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(m)) + "\n")
        }
        File(app, "Contents/runtime").takeIf { File(it, "Contents/Info.plist").isFile }?.let { rt ->
            run("codesign", "--force", "--sign", "-", "--timestamp=none", rt.path)
        }
        run("codesign", "--force", "--sign", "-", "--timestamp=none", app.path)
        val verify = run("codesign", "--verify", "--deep", "--strict", "--verbose=2", app.path).second
        val info = run("codesign", "-dv", app.path).second
        if (!info.contains("Signature=adhoc")) throw GradleException("签名不是 ad-hoc：\n$info")



        val appsLink = File(stage, "Applications").toPath()
        val dmg = dmgFile.get().asFile.apply { parentFile.mkdirs(); delete() }
        Files.createSymbolicLink(appsLink, File("/Applications").toPath())
        try {
            run("hdiutil", "create", "-volname", volumeName.get(), "-srcfolder", stage.path, "-ov", "-format", "UDZO", "-fs", "HFS+", dmg.path)
        } finally {
            if (Files.isSymbolicLink(appsLink)) Files.delete(appsLink)
        }
        val digest = MessageDigest.getInstance("SHA-256")
        dmg.inputStream().use { ins -> val buf = ByteArray(1 shl 20); while (true) { val n = ins.read(buf); if (n < 0) break; digest.update(buf, 0, n) } }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        val report = linkedMapOf<String, Any?>(
            "file" to dmg.name,
            "size" to dmg.length(),
            "sha256" to sha,
            "version" to version.get(),
            "app" to app.name,
            "minos" to minos,
            "machO" to machos.size,
            "bundledFromHost" to bundled,
            "signature" to "adhoc",
            "verify" to verify.lines().filter { it.isNotBlank() }.takeLast(2),
        )
        reportFile.get().asFile.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(report)) + "\n")
        logger.lifecycle("macOS 安装包：${dmg.path}（${dmg.length() / 1024 / 1024} MiB，minos $minos，$sha）")
    }
}

if (isMacBuild) {
    tasks.register<PackageMacDmgTask>("packageMacDmg") {
        group = "distribution"
        description = "macOS：createDistributable → ad-hoc 签名（由里到外）→ hdiutil 出 .dmg（build/release/gugaart-<版本>-macos.dmg）"
        dependsOn("createDistributable")
        appDir.set(layout.buildDirectory.dir("compose/binaries/main/app"))
        version.set(gugaartVersion)
        appName.set("gugaart")
        volumeName.set("gugaart $gugaartVersion")
        workDir.set(layout.buildDirectory.dir("release/macdmg"))
        dmgFile.set(layout.buildDirectory.file("release/gugaart-$gugaartVersion-macos.dmg"))
        reportFile.set(layout.buildDirectory.file("release/gugaart-$gugaartVersion-macos.json"))
    }
}
