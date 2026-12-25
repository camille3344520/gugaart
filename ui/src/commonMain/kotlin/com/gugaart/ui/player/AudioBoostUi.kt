package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugugaga.app.player.AUDIO_GAIN_STEPS
import com.gugugaga.app.player.audioGainLabel
import com.gugugaga.app.ui.LocalGraph






@Composable
fun RememberAudioBoostApply(play: PlaySession) {
    val prefs by rememberGugaStore().prefs.collectAsState()
    val engine by play.controller.engineFlow.collectAsState()
    val boost = prefs.audioBoost
    LaunchedEffect(engine, boost) { engine?.audioBoost?.set(boost) }
}


class AudioBoostRows(

    val canDialogue: Boolean,
    val dialogue: Boolean,
    val gainAt: Int,
    val gainLabels: List<String>,

    val note: String?,
    val setDialogue: (Boolean) -> Unit,
    val setGain: (Int) -> Unit,
)

@Composable
fun rememberAudioBoostRows(play: PlaySession): AudioBoostRows? {
    val store = rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val engine by play.controller.engineFlow.collectAsState()
    val control = engine?.audioBoost ?: return null
    val g = LocalGraph.current

    val label = g.deps.platformLabel
    val passthrough = com.gugaart.ui.data.audioPassthroughVisible(label.startsWith("Android"), label.startsWith("macOS"), label.startsWith("iOS ")) &&
        prefs.audioPassthroughFor(label)
    return AudioBoostRows(
        canDialogue = control.dialogue,
        dialogue = prefs.dialogueBoost,
        gainAt = AUDIO_GAIN_STEPS.indexOf(prefs.audioGainDb).coerceAtLeast(0),
        gainLabels = AUDIO_GAIN_STEPS.map(::audioGainLabel),
        note = "音频直通时不起作用".takeIf { passthrough && ((control.dialogue && prefs.dialogueBoost) || prefs.audioGainDb > 0) },
        setDialogue = { on -> store.update { it.copy(dialogueBoost = on) } },
        setGain = { i -> store.update { it.copy(audioGainDb = AUDIO_GAIN_STEPS[i.coerceIn(0, AUDIO_GAIN_STEPS.size - 1)]) } },
    )
}
