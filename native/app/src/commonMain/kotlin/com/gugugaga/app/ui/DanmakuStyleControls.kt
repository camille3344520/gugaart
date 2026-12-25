package com.gugugaga.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugugaga.danmaku.settings.DanmakuFont
import com.gugugaga.danmaku.settings.DanmakuWeight
import com.gugugaga.danmaku.ui.danmakuFontWeight
import com.gugugaga.danmaku.ui.rememberDanmakuFontFamily
import com.gugugaga.ds.components.FilterChip
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusInset
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import kotlin.math.roundToInt















const val DANMAKU_SAMPLE = "前方高能！666 哈哈哈哈 笑死我了"


@Composable
internal fun danmakuSampleStyle(font: DanmakuFont, weight: DanmakuWeight, size: Float = 13f) =
    GuguTheme.type.caption.copy(fontFamily = rememberDanmakuFontFamily(font), fontWeight = danmakuFontWeight(weight), fontSize = size.sp)





@Composable
internal fun DanmakuFontRows(
    current: DanmakuFont,
    onPick: (DanmakuFont) -> Unit,
    tagPrefix: String,
    textColor: Color = GuguTheme.colors.text,
    dim: Color = GuguTheme.colors.textFaint,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (font in DanmakuFont.entries) {
            val on = font == current
            val press = rememberPressState(PressKind.Button)
            Row(
                Modifier
                    .fillMaxWidth()
                    .testTag("$tagPrefix-${font.id}")
                    .semantics { selected = on }


                    .pressGraphics(press)
                    .clip(shape)
                    .focusInset(press, shape, com.gugugaga.ds.components.rowFocusFill(GuguTheme.colors))
                    .pressHighlight(press, shape)
                    .pressable(press, role = Role.Button, label = "弹幕字体 ${font.label}") { onPick(font) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    if (on) Icon(GuguIcon.Check, textColor, 16.dp, strokeWidth = 2.8f)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        font.label,
                        style = GuguTheme.type.body.copy(fontFamily = rememberDanmakuFontFamily(font), fontWeight = FontWeight.Medium),
                        color = textColor,
                        maxLines = 1,
                    )
                    Text(DANMAKU_SAMPLE, style = danmakuSampleStyle(font, DanmakuWeight.Regular, 12f), color = dim, maxLines = 1)
                }
            }
        }
    }
}





fun danmakuFontScaleLabel(scale: Double): String {
    val name = when {
        scale < 0.9 -> "小"
        scale < 1.15 -> "标准"
        scale < 1.6 -> "大"
        else -> "特大"
    }
    val hundredths = (scale * 100).roundToInt()
    val num = if (hundredths % 100 == 0) "${hundredths / 100}×" else "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}×"
    return "$name · $num"
}


fun danmakuDpLabel(v: Double): String {
    val tenths = (v * 10).roundToInt()
    return "${tenths / 10}.${tenths % 10} dp"
}


fun danmakuPercentLabel(v: Double): String = "${(v * 100).roundToInt()}%"






@Composable
internal fun DanmakuWeightChips(
    font: DanmakuFont,
    weight: DanmakuWeight,
    onPick: (DanmakuWeight) -> Unit,
    tag: String,
    textColor: Color = GuguTheme.colors.text,
    dim: Color = GuguTheme.colors.textFaint,
    modifier: Modifier = Modifier,
) {
    val bundled = font != DanmakuFont.System



    val shown = if (bundled && weight == DanmakuWeight.Regular) DanmakuWeight.Medium else weight
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (w in DanmakuWeight.entries) {
                val enabled = !(bundled && w == DanmakuWeight.Regular)
                Box(Modifier.alpha(if (enabled) 1f else 0.4f)) {

                    FilterChip(w.label, shown == w, { if (enabled) onPick(w) }, Modifier.testTag("$tag-${w.id}").semantics {
                        if (!enabled) disabled()

                        if (shown == w) selected = true
                    })
                }
            }
        }
        Text(
            if (bundled) "该字体只有中等与粗体" else "系统字体有常规、中等和真粗体",
            style = GuguTheme.type.caption,
            color = dim,
            maxLines = 1,
            modifier = Modifier.testTag("$tag-hint"),
        )
    }
}






fun outlineCapDpFor(heightDp: Double, fontScale: Double, density: Float): Double =
    com.gugugaga.danmaku.render.outlineCapDp(com.gugugaga.danmaku.render.danmakuFontPx(heightDp, fontScale), density.toDouble())


@Composable
fun windowOutlineCapDp(fontScale: Double): Double {
    val density = LocalDensity.current.density
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val heightDp = if (window.height > 0) window.height / density else 1080.0
    return outlineCapDpFor(heightDp.toDouble(), fontScale, density)
}