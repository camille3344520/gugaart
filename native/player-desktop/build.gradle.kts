



plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.foundation)
    implementation(libs.kotlinx.coroutines.swing)

    implementation(libs.kotlinx.serialization.json)

    implementation(libs.jna.platform)
    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}



tasks.register<JavaExec>("probe") {
    group = "verification"
    description = "window stack + embedded mpv probe"
    mainClass.set("com.gugugaga.desktop.probe.ProbeMainKt")
    classpath = sourceSets["main"].runtimeClasspath
    workingDir = projectDir
}


providers.gradleProperty("gugu.mpv").orNull?.trim()?.takeIf { it.isNotEmpty() }?.let { p ->
    tasks.withType<JavaExec>().configureEach { systemProperty("gugu.mpv.bundled", p) }
}

providers.gradleProperty("gugu.mock.url").orNull?.let { m -> tasks.withType<JavaExec>().configureEach { systemProperty("gugu.mock.url", m) } }
