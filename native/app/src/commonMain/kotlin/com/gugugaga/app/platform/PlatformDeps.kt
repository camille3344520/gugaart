package com.gugugaga.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gugugaga.core.ClientInfo
import com.gugugaga.core.KeyValueStore
import com.gugugaga.core.Transport
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.GlassHost
import com.gugugaga.ds.theme.UiMode





data class PlatformDeps(

    val uiMode: UiMode,

    val identity: ClientInfo,

    val local: LocalStore,

    val secure: KeyValueStore,

    val secureMode: () -> String,
    val appVersion: String,

    val platformLabel: String,

    val debug: DebugOptions = DebugOptions.None,




    val presetServer: PresetServer? = null,

    val windowControls: WindowControls? = null,

    val glassBackendOverride: GlassBackend? = null,

    val glLayer: (@Composable (GlassHost, Modifier, onFailure: (String) -> Unit) -> Unit)? = null,

    val transport: Transport? = null,





    val fetchImageBytes: (suspend (String) -> ByteArray?)? = null,

    val copyText: ((String) -> Unit)? = null,

    val player: com.gugugaga.app.player.PlayerPlatform? = null,





    val blobCache: BlobCache? = null,





    val imageCache: BlobCache? = null,





    val danmakuComments: com.gugugaga.danmaku.match.CommentStore? = null,

    val playbackLauncher: PlaybackLauncher? = null,




    val updateHost: com.gugugaga.app.update.UpdateHost? = null,




    val updateConfig: com.gugugaga.app.update.UpdateConfig = com.gugugaga.app.update.UpdateConfig(versionName = appVersion),




    val updateTransport: Transport? = null,




    val productName: String = "咕咕嘎嘎播放器",

    val updateInstallProblem: (() -> String?)? = null,





    val meteredNetwork: (() -> Boolean)? = null,





    val reducedMotion: () -> Boolean = { false },
)







data class DebugOptions(

    val mockAccount: MockAccount? = null,

    val lab: Boolean = false,




    val defaultSecrets: DefaultSecrets? = null,
) {
    companion object {
        val None = DebugOptions()
    }
}


interface WindowControls {
    val maximized: Boolean
    fun minimize()
    fun toggleMaximize()
    fun close()





    val fullscreen: Boolean get() = false
    fun setFullscreen(on: Boolean) {}





    val alwaysOnTop: Boolean get() = false
    fun setAlwaysOnTop(on: Boolean) {}


    @Composable
    fun DragArea(modifier: Modifier, content: @Composable () -> Unit)
}
