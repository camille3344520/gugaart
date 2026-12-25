package com.gugugaga.app.servers

import com.gugugaga.app.login.civilFromMillis
import com.gugugaga.app.nav.LibraryIconKind
import com.gugugaga.app.nav.libraryIconKind
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.StoredAccount
import com.gugugaga.core.StoredServer



private val KIND_LABEL = mapOf(
    LibraryIconKind.Movies to "电影",
    LibraryIconKind.TvShows to "剧集",
    LibraryIconKind.Music to "音乐",
    LibraryIconKind.MusicVideos to "音乐视频",
    LibraryIconKind.HomeVideos to "家庭视频",
    LibraryIconKind.BoxSets to "合集",
    LibraryIconKind.Playlists to "播放列表",
    LibraryIconKind.Photos to "照片",
    LibraryIconKind.Books to "图书",
    LibraryIconKind.Folder to "文件夹",
)


fun libraryKindLabel(kind: LibraryIconKind): String = KIND_LABEL.getValue(kind)

class LibraryCardModel(
    val id: String,
    val name: String,
    val kind: LibraryIconKind,

    val kindLabel: String,

    val countLabel: String? = null,
)


fun libraryCards(views: List<BaseItemDto>?): List<LibraryCardModel> {
    val out = ArrayList<LibraryCardModel>()
    for (v in views.orEmpty()) {
        if (v.id.isEmpty() || v.name.isEmpty()) continue
        val kind = libraryIconKind(v.collectionType)
        out += LibraryCardModel(v.id, v.name, kind, libraryKindLabel(kind), v.childCount?.takeIf { it != 0 }?.let { "$it 项" })
    }
    return out
}

enum class ServerStatusTone { Neutral, Success, Warning, Danger }

class StatusView(val tone: ServerStatusTone, val text: String)

sealed interface ServerStatus {
    data object Checking : ServerStatus
    data class Online(val latencyMs: Long, val version: String? = null) : ServerStatus
    data object Offline : ServerStatus
}


fun describeServerStatus(s: ServerStatus): StatusView = when (s) {
    ServerStatus.Checking -> StatusView(ServerStatusTone.Neutral, "正在检测…")
    ServerStatus.Offline -> StatusView(ServerStatusTone.Danger, "无法连接")
    is ServerStatus.Online -> {
        val ms = maxOf(0L, s.latencyMs)
        StatusView(if (ms >= 600) ServerStatusTone.Warning else ServerStatusTone.Success, "在线 · $ms ms${s.version?.takeIf { it.isNotEmpty() }?.let { " · v$it" } ?: ""}")
    }
}


fun pickServerAccount(server: StoredServer): StoredAccount? =
    server.accounts.firstOrNull { it.userId == server.activeUserId } ?: server.accounts.firstOrNull()





fun relativeTimeZh(ts: Long?, now: Long, zoneOffsetMs: (Long) -> Long = { 0L }): String {
    if (ts == null || ts <= 0) return ""
    val diff = maxOf(0L, now - ts)
    val min = diff / 60_000
    if (min < 1) return "刚刚"
    if (min < 60) return "$min 分钟前"
    val h = min / 60
    if (h < 24) return "$h 小时前"
    val d = h / 24
    if (d == 1L) return "昨天"
    if (d < 7) return "$d 天前"
    val (_, month, day) = civilFromMillis(ts + zoneOffsetMs(ts))
    return "${month}月${day}日"
}
