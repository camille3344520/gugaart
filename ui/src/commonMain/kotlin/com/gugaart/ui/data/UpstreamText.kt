package com.gugaart.ui.data

import com.gugugaga.core.describeEmbyError







internal val UPSTREAM_TEXTS: Map<String, String> = mapOf(

    "这一集放完了" to "本集播放完毕",
    "播完这一集" to "本集结束后",

    "mpv（FFmpeg 全能内核）" to "mpv（FFmpeg 内核）",
    "libVLC（强网络容错）" to "VLC（网络容错）",
    "VLC（网络容错内核）" to "VLC（网络容错）",

    "切换回内置播放核心" to "切换回内置播放内核",
    "播放核心意外退出" to "播放内核意外退出",
    "内置播放核心无法启动" to "内置播放内核无法启动",
    "当前播放核心无法解码此片源" to "当前播放内核无法解码此片源",
    "这台设备上没有可用的播放内核" to "本设备无可用的播放内核",

    "令牌不对（401）" to "令牌错误（401）",
    "请求太频繁（429），稍后再试" to "请求过于频繁（429），请稍后重试",
    "服务器出错" to "服务器错误",

    "服务器返回了无法识别的数据（地址可能不是 Emby 服务器）" to "服务器返回了无法识别的数据，请检查地址是否为 Emby 或 Jellyfin 服务器",
    "地址不对，不是 Emby 服务器" to "地址错误，不是 Emby 或 Jellyfin 服务器",
    "地址格式不对" to "地址格式错误",
    "连接被拒绝，检查端口" to "连接被拒绝，请检查端口",
    "访问被拒绝（403），检查令牌或服务器防火墙" to "访问被拒绝（403），请检查令牌或服务器防火墙",
    "没有填写弹幕服务器地址" to "未填写弹幕服务器地址",
    "找不到这个地址" to "无法解析地址",
    "连不上，检查地址和网络" to "无法连接，请检查地址和网络",

    "连不上弹幕服务器" to "无法连接弹幕服务器",
    "弹幕地址里的令牌不对（401）" to "弹幕地址中的令牌错误（401）",
    "弹幕服务器请求太频繁，稍后自动重试" to "弹幕服务器请求过于频繁，稍后自动重试",
    "弹幕服务器响应太慢" to "弹幕服务器响应过慢",
    "弹幕服务器响应太慢（超过 45 秒）" to "弹幕服务器响应过慢（超过 45 秒）",
    "弹幕服务器暂时取不到这一集的弹幕（上游 503 / 被限流 429），稍后再试" to "弹幕服务器暂时无法提供本集弹幕（503 / 429），请稍后重试",

    "连不上更新服务器" to "无法连接更新服务器",
    "更新清单格式不对" to "更新清单格式错误",
    "更新清单属于别的渠道，已忽略" to "更新清单属于其他渠道，已忽略",
    "已是最新（清单里没有本设备的安装包）" to "已是最新（无本设备安装包）",
    "上次检查没有完成" to "上次检查未完成",
    "这个平台不能自动安装更新" to "当前平台不支持自动安装更新",
    "没有可写入的临时目录" to "无可写入的临时目录",
    "安装失败：这个安装包与设备不兼容" to "安装失败：安装包与设备不兼容",
    "安装被系统阻止：请在系统设置里允许本应用安装应用" to "安装被系统阻止，请在系统设置中允许本应用安装应用",
    "下载的文件不见了，请重试" to "下载的文件已丢失，请重试",
    "服务器返回的片段位置不对" to "服务器返回的片段位置错误",
    "服务器没有返回数据" to "服务器未返回数据",
    "这次更新没有填写说明。" to "本次更新暂无说明",
)


internal val UPSTREAM_STARTS: List<Pair<String, String>> = listOf(
    "服务器出错（" to "服务器错误（",
    "弹幕服务器出错（" to "弹幕服务器错误（",
    "地址不对，不是弹幕服务器（" to "地址错误，非弹幕服务器（",
    "下载的大小不对（" to "下载大小不符（",
)


private val LEADS = listOf("不可用：", "下载失败：", "下载中断：", "自动下载失败：")


fun serverProblem(e: Throwable): String = upstreamText(describeEmbyError(e))


fun upstreamText(s: String): String {
    UPSTREAM_TEXTS[s]?.let { return it }
    UPSTREAM_STARTS.firstOrNull { s.startsWith(it.first) }?.let { return it.second + s.removePrefix(it.first) }
    LEADS.firstOrNull { s.startsWith(it) }?.let { return it + upstreamText(s.removePrefix(it)) }
    return s
}
