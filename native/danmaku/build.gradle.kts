import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.time.Duration
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}



val iosTargets = System.getProperty("os.name").startsWith("Mac") &&
    providers.gradleProperty("gugu.ios").orNull?.trim()?.lowercase() != "false"

kotlin {
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }


    android {
        namespace = "com.gugugaga.nativeapp.danmaku"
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

            api(project(":core"))
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.ui.graphics)

            api(libs.compose.components.resources)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("jvmSharedTest").dependencies { implementation(libs.junit) }

        getByName("desktopTest").dependencies {
            implementation(libs.compose.ui.test)
            implementation(libs.junit)
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
    compilerOptions {
        optIn.add("kotlin.concurrent.atomics.ExperimentalAtomicApi")
    }
}



compose.resources {
    publicResClass = true
    packageOfResClass = "com.gugugaga.danmaku.res"
    generateResClass = always
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "2g"

    systemProperty("gugu.danmakuOut", providers.gradleProperty("gugu.danmakuOut").getOrElse(layout.buildDirectory.dir("danmaku").get().asFile.absolutePath))
    systemProperty("gugu.bench", providers.gradleProperty("gugu.bench").getOrElse("false"))


    timeout.set(Duration.ofMinutes(providers.gradleProperty("gugu.testTimeoutMinutes").orNull?.toLong() ?: 45L))
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
    }
}



tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    environment("SIMCTL_CHILD_GUGU_TEST_RESOURCES", layout.projectDirectory.dir("src/commonTest/resources").asFile.absolutePath)
    providers.gradleProperty("gugu.ios.simulator").orNull?.let { device.set(it) }
}
