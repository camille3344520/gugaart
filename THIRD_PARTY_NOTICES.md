# 第三方声明

本仓库的代码按 GNU GPL 第 3 版发布，原文见 `LICENSE`。下列内容来自其他项目，沿用各自的许可证。
安装包里随带的播放内核和运行库另见 `shell-desktop/packaging/NOTICE.md`。

应用名称、图标、吉祥物形象和本仓库中的图片不属于 GPL 授权范围。Emby、TMDB、Trakt 等名称和商标归各自所有者。

## 源码中包含的内容

| 内容 | 位置 | 许可证 | 来源 |
|---|---|---|---|
| Lucide 图标 1.66.0（矢量路径，由脚本转成 Kotlin） | `native/designsystem/…/icons/GuguIconData.kt` | ISC；源自 Feather 的图标为 MIT | <https://lucide.dev>，原文 `third_party/lucide/LICENSE` |
| 繁简单字表（弹幕匹配） | `native/danmaku/…/match/T2sTable.kt` | opencc-js 1.4.2：MIT，Copyright (c) 2020-2021 The nk2028 Project；字表数据来自 OpenCC：Apache-2.0。改动：只留单字，改写成 Kotlin 常量 | <https://github.com/nk2028/opencc-js>、<https://github.com/BYVoid/OpenCC>，原文 `third_party/opencc-js/LICENSE`、`third_party/opencc/LICENSE` |
| 繁简单字表和拼音表（片库搜索） | `ui/…/search/SearchTables.kt`、`ui/…/data/PinyinTable.kt` | OpenCC：Apache-2.0；Unicode CLDR：Unicode License V3 | 说明和原文见 `third_party/opencc/`、`third_party/unicode/` |
| 字幕站的文件指纹和接口规则 | `ui/…/subtitle/` | MeiamSubtitles：Apache-2.0 | 说明和原文见 `third_party/meiamsub/` |
| 二维码生成 | `ui/…/qr/QrCode.kt` | MIT，Copyright (c) Project Nayuki | <https://www.nayuki.io/page/qr-code-generator-library>，原文在文件开头 |
| 画质增强着色器 Anime4K、FSR | `third_party/shaders/` | 见各目录里的 `LICENSE` | 说明见 `third_party/shaders/README.md` |
| 思源宋体、思源黑体（界面用的子集） | `third_party/fonts/` | SIL OFL 1.1 | 原文见各目录里的 `OFL.txt` |
| 霞鹜文楷 Medium 1.530（弹幕字体，子集） | `native/danmaku/…/font/danmaku_lxgw_wenkai.ttf` | SIL OFL 1.1，Copyright 2021-2026 LXGW；Copyright 2020 The Klee Project Authors | <https://github.com/lxgw/LxgwWenKai>，原文 `native/third_party/danmaku-fonts/OFL-LXGWWenKai.txt` |
| 得意黑 2.0.1（弹幕字体，子集） | `native/danmaku/…/font/danmaku_smiley_sans.ttf` | SIL OFL 1.1，Copyright (c) 2022-2024 atelierAnchor | <https://github.com/atelier-anchor/smiley-sans>，原文 `native/third_party/danmaku-fonts/OFL-SmileySans.txt` |
| 思源黑体 Noto Sans SC Medium（弹幕字体，子集） | `native/danmaku/…/font/danmaku_noto_sans_sc_medium.ttf` | SIL OFL 1.1，Copyright 2014-2021 Adobe | <https://github.com/google/fonts>，原文 `native/third_party/danmaku-fonts/OFL-NotoSansSC.txt` |
| 液态玻璃的材质、着色器和动效计算（移植并改动） | `native/designsystem/…/glass/`、`…/physics/`、`…/components/Nav.kt` | MIT，Copyright (c) 2024-2026 Sebastian Degenaar；Copyright 2025 Tim Lehmann for whynotmake.it | 文件清单和原文见 `native/NOTICE` |
| 按压与玻璃的部分参数（没有拷贝代码） | `native/designsystem/…/physics/PressConfig.kt` | Apache-2.0，Copyright 2025 Kyant | <https://github.com/Kyant0/AndroidLiquidGlass> |
| TVBox 爬虫的宿主接口（按公开签名编写，没有拷贝实现） | `ui/src/androidMain/kotlin/com/github/catvod/` | 接口来自 FongMi TV 的 catvod 模块，GPL-3.0 | <https://github.com/FongMi/TV> |

## 构建时取得、随安装包分发的内容（补充）

| 内容 | 用在 | 许可证 | 说明 |
|---|---|---|---|
| ML Kit 人像分割 16.0.0-beta6，及其依赖的 Google Play 服务组件 | 安卓安装包 | ML Kit 服务条款；Android SDK 许可协议。**闭源组件，不属于 GPL 授权范围** | 用于「弹幕避开人物」，默认关闭 |
| NextLib 1.11.1-0.18.0 | 安卓安装包 | GPL-3.0 | <https://github.com/anilbeesetti/nextlib>。构建时把其中 4 个 FFmpeg 库改名为 `libnl*.so`，以便和 libmpv 的 FFmpeg 共存；步骤在 `native/player-android/build.gradle.kts` |
| libmpv-android 1.0.0 | 安卓安装包 | 封装 MIT，所附 FFmpeg 为 GPL-3.0-or-later | <https://github.com/jarnedemeulemeester/libmpv-android>。FFmpeg n8.1 是 `libmpv.so` 调用的 7 个独立动态库（`libavcodec.so` 等） |
| LLVM libc++（`libc++_shared.so`） | 安卓安装包 | Apache-2.0 WITH LLVM-exception | 随 Android NDK 的 C++ 运行库，由 `libmpv.so`、`libvlc.so` 等调用。<https://libcxx.llvm.org> |
| Gson 2.11.0 | 安卓 TVBox 版 | Apache-2.0 | <https://github.com/google/gson> |
| mpv（`mpv.exe`） | Windows 安装包 | 按 GPL 分发 | 源码 <https://github.com/mpv-player/mpv>，构建脚本 <https://github.com/shinchiro/mpv-winbuild-cmake> |
| `d3dcompiler_43.dll` | Windows 安装包 | 微软可再发行组件，闭源 | 随 mpv 构建附带 |
