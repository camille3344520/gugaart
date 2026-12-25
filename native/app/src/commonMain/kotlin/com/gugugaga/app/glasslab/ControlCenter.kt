package com.gugugaga.app.glasslab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugugaga.app.res.Res
import com.gugugaga.app.res.cc_backdrop
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.GlassHost
import com.gugugaga.ds.glass.GlassScene
import com.gugugaga.ds.glass.GlassTheme
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.uiFontFamily
import org.jetbrains.compose.resources.imageResource








@Composable
fun ControlCenterStage(
    backend: GlassBackend,
    modifier: Modifier = Modifier,
    glass: Boolean = true,
    content: Boolean = true,
    glLayer: (@Composable (GlassHost, Modifier) -> Unit)? = null,
) {
    val backdrop = imageResource(Res.drawable.cc_backdrop)
    GlassScene(
        backend = backend,
        backdrop = backdrop,
        modifier = modifier.size(CcLayout.STAGE_W.dp, CcLayout.STAGE_H.dp),
        theme = GlassTheme.Dark,
        glass = glass,
        glLayer = glLayer,
    ) {
        if (glass) ControlCenter(content)
    }
}

private val Label = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = uiFontFamily())
private val Sub = Label.copy(color = Color.White.copy(alpha = 0.66f), fontSize = 9.5.sp, fontWeight = FontWeight.Medium)

private val CcRect.pos: Modifier get() = Modifier.offset(x.dp, y.dp).size(w.dp, h.dp)

@Composable
private fun ControlCenter(content: Boolean) {
    val L = CcLayout
    Pill(L.wifi, GuguIcon.Wifi, "Wi-Fi", "Home", true, content)
    Pill(L.bt, GuguIcon.Bluetooth, "蓝牙", "打开", true, content)
    Media(L.media, content)
    Pill(L.airdrop, GuguIcon.Radio, "隔空投送", "仅限联系人", true, content)
    Circle(L.windows, GuguIcon.AppWindow, false, content)
    Circle(L.off, GuguIcon.Monitor, false, content, material = MaterialName.Off)
    Pill(L.focus, GuguIcon.Moon, "专注模式", null, false, content)
    Circle(L.liquid, GuguIcon.Droplet, false, content)
    Slider(L.display, "显示器", GuguIcon.Sun, 0.72f, content)
    Slider(L.sound, "声音", GuguIcon.Volume2, 0f, content)
    Edit(L.edit, content)
    Circle(L.stage1, GuguIcon.PanelsTopLeft, true, content)
    Circle(L.contrast, GuguIcon.Contrast, true, content)
    Circle(L.stage2, GuguIcon.PanelsTopLeft, true, content)
}

@Composable
private fun Pill(r: CcRect, icon: GuguIcon, label: String, sub: String?, initial: Boolean, content: Boolean) {
    var on by remember { mutableStateOf(initial) }
    val press = rememberPressState()
    Box(r.pos.glass(MaterialName.Clear, r.r.dp, press).pressable(press) { on = !on }, contentAlignment = Alignment.CenterStart) {
        if (content) {
            Box(
                Modifier.padding(start = 13.dp).size(38.dp).background(Color.White.copy(alpha = if (on) 1f else 0.22f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, tint = if (on) Color(0xFF111111) else Color.White, size = 20.dp, strokeWidth = 2.2f) }
            Column(Modifier.padding(start = 58.dp)) {
                BasicText(label, style = Label)
                if (sub != null) BasicText(sub, style = Sub)
            }
        }
    }
}

@Composable
private fun Circle(r: CcRect, icon: GuguIcon, initial: Boolean, content: Boolean, material: MaterialName = MaterialName.Clear) {
    var on by remember { mutableStateOf(initial) }
    val press = rememberPressState()
    val mat = if (material == MaterialName.Off && on) MaterialName.Clear else material
    Box(r.pos.glass(mat, r.r.dp, press).pressable(press) { on = !on }, contentAlignment = Alignment.Center) {
        if (content) {
            if (on && material != MaterialName.Off) Box(Modifier.fillMaxSize().background(Color.White, CircleShape))
            Icon(icon, tint = if (on && material != MaterialName.Off) Color(0xFF111111) else Color.White, size = 26.dp, strokeWidth = 2f)
        }
    }
}

@Composable
private fun Media(r: CcRect, content: Boolean) {
    val press = rememberPressState()
    Box(r.pos.glass(MaterialName.Clear, r.r.dp, press).pressable(press)) {
        if (content) {
            Box(Modifier.offset(14.5.dp, 13.dp).size(40.dp, 41.dp).background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(10.dp)))
            BasicText("未在播放", style = Label, modifier = Modifier.offset(14.5.dp, 74.dp))
            Row(Modifier.offset(16.dp, 100.dp).width(110.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val dim = Color.White.copy(alpha = 0.7f)
                Icon(GuguIcon.SkipBack, tint = dim, size = 20.dp, filled = true)
                Icon(GuguIcon.Play, tint = dim, size = 22.dp, filled = true)
                Icon(GuguIcon.SkipForward, tint = dim, size = 20.dp, filled = true)
            }
        }
    }
}

@Composable
private fun Slider(r: CcRect, title: String, icon: GuguIcon, initial: Float, content: Boolean) {
    var value by remember { mutableFloatStateOf(initial) }
    val press = rememberPressState()
    Box(r.pos.glass(MaterialName.Clear, r.r.dp, press).pressable(press) { value = if (value > 0.5f) 0.2f else 0.8f }) {
        if (content) {
            BasicText(title, style = Label, modifier = Modifier.offset(16.5.dp, 12.dp))
            Icon(icon, tint = Color.White.copy(alpha = 0.8f), size = 14.dp, modifier = Modifier.offset(15.dp, 35.dp))
            val trackW: Dp = (r.w - 75f).dp
            Box(Modifier.offset(36.dp, 39.5.dp).size(trackW, 5.dp).background(Color.White.copy(alpha = 0.18f), CircleShape)) {
                Box(Modifier.fillMaxWidth(value.coerceIn(0.001f, 1f)).size(trackW * value, 5.dp).background(Color.White, CircleShape))
            }
        }
    }
}

@Composable
private fun Edit(r: CcRect, content: Boolean) {
    val press = rememberPressState()
    Box(r.pos.glass(MaterialName.Clear, r.r.dp, press).pressable(press), contentAlignment = Alignment.Center) {
        if (content) BasicText("编辑控制", style = Label.copy(fontSize = 10.sp))
    }
}
