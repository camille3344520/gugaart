import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinJvmCompilation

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
        namespace = "com.gugugaga.nativeapp.designsystem"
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
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
            api(libs.compose.ui.graphics)
            api(libs.kyant.backdrop)


            api(libs.compose.components.resources)
            implementation(libs.kotlinx.coroutines.core)

            implementation(libs.kotlinx.atomicfu)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }

        getByName("desktopTest").dependencies {
            implementation(libs.compose.ui.test)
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
    packageOfResClass = "com.gugugaga.ds.res"
    generateResClass = always
}



tasks.withType<Test>().configureEach {
    systemProperty("gugu.goldens", layout.projectDirectory.dir("goldens").asFile.absolutePath)
    systemProperty("gugu.galleryOut", providers.gradleProperty("gugu.galleryOut").getOrElse(layout.buildDirectory.dir("gallery").get().asFile.absolutePath))
    systemProperty("gugu.updateGoldens", providers.gradleProperty("gugu.updateGoldens").getOrElse("false"))

    systemProperty("gugu.reports", layout.projectDirectory.dir("reports").asFile.absolutePath)
    systemProperty("gugu.updateReports", providers.gradleProperty("gugu.updateReports").getOrElse("false"))

    providers.gradleProperty("gugu.shots").orNull?.let { systemProperty("gugu.shots", it) }

    providers.gradleProperty("gugu.backerSweep").orNull?.let { systemProperty("gugu.backerSweep", it) }

    systemProperty("gugu.iconSrc", File(rootDir.parentFile, "assets/icons-src/png").absolutePath)
    systemProperty("gugu.iconRes", layout.projectDirectory.dir("src/commonMain/composeResources/drawable").asFile.absolutePath)
    systemProperty("gugu.iconUsageSrc", rootDir.absolutePath)
    maxHeapSize = "2g"
}



tasks.register<JavaExec>("runGallery") {
    group = "application"
    description = "Opens the design-system gallery window (desktop)."
    val test = kotlin.targets.getByName("desktop").compilations.getByName("test") as KotlinJvmCompilation
    dependsOn(test.compileTaskProvider)
    classpath = files(test.output.allOutputs, test.runtimeDependencyFiles)
    mainClass.set("com.gugugaga.ds.gallery.GalleryWindowKt")
    args = providers.gradleProperty("gugu.galleryArgs").getOrElse("").split(" ").filter { it.isNotBlank() }
}


tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    providers.gradleProperty("gugu.ios.simulator").orNull?.let { device.set(it) }
}
