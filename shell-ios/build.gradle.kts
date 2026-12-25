



plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

val gugaartVersion = rootProject.extra["gugaartVersion"] as String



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
    inputs.property("version", version)
    inputs.property("code", code)
    inputs.property("trakt", (traktId + traktSecret).hashCode())
    outputs.dir(out)
    doLast {
        val f = out.get().file("com/gugaart/ios/BuildInfo.kt").asFile
        f.parentFile.mkdirs()
        f.writeText("package com.gugaart.ios\n\ninternal object BuildInfo {\n    const val APP_VERSION = \"$version\"\n    const val VERSION_CODE = $code\n    const val TRAKT_CLIENT_ID = \"$traktId\"\n    const val TRAKT_CLIENT_SECRET = \"$traktSecret\"\n}\n")
    }
}

kotlin {
    compilerOptions {

        optIn.add("kotlinx.cinterop.ExperimentalForeignApi")
        optIn.add("kotlinx.cinterop.BetaInteropApi")
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "GugaartShell"
            isStatic = true
        }
    }
    sourceSets {
        iosMain {
            kotlin.srcDir(generateBuildInfo)



            val accept = providers.gradleProperty("gugaart.accept").orNull == "true" && file("src/acceptMain/kotlin").isDirectory
            kotlin.srcDir(if (accept) "src/acceptMain/kotlin" else "src/acceptOff/kotlin")
            dependencies {
                implementation(project(":ui"))

                implementation(project(":player-apple"))
            }
        }
        iosTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}


tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    providers.gradleProperty("gugu.ios.simulator").orNull?.let { device.set(it) }
}
