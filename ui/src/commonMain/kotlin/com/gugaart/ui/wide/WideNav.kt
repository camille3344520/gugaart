package com.gugaart.ui.wide

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.gugugaga.app.nav.Route
import com.gugugaga.app.session.SessionEvent
import com.gugugaga.app.ui.LocalGraph







enum class WideTab(val id: String, val label: String) {
    Home("home", "首页"),
    Discover("discover", "发现"),
    Libs("libs", "片库"),
    Me("me", "我的"),
    ;

    companion object {
        fun of(id: String?): WideTab = entries.firstOrNull { it.id == id } ?: Home
    }
}





@Stable
class WideNav(start: WideTab = WideTab.Home) {
    var tab: WideTab by mutableStateOf(start)


    var scrollPx: Float by mutableFloatStateOf(0f)


    var bleed: Boolean by mutableStateOf(false)


    var onReprint: (() -> Unit)? by mutableStateOf(null)


    var railOpen: Boolean by mutableStateOf(false)






    var sessionExpired: Boolean by mutableStateOf(false)






    var bleedBackdrop: androidx.compose.ui.graphics.ImageBitmap? by mutableStateOf(null)


    var shell: Any? = null


    fun activeTab(route: Route): WideTab? = when (route) {
        Route.Home -> tab
        Route.Discover -> WideTab.Discover
        is Route.History -> WideTab.Me
        else -> null
    }
}

val LocalWideNav = staticCompositionLocalOf { WideNav() }





@Composable
fun WatchSessionExpiry() {
    val graph = LocalGraph.current
    val nav = LocalWideNav.current
    LaunchedEffect(graph, nav) {
        nav.sessionExpired = false
        graph.session.events.collect { if (it is SessionEvent.Expired) nav.sessionExpired = true }
    }
}
