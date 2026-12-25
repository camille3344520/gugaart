plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.kmp.library) apply false
}


val gugaartVersion: String = (findProperty("gugaart.version") as String?)?.trim().orEmpty()
require(Regex("""\d{1,3}\.\d{1,3}\.\d{1,3}""").matches(gugaartVersion)) { "gugaart.version 必须是 x.y.z，现在是 '$gugaartVersion'" }
extra["gugaartVersion"] = gugaartVersion
extra["gugaartVersionCode"] = gugaartVersion.split('.').let { (a, b, c) -> a.toInt() * 10000 + b.toInt() * 100 + c.toInt() }

@Suppress("UNCHECKED_CAST")
val upstreamModules = gradle.extra["gugaartUpstreamModules"] as List<String>

subprojects {
    tasks.withType<Test>().configureEach {
        testLogging {
            events("passed", "skipped", "failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }



    val upstreamTestsAllowed = (findProperty("gugaart.upstreamTests") as String?).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    if (name in upstreamModules && name !in upstreamTestsAllowed) {
        tasks.withType<Test>().configureEach {
            onlyIf("核心模块的测试没有随源码公开") { false }
        }
    }
}


