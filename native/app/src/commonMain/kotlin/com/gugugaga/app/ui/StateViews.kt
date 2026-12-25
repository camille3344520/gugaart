package com.gugugaga.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugugaga.core.describeEmbyError
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.theme.GuguTheme





@Composable
fun EmptyState(
    icon: GuguIcon?,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Column(
        modifier.fillMaxWidth().padding(horizontal = d.space4, vertical = d.space7).testTag("empty-state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(d.r(0.75f)),
    ) {
        if (icon != null) {
            Box(Modifier.size(d.r(4.5f)).background(c.fill1, CircleShape).border(1.dp, c.border, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, c.accentSafeText, d.r(2f))
            }
        }
        Text(title, style = GuguTheme.type.title, weight = FontWeight.Bold, align = TextAlign.Center)
        if (description != null) Text(description, Modifier.widthIn(max = d.r(26f)), color = c.textDim, align = TextAlign.Center)
        if (action != null) Box(Modifier.padding(top = d.space2)) { action() }
    }
}


@Composable
fun ErrorState(error: Throwable?, modifier: Modifier = Modifier, title: String = "加载失败", onRetry: (() -> Unit)? = null) {
    EmptyState(
        icon = GuguIcon.TriangleAlert,
        title = title,
        modifier = modifier.testTag("error-state"),
        description = error?.let { describeEmbyError(it) },
        action = onRetry?.let { retry -> { GlassButton("重试", retry, icon = GuguIcon.RotateCw, modifier = Modifier.testTag("error-retry")) } },
    )
}





@Composable
fun Section(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Column(modifier.fillMaxWidth().padding(vertical = d.space5)) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(bottom = d.space3),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(d.space4),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = GuguTheme.type.title.copy(letterSpacing = (-0.015f).em), weight = FontWeight.Bold, maxLines = 1)
                if (subtitle != null) Text(subtitle, Modifier.padding(top = d.r(0.15f)), style = GuguTheme.type.caption, color = c.textDim)
            }
            action?.invoke()
        }
        content()
    }
}
