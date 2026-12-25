package com.gugugaga.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.model.describeWideCard
import com.gugugaga.app.model.jsToFixed
import com.gugugaga.app.model.CardImageKind
import com.gugugaga.core.BaseItemDto
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.ArtProgress
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.focus.focusKey
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme








internal fun senSubtitle(item: BaseItemDto): String {
    if (item.type == "Episode") {
        val s = item.parentIndexNumber?.let { "S" + it.toString().padStart(2, '0') }
        val e = item.indexNumber?.let { "E" + it.toString().padStart(2, '0') }
        return listOfNotNull(s, e, item.name.takeIf { it.isNotBlank() }).joinToString(" · ")
    }
    return item.productionYear?.toString() ?: ""
}


internal fun senTitle(item: BaseItemDto): String = if (item.type == "Episode") item.seriesName ?: item.name else item.name


@Composable
internal fun CountLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = GuguTheme.colors
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier.clip(shape).pressHighlight(press, shape).focusRing(press, shape).pressable(press, label = "查看全部（$text）", onClick = onClick).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text, color = c.textDim, weight = FontWeight.SemiBold, size = remSp(1.05f), style = GuguTheme.type.body.copy(fontFeatureSettings = "tnum"))
        Icon(GuguIcon.ChevronRight, c.textDim, 18.dp, strokeWidth = 2.6f)
    }
}


@Composable
internal fun SenWideCard(item: BaseItemDto, width: Dp, onOpen: () -> Unit, tag: String? = null, priority: com.gugugaga.app.data.ImagePriority = com.gugugaga.app.data.ImagePriority.Visible) {
    val c = GuguTheme.colors
    val ctx = rememberUrlContext()
    val model = remember(item) { describeWideCard(item) }
    val image = rememberImage(remember(item, ctx) { ctx?.let { com.gugugaga.app.media.landscapeUrls(it, item, cardImageOptions(CardImageKind.Landscape)) }.orEmpty() }, priority = priority)
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(14.dp)
    val title = senTitle(item)
    val sub = senSubtitle(item)

    val contextMenu = LocalItemContextMenu.current
    val onLong = if (contextMenu != null) ({ contextMenu.open(item) }) else null
    Column(
        Modifier.focusKey(item.id).width(width).pressable(press, label = listOf(title, sub).filter { it.isNotEmpty() }.joinToString("，"), onLongClick = onLong, onClick = onOpen).then(if (tag != null) Modifier.testTag(tag) else Modifier),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).focusRing(press, shape, lift = 0.67f).pressGraphics(press).clip(shape)
                .background(if (c.isDark) Color(0xFF2B2B2F) else Color(0xFFDADADD)).pressHighlight(press, shape)
                .testTag("sen-still-${item.id}"),
        ) {

            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(GuguIcon.Clapperboard, c.textFaint, 44.dp, strokeWidth = 1.6f) }
            ArtImage(image, title, Modifier.fillMaxSize())
            if (model.progress != null) ArtProgress(model.progress.toFloat(), Modifier.align(Alignment.BottomCenter).padding(8.dp))
        }
        Text(title, Modifier.padding(start = 6.dp, top = 6.dp), weight = FontWeight.SemiBold, size = remSp(SEN_TITLE_SP), maxLines = 1)
        if (sub.isNotEmpty()) Text(sub, Modifier.padding(start = 6.dp), style = GuguTheme.type.caption, size = remSp(SEN_SUB_SP), color = c.textDim, weight = FontWeight.Medium, maxLines = 1)
    }
}


@Composable
internal fun SenPosterCard(item: BaseItemDto, width: Dp, onOpen: () -> Unit, tag: String? = null, priority: com.gugugaga.app.data.ImagePriority = com.gugugaga.app.data.ImagePriority.Visible) {
    val c = GuguTheme.colors
    val ctx = rememberUrlContext()
    val image = rememberImage(remember(item, ctx) { ctx?.let { com.gugugaga.app.media.portraitUrls(it, item, cardImageOptions(CardImageKind.Portrait)) }.orEmpty() }, priority = priority)
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(12.dp)
    val title = senTitle(item)
    val rating = item.communityRating?.takeIf { it > 0 }
    val contextMenu = LocalItemContextMenu.current
    val onLong = if (contextMenu != null) ({ contextMenu.open(item) }) else null
    Column(
        Modifier.focusKey(item.id).width(width).pressable(press, label = title, onLongClick = onLong, onClick = onOpen).then(if (tag != null) Modifier.testTag(tag) else Modifier),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).focusRing(press, shape, lift = 0.67f).pressGraphics(press).clip(shape)
                .background(if (c.isDark) Color(0xFF2B2B2F) else Color(0xFFDADADD)).pressHighlight(press, shape)
                .testTag("sen-poster-${item.id}"),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(GuguIcon.Film, c.textFaint, 36.dp, strokeWidth = 1.6f) }
            ArtImage(image, title, Modifier.fillMaxSize())
            if (rating != null) {
                Text(
                    jsToFixed(rating.toDouble(), 1),
                    Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 5.dp, vertical = 1.dp).testTag("rating"),
                    color = Color.White, weight = FontWeight.Bold, size = remSp(0.6875f), style = GuguTheme.type.label.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
        Text(title, Modifier.padding(start = 4.dp, top = 2.dp), weight = FontWeight.Medium, size = remSp(SEN_SUB_SP), color = c.textDim, maxLines = 1)
    }
}





private const val SEN_TITLE_SP = 1.0625f
private const val SEN_SUB_SP = 0.875f
