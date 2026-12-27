import org.jetbrains.kotlin.gradle.dsl.JvmTarget




plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

val iosTargets = gradle.extra.properties["gugaartIos"] == true

kotlin {
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    android {
        namespace = "com.gugaart.ui"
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

    sourceSets {
        commonMain.dependencies {

            api(project(":app"))
            implementation(libs.compose.components.resources)
        }


        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }

        val jvmShared by creating { dependsOn(commonMain.get()) }
        getByName("desktopMain").dependsOn(jvmShared)
        getByName("androidMain").dependsOn(jvmShared)

        if (iosTargets) {
            val iosMain by creating { dependsOn(commonMain.get()) }
            getByName("iosArm64Main").dependsOn(iosMain)
            getByName("iosSimulatorArm64Main").dependsOn(iosMain)
            val iosTest by creating { dependsOn(commonTest.get()) }
            getByName("iosArm64Test").dependsOn(iosTest)
            getByName("iosSimulatorArm64Test").dependsOn(iosTest)
        }
        getByName("desktopTest").dependencies {
            implementation(libs.compose.ui.test)
            implementation(compose.desktop.currentOs)
            implementation(libs.junit)
        }
    }
}



val gugaResources = tasks.register<Sync>("gugaResources") {
    from(layout.projectDirectory.dir("src/commonMain/composeResources"))
    from(rootProject.layout.projectDirectory.dir("third_party/fonts/noto-serif-sc/subset")) {
        include("*.ttf", "OFL.txt")
        into("files/fonts")
    }

    from(rootProject.layout.projectDirectory.dir("third_party/fonts/noto-sans-sc/subset")) {
        include("*.ttf", "OFL.txt")
        rename("OFL.txt", "OFL-NotoSansSC.txt")
        into("files/fonts")
    }

    from(rootProject.layout.projectDirectory.dir("third_party/shaders")) {
        include("Anime4K/*.glsl", "Anime4K/LICENSE", "FSR/FSR.glsl", "FSR/LICENSE")
        into("files/shaders")
    }
    into(layout.buildDirectory.dir("gugaResources/commonMain"))
}

compose.resources {
    customDirectory("commonMain", layout.dir(gugaResources.map { it.destinationDir }))
    publicResClass = true
    packageOfResClass = "com.gugaart.ui.res"
    generateResClass = always
}





tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    providers.gradleProperty("gugu.ios.simulator").orNull?.let { device.set(it) }
    environment("SIMCTL_CHILD_GUGAART_TEST_RESOURCES", layout.projectDirectory.dir("src/commonTest/resources").asFile.absolutePath)
}

tasks.withType<Test>().configureEach {

    providers.gradleProperty("gugaart.shots").orNull?.let { systemProperty("gugaart.shots", it) }

    providers.gradleProperty("gugu.mock.url").orNull?.let { systemProperty("gugu.mock.url", it) }

    providers.gradleProperty("gugaart.mockServers").orNull?.let { systemProperty("gugaart.mockServers", it) }
    providers.gradleProperty("gugaart.mockOffline").orNull?.let { systemProperty("gugaart.mockOffline", it) }

    providers.gradleProperty("gugaart.realEmby").orNull?.let { systemProperty("gugaart.realEmby", it) }

    providers.gradleProperty("gugaart.envFile").orNull?.let { systemProperty("gugaart.envFile", it) }

    providers.gradleProperty("gugaart.fixture").orNull?.let { systemProperty("gugaart.fixture", it) }

    providers.gradleProperty("gugaart.dmProbe").orNull?.let { systemProperty("gugaart.dmProbe", it) }
    providers.gradleProperty("gugaart.dmQueries").orNull?.let { systemProperty("gugaart.dmQueries", it) }

    providers.gradleProperty("tvbox.live").orNull?.let {
        systemProperty("tvbox.live", it)
        testLogging {
            events("passed", "skipped", "failed")
            showStandardStreams = true
        }
    }

    providers.gradleProperty("tvbox.pansou").orNull?.let {
        systemProperty("tvbox.pansou", it)
        testLogging {
            events("passed", "skipped", "failed")
            showStandardStreams = true
        }
    }

    providers.gradleProperty("tvbox.pan.live").orNull?.let { systemProperty("tvbox.pan.live", it) }

    systemProperty("gugaart.nativeDir", (gradle.extra["gugaartNativeDir"] as File).path)
    maxHeapSize = "2g"




    forkEvery = 2
}



if (providers.gradleProperty("gugaart.composeReports").orNull == "true") {
    composeCompiler {
        reportsDestination = layout.buildDirectory.dir("compose_reports")
        metricsDestination = layout.buildDirectory.dir("compose_metrics")
    }
}
