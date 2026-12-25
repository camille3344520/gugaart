package com.gugugaga.app.platform

import com.gugugaga.app.nav.NavController
import com.gugugaga.app.nav.Route






fun interface PlaybackLauncher {
    fun play(route: Route.Play)
}


class DefaultPlaybackLauncher(private val nav: NavController) : PlaybackLauncher {
    override fun play(route: Route.Play) {
        nav.navigate(route)
    }
}
