package com.gugugaga.app.glasslab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.GlassHost





@Composable
fun GlassLabScreen(
    initial: GlassBackend,
    available: List<GlassBackend>,
    status: String,
    glLayer: (@Composable (GlassHost, Modifier) -> Unit)? = null,
    initialGlass: Boolean = true,
    initialContent: Boolean = true,
) {
    var backend by remember { mutableStateOf(initial) }
    var glass by remember { mutableStateOf(initialGlass) }
    var content by remember { mutableStateOf(initialContent) }
    Row(Modifier.fillMaxSize().background(Color(0xFF101217))) {
        ControlCenterStage(backend, glass = glass, content = content, glLayer = glLayer)
        Column(Modifier.padding(12.dp).width(180.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicText("咕咕嘎嘎 · 原生玻璃", style = Txt.copy(fontSize = 13.sp))
            BasicText(status, style = Txt.copy(color = Color(0xFF9AA3B8)))
            BasicText("后端", style = Txt)
            for (b in available) Chip(b.name, b == backend) { backend = b }
            BasicText("显示", style = Txt)
            Chip("玻璃 ${if (glass) "开" else "关"}", glass) { glass = !glass }
            Chip("内容 ${if (content) "开" else "关"}", content) { content = !content }
        }
    }
}

private val Txt = TextStyle(color = Color(0xFFE8EBF2), fontSize = 12.sp)

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(if (selected) Color(0xFFE8EBF2) else Color(0xFF262A35), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = Txt.copy(color = if (selected) Color(0xFF101217) else Color(0xFFE8EBF2)))
    }
}
