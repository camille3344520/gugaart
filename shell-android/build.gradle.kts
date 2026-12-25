










import java.util.Properties
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}



val mockAccountUrl: String? = providers.gradleProperty("gugaart.mockAccount").orNull?.trim()?.takeIf { it.isNotEmpty() }
if (mockAccountUrl != null) require(Regex("""^https?://[^\s"\\]+$""").matches(mockAccountUrl)) { "-Pgugaart.mockAccount 必须是 http(s) 地址：$mockAccountUrl" }



val auditOn: Boolean = providers.gradleProperty("gugaart.audit").orNull?.trim() == "true"
val mockServerUrls: List<String> = providers.gradleProperty("gugaart.mockServers").orNull?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
mockServerUrls.forEach { require(Regex("""^https?://[^\s"\\]+$""").matches(it)) { "-Pgugaart.mockServers 必须是 http(s) 地址：$it" } }
val mockServersJson: String = if (mockServerUrls.isEmpty()) "" else mockServerUrls.joinToString(",", prefix = ""","servers":[""", postfix = "]") { "\"$it\"" }
val mockAccountJson: String = if (mockAccountUrl == null) "" else """{"server":"$mockAccountUrl","username":"demo","password":"demo"$mockServersJson}"""
fun javaLiteral(v: String): String = "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\""





class ReleaseKeystore(val storeFile: File, val storePassword: String, val keyAlias: String, val keyPassword: String)

fun envFileValue(key: String): String? {
    val f = rootProject.file(".env").takeIf { it.isFile } ?: return null
    val re = Regex("""^\s*${Regex.escape(key)}\s*=\s*(.*)$""")
    return f.readLines().firstNotNullOfOrNull { line ->
        re.find(line)?.groupValues?.get(1)?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")?.takeIf { it.isNotEmpty() }
    }
}

fun loadReleaseKeystore(): Pair<ReleaseKeystore?, String?> {
    val path = providers.gradleProperty("gugaart.keystoreProps").orNull?.trim()?.takeIf { it.isNotEmpty() }
        ?: providers.environmentVariable("GUGAART_KEYSTORE_PROPS").orNull?.trim()?.takeIf { it.isNotEmpty() }
        ?: envFileValue("GUGAART_KEYSTORE_PROPS")
        ?: return null to "没有设置 GUGAART_KEYSTORE_PROPS（.env / 环境变量 / -Pgugaart.keystoreProps）"
    val propsFile = File(path)
    if (!propsFile.isFile) return null to "GUGAART_KEYSTORE_PROPS 指向的文件不存在"
    val p = Properties().apply { propsFile.inputStream().use { load(it) } }
    val store = p.getProperty("storeFile")?.trim()?.takeIf { it.isNotEmpty() }?.let { File(it).let { f -> if (f.isAbsolute) f else File(propsFile.parentFile, it) } }
    val sp = p.getProperty("storePassword")
    val alias = p.getProperty("keyAlias")
    val kp = p.getProperty("keyPassword")
    if (store == null || !store.isFile || sp.isNullOrEmpty() || alias.isNullOrEmpty() || kp.isNullOrEmpty()) {
        return null to "keystore.properties 不完整，或 storeFile 不存在（内容不打印）"
    }
    return ReleaseKeystore(store, sp, alias, kp) to null
}

val (releaseKeystore, keystoreProblem) = loadReleaseKeystore()

