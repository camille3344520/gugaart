package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.gugaart.ui.data.LocalFontImport
import com.gugaart.ui.screens.settings.rememberGugaStore











@Composable
fun RememberShaderApply(play: PlaySession) {
    val store = rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val engine by play.controller.engineFlow.collectAsState()
    val snap by play.controller.snapshot.collectAsState()
    val host = LocalFontImport.current
    val itemKey = com.gugaart.ui.data.shaderItemKey(snap.item?.seriesId, snap.itemId)
    val preset = prefs.shaderFor(itemKey)
    LaunchedEffect(engine, preset, host) {
        val control = engine?.shaders ?: return@LaunchedEffect
        control.set(extractShaders(preset, host))
    }


    val pageState = com.gugaart.ui.screens.LocalPageState.current
    LaunchedEffect(pageState, snap.item != null) {
        val ps = pageState ?: return@LaunchedEffect
        if (ps.startsWith("shader-click=")) {
            val chosen = ShaderPreset.of(ps.removePrefix("shader-click="))
            store.update { it.withItemShader(itemKey, chosen) }
        }
    }
}
