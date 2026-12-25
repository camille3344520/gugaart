package com.gugaart.ios

import androidx.compose.runtime.Composable
import com.gugugaga.app.AppGraph
import com.gugugaga.app.platform.DebugOptions
import com.gugugaga.app.player.PlayController
import com.gugugaga.player.apple.AppleMpvEngines


internal object Accept {
    fun start(graph: AppGraph, engines: AppleMpvEngines, platform: IosPlayerPlatform) {}

    fun debugOptions(): DebugOptions = DebugOptions.None


    fun updateVersion(): Pair<String, Int>? = null

    fun onController(controller: PlayController) {}

    fun onPlaySession(play: com.gugaart.ui.player.PlaySession) {}

    @Composable
    fun Content(app: @Composable () -> Unit) = app()
}
