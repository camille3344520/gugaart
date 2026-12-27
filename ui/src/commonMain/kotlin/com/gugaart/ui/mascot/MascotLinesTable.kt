
package com.gugaart.ui.mascot

internal val MASCOT_LINE_TABLE: List<MascotLine> = listOf(
    MascotLine("home.resume", "第 {ep} 集 · 剩余 {remain}", null, null, null),
    MascotLine("home.resume", "第 {ep} 集 · 已看 {pct}%", null, null, null),
    MascotLine("home.unstarted", "第 {ep} 集 · 未看", null, null, null),
    MascotLine("home.movie", "剩余 {remain}", null, null, null),
    MascotLine("home.movie", "已看 {pct}%", null, null, null),
    MascotLine("home.fresh", "最近添加", null, null, null),
    MascotLine("fav.on", "已加入收藏", null, null, null),
    MascotLine("fav.off", "已取消收藏", null, null, null),
    MascotLine("played.on", "第 {ep} 集已标记为已看", null, null, null),
    MascotLine("played.off", "第 {ep} 集已标记为未看", null, null, null),
    MascotLine("detail.resume", "第 {ep} 集 · 已看至 {time}", null, null, null),
    MascotLine("detail.resume", "第 {ep} 集 · 剩余 {remain}", null, null, null),
    MascotLine("detail.next", "下一集：第 {ep} 集", null, null, null),
    MascotLine("detail.fresh", "共 {n} 集 · 未看", null, null, null),
    MascotLine("detail.partly", "共 {n} 集 · 已看 {seen} 集", null, null, null),
    MascotLine("detail.done", "共 {n} 集 · 已全部看完", null, null, null),
    MascotLine("detail.movie.resume", "已看至 {time} · 剩余 {remain}", null, null, null),
    MascotLine("search.idle", "支持片名、演员和拼音首字母", null, null, null),
    MascotLine("search.none", "请更换关键词，或使用拼音首字母", null, null, null),
    MascotLine("wall.none", "请减少筛选条件", null, null, null),
    MascotLine("offline", "请检查网络连接", null, null, null),
    MascotLine("server", "请检查服务器是否在线，或稍后重试", null, null, null),
)