android {
    namespace = "com.gugaart.android"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {

        applicationId = "com.gugugaga.art"
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = rootProject.extra["gugaartVersionCode"] as Int

        versionName = (rootProject.extra["gugaartVersion"] as String) + (findProperty("gugaart.testTag") as String?)?.let { "-$it" }.orEmpty()

        buildConfigField("boolean", "AUDIT", auditOn.toString())
        buildConfigField("String", "TRAKT_CLIENT_ID", javaLiteral(providers.environmentVariable("TRAKT_CLIENT_ID").orNull?.trim()?.takeIf { it.isNotEmpty() } ?: envFileValue("TRAKT_CLIENT_ID").orEmpty()))
        buildConfigField("String", "TRAKT_CLIENT_SECRET", javaLiteral(providers.environmentVariable("TRAKT_CLIENT_SECRET").orNull?.trim()?.takeIf { it.isNotEmpty() } ?: envFileValue("TRAKT_CLIENT_SECRET").orEmpty()))

        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore.storeFile
                storePassword = releaseKeystore.storePassword
                keyAlias = releaseKeystore.keyAlias
                keyPassword = releaseKeystore.keyPassword
                if (releaseKeystore.storeFile.extension.equals("p12", ignoreCase = true)) storeType = "PKCS12"
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    flavorDimensions += listOf("device", "edition")
    productFlavors {
        create("mobile") {
            dimension = "device"
            minSdk = (project.findProperty("gugaart.mobileMinSdk") as String?)?.toInt() ?: libs.versions.androidMinSdkMobile.get().toInt()
            buildConfigField("String", "DEVICE_FLAVOR", "\"mobile\"")
        }
        create("tv") {
            dimension = "device"
            minSdk = libs.versions.androidMinSdkTv.get().toInt()
            applicationIdSuffix = ".tv"
            buildConfigField("String", "DEVICE_FLAVOR", "\"tv\"")
        }
        create("standard") {
            dimension = "edition"
            isDefault = true
            buildConfigField("boolean", "TVBOX_ENABLED", "false")
            manifestPlaceholders["appLabel"] = "咕咕嘎嘎"
        }


        create("tvbox") {
            dimension = "edition"
            applicationIdSuffix = ".tvbox"
            buildConfigField("boolean", "TVBOX_ENABLED", "true")
            manifestPlaceholders["appLabel"] = "咕咕嘎嘎 TVBox"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            buildConfigField("String", "MOCK_ACCOUNT", javaLiteral(mockAccountJson))
            ndk { abiFilters += "x86" }
        }
        release {
            buildConfigField("String", "MOCK_ACCOUNT", "\"\"")
            isMinifyEnabled = false
            isShrinkResources = false

            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release") else null
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs.useLegacyPackaging = true


        dex.useLegacyPackaging = true


        jniLibs.pickFirsts += listOf("**/libc++_shared.so")
        resources.excludes += setOf("META-INF/INDEX.LIST", "META-INF/io.netty.versions.properties", "META-INF/*.kotlin_module")
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":ui"))

    implementation(project(":player-android"))

    implementation(libs.media3.ui)

    implementation(libs.media3.exoplayer)
    implementation(libs.androidx.activity.compose)

    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")

    "tvboxImplementation"(libs.gson.get().toString()) {
        exclude(group = "com.google.errorprone", module = "error_prone_annotations")
    }
}




val libmpvAar: Configuration = configurations.create("libmpvAar") {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
dependencies { add(libmpvAar.name, "dev.jdtech.mpv:libmpv:${libs.versions.libmpv.get()}@aar") }

abstract class CxxSharedTask : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val aar: ConfigurableFileCollection
    @get:OutputDirectory abstract val jniDir: DirectoryProperty

    @TaskAction
    fun extract() {
        val out = jniDir.get().asFile.apply { deleteRecursively(); mkdirs() }
        var n = 0
        ZipFile(aar.singleFile).use { zip ->
            for (e in zip.entries()) {
                if (e.isDirectory || !e.name.startsWith("jni/") || !e.name.endsWith("/libc++_shared.so")) continue
                val abi = e.name.split('/')[1]
                zip.getInputStream(e).use { inp -> File(out, "$abi/libc++_shared.so").apply { parentFile.mkdirs() }.outputStream().use { inp.copyTo(it) } }
                n++
            }
        }
        if (n == 0) throw GradleException("libmpv 的 AAR 里没有 libc++_shared.so 了：升级 libmpv 之前先查")
    }
}

val cxxShared = tasks.register<CxxSharedTask>("cxxSharedFromLibmpv") {
    aar.from(libmpvAar)
    jniDir.set(layout.buildDirectory.dir("generated/cxxShared"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(cxxShared, CxxSharedTask::jniDir)
    }
}






val releaseMobileMinSdk = (project.findProperty("gugaart.mobileMinSdk") as String?)?.toInt() ?: libs.versions.androidMinSdkMobile.get().toInt()
val verifyReleaseConfig = tasks.register("verifyReleaseConfig") {
    group = "verification"
    description = "发版闸门：专用证书、release BuildConfig 没有 Mock 账号、手机 minSdk 33"
    dependsOn(
        "generateMobileStandardReleaseBuildConfig",
        "generateMobileTvboxReleaseBuildConfig",
        "generateTvStandardReleaseBuildConfig",
        "generateTvTvboxReleaseBuildConfig",
    )
    val problem = keystoreProblem
    val minSdk = releaseMobileMinSdk
    val genRoot = layout.buildDirectory.dir("generated/source/buildConfig")
    doLast {
        if (problem != null) throw GradleException("release 不能打包：$problem。")
        if (minSdk != 33) throw GradleException("release 的手机 minSdk 必须是 33，现在是 $minSdk（去掉 -Pgugaart.mobileMinSdk）")
        for (variant in listOf("mobileStandard/release", "mobileTvbox/release", "tvStandard/release", "tvTvbox/release")) {
            val f = genRoot.get().dir(variant).asFileTree.matching { include("**/BuildConfig.java") }.singleFile
            val line = f.readLines().firstOrNull { "MOCK_ACCOUNT" in it } ?: throw GradleException("$variant 的 BuildConfig 里没有 MOCK_ACCOUNT 字段")
            if (!line.trimEnd().endsWith("MOCK_ACCOUNT = \"\";")) throw GradleException("$variant 的 BuildConfig.MOCK_ACCOUNT 不是空串：release 不能带 Mock 自动登录")
        }
        logger.lifecycle("verifyReleaseConfig: 专用证书在；release BuildConfig 没有 Mock 账号（4 个变体）；手机 minSdk 33")
    }
}
tasks.matching { Regex("^(assemble|bundle|package)(Mobile|Tv)(Standard|Tvbox)Release$").matches(it.name) }.configureEach { dependsOn(verifyReleaseConfig) }
