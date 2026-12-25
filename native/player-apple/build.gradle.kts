






import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}


val iosTargets = System.getProperty("os.name").startsWith("Mac") &&
    providers.gradleProperty("gugu.ios").orNull?.trim()?.lowercase() != "false"





val mpvkitVersion: String? = file("binaries.lock").takeIf { it.isFile }?.readLines()?.firstOrNull { it.startsWith("mpvkit_version=") }?.substringAfter('=')?.trim()
val mpvkitRoot: File? = (providers.gradleProperty("gugu.mpvkit.dir").orNull ?: System.getenv("GUGU_MPVKIT_DIR"))?.let { File(it) }
    ?: mpvkitVersion?.let { File(System.getProperty("user.home"), "dev/gugu/third_party/mpvkit/$it") }
val mpvkitFrameworks: File? = mpvkitRoot?.let { File(it, "xcframeworks") }?.takeIf { File(it, "Libmpv.xcframework").isDirectory }
val iosMpv = iosTargets && mpvkitFrameworks != null
if (iosTargets && !iosMpv) logger.lifecycle(":player-apple: no MPVKit xcframeworks under ${mpvkitRoot ?: "<unset>"}/xcframeworks - the iOS half is the skeleton (no engine)")


fun mpvLinkerOpts(slice: String): List<String> {
    val out = ArrayList<String>()
    for (x in mpvkitFrameworks!!.listFiles { f -> f.name.endsWith(".xcframework") }!!.sortedBy { it.name }) {
        val name = x.name.removeSuffix(".xcframework")
        val dir = File(x, slice)
        when {
            File(dir, "$name.framework/$name").isFile -> out += listOf("-F${dir.absolutePath}", "-framework", name)
            else -> dir.listFiles { f -> f.name.startsWith("lib") && f.name.endsWith(".a") }?.forEach { a ->
                out += listOf("-L${dir.absolutePath}", "-l" + a.name.removePrefix("lib").removeSuffix(".a"))
            }
        }
    }
    out += listOf("-lbz2", "-lc++", "-lexpat", "-liconv", "-lresolv", "-lxml2", "-lz")
    for (f in listOf("AudioToolbox", "AVFoundation", "CoreAudio", "CoreFoundation", "CoreMedia", "CoreVideo", "Metal", "VideoToolbox",
        "Foundation", "QuartzCore", "IOSurface", "CoreGraphics", "CoreText", "Security", "SystemConfiguration", "UIKit")) out += listOf("-framework", f)
    return out
}




val libmpvDef = if (!iosMpv) null else tasks.register("generateLibmpvDef") {
    val base = file("src/nativeInterop/cinterop/libmpv.def")
    val out = layout.buildDirectory.file("generated/cinterop/libmpv.def")
    val lines = listOf("ios_arm64" to "ios-arm64", "ios_simulator_arm64" to "ios-arm64_x86_64-simulator")
        .map { (konan, slice) -> "linkerOpts.$konan = " + mpvLinkerOpts(slice).joinToString(" ") }
    inputs.file(base)
    inputs.property("linkerOpts", lines)
    outputs.file(out)
    doLast { out.get().asFile.apply { parentFile.mkdirs() }.writeText(base.readText().trimEnd() + "\n" + lines.joinToString("\n") + "\n") }
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    if (iosTargets) {
        for ((target, slice) in listOf(iosArm64() to "ios-arm64", iosSimulatorArm64() to "ios-arm64_x86_64-simulator")) {
            if (!iosMpv) continue
            target.compilations.getByName("main").cinterops.create("libmpv") {
                definitionFile.set(libmpvDef!!.map { layout.buildDirectory.file("generated/cinterop/libmpv.def").get() })
                includeDirs(File(mpvkitFrameworks, "Libmpv.xcframework/$slice/Libmpv.framework/Headers"))
            }
        }
    }

    sourceSets {
        commonMain.dependencies {

            api(project(":app"))

            implementation(libs.kotlinx.atomicfu)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        if (iosTargets) {
            iosMain { kotlin.srcDir(if (iosMpv) "src/iosMpv/kotlin" else "src/iosNoMpv/kotlin") }
            if (iosMpv) iosTest { kotlin.srcDir("src/iosMpvTest/kotlin") }
        }
        jvmMain.dependencies {

            implementation(libs.jna.platform)

            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
}




tasks.withType<Test>().configureEach {
    providers.gradleProperty("gugu.apple.mpvTest").orNull?.let { systemProperty("gugu.apple.mpvTest", it) }
    providers.gradleProperty("gugu.apple.libmpv").orNull?.let { systemProperty("gugu.apple.libmpv", it) }
}


tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    providers.gradleProperty("gugu.ios.simulator").orNull?.let { device.set(it) }

    providers.gradleProperty("gugu.apple.mpvTest").orNull?.let { environment("SIMCTL_CHILD_GUGU_APPLE_MPV_TEST", it) }
}



tasks.register<JavaExec>("probe") {
    group = "verification"
    description = "libmpv in-process under a Compose window (prototype)"
    val test = kotlin.jvm().compilations.getByName("test")
    dependsOn(test.compileTaskProvider)
    mainClass.set("com.gugugaga.player.apple.probe.ProbeMainKt")
    classpath = files(test.output.allOutputs, test.runtimeDependencyFiles)
    workingDir = projectDir
    systemProperty("gugu.appleProbe", "player")
    providers.gradleProperty("gugu.apple.probe").orNull?.let { systemProperty("gugu.apple.probe.steps", it) }
    providers.gradleProperty("gugu.apple.probeArgs").orNull?.let { systemProperty("gugu.apple.probe.args", it) }
    providers.gradleProperty("gugu.apple.libmpv").orNull?.let { systemProperty("gugu.apple.libmpv", it) }

    providers.gradleProperty("gugu.apple.adoptLayer").orNull?.let { systemProperty("gugu.apple.adoptLayer", it) }

    jvmArgs(
        "-Dapple.awt.application.appearance=NSAppearanceNameDarkAqua",
        "-Dcompose.interop.blending=true",
        "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
    )

    args("-ApplePersistenceIgnoreState", "YES")
}
