package com.gugugaga.app.nav

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue









@Stable
class NavController(initial: Route = Route.Home, private val layout: () -> NavLayout = { NavLayout.Top }) {

    class Entry(val route: Route, val key: Long) {
        override fun toString(): String = "Entry(${route.path})"
    }

    private var seq = 0L
    private val stack = mutableStateListOf(Entry(initial, seq++))

    val current: Entry get() = stack.last()
    val route: Route get() = current.route
    val path: String get() = route.path


    val pathname: String get() = splitPath(path).first

    val depth: Int get() = stack.size
    val canGoBack: Boolean get() = stack.size > 1

    var lastTab by mutableStateOf<MobileTab?>(mobileTabForPath(splitPath(initial.path).first))
        private set

    fun routes(): List<Route> = stack.map { it.route }


    fun entryKeys(): List<Long> = stack.map { it.key }





    var overlayBack: () -> Boolean = { false }

    fun navigate(route: Route) {
        if (route == this.route) return
        stack.add(Entry(route, seq++))
        noteTab()
    }

    fun navigate(path: String) = navigate(parseRoute(path))





    fun replace(route: Route) {
        stack[stack.lastIndex] = Entry(route, current.key)
        noteTab()
    }

    fun replace(path: String) = replace(parseRoute(path))


    fun reset(route: Route) {
        stack.clear()
        stack.add(Entry(route, seq++))
        noteTab()
    }


    fun pop(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        noteTab()
        return true
    }


    fun backOrHome() {
        if (!pop()) replace(Route.Home)
    }






    fun handleBack(): Boolean {
        if (overlayBack()) return true
        if (pathname == "/") return false
        backOrHome()
        return true
    }

    private fun noteTab() {
        mobileTabForPath(pathname)?.let { lastTab = it }
    }
}
