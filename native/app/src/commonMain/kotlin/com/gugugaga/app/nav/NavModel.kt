package com.gugugaga.app.nav

import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.theme.UiMode







typealias NavKey = String

object NavKeys {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SERVERS = "servers"
    const val SEARCH = "search"
    const val FAVORITES = "favorites"
    const val SETTINGS = "settings"
    fun library(id: String): NavKey = "lib:$id"
    fun isLibrary(key: NavKey) = key.startsWith("lib:")
}

enum class LibraryIconKind { Movies, TvShows, Music, MusicVideos, HomeVideos, BoxSets, Playlists, Photos, Books, Folder }


fun libraryIconKind(collectionType: String?): LibraryIconKind = when (collectionType) {
    "movies" -> LibraryIconKind.Movies
    "tvshows" -> LibraryIconKind.TvShows
    "music" -> LibraryIconKind.Music
    "musicvideos" -> LibraryIconKind.MusicVideos
    "homevideos" -> LibraryIconKind.HomeVideos
    "boxsets" -> LibraryIconKind.BoxSets
    "playlists" -> LibraryIconKind.Playlists
    "photos" -> LibraryIconKind.Photos
    "books" -> LibraryIconKind.Books
    else -> LibraryIconKind.Folder
}


enum class NavLayout { Top, Bottom }

fun navLayoutFor(mode: UiMode): NavLayout = if (mode == UiMode.Phone) NavLayout.Bottom else NavLayout.Top

data class NavEntry(val key: NavKey, val label: String, val kind: LibraryIconKind? = null)


data class NavLibrary(val id: String, val name: String?, val collectionType: String?)





fun topMenuEntries(views: List<NavLibrary> = emptyList()): List<NavEntry> =
    listOf(NavEntry(NavKeys.HOME, "首页")) +
        views.map { NavEntry(NavKeys.library(it.id), it.name ?: "媒体库", libraryIconKind(it.collectionType)) } +
        listOf(
            NavEntry(NavKeys.SEARCH, "搜索"),
            NavEntry(NavKeys.FAVORITES, "收藏"),
            NavEntry(NavKeys.HISTORY, "记录"),
            NavEntry(NavKeys.SETTINGS, "设置"),
        )


enum class MobileTab(val key: String, val label: String, val icon: GuguIcon) {
    Home("home", "首页", GuguIcon.House),
    History("history", "记录", GuguIcon.History),
    Servers("servers", "服务器", GuguIcon.Server),
    Settings("settings", "设置", GuguIcon.Settings),
}

val MOBILE_TABS: List<MobileTab> = MobileTab.entries.toList()





fun mobileTabForPath(pathname: String): MobileTab? = when {
    pathname == "/" || pathname == "" -> MobileTab.Home
    pathname.startsWith("/discover") -> MobileTab.Home
    pathname.startsWith("/history") -> MobileTab.History
    pathname.startsWith("/servers") || pathname.startsWith("/library/") || pathname.startsWith("/browse/favorites") -> MobileTab.Servers
    pathname.startsWith("/settings") -> MobileTab.Settings
    else -> null
}





fun isDetailPath(pathname: String): Boolean = pathname.startsWith("/item/")


fun isSearchPath(pathname: String): Boolean = Regex("^/search(/|$)").containsMatchIn(pathname)

fun isDiscoverPath(pathname: String): Boolean = Regex("^/discover(/|$)").containsMatchIn(pathname)






fun resolveMobileTab(pathname: String, last: MobileTab?): MobileTab? {
    if (isSearchPath(pathname)) return null
    return mobileTabForPath(pathname) ?: last ?: MobileTab.Home
}

fun pathForMobileTab(tab: MobileTab): String = when (tab) {
    MobileTab.Home -> Paths.home()
    MobileTab.History -> Paths.history()
    MobileTab.Servers -> Paths.servers()
    MobileTab.Settings -> Paths.settings()
}


