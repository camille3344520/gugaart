





pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}





val nativeDir: File = run {
    val given = providers.gradleProperty("gugaart.nativeDir").orNull?.trim()?.takeIf { it.isNotEmpty() }
    val f = when {
        given != null -> File(given).let { if (it.isAbsolute) it else File(rootDir, given) }
        File(rootDir, "native/gradle/libs.versions.toml").isFile -> File(rootDir, "native")
        else -> File(rootDir, "native")
    }.canonicalFile
    require(File(f, "gradle/libs.versions.toml").isFile) { "找不到核心模块的目录：$f（可以用 -Pgugaart.nativeDir=<路径> 指定）" }
    f
}
gradle.extra["gugaartNativeDir"] = nativeDir


val withIos = System.getProperty("os.name").startsWith("Mac") &&
    providers.gradleProperty("gugu.ios").orNull?.trim()?.lowercase() != "false" &&
    File(nativeDir, "app/build.gradle.kts").readText().contains("iosSimulatorArm64()")
gradle.extra["gugaartIos"] = withIos

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }

    versionCatalogs {
        create("libs") { from(files(File(nativeDir, "gradle/libs.versions.toml"))) }
    }
}

rootProject.name = "gugaart"



val upstreamModules = listOf("core", "designsystem", "danmaku", "app", "player-desktop", "player-android") +
    listOfNotNull("accelerator".takeIf { File(nativeDir, "accelerator/build.gradle.kts").isFile })

val withAndroid = providers.gradleProperty("gugaart.android").orNull?.trim()?.lowercase() != "false"
val mounted = upstreamModules.filter { withAndroid || it != "player-android" }
for (name in mounted) {
    include(":$name")
    project(":$name").projectDir = File(nativeDir, name)
}
gradle.extra["gugaartUpstreamModules"] = mounted




val withPlayerApple = System.getProperty("os.name").startsWith("Mac") && File(nativeDir, "player-apple/build.gradle.kts").isFile
if (withPlayerApple) {
    include(":player-apple")
    project(":player-apple").projectDir = File(nativeDir, "player-apple")
}
gradle.extra["gugaartPlayerApple"] = withPlayerApple

gradle.beforeProject {
    if ((name in mounted || (withPlayerApple && name == "player-apple")) && projectDir.canonicalFile.startsWith(nativeDir)) {
        layout.buildDirectory.set(File(rootDir, "build/upstream/$name"))
    }
}


include(":ui")
include(":shell-desktop")
if (withAndroid) include(":shell-android")
if (withIos) include(":shell-ios")
