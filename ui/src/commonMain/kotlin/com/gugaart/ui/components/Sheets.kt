package com.gugaart.ui.components

import androidx.compose.animation.core.spring
import androidx.compose.runtime.remember
import com.gugugaga.ds.theme.UiMode
import com.gugugaga.ds.physics.LocalMotionPrefs
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.presswork.meltStops
import com.gugaart.ui.presswork.grain
import com.gugaart.ui.presswork.bell
import com.gugaart.ui.presswork.SheetGhosts
import com.gugaart.ui.presswork.Ghost
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState


object SheetSpec {

    const val SCRIM = 0.72f

    val SLIP = Color(0xFF1A1712)

    val FRAME_GAP = 5.dp
    val PADDING = 22.dp
    val MAX_WIDTH = 520.dp
}




@Composable
fun Slip(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = Guga.colors
    Column(
        modifier
            .background(SheetSpec.SLIP)
            .border(1.dp, colors.line)
            .padding(SheetSpec.FRAME_GAP)
            .border(1.dp, colors.ink.copy(alpha = 0.85f))
            .padding(SheetSpec.PADDING),
        content = content,
    )
}








@Composable
fun SheetHost(onDismiss: (() -> Unit)?, modifier: Modifier = Modifier, tag: String = "sheet", bottom: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = Guga.colors
    val back = LocalBackDispatcher.current
    val dismiss = rememberUpdatedState(onDismiss)
    DisposableEffect(back) {
        val off = back.push {
            dismiss.value?.invoke()
            true
        }
        onDispose { off() }
    }
    if (Guga.uiMode == UiMode.Phone) {
        PhoneSheet({ dismiss.value?.invoke() }, modifier, tag, bottom, content)
        return
    }
    Box(
        modifier.fillMaxSize().background(colors.paper.copy(alpha = SheetSpec.SCRIM)).imePadding().pointerInput(Unit) { detectTapGestures { dismiss.value?.invoke() } }.testTag("$tag-scrim"),
        contentAlignment = if (bottom) Alignment.BottomCenter else Alignment.Center,
    ) {
        Slip(
            Modifier.padding(horizontal = Guga.dimens.margin - 6.dp).then(if (bottom) Modifier.padding(bottom = Guga.dimens.bottomBar) else Modifier).widthIn(max = SheetSpec.MAX_WIDTH).fillMaxWidth()

                .pointerInput(Unit) { detectTapGestures { } }.testTag(tag),
            content = content,
        )
    }
}


@Composable
private fun PhoneSheet(onOutside: () -> Unit, modifier: Modifier, tag: String, bottom: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val colors = Guga.colors
    val reduced = LocalMotionPrefs.current.reducedMotion
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, if (reduced) tween(PressSpec.QUIET_MS) else spring(PressSpec.QUIET_DAMPING, PressSpec.SHEET_STIFFNESS)) }
    val rise = if (reduced) 0f else with(LocalDensity.current) { PressSpec.SHEET_RISE.toPx() }
    val paper = colors.paper
    val shade: DrawScope.(Float) -> Unit = remember(paper) { { p -> drawRect(paper, alpha = SheetSpec.SCRIM * p) } }
    val context = LocalGraphicsContext.current
    val slip = remember { context.createGraphicsLayer() }
    val at = remember { arrayOf(Offset.Zero) }
    DisposableEffect(Unit) { onDispose { SheetGhosts.leave(Ghost(context, slip, at[0], shown.value, rise, shade)) } }
    val rising = Modifier.onPlaced { at[0] = it.positionInRoot() }.graphicsLayer {
        alpha = shown.value
        translationY = rise * (1f - shown.value)
    }.drawWithContent {
        slip.record { this@drawWithContent.drawContent() }
        drawLayer(slip)
    }
    Box(
        modifier.fillMaxSize().drawBehind { shade(shown.value) }.imePadding().pointerInput(Unit) { detectTapGestures { onOutside() } }.testTag("$tag-scrim"),
        contentAlignment = if (bottom) Alignment.BottomCenter else Alignment.Center,
    ) {

        val still = Modifier.pointerInput(Unit) { detectTapGestures { } }.testTag(tag)
        if (bottom) Column(
            rising.fillMaxWidth().drawWithCache {
                val melt = PressSpec.SHEET_MELT.toPx()
                val ground = Brush.verticalGradient(colorStops = meltStops(SheetSpec.SLIP, 0f, 1f), startY = 0f, endY = melt)
                onDrawBehind {
                    drawRect(ground)
                    grain(0f, melt) { bell(it) }
                }
            }.then(still).padding(top = PressSpec.SHEET_MELT * PressSpec.SHEET_TEXT_AT).padding(horizontal = Guga.dimens.margin).padding(bottom = Guga.dimens.bottomBar + SheetSpec.FRAME_GAP),
            content = content,
        ) else Slip(Modifier.padding(horizontal = Guga.dimens.margin - 6.dp).widthIn(max = SheetSpec.MAX_WIDTH).fillMaxWidth().then(rising).then(still), content = content)
    }
}


@Composable
fun SlipHeader(badge: String, english: String, trailing: String? = null) {
    val colors = Guga.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(badge, Modifier.background(colors.seal).padding(horizontal = 9.dp, vertical = 3.dp), style = Guga.song(15.sp, FontWeight.Black, colors.ink, letterSpacing = 0.2.em), maxLines = 1)
        BasicText(english, Modifier.padding(start = 10.dp).weight(1f), style = Guga.note(Guga.type.kicker, colors.dim, letterSpacing = 0.2.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) BasicText(trailing, style = Guga.numeral(Guga.type.caption, colors.dim), maxLines = 1)
    }
    Rule(Modifier.padding(top = 10.dp), strong = true)
}





@Composable
fun ConfirmSheet(title: String, text: String = "", confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = false, cancel: String = "取消") {
    val colors = Guga.colors
    SheetHost(onDismiss, tag = "confirm-sheet") {
        SlipHeader("确认", "CONFIRM")
        BasicText(title, Modifier.padding(top = 16.dp), style = Guga.song(Guga.type.section, FontWeight.Black), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (text.isNotBlank()) BasicText(text, Modifier.padding(top = 8.dp), style = Guga.song(Guga.type.lead * 0.94f, color = colors.dim, lineHeight = 24.sp))
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (danger) TextLink(confirm, onConfirm, color = colors.seal) else PrimaryButton(confirm, onConfirm, icon = null)
            TextLink(cancel, onDismiss, color = if (danger) colors.ink else colors.dim)
        }
    }
}





@Composable
fun MenuRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: GuguIcon? = null, trailing: String? = null, danger: Boolean = false, failed: Boolean = false) {
    val colors = Guga.colors
    val press = rememberPressState()
    val ink = if (danger) colors.seal else colors.ink
    Row(
        modifier.fillMaxWidth().heightIn(min = Guga.dimens.minTarget).pressGraphics(press).pressable(press, label = text, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, ink, 16.dp)
        BasicText(text, Modifier.weight(1f), style = Guga.song(Guga.type.row * 0.94f, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) BasicText(trailing, style = Guga.note(Guga.type.caption, if (failed) colors.seal else colors.dim), maxLines = 1)
    }
}
