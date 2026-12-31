package com.gugaart.ui.screens.settings

import com.gugugaga.ds.theme.UiMode










data class LicenseEntry(val name: String, val license: String, val note: String? = null)


data class LicenseGroup(val title: String, val english: String, val entries: List<LicenseEntry>, val note: String? = null)


enum class LicensePlatform { Windows, MacOS, Ios, Android }

object OpenSourceLicenses {

    const val KEY = "licenses"


    const val APP_SOURCE = "github.com/camille3344520/gugaart"


    fun platformOf(platformLabel: String, uiMode: UiMode, macHost: Boolean): LicensePlatform = when {
        platformLabel.startsWith("macOS") -> LicensePlatform.MacOS
        platformLabel.startsWith("iOS") -> LicensePlatform.Ios
        platformLabel.startsWith("Android") -> LicensePlatform.Android
        platformLabel.startsWith("Windows") -> LicensePlatform.Windows
        uiMode == UiMode.Desktop -> if (macHost) LicensePlatform.MacOS else LicensePlatform.Windows
        else -> LicensePlatform.Android
    }


    const val INTRO = "以下为本版本随附的第三方组件及其许可证。GPL / LGPL 组件的源码可从各行所列的上游地址获取。"


    fun footer(p: LicensePlatform): String? = when (p) {
        LicensePlatform.Windows -> "完整声明见安装目录下的 app/resources/NOTICE.md。"
        LicensePlatform.MacOS -> "完整声明（含将静态库链接为 libmpv.dylib 的命令）见 gugaart.app/Contents/app/resources/NOTICE.md。"
        else -> null
    }





    fun groups(p: LicensePlatform, iosPlayer: Boolean = false, tvbox: Boolean = false): List<LicenseGroup> = listOfNotNull(
        LicenseGroup("本应用", "THIS APP", listOf(LicenseEntry("gugaart", "GPL-3.0", "完整源码 · $APP_SOURCE"))),
        engine(p, iosPlayer),
        LicenseGroup("运行库与组件", "RUNTIME", runtime(p, tvbox)),
    )

