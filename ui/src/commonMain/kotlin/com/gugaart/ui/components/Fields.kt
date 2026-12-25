package com.gugaart.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.icons.GuguIcon
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.DisposableEffect
import com.gugugaga.app.ui.LocalGraph
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState


object FieldSpec {

    val TEXT = 22.sp

    val TEXT_BIG = 30.sp

    val UNDERLINE = 2.dp
}





fun Modifier.typingTarget(): Modifier = composed {
    val graph = LocalGraph.current
    var focused by remember { mutableStateOf(false) }
    DisposableEffect(graph) { onDispose { if (focused) graph.typingFocusChanged(false) } }
    onFocusChanged {
        focused = it.isFocused
        graph.typingFocusChanged(it.isFocused)
    }
}








@Composable
fun PaperField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    password: Boolean = false,
    error: Boolean = false,
    big: Boolean = false,
    enabled: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    ime: ImeAction = ImeAction.Next,
    onIme: (() -> Unit)? = null,
    tag: String = "paper-field",
    fieldFocus: androidx.compose.ui.focus.FocusRequester? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = Guga.colors
    val size: TextUnit = if (big) FieldSpec.TEXT_BIG else FieldSpec.TEXT
    var reveal by remember { mutableStateOf(false) }
    val masked = password && !reveal
    Column(modifier.fillMaxWidth()) {
        BasicText(label, style = Guga.song(Guga.type.caption, color = colors.spot, letterSpacing = 0.3.em), maxLines = 1)
        Row(Modifier.fillMaxWidth().heightIn(min = if (big) 64.dp else 54.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) BasicText(placeholder, style = Guga.song(size * 0.72f, color = colors.faint), maxLines = 1)
                BasicTextField(
                    value,
                    onChange,
                    Modifier
                        .fillMaxWidth()
                        .then(if (fieldFocus != null) Modifier.focusRequester(fieldFocus) else Modifier)
                        .testTag(tag)
                        .typingTarget()
                        .semantics { contentDescription = label },
                    enabled = enabled,
                    textStyle = Guga.song(size, FontWeight.Black, if (enabled) colors.ink else colors.dim, letterSpacing = if (masked) 0.4.em else TextUnit.Unspecified),
                    singleLine = true,
                    cursorBrush = SolidColor(colors.spot),
                    visualTransformation = if (masked) PasswordVisualTransformation('•') else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard, imeAction = ime, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onAny = { onIme?.invoke() }),
                )
            }
            trailing?.invoke()
            if (password) {
                val press = rememberPressState()
                Box(Modifier.size(44.dp).pressGraphics(press).pressable(press, enabled = enabled, label = if (reveal) "隐藏密码" else "显示密码") { reveal = !reveal }.testTag("$tag-reveal"), contentAlignment = Alignment.Center) {
                    Icon(if (reveal) GuguIcon.EyeOff else GuguIcon.Eye, colors.dim, 20.dp)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(FieldSpec.UNDERLINE).background(if (error) colors.seal else colors.ink))
    }
}




@Composable
fun Segments(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Row(modifier.border(1.dp, colors.dim)) {
        for ((i, o) in options.withIndex()) {
            val press = rememberPressState()
            val on = i == selected
            Box(
                Modifier.pressGraphics(press).heightIn(min = 34.dp).then(if (on) Modifier.background(colors.ink) else Modifier.border(0.5.dp, colors.line))
                    .pressable(press, label = o) { onSelect(i) }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(o, style = Guga.song(13.sp, FontWeight.Bold, if (on) colors.onInk else colors.dim), maxLines = 1)
            }
        }
    }
}
