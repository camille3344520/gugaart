package com.gugaart.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.ActionWord
import com.gugaart.ui.components.InputLine
import com.gugaart.ui.components.SettingRow
import com.gugaart.ui.subtitle.AiConfig
import com.gugaart.ui.subtitle.AiConfigState
import com.gugaart.ui.subtitle.AiTranslateException
import com.gugaart.ui.subtitle.AiTranslator
import com.gugaart.ui.subtitle.SubtitleTranslate
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.launch

/** 「测试」：翻一句，回来的译文 / 失败原因。 */
suspend fun testAiConfig(c: AiConfig): String = try {
    val got = AiTranslator.translate(SubtitleTranslate.netFactory(), c, listOf("Where have you been all this time?"), null, emptyList())
    got.firstOrNull()?.let { "能用：$it" } ?: "接口回了，但没有译文"
} catch (e: AiTranslateException) {
    e.message ?: "出错了"
}

/** 设置 › 字幕「AI 翻译」（2.2）：OpenAI 兼容的接口。密钥存系统安全存储。 */
@Composable
internal fun AiTranslateGroup() {
    val g = LocalGraph.current
    val colors = Guga.colors
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { AiConfigState.ensure(g.deps.secure) }
    val saved = AiConfigState.config ?: AiConfig("", "", "")
    var url by remember(saved) { mutableStateOf(saved.url) }
    var key by remember(saved) { mutableStateOf(saved.key) }
    var model by remember(saved) { mutableStateOf(saved.model) }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val dirty = url != saved.url || key != saved.key || model != saved.model
    SettingRow("AI 翻译", note = "OpenAI 兼容接口；播放器字幕面板里用", tag = "set-ai")
    InputLine(url, { url = it }, "https://api.openai.com/v1", Modifier.fillMaxWidth().padding(start = 20.dp), tag = "set-ai-url")
    InputLine(key, { key = it }, "密钥", Modifier.fillMaxWidth().padding(start = 20.dp), secret = true, tag = "set-ai-key")
    InputLine(model, { model = it }, "模型，如 gpt-4o-mini", Modifier.fillMaxWidth().padding(start = 20.dp), tag = "set-ai-model")
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        if (dirty) ActionWord("保存", {
            scope.launch {
                AiConfigState.save(g.deps.secure, AiConfig(url, key, model))
                msg = null
            }
        }, modifier = Modifier.testTag("set-ai-save"))
        ActionWord(if (busy) "测试中…" else "测试", {
            busy = true
            scope.launch {
                msg = testAiConfig(saved)
                busy = false
            }
        }, enabled = !dirty && saved.complete && !busy)
    }
    msg?.let { BasicText(it, Modifier.padding(start = 20.dp, top = 8.dp).testTag("set-ai-msg"), style = Guga.note(Guga.type.caption, colors.ink), maxLines = 3) }
}