    private fun engine(p: LicensePlatform, iosPlayer: Boolean): LicenseGroup? = when (p) {
        LicensePlatform.Windows -> LicenseGroup(
            "播放内核", "ENGINE",
            listOf(
                LicenseEntry("mpv", "GPL-2.0-or-later（以 -Dgpl=false 构建的是 LGPL-2.1-or-later）", "mpv.io · 源码 github.com/mpv-player/mpv"),
                LicenseEntry("FFmpeg", "LGPL-2.1-or-later / GPL-2.0-or-later", "ffmpeg.org"),
                LicenseEntry("libass", "ISC", "github.com/libass/libass"),
                LicenseEntry("libplacebo", "LGPL-2.1-or-later", "code.videolan.org/videolan/libplacebo"),
                LicenseEntry("dav1d", "BSD-2-Clause", "code.videolan.org/videolan/dav1d"),

                LicenseEntry("d3dcompiler_43.dll", "微软可再发行组件", "闭源组件，不属于 GPL 授权范围 · Direct3D 着色器编译器，随 mpv 构建附带 · © Microsoft Corporation"),
            ) + SHADERS,
            note = "安装包的 resources/mpv/ 目录包含未经修改的 mpv.exe 及其 DLL，应用将其作为独立程序启动。" +
                "所附二进制的确切条款以其构建来源为准，见同一目录的 BUNDLE.json（source、version、sha256）。",
        )
        LicensePlatform.MacOS -> LicenseGroup(
            "播放内核", "ENGINE", MPVKIT + SHADERS,
            note = "应用包内的 libmpv.dylib 由 MPVKit 1.0.0（GPL 构建）各仓库正式发布的静态库链接而成，整体按 GNU GPL 第 3 版或更新版本分发" +
                "（与本应用相同）。二进制出自 github.com/mpvkit 下各仓库的正式发布；各库的源码可从各行所列的上游地址获取。",
        )
        LicensePlatform.Ios -> if (!iosPlayer) null else LicenseGroup(
            "播放内核", "ENGINE", MPVKIT.filter { it.name !in NOT_IN_IOS } + SHADERS,
            note = "应用链接的 libmpv 来自 MPVKit 1.0.0（GPL 构建），整体按 GNU GPL 第 3 版或更新版本分发（与本应用相同）。" +
                "二进制出自 github.com/mpvkit 下各仓库的正式发布；各库的源码可从各行所列的上游地址获取。",
        )

        LicensePlatform.Android -> LicenseGroup(
            "播放内核", "ENGINE",
            listOf(
                LicenseEntry("Media3 ExoPlayer", "Apache-2.0", "github.com/androidx/media"),
                LicenseEntry("NextLib", "GPL-3.0", "ExoPlayer 的 FFmpeg 解码器 · github.com/anilbeesetti/nextlib"),

                LicenseEntry(
                    "libmpv-android", "GPL-3.0-or-later",
                    "libmpv.so 整体按 GPL-3.0-or-later 分发：封装 MIT，mpv 0.41 是 LGPL-2.1-or-later，但同包的 FFmpeg n8.1 以 " +
                        "--enable-gpl --enable-version3 构建 · dev.jdtech.mpv:libmpv 1.0.0 · github.com/jarnedemeulemeester/libmpv-android",
                ),
                LicenseEntry(
                    "libVLC", "LGPL-2.1-or-later",
                    "整体含 GPL-2.0-or-later 组件：libvlc.so 静态链接 a52dec（liba52）、faad2（GPL-2.0-or-later）和 GnuTLS / Nettle / Hogweed / GMP（LGPL）；" +
                        "其中的 FFmpeg 4.4.5 是 LGPL 构建 · libvlc-all 3.6.2 · code.videolan.org/videolan/vlc-android",
                ),

                LicenseEntry(
                    "FFmpeg（libmpv-android 附带）", "GPL-3.0-or-later",
                    "n8.1，由 libmpv.so 调用的独立动态库 libavcodec、libavdevice、libavfilter、libavformat、libavutil、libswresample、libswscale · ffmpeg.org",
                ),
                LicenseEntry("FFmpeg（NextLib 附带）", "LGPL-3.0-or-later", "9.0.1，已更名为 libnl*.so · ffmpeg.org"),
                LicenseEntry("LLVM libc++", "Apache-2.0 WITH LLVM-exception", "C++ 运行库 libc++_shared.so，随 Android NDK，由 libmpv.so、libvlc.so 等调用 · libcxx.llvm.org"),
                LicenseEntry("libplacebo", "LGPL-2.1-or-later", "静态链接于 libmpv.so · code.videolan.org/videolan/libplacebo"),
                LicenseEntry("FriBidi", "LGPL-2.1-or-later", "1.0.16（NextLib） · github.com/fribidi/fribidi"),
                LicenseEntry("a52dec（liba52）、faad2", "GPL-2.0-or-later", "静态链接于 libvlc.so · code.videolan.org/videolan/vlc-android"),
                LicenseEntry("GnuTLS", "LGPL-2.1-or-later", "gnutls.org"),
                LicenseEntry("Nettle、Hogweed", "LGPL-3.0-or-later 或 GPL-2.0-or-later", "lysator.liu.se/~nisse/nettle"),
                LicenseEntry("GMP", "LGPL-3.0-or-later 或 GPL-2.0-or-later", "gmplib.org"),
                LicenseEntry("Mbed TLS", "Apache-2.0 或 GPL-2.0-or-later", "github.com/Mbed-TLS/mbedtls"),
                LicenseEntry("FreeType", "FreeType License（FTL）或 GPL-2.0", "freetype.org"),
                LicenseEntry("libass", "ISC", "github.com/libass/libass"),
                LicenseEntry("dav1d", "BSD-2-Clause", "code.videolan.org/videolan/dav1d"),
                LicenseEntry("其他宽松许可组件", "MIT / zlib 等宽松许可", "fontconfig、HarfBuzz、expat、libunibreak、libxml2"),
            ) + SHADERS,
        )
    }







    val NOT_IN_IOS = setOf("LuaJIT", "OpenSSL（libssl、libcrypto）")






