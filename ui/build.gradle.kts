import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// :ui —— 「咕嘎画报」界面层，三端共用（docs/adr/0001-architecture.md §4）。
// 只放界面：主题 token、画报组件、各界面。逻辑（会话、设置、查询缓存、播放控制、弹幕、Emby 接口）全部来自上游的 :app / :core / :danmaku，
// 玻璃来自上游的 :designsystem。这里【不】写平台分支，只按 UiMode { Phone, Desktop, Tv } 分版式。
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
    // M3-3：iOS（iPhone + Apple 芯片的模拟器）。开不开由 settings.gradle.kts 定（macOS 主机 + 上游有 iOS 目标）；jvmShared 不挂到 iOS。
    if (iosTargets) {
        iosArm64()
        iosSimulatorArm64()
    }

    sourceSets {
        commonMain.dependencies {
            // 上游：AppGraph / 会话 / 设置 / 导航模型 / 查询缓存 / 图片加载 / PlayController；api 把 :designsystem :core :danmaku 一起带出来
            api(project(":app"))
            implementation(libs.compose.components.resources)
        }
        // TVBox jar 爬虫的宿主类（com.github.catvod.crawler.Spider.safeDns 返回 okhttp3.Dns）要在编译时看到 okhttp；
        // okhttp 本来就经上游 :core 的 Ktor 引擎在安卓包里（版本跟上游），这里只是让 :ui 的安卓代码编译得到它，不新增版本
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        // 桌面和安卓共用的 JVM 代码（不是界面分支）：弹幕中转在本机回环上的小 HTTP 服务（danmaku/LoopbackRelayHost.kt）
        val jvmShared by creating { dependsOn(commonMain.get()) }
        getByName("desktopMain").dependsOn(jvmShared)
        getByName("androidMain").dependsOn(jvmShared)
        // iOS：上面手写了 dependsOn，默认的层级模板就不套了，iosMain / iosTest 也手写（两个 iOS 目标共用）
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

// 资源 = 自己的 composeResources + 宋体子集（界面）+ 黑体子集（iOS 字幕）（third_party/fonts/*/subset → files/fonts/）。
// 字体只在 third_party/ 里存一份（带着授权和收录表），构建时合进资源目录；docs/decisions.md Q3。
val gugaResources = tasks.register<Sync>("gugaResources") {
    from(layout.projectDirectory.dir("src/commonMain/composeResources"))
    from(rootProject.layout.projectDirectory.dir("third_party/fonts/noto-serif-sc/subset")) {
        include("*.ttf", "OFL.txt")
        into("files/fonts")
    }
    // iOS 内嵌字幕的黑体（Noto Sans SC Regular 子集，docs/decisions.md Q3）：同进 files/fonts/；OFL 改名避免与宋体的撞名。
    from(rootProject.layout.projectDirectory.dir("third_party/fonts/noto-sans-sc/subset")) {
        include("*.ttf", "OFL.txt")
        rename("OFL.txt", "OFL-NotoSansSC.txt")
        into("files/fonts")
    }
    // 画质增强着色器（Anime4K / FSR）：third_party/shaders → files/shaders/（照 fonts 先例；原件与许可证见 third_party/shaders/README.md）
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

// commonTest 也在 iOS 模拟器上跑（`:ui:iosSimulatorArm64Test --tests "*Ed25519*"`：iPhone 的更新清单验签）；`-Pgugu.ios.simulator=<udid 或名字>`
// 选模拟器（和 :shell-ios、上游同一个属性）。iOS 模拟器上跑 commonTest 时没有类路径：录下来的样本
// （src/commonTest/resources）按绝对路径读，目录经 simctl 的 SIMCTL_CHILD_<X> 交给测试进程（和上游 core 同一个做法；
// 字幕搜索的解析测试用，docs/subtitle-search.md §9）。
tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
    providers.gradleProperty("gugu.ios.simulator").orNull?.let { device.set(it) }
    environment("SIMCTL_CHILD_GUGAART_TEST_RESOURCES", layout.projectDirectory.dir("src/commonTest/resources").asFile.absolutePath)
}

tasks.withType<Test>().configureEach {
    // 界面测试才出截图：-Pgugaart.shots=<目录>
    providers.gradleProperty("gugaart.shots").orNull?.let { systemProperty("gugaart.shots", it) }
    // 带 Mock 的集成测试：不给就 SKIPPED（和上游同一个约定）
    providers.gradleProperty("gugu.mock.url").orNull?.let { systemProperty("gugu.mock.url", it) }
    // 三台 Mock 的服务器切换验收（任务 A1）：不给就 SKIPPED
    providers.gradleProperty("gugaart.mockServers").orNull?.let { systemProperty("gugaart.mockServers", it) }
    providers.gradleProperty("gugaart.mockOffline").orNull?.let { systemProperty("gugaart.mockOffline", it) }
    // 用户真实服务器的离屏实拍（只读；运行时读仓库根的 .env）：默认不跑，-Pgugaart.realEmby=true 才跑
    providers.gradleProperty("gugaart.realEmby").orNull?.let { systemProperty("gugaart.realEmby", it) }
    // 只读复现探针（SearchReproTest）在 worktree 里向上找不到主检出的 .env：-Pgugaart.envFile=<文件> 指给它（测试自己读，值不打印）
    providers.gradleProperty("gugaart.envFile").orNull?.let { systemProperty("gugaart.envFile", it) }
    // 换一个数据包（README 截图用 scripts/art/mock-pack.py 生成的全虚构数据包）：-Pgugaart.fixture=<目录>
    providers.gradleProperty("gugaart.fixture").orNull?.let { systemProperty("gugaart.fixture", it) }
    // 弹幕判定的在线核验（DanmakuOnlineProbeTest，只读迅雷公开接口）：-Pgugaart.dmProbe=<.tmp 下的目录>，查询词 -Pgugaart.dmQueries=词1|词2
    providers.gradleProperty("gugaart.dmProbe").orNull?.let { systemProperty("gugaart.dmProbe", it) }
    providers.gradleProperty("gugaart.dmQueries").orNull?.let { systemProperty("gugaart.dmQueries", it) }
    // TVBox 联网冒烟探针：不给就 SKIPPED，-Ptvbox.live=<订阅地址> 才跑
    providers.gradleProperty("tvbox.live").orNull?.let {
        systemProperty("tvbox.live", it)
        testLogging {
            events("passed", "skipped", "failed")
            showStandardStreams = true
        }
    }
    // 盘搜联网冒烟探针：不给就 SKIPPED，-Ptvbox.pansou=<siteUrl> 才跑
    providers.gradleProperty("tvbox.pansou").orNull?.let {
        systemProperty("tvbox.pansou", it)
        testLogging {
            events("passed", "skipped", "failed")
            showStandardStreams = true
        }
    }
    // 网盘扫码的真服务冒烟（PanLiveSmokeTest，匿名取二维码 + 查一次状态，不登录）：-Ptvbox.pan.live=true 才跑
    providers.gradleProperty("tvbox.pan.live").orNull?.let { systemProperty("tvbox.pan.live", it) }
    maxHeapSize = "2g"
    // 每 6 个测试类换一个新的测试 JVM（用户 2026-11-15：一个测试 JVM 涨到 16 GB，把机器 OOM 了）。
    // 堆只有 2 GB，涨的是本机内存：每一帧离屏渲染的整屏快照 / 位图是 Skia 的本机内存，Java 堆几乎不长、垃圾回收很少跑，
    // 全量 40 多个类、几百个测试在同一个 JVM 里跑完会一直攒着。换 JVM = 这些本机内存整块还给系统；多出的启动开销每次几秒。
    forkEvery = 6
}

// 性能排查（1.5.1）：-Pgugaart.composeReports=true 才出 Compose 编译器的报告 / 指标（build/compose_reports、build/compose_metrics，
// 哪些参数不稳定、哪些函数不可跳过）；平时不出。报告不算编译的输出，构建缓存命中时不会生成：要配 `:ui:compileKotlinDesktop --rerun`。
if (providers.gradleProperty("gugaart.composeReports").orNull == "true") {
    composeCompiler {
        reportsDestination = layout.buildDirectory.dir("compose_reports")
        metricsDestination = layout.buildDirectory.dir("compose_metrics")
    }
}
