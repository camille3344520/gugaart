package com.gugugaga.app.player

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.GlassHost
import com.gugugaga.ds.glass.GlassScene
import com.gugugaga.ds.glass.LocalGlassHost
import com.gugugaga.ds.glass.containBackdropRect


internal const val PLAYER_LIVE_BUDGET = 20






private const val PLAYER_GL_BODIES = true


private val noFrame: ImageBitmap by lazy { ImageBitmap(1, 1) }

















@Composable
internal fun PlayerGlassScene(
    controller: PlayController,
    modifier: Modifier = Modifier,
    glLayer: (@Composable (GlassHost, Modifier, onFailure: (String) -> Unit) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val frame by controller.video.frame.collectAsState()
    var scene by remember { mutableStateOf(IntSize.Zero) }

    var glFailed by remember { mutableStateOf(false) }
    val outer = LocalGlassHost.current?.backend
    val gl = glLayer?.takeIf { !glFailed }
    val base = when (outer) {
        null -> GlassBackend.Plates




        GlassBackend.ControlledGl -> if (gl != null && PLAYER_GL_BODIES) GlassBackend.ControlledGl else GlassBackend.Plates
        else -> outer
    }
    val f = frame

    val backend = if (f == null && base != GlassBackend.Solid) GlassBackend.Plates else base
    val sceneGl: (@Composable (GlassHost, Modifier) -> Unit)? = if (backend == GlassBackend.ControlledGl && gl != null) {
        { host, mod -> gl(host, mod) { glFailed = true } }
    } else {
        null
    }
    GlassScene(
        backend = backend,
        backdrop = f?.image ?: noFrame,
        modifier = modifier.onSizeChanged { scene = it },
        glLayer = sceneGl,
        backdropVisible = false,
        backdropRect = f?.let { containBackdropRect(scene.width, scene.height, it.image.width, it.image.height) },
        backdropPrevious = f?.previous,
        backdropBlend = f?.blend ?: 1f,







        liveBudget = PLAYER_LIVE_BUDGET,
        content = content,
    )
}