    val MPVKIT: List<LicenseEntry> = listOf(
        LicenseEntry("mpv（libmpv）", "GPL-2.0-or-later（GPL 构建）", "0.41.0 + MPVKit 的补丁 · mpv.io"),
        LicenseEntry("FFmpeg", "GPL-2.0-or-later（GPL 构建；部分文件 LGPL-2.1-or-later）", "n8.1.2 · ffmpeg.org"),
        LicenseEntry("libass", "ISC", "0.17.5 · github.com/libass/libass"),
        LicenseEntry("FreeType", "FreeType License（FTL）", "libass-build 0.17.5 · freetype.org"),
        LicenseEntry("FriBidi", "LGPL-2.1-or-later", "libass-build 0.17.5 · github.com/fribidi/fribidi"),
        LicenseEntry("HarfBuzz", "MIT（Old MIT）", "libass-build 0.17.5 · harfbuzz.github.io"),
        LicenseEntry("libunibreak", "zlib", "libass-build 0.17.5 · github.com/adah1972/libunibreak"),
        LicenseEntry("libplacebo", "LGPL-2.1-or-later", "7.360.1 · code.videolan.org/videolan/libplacebo"),
        LicenseEntry("MoltenVK", "Apache-2.0", "1.4.2 · github.com/KhronosGroup/MoltenVK"),
        LicenseEntry("shaderc（含 glslang、SPIRV-Tools）", "Apache-2.0（glslang 另有 BSD-3-Clause 等）", "2025.5.0 · github.com/google/shaderc"),
        LicenseEntry("Little CMS 2", "MIT", "2.17.0 · littlecms.com"),
        LicenseEntry("libdovi", "MIT", "3.3.2 · github.com/quietvoid/dovi_tool"),
        LicenseEntry("dav1d", "BSD-2-Clause", "1.5.3 · code.videolan.org/videolan/dav1d"),
        LicenseEntry("GnuTLS", "LGPL-2.1-or-later", "3.8.11 · gnutls.org"),
        LicenseEntry("Nettle、Hogweed", "LGPL-3.0-or-later 或 GPL-2.0-or-later", "gnutls-build 3.8.11 · lysator.liu.se/~nisse/nettle"),
        LicenseEntry("GMP", "LGPL-3.0-or-later 或 GPL-2.0-or-later", "gnutls-build 3.8.11 · gmplib.org"),
        LicenseEntry("libsmbclient（Samba）", "GPL-3.0-or-later", "4.15.13 · samba.org"),
        LicenseEntry("libbluray", "LGPL-2.1-or-later", "1.4.0 · videolan.org/developers/libbluray.html"),
        LicenseEntry("uavs3d", "BSD-3-Clause", "1.2.1 · github.com/uavs3/uavs3d"),
        LicenseEntry("uchardet", "MPL-1.1 或 GPL-2.0-or-later 或 LGPL-2.1-or-later", "0.0.8 · freedesktop.org/wiki/Software/uchardet"),
        LicenseEntry("LuaJIT", "MIT", "2.1.0 · luajit.org"),
    )


    val SHADERS: List<LicenseEntry> = listOf(
        LicenseEntry("Anime4K", "MIT", "v4.0.1 · github.com/bloc97/Anime4K"),
        LicenseEntry("FSR（FidelityFX Super Resolution）", "MIT", "v1.0.2 · gist.github.com/agyild/82219c545228d70c5604f865ce0b0ce5"),
    )






