import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.time.Duration
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kmp.library)
}



val iosTargets = System.getProperty("os.name").startsWith("Mac") &&
    providers.gradleProperty("gugu.ios").orNull?.trim()?.lowercase() != "false"

kotlin {
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }


    android {
        namespace = "com.gugugaga.nativeapp.app"
        compileSdk = libs.versions.androidCompileSdk.get().toInt()
        minSdk = libs.versions.androidMinSdkLibs.get().toInt()
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }



        androidResources { enable = true }


        withHostTest {}
    }
    if (iosTargets) {
        iosArm64()
        iosSimulatorArm64()
    }



    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmShared") {
                withCompilations { it.platformType == KotlinPlatformType.jvm || it.platformType == KotlinPlatformType.androidJvm }
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":designsystem"))
            api(project(":core"))

            api(project(":accelerator"))

            api(project(":danmaku"))
            implementation(libs.compose.components.resources)

            implementation(libs.kotlinx.atomicfu)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("jvmSharedTest").dependencies { implementation(libs.junit) }

        if (iosTargets) getByName("iosMain").dependencies { implementation(libs.ktor.client.darwin) }
        getByName("desktopMain").dependencies {

            implementation(libs.jna.platform)
        }
        getByName("desktopTest").dependencies {
            implementation(libs.compose.ui.test)
            implementation(compose.desktop.currentOs)
            implementation(libs.junit)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.gugugaga.app.res"
    generateResClass = always
}




tasks.withType<Test>().configureEach {
    providers.gradleProperty("gugu.mock.url").orNull?.let { systemProperty("gugu.mock.url", it) }
    providers.gradleProperty("gugu.shots").orNull?.let { systemProperty("gugu.shots", it) }

    providers.gradleProperty("gugu.emby.url").orNull?.let { systemProperty("gugu.emby.url", it) }


    providers.gradleProperty("gugu.danmaku.url").orNull?.let { systemProperty("gugu.danmaku.url", it) }

    providers.gradleProperty("gugu.bench").orNull?.let { systemProperty("gugu.bench", it) }

    systemProperty("gugu.nativeRoot", layout.projectDirectory.asFile.parent)


    providers.gradleProperty("gugu.flakyRuns").orNull?.let { systemProperty("gugu.flakyRuns", it) }



    timeout.set(Duration.ofMinutes(providers.gradleProperty("gugu.testTimeoutMinutes").orNull?.toLong() ?: 45L))



    providers.gradleProperty("gugu.testForks").orNull?.toIntOrNull()?.let { maxParallelForks = it.coerceIn(1, 4) }
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
    }
}



tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    environment("SIMCTL_CHILD_GUGU_TEST_RESOURCES", layout.projectDirectory.dir("src/commonTest/resources").asFile.absolutePath)
    providers.gradleProperty("gugu.ios.simulator").orNull?.let { device.set(it) }
}
