package com.gugugaga.ds.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.gugugaga.ds.glass.glassFlatSource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme


@Composable
fun SettingsSection(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Column(modifier.fillMaxWidth().padding(bottom = d.r(1.75f))) {
        if (title != null) {
            Text(title, Modifier.padding(horizontal = d.space4).padding(bottom = d.space2), style = GuguTheme.type.caption, color = c.textDim, weight = FontWeight.Bold)
        }
        SettingsGroup(content = content)
    }
}





@Composable
fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val shape = RoundedCornerShape(d.radiusLg)
    val fill = if (c.isDark) c.fill1 else c.fill2


    Column(modifier.fillMaxWidth().glassFlatSource(shape, fill).clip(shape).background(fill, shape)) {
        androidx.compose.runtime.CompositionLocalProvider(com.gugugaga.ds.glass.LocalLensUnderlay provides fill) { content() }
    }
}

sealed interface SettingsTrailing {
    data object Chevron : SettingsTrailing
    data class Toggle(val checked: Boolean, val onChange: (Boolean) -> Unit) : SettingsTrailing
    data class Value(val text: String) : SettingsTrailing
    data object None : SettingsTrailing
}






@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: GuguIcon? = null,
    subtitle: String? = null,
    trailing: SettingsTrailing = SettingsTrailing.Chevron,
    first: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val (tint, k) = ghostTint(c)
    val click: (() -> Unit)? = when (trailing) {
        is SettingsTrailing.Toggle -> ({ trailing.onChange(!trailing.checked) })
        else -> onClick
    }
    Column(modifier.fillMaxWidth()) {
        if (!first) {
            val inset = d.space4 + if (icon != null) d.r(1.5f) + d.space4 else d.r(0f)
            Box(Modifier.fillMaxWidth().padding(start = inset).height(1.dp).background(c.hairline))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = d.r(3.5f))
                .then(if (click != null) Modifier.flatRow(press, RectangleShape, c.fill1, tint, k).pressable(press, enabled = enabled, role = if (trailing is SettingsTrailing.Toggle) Role.Switch else Role.Button, label = title, onClick = click) else Modifier)
                .padding(horizontal = d.space4, vertical = d.r(0.6875f)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(d.space4),
        ) {
            if (icon != null) Icon(icon, c.text, d.r(1.5f), strokeWidth = 1.75f)
            Column(Modifier.weight(1f)) {
                Text(title, weight = FontWeight.Medium, size = remSp(1f), maxLines = 1, style = GuguTheme.type.body.copy(lineHeight = 1.35f.em))
                if (subtitle != null) Text(subtitle, style = GuguTheme.type.caption, color = c.textFaint, maxLines = 2)
            }
            when (trailing) {
                SettingsTrailing.Chevron -> if (click != null) Icon(GuguIcon.ChevronRight, c.textFaint, d.r(1.125f))
                is SettingsTrailing.Toggle -> Switch(trailing.checked, trailing.onChange, label = title, focusable = false)
                is SettingsTrailing.Value -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space2)) {
                    Text(trailing.text, style = GuguTheme.type.caption, color = c.textFaint, maxLines = 1)
                    if (click != null) Icon(GuguIcon.ChevronRight, c.textFaint, d.r(1.125f))
                }
                SettingsTrailing.None -> {}
            }
        }
    }
}

