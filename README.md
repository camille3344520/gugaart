<div align="center">

<a href="https://guga.camille520.com"><img src="docs/screenshots/cover.jpg" width="100%" alt="gugaart 主页：开源的第三方 Emby 客户端，兼容 TVBox 订阅"></a>

**开源的第三方 Emby 客户端，兼容 TVBox 订阅**

支持安卓手机、安卓电视、Windows、macOS 和 iPhone（测试版）。免费，无广告。

[![最新版本](https://img.shields.io/github/v/release/camille3344520/gugaart?include_prereleases&label=%E6%9C%80%E6%96%B0%E7%89%88%E6%9C%AC&color=d8432a)](https://github.com/camille3344520/gugaart/releases)
[![下载量](https://img.shields.io/github/downloads/camille3344520/gugaart/total?label=%E4%B8%8B%E8%BD%BD&color=efe6d4&labelColor=100e0b)](https://github.com/camille3344520/gugaart/releases)
[![许可证](https://img.shields.io/github/license/camille3344520/gugaart?label=%E8%AE%B8%E5%8F%AF%E8%AF%81&color=555)](LICENSE)

### [项目主页：guga.camille520.com](https://guga.camille520.com)

[功能展示](#功能展示) · [TVBox 订阅](#tvbox-订阅) · [功能列表](#功能列表) · [下载](#下载) · [安装](#安装) · [常见问题](#常见问题) · [源码](#源码与编译)

</div>

## 功能展示

### 安卓电视

封面展开为全屏剧照详情页，返回时收回原位置。界面配色取自当前影片的海报，全部操作可用遥控器完成。

<img src="docs/screenshots/tv.webp" width="100%" alt="安卓电视：切换封面，封面展开为全屏详情页，返回首页">

### 安卓手机

点击封面打开详情页，向下滚动查看简介与分集，返回时保留首页的浏览位置。iPhone 测试版使用同一套手机界面。

<p align="center">
<img src="docs/screenshots/phone.webp" width="32%" alt="安卓手机：打开详情页，浏览分集列表，返回首页">
<img src="docs/screenshots/phone-home.webp" width="32%" alt="安卓手机首页">
<img src="docs/screenshots/phone-detail.webp" width="32%" alt="安卓手机详情页">
</p>

### Windows 与 macOS

继续观看、最近添加、媒体库、剧集、电影与动漫分栏显示，版面随窗口尺寸调整。支持鼠标、右键菜单与键盘快捷键。

<img src="docs/screenshots/desktop.webp" width="100%" alt="桌面端：滚动首页栏目，点击海报打开详情页">

### 播放器、弹幕与字幕

弹幕按季、集数、期数和播出日期自动匹配，支持综艺与多季动漫；安卓与 macOS 可开启「避开人物」，弹幕不遮挡画面中的人物。电视端打开播放设置时画面缩小并左移，面板不遮挡画面。影片没有字幕时自动查找在线字幕，优先中文，其次英文。

<img src="docs/screenshots/player.webp" width="100%" alt="安卓电视播放器：弹幕从人物后方经过，打开播放设置面板后画面缩小">

### TVBox 订阅

TVBox 版支持 TVBox 订阅，无需登录 Emby，提供安卓手机、安卓电视与 Windows 版本，可与普通版同时安装。线路列表显示所属网盘、秒播与中文字幕标记；线路失效时自动切换线路，全部失效时在其他站点查找同一影片的同一集继续播放。支持夸克、UC 与阿里云盘扫码登录播放；应用不内置任何订阅。

**Windows 版不能运行 JAR（`csp_`）爬虫站点**：这类站点只有安卓版能运行，JS 与 Python 爬虫站点各版本都不支持。Windows 版可以使用采集站（CMS）、远程站（T4）、盘搜、网盘与直播。主流订阅的站点大多是 JAR 爬虫，使用这类订阅时，Windows 版上可浏览的站点会很少或没有。

<img src="docs/screenshots/tvbox.webp" width="100%" alt="TVBox 版：在线路列表中选择线路，线路失效后自动切换到下一条">

<details>
<summary><b>静态截图</b></summary>
<br>
<table>
<tr>
<td width="50%"><img src="docs/screenshots/tv-home.webp" alt="安卓电视首页"></td>
<td width="50%"><img src="docs/screenshots/tv-detail.webp" alt="安卓电视详情页"></td>
</tr>
<tr>
<td><img src="docs/screenshots/windows-home.webp" alt="Windows 首页"></td>
<td><img src="docs/screenshots/windows-detail.webp" alt="Windows 详情页"></td>
</tr>
<tr>
<td><img src="docs/screenshots/player-danmaku.webp" alt="播放器：弹幕与播放设置面板"></td>
<td><img src="docs/screenshots/tvbox-lines.webp" alt="TVBox 版线路列表"></td>
</tr>
</table>
</details>

> 演示画面由应用实际渲染，其中的片名、海报与剧照均为虚构。

## 功能列表

| 类别 | 说明 |
|---|---|
| **片库** | 封面首页、继续观看、最近添加与分类栏目，媒体库可以调整顺序或隐藏；海报墙支持筛选、排序与随机播放 |
| **服务器** | 支持 Emby 与 Jellyfin，Jellyfin 可使用「快速连接」登录；一台服务器可以添加多条备用线路，主地址无法连接时自动改用能连接的线路；整台服务器可以设为私密 |
| **搜索** | 支持片名、单集、演员、年份与类型，支持拼音首字母；可同时搜索多台服务器 |
| **播放** | 安卓端内置 ExoPlayer、VLC 与 mpv，播放失败时依次切换；Windows、macOS 与 iPhone 使用 mpv。支持跳过片头片尾（可手动标记）、自动播放下一集、合集连续播放、随机播放、0.25 至 4 倍速与定时关闭 |
| **字幕** | 自动查找在线字幕，按影片记录字幕选择；可填写自备接口，将外文字幕实时翻译为中文 |
| **弹幕** | 支持多个弹幕服务器、手动搜索与按视频网页链接加载，提供弹幕热度条与自定义字体；需填写弹幕服务器地址 |
| **离线下载** | 安卓手机、iPhone、Windows 与 macOS 可下载原画文件和外挂字幕，支持暂停与断点续传；需服务器允许该账号下载 |
| **专辑** | 将电影与剧集归入自己的专辑，保存在当前设备 |
| **Trakt** | 使用配对码连接，自动记录观看历史，可同步到 Emby；支持追更与追更日历 |
| **备份与恢复** | 设置与服务器地址可导出为文件或备份到 WebDAV，手机、电视与电脑通用；备份不包含登录令牌 |
| **观影记录** | 观影时长统计、年度总结，10 个等级称号与 48 个特别称号 |
| **快捷键** | 桌面端：`Ctrl K`（macOS 为 `⌘K`）搜索、`F` 全屏、`V` 收藏、`W` 标记已看、`B` 开关字幕、`R` 回听 10 秒；在 Windows 上开启中文输入法时，单键快捷键仍然有效 |

## 下载

安装包发布在 [Releases](https://github.com/camille3344520/gugaart/releases/latest)：

| 设备 | 文件 | 系统要求 |
|---|---|---|
| 安卓手机 / 平板 | `gugaart-<版本>-phone.apk` | Android 12 及以上 |
| 安卓电视 / 盒子 | `gugaart-<版本>-tv.apk` | Android 9 及以上（ARM） |
| 安卓手机 · TVBox 版 | `gugaart-<版本>-phone-tvbox.apk` | Android 12 及以上 |
| 安卓电视 · TVBox 版 | `gugaart-<版本>-tv-tvbox.apk` | Android 9 及以上（ARM） |
| Windows | `gugaart-<版本>-windows.msi` | Windows 10 / 11，64 位 |
| Windows · TVBox 版 | `gugaart-<版本>-windows-tvbox.msi` | Windows 10 / 11，64 位 |
| macOS | `gugaart-<版本>-macos.dmg` | macOS 27.2 及以上，Apple 芯片 |
| iPhone（测试版） | `gugaart-<版本>-ios-unsigned.ipa` | iOS 15 及以上，**未签名**，需自行签名 |

每个版本均附带 `SHA256SUMS.txt`，校验方法见[常见问题](#常见问题)。安装包不包含任何服务器地址、账号或令牌。

## 安装

安装后的应用名称为「gugaart」，TVBox 版为「gugaart TVBox」。2.5 及以前的版本叫「咕咕嘎嘎」。

<details>
<summary><b>安卓手机</b></summary>

1. 下载并打开 `…-phone.apk`（TVBox 版为 `…-phone-tvbox.apk`）；
2. 系统提示禁止安装未知来源应用时，按提示授予安装权限。
</details>

<details>
<summary><b>安卓电视 / 盒子</b></summary>

- 将 `…-tv.apk`（TVBox 版为 `…-tv-tvbox.apk`）复制到 U 盘，在电视的文件管理器中打开并安装；
- 或通过局域网 adb 安装：

  ```
  adb connect <电视的 IP>:5555
  adb install -r gugaart-<版本>-tv.apk
  ```
</details>

<details>
<summary><b>Windows</b></summary>

- 运行 `…-windows.msi`（TVBox 版为 `…-windows-tvbox.msi`）。应用安装到当前用户目录，无需管理员权限；开始菜单中的名称为 `gugaart`（TVBox 版为 `gugaartTVBox`）。
- 安装包未使用代码签名证书。首次运行时如果出现「Windows 已保护你的电脑」，选择「更多信息」→「仍要运行」。
</details>

<details>
<summary><b>macOS</b></summary>

- 打开 `…-macos.dmg`，将「gugaart」拖入「应用程序」文件夹；从 2.5 及以前的版本更新时，再删除旧的「咕咕嘎嘎」，设置和登录信息会保留。
- 应用未经 Apple 公证，首次打开时会被系统阻止。选择「完成」后，在「系统设置 › 隐私与安全性」中找到「已阻止使用“gugaart”」，选择「仍要打开」并确认。也可在终端执行 `xattr -dr com.apple.quarantine /Applications/咕咕嘎嘎.app`。
- 更新时，应用下载并打开新的 `.dmg` 文件，随后自动退出。将新版本拖入「应用程序」文件夹完成替换，设置会保留。从 1.3.x 更新到 1.4.0 或更高版本需要重新登录一次。
</details>

<details>
<summary><b>iPhone（测试版）</b></summary>

- 在 AltStore 中添加以下软件源，添加后可自动更新与续签，无需付费开发者账号：

  ```
  https://raw.githubusercontent.com/camille3344520/gugaart/main/update/altstore/source.json
  ```
- 也可下载 `…-ios-unsigned.ipa`，使用 Sideloadly 或开发者证书自行签名安装。安装包**未签名**，未上架 App Store。
- 使用免费 Apple ID 签名的应用需每 7 天重新签名。
</details>

**首次使用**：选择「添加服务器」，填写 Emby 或 Jellyfin 服务器地址、用户名和密码。如需弹幕或更完整的影片资料，在设置中填写弹幕服务器地址与 TMDB 令牌。TVBox 版在应用内填写订阅地址，无需 Emby 服务器。

## 更新

- 应用在启动时检查新版本，也可在「设置 › 系统」中手动检查。发现新版本时提供「下载并安装」「忽略此版本」「稍后」三个选项（macOS 为「下载安装包」），不会自动下载或安装。更新后保留登录信息与设置。
- 安卓安装包使用同一证书签名，后续版本可直接覆盖安装。
- 安卓与 Windows 的普通版、TVBox 版分别更新。
- iPhone 通过 AltStore 更新；手动安装时，更新提示中的「打开发布页」用于下载新的 `.ipa` 文件。
- 更新清单带有签名，下载完成后校验 SHA-256，校验失败时不安装。检查与下载同时使用 GitHub 和国内备用线路，以签名有效的最新版本为准。

各版本的更新内容见 [Releases](https://github.com/camille3344520/gugaart/releases)。

## 常见问题

<details>
<summary><b>如何校验安装包？</b></summary>

将计算结果与同一 Release 中 `SHA256SUMS.txt` 的值进行比对：

- Windows：`certutil -hashfile <文件> SHA256`
- macOS / Linux：`shasum -a 256 <文件>`

安卓包的签名证书 SHA-256 指纹：

```
51:98:10:32:E5:0A:F5:C9:FF:3F:4E:F6:5B:BC:AF:38:58:EB:C5:1F:63:DE:41:E4:66:66:67:27:9D:7A:B8:37
```

证书指纹不一致的安装包并非由本项目发布。
</details>

<details>
<summary><b>自动查找字幕时会发送哪些信息？</b></summary>

影片没有字幕时，应用会将片名发送给在线字幕服务。该功能默认开启，可在「设置 › 字幕」中关闭「无字幕时自动搜索并下载」。
</details>

<details>
<summary><b>开始播放时如何选择字幕？</b></summary>

「设置 › 字幕」中的「默认字幕」默认为「跟随上次」，应用按影片或剧集记录上次的字幕选择；没有记录时按「首选字幕语言」的顺序选择，默认简体中文优先。该选项也可设为「自动」或「关闭」。
</details>

<details>
<summary><b>首页为何没有「综艺」栏目？</b></summary>

「综艺」栏目根据媒体库名称（包含「综艺」）或影片类型（真人秀、脱口秀、综艺等）识别内容，未识别到内容时不显示。
</details>

<details>
<summary><b>能否与旧版应用同时安装？</b></summary>

可以。本应用可与旧版「咕咕嘎嘎」原生播放器同时安装，普通版与 TVBox 版也可同时安装，登录信息与数据相互独立。
</details>

其他问题与建议请提交 [Issue](https://github.com/camille3344520/gugaart/issues)。

## 源码与编译

从 2.4.0 起，本仓库包含应用的完整源码：

- `ui/`：各端共用的界面；`shell-android/`、`shell-desktop/`、`shell-ios/`：各平台的应用外壳
- `native/`：播放内核的调用与切换、弹幕匹配与渲染、Emby 接口、多连接下载与玻璃效果，需从仓库根目录统一编译
- `third_party/`：第三方字体、着色器与数据，附许可证原文

公开源码由开发仓库导出，不包含测试代码；除许可证与出处声明外，注释已移除。

编译需要 JDK 21 与 Android SDK（仅编译桌面版时同样需要），首次构建需要联网。在仓库根目录执行：

| 目标 | 命令 | 其他要求 |
|---|---|---|
| 安卓手机 | `./gradlew :shell-android:assembleMobileStandardDebug` | TVBox 版将 `Standard` 改为 `Tvbox` |
| 安卓电视 | `./gradlew :shell-android:assembleTvStandardDebug` | 同上 |
| Windows | `./gradlew :shell-desktop:run -Pgugu.mpvDir=<目录>` | 目录中包含 `mpv.exe`；TVBox 版加 `-Pgugaart.edition=tvbox` |
| macOS | `./gradlew :shell-desktop:run -Pgugaart.android=false` | libmpv，可使用 `brew install mpv` 安装 |
| iOS | 打开 `shell-ios/xcode/Gugaart.xcodeproj` | Xcode 与 Node.js 18 或更高版本；需先运行 `native/player-apple/tools/fetch-mpvkit.sh` |

公开源码尚未进行独立构建验证，如遇问题请提交 [Issue](https://github.com/camille3344520/gugaart/issues)。自行编译的安卓版使用不同的签名，无法覆盖安装官方版本。

## 致谢

- [mpv](https://mpv.io/) / [libmpv](https://github.com/mpv-player/mpv)、[VLC](https://www.videolan.org/)、[ExoPlayer / Media3](https://github.com/androidx/media)：播放内核
- [Compose Multiplatform](https://www.jetbrains.com/compose-multiplatform/)、[Kotlin](https://kotlinlang.org/)：跨平台界面
- [Kyant Backdrop](https://github.com/Kyant0/AndroidLiquidGlass)：液态玻璃
- [Noto Serif SC](https://fonts.google.com/noto/specimen/Noto+Serif+SC)（SIL OFL 1.1）：界面字体
- [Emby](https://emby.media/)、[TMDB](https://www.themoviedb.org/)：媒体服务器与元数据

## 免责声明

本项目为第三方客户端，与 Emby、TMDB 无隶属关系，不提供任何影音内容。使用前需准备 Emby 或 Jellyfin 服务器，或 TVBox 订阅。

## 许可证

[GPL-3.0](LICENSE) © gugaart 的贡献者

第三方内容的许可证见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 与 [NOTICE.md](shell-desktop/packaging/NOTICE.md)。应用名称、图标、吉祥物与图片不在 GPL 授权范围内；安卓版使用的 ML Kit 为闭源组件。

## 赞助

赞助为自愿行为，不影响任何功能的使用。

<table>
  <tr>
    <td align="center"><img src="docs/donate/alipay.jpg" width="300" alt="支付宝赞助二维码"><br><b>支付宝</b></td>
    <td align="center"><img src="docs/donate/wechat.jpg" width="300" alt="微信赞助二维码"><br><b>微信</b></td>
  </tr>
</table>