fun tabDirection(from: MobileTab?, to: MobileTab?): Int {
    if (from == null || to == null || from == to) return 0
    return if (MOBILE_TABS.indexOf(to) > MOBILE_TABS.indexOf(from)) 1 else -1
}


fun navKeyForPath(pathname: String): NavKey? {
    if (pathname == "/" || pathname == "") return NavKeys.HOME
    if (pathname.startsWith("/discover")) return NavKeys.HOME
    Regex("^/library/([^/]+)").find(pathname)?.groupValues?.get(1)?.let { return NavKeys.library(it) }
    return when {
        pathname.startsWith("/search") -> NavKeys.SEARCH
        pathname.startsWith("/history") -> NavKeys.HISTORY
        pathname.startsWith("/servers") -> NavKeys.SERVERS
        pathname.startsWith("/browse/favorites") -> NavKeys.FAVORITES
        pathname.startsWith("/settings") -> NavKeys.SETTINGS
        else -> null
    }
}


fun pathForNavKey(key: NavKey): String = when (key) {
    NavKeys.HOME -> Paths.home()
    NavKeys.SEARCH -> Paths.search()
    NavKeys.HISTORY -> Paths.history()
    NavKeys.SERVERS -> Paths.servers()
    NavKeys.FAVORITES -> Paths.browse(BrowseKind.Favorites)
    NavKeys.SETTINGS -> Paths.settings()
    else -> Paths.library(key.removePrefix("lib:"))
}


fun pageTitleForPath(pathname: String, views: List<NavLibrary> = emptyList()): String {
    val key = navKeyForPath(pathname)
    if (pathname.startsWith("/discover")) return "发现"
    return when {
        key == NavKeys.HOME -> "首页"
        key == NavKeys.SEARCH -> "搜索"
        key == NavKeys.HISTORY -> "记录"
        key == NavKeys.SERVERS -> "服务器"
        key == NavKeys.FAVORITES -> "收藏"
        key == NavKeys.SETTINGS -> "设置"
        key != null && NavKeys.isLibrary(key) -> views.firstOrNull { NavKeys.library(it.id) == key }?.name ?: "媒体库"
        pathname.startsWith("/item/") -> "详情"
        else -> "咕咕嘎嘎"
    }
}






fun isRootPath(pathname: String, layout: NavLayout = NavLayout.Top): Boolean {

    if (pathname == "/" || Regex("^/(search|history|servers)(/|$)").containsMatchIn(pathname) ||
        Regex("^/settings/?$").containsMatchIn(pathname) || Regex("^/browse/favorites/?$").containsMatchIn(pathname)
    ) return true

    if (Regex("^/discover/?$").containsMatchIn(pathname)) return true
    return layout != NavLayout.Bottom && Regex("^/library/[^/]+/?$").containsMatchIn(pathname)
}






fun showsBack(pathname: String, canGoBack: Boolean, layout: NavLayout = NavLayout.Top): Boolean {
    if (pathname == "/" || pathname == "" || Regex("^/discover/?$").containsMatchIn(pathname)) return false
    return canGoBack || !isRootPath(pathname, layout)
}





fun pageTransitionKey(pathname: String): String {
    if (pathname == "/" || pathname == "") return "home"
    val seg = pathname.split('/').getOrNull(1) ?: ""
    return seg.ifEmpty { "home" }
}






fun isImmersiveRoute(route: Route): Boolean = route is Route.Home || route is Route.Item || route is Route.Discover


fun isPlayerRoute(route: Route): Boolean = route is Route.Play


fun safeReturnPath(from: String?): String {
    if (from == null || !from.startsWith("/") || from.startsWith("//") || from.startsWith("/login")) return "/"
    if (from == "/discover" || from.startsWith("/discover?") || from.startsWith("/discover/")) return "/"
    return from
}





fun scrollRestoreKey(pathname: String, entryKey: String): String =
    if (isRootPath(pathname, NavLayout.Bottom) && !pathname.startsWith("/search")) "tab:$pathname" else entryKey