    private fun runtime(p: LicensePlatform, tvbox: Boolean): List<LicenseEntry> {
        val desktop = p == LicensePlatform.Windows || p == LicensePlatform.MacOS
        val android = p == LicensePlatform.Android
        return listOfNotNull(
            LicenseEntry("Java 运行时", "GPL-2.0 with the Classpath Exception", "OpenJDK，jlink 裁剪 · openjdk.org").takeIf { desktop },
            LicenseEntry(
                "运行时附带的图形库",
                "各按其许可证",
                "FreeType（FTL 或 GPL-2.0）；HarfBuzz、Brotli、Little CMS 2、GIFLIB（MIT）；GLib、libintl、Graphite2（LGPL-2.1-or-later）；" +
                    "PCRE2（BSD-3-Clause）；libpng（libpng License）；libjpeg-turbo（IJG / BSD-3-Clause）",
            ).takeIf { p == LicensePlatform.MacOS },
            LicenseEntry("Kotlin 标准库、kotlinx.coroutines / serialization / io / atomicfu", "Apache-2.0"),
            if (android) LicenseEntry("Jetpack Compose、AndroidX", "Apache-2.0")
            else LicenseEntry("Compose Multiplatform、Skiko（Skia 绑定）", "Apache-2.0（Skia：BSD-3-Clause）"),
            LicenseEntry("ICU 数据（icudtl.dat）", "Unicode-3.0", "随 Skiko 附带 · © Unicode, Inc. · unicode.org/license.txt").takeIf { p == LicensePlatform.Windows },
            LicenseEntry(if (p == LicensePlatform.Ios) "Ktor client、Okio" else "Ktor client、OkHttp、Okio", "Apache-2.0"),

            LicenseEntry("SLF4J API", "MIT", "Ktor 使用的日志接口 · Copyright (c) 2004-2022 QOS.ch Sarl · slf4j.org").takeIf { p != LicensePlatform.Ios },
            LicenseEntry("JNA", "Apache-2.0 或 LGPL-2.1-or-later（双许可）", "github.com/java-native-access/jna").takeIf { desktop },
            LicenseEntry(if (desktop) "JetBrains annotations、JBR API、JSpecify" else "JetBrains annotations、JSpecify", "Apache-2.0").takeIf { p != LicensePlatform.Ios },
            LicenseEntry("Guava", "Apache-2.0", "Media3 的依赖 · github.com/google/guava").takeIf { android },
            LicenseEntry("Kyant backdrop / shapes", "Apache-2.0", "github.com/Kyant0/AndroidLiquidGlass"),

            LicenseEntry(
                "Google ML Kit 人像分割（含 Google Play 服务组件）", "ML Kit 服务条款；Android SDK 许可协议",
                "闭源组件，不属于 GPL 授权范围 · 16.0.0-beta6 · 用于「弹幕避开人物」，默认关闭 · developers.google.com/ml-kit",
            ).takeIf { android },
            LicenseEntry("Gson", "Apache-2.0", "2.11.0 · github.com/google/gson").takeIf { android && tvbox },
            LicenseEntry("TVBox 爬虫的宿主接口", "GPL-3.0", "按 FongMi TV 公开的接口签名编写，不含其实现 · github.com/FongMi/TV").takeIf { android && tvbox },
            LicenseEntry(
                "液态玻璃着色器",
                "MIT",
                "移植自 liquid_glass_widgets（Copyright (c) 2024–2026 Sebastian Degenaar）、liquid_glass_renderer（Copyright 2025 Tim Lehmann for whynotmake.it）",
            ),

            LicenseEntry("MeiamSubtitles（字幕搜索）", "Apache-2.0", "迅雷 / 射手的指纹算法与接口用法，移植并改动 · Copyright Meiam · github.com/91270/MeiamSubtitles"),

            LicenseEntry("OpenCC 繁简字表（媒体库搜索）", "Apache-2.0", "TSCharacters 单字表，改写为 Kotlin 常量 · github.com/BYVoid/OpenCC"),

            LicenseEntry("opencc-js 繁简字表（弹幕匹配）", "MIT（字表数据来自 OpenCC：Apache-2.0）", "1.4.2，仅保留单字，改写为 Kotlin 常量 · Copyright (c) 2020-2021 The nk2028 Project · github.com/nk2028/opencc-js"),
            LicenseEntry("Unicode CLDR 拼音数据（媒体库搜索）", "Unicode-3.0", "ICU Han-Latin 转写的每字读音，去掉声调 · © Unicode, Inc. · unicode.org/license.txt"),
            LicenseEntry("二维码生成 QR Code generator", "MIT", "Copyright (c) Project Nayuki · nayuki.io/page/qr-code-generator-library"),
            LicenseEntry("Lucide 图标", "ISC", "矢量路径 · lucide.dev"),
            LicenseEntry("思源宋体子集 Noto Serif SC", "SIL Open Font License 1.1", "界面字体"),
            LicenseEntry("思源黑体子集 Noto Sans SC", "SIL Open Font License 1.1", if (p == LicensePlatform.Ios) "弹幕字体（Medium）、内嵌字幕字体（Regular）" else "弹幕字体（Medium）"),

            LicenseEntry("霞鹜文楷子集 LXGW WenKai", "SIL Open Font License 1.1", "弹幕字体（Medium 1.530） · Copyright 2021-2026 LXGW；2020 The Klee Project Authors · github.com/lxgw/LxgwWenKai"),
            LicenseEntry("得意黑子集 Smiley Sans", "SIL Open Font License 1.1", "弹幕字体（2.0.1） · Copyright (c) 2022-2024 atelierAnchor · github.com/atelier-anchor/smiley-sans"),

            LicenseEntry("站酷快乐体 ZCOOL KuaiLe", "SIL Open Font License 1.1", "字幕 / 弹幕字体，选用时下载 · Copyright 2018 The ZCOOL KuaiLe Project Authors"),
        )
    }
}
