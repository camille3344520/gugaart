import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    alias(libs.plugins.kotlin.multiplatform)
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
        namespace = "com.gugugaga.nativeapp.core"
        compileSdk = libs.versions.androidCompileSdk.get().toInt()
        minSdk = libs.versions.androidMinSdkLibs.get().toInt()
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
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
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
            api(libs.ktor.client.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        getByName("jvmSharedMain").dependencies { implementation(libs.ktor.client.okhttp) }
        getByName("jvmSharedTest").dependencies { implementation(libs.junit) }
        if (iosTargets) getByName("iosMain").dependencies { implementation(libs.ktor.client.darwin) }
    }
}



tasks.withType<Test>().configureEach {
    providers.gradleProperty("gugu.mock.url").orNull?.let { systemProperty("gugu.mock.url", it) }
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
    }
}





tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    environment("SIMCTL_CHILD_GUGU_TEST_RESOURCES", layout.projectDirectory.dir("src/commonTest/resources").asFile.absolutePath)
    val mock = providers.gradleProperty("gugu.mock.url").orNull
    if (mock != null) environment("SIMCTL_CHILD_GUGU_MOCK_URL", mock) else filter.excludeTestsMatching("*MockEmbyIntegrationTest*")
    providers.gradleProperty("gugu.ios.simulator").orNull?.let { device.set(it) }
}
