package com.gugugaga.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.nav.NavLayout
import com.gugugaga.app.nav.Route
import com.gugugaga.app.platform.WindowControls
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassSurface
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.LargeTitleHeader
import com.gugugaga.ds.components.FloatField
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.theme.GuguTheme


@Composable
fun EdgeVeil(scrolled: Boolean, layout: NavLayout, topInset: Dp) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val a by animateFloatAsState(if (scrolled) 1f else 0f, tween(240), label = "edgeTop")
    val scrim = if (c.isDark) Color(10, 10, 12, 128) else Color(244, 243, 241, 168)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(topInset + d.safeY + d.r(2.5f) + d.space3 * 2 + d.r(1.5f))
                .alpha(a)
                .background(Brush.verticalGradient(0f to scrim, 0.52f to scrim, 1f to Color.Transparent)),
        )
        if (layout == NavLayout.Bottom) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(d.r(7f)).background(Brush.verticalGradient(0f to Color.Transparent, 1f to scrim)),
            )
        }
    }
}


@Composable
fun Placeholder(title: String, what: String, owner: String, immersive: Boolean = false) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Page(Modifier.testTag("placeholder")) {
        LargeTitleHeader(title)
        GlassSurface(Modifier.fillMaxWidth(), material = MaterialName.Panel) {
            Column(Modifier.padding(d.space5), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                Text("页面内容由 $owner 完成", weight = FontWeight.Bold, style = GuguTheme.type.title)
                Text(what, color = c.textDim)
                Text("这里是占位页：路由、返回栈与壳层已就绪，页面主体尚未实现。", color = c.textFaint, style = GuguTheme.type.caption)
            }
        }
    }
}

@Composable
fun NotFoundPage() {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Page(Modifier.testTag("not-found")) {
        Column(Modifier.fillMaxWidth().padding(top = d.space8), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d.space3)) {
            Icon(GuguIcon.Compass, c.textDim, d.r(3f))
            Text("页面不存在", style = GuguTheme.type.title, weight = FontWeight.Bold)
            Text("这个地址没有对应的页面，可能是链接已失效，或该功能尚未开放。", color = c.textDim, align = TextAlign.Center)
            GlassButton("回到首页", { g.nav.navigate(Route.Home) })
        }
    }
}


@Composable
fun AppField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leading: GuguIcon? = null,
    trailing: (@Composable () -> Unit)? = null,
    placeholder: String? = null,
    alwaysFloat: Boolean = false,
    error: String? = null,
    hint: String? = null,
    password: Boolean = false,
    large: Boolean = false,
    keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
    imeAction: androidx.compose.ui.text.input.ImeAction = androidx.compose.ui.text.input.ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    testTag: String? = null,
    maxLength: Int? = null,
    onBlur: (() -> Unit)? = null,
) {
    val g = LocalGraph.current
    var focused by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (focused) g.typingFocusChanged(false) } }
    FloatField(
        value, onValueChange, label, modifier, leading, trailing, placeholder, alwaysFloat, error, hint, password, large,
        keyboardType = keyboardType, imeAction = imeAction, onImeAction = onImeAction, focusRequester = focusRequester,
        onFocusChange = { f -> if (f != focused) { focused = f; g.typingFocusChanged(f); if (!f) onBlur?.invoke() } }, testTag = testTag, maxLength = maxLength,
    )
}
