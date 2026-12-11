package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugugaga.app.player.AUDIO_GAIN_STEPS
import com.gugugaga.app.player.audioGainLabel
import com.gugugaga.app.ui.LocalGraph

/*
 * 对白增强 / 音量增益（2.2）：画报存一份（GugaPrefs.dialogueBoost / audioGainDb，全局），引擎一换或设置一改就下发；
 * 三端的播放器在 [GugaPlayerScreen] 一处接，面板（手机 / 电脑的音轨面板、电视的「音轨」子行）改的是同一个 store。
 */

@Composable
fun RememberAudioBoostApply(play: PlaySession) {
    val prefs by rememberGugaStore().prefs.collectAsState()
    val engine by play.controller.engineFlow.collectAsState()
    val boost = prefs.audioBoost
    LaunchedEffect(engine, boost) { engine?.audioBoost?.set(boost) }
}

/** 音轨面板里「对白增强」「音量增益」两行要的东西；这个内核做不了（null）就不出这两行。 */
class AudioBoostRows(
    /** 这个内核做得了对白增强（安卓的 mpv 只能做增益：它的 FFmpeg 没有音频滤镜）；做不了就不出那一行。 */
    val canDialogue: Boolean,
    val dialogue: Boolean,
    val gainAt: Int,
    val gainLabels: List<String>,
    /** 开着音频直通时，杜比 / DTS 原样交给功放，这两样管不到。 */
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
    // 直通只有安卓、安卓电视、Windows 做（同 设置 › 播放 › 音频直通 那一行出不出现）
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
