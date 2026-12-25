package com.gugugaga.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugugaga.app.media.ImagePurpose
import com.gugugaga.app.media.ImageSizes
import com.gugugaga.app.media.cardTexts
import com.gugugaga.app.media.episodeStillUrls
import com.gugugaga.app.media.landscapeUrls
import com.gugugaga.app.media.remainingText
import com.gugugaga.app.media.rememberOnScreen
import com.gugugaga.app.media.rememberRemoteImage
import com.gugugaga.app.media.watchProgress
import com.gugugaga.app.nav.Paths
import com.gugugaga.app.history.playedAtLabel
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.lastPlayedMs
import com.gugugaga.ds.glass.glassFlatSource
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.MenuSeparator
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme


private val TV_ROW_CIRCLE = 34.dp





@Composable
internal fun TvPageHeading(
    title: String, caption: String? = null, modifier: Modifier = Modifier, bottom: Dp = GuguTheme.dimens.r(2f),
    titleTag: String? = null, captionTag: String = "page-caption",
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens

    Column(modifier.fillMaxWidth().padding(top = d.r(1.4f), bottom = bottom), verticalArrangement = Arrangement.spacedBy(d.r(0.3f))) {
        Text(
            title, if (titleTag != null) Modifier.testTag(titleTag) else Modifier, weight = FontWeight.Bold, size = remSp(2f), maxLines = 1,
            style = GuguTheme.type.heading.copy(letterSpacing = (-0.02f).em, lineHeight = 1.2f.em),
        )
        if (caption != null) Text(caption, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1, modifier = Modifier.testTag(captionTag))
    }
}










@Composable
internal fun TvHistoryRow(item: BaseItemDto, kind: HistoryRowKind, onMarkUnplayed: () -> Unit, modifier: Modifier = Modifier, meta: String? = null, nowMs: Long = 0L) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val session by g.session.session.collectAsState()


    val texts = remember(item) { cardTexts(item) }
    val historical = kind == HistoryRowKind.History
    val progress = remember(item, historical) { if (historical) watchProgress(item) else null }
    val remaining = remember(item, historical) { if (historical) remainingText(item) else null }
    val whenText = remember(item, historical, nowMs) {
        if (historical) playedAtLabel(lastPlayedMs(item), if (nowMs > 0L) nowMs else currentTimeMillis()) else ""
    }
    val ctx = session?.client?.urlContext







    val onScreen = rememberOnScreen(margin = d.r(2f))
    val opts = ImageSizes.options(ImagePurpose.CardWide)
    val image = rememberRemoteImage(
        remember(item, ctx) {
            ctx?.let { if (item.type == "Episode") episodeStillUrls(it, item, opts = opts) else landscapeUrls(it, item, opts) }.orEmpty()
        },
        enabled = onScreen.visible,
    )
    val playable = item.type == "Movie" || item.type == "Episode"
    val pos = item.userData?.playbackPositionTicks
    val shape = remember(d) { RoundedCornerShape(d.radiusLg) }
    val artShape = remember(d) { RoundedCornerShape(d.radiusMd) }
    val artW = d.r(11f)
    val artH = d.r(6.2f)
    var menuOpen by remember { mutableStateOf(false) }
    val anchor = remember { SceneAnchor() }
    val press = rememberPressState(PressKind.Button)

    val play = { g.nav.navigate(Paths.play(item.id, startMs = if (pos != null && pos > 0 && progress != null) (pos + 5_000) / 10_000 else null)) }
    val details = { g.nav.navigate(Paths.itemTarget(item.id, item.type)) }
    val label = remember(texts) { "${texts.first}${texts.second?.let { "，$it" } ?: ""}" }

    val markUnplayedNow by rememberUpdatedState(onMarkUnplayed)
    val menu = remember(item, playable, historical, pos, progress) {
        buildList<com.gugugaga.ds.components.MenuEntry> {
            if (playable) add(MenuItem(if (progress != null) "继续播放" else "播放", { play() }, icon = GuguIcon.Play))
            add(MenuItem("查看详情", { details() }, icon = GuguIcon.History))
            if (historical) {
                add(MenuSeparator)
                add(MenuItem("标记未看", { markUnplayedNow() }, icon = GuguIcon.Eye))
            }
        }
    }


    val cardPlate = remember(d, c, shape, item.id) {
        Modifier.fillMaxWidth().glassFlatSource(shape, c.fill1).background(c.fill1, shape).border(1.dp, c.border, shape)

            .padding(d.r(0.9f))
            .testTag("hrow-${item.id}")
    }
    val artBox = remember(d, c, artShape, artW, artH, item.id) {
        Modifier.size(artW, artH).clip(artShape).background(c.fill2).border(1.dp, c.border, artShape).testTag("hrow-art-${item.id}")
    }

    val openR = remember { FocusRequester() }
    val playR = remember { FocusRequester() }
    val moreR = remember { FocusRequester() }
    val afterOpen = if (playable) playR else moreR
    val beforeMore = if (playable) playR else openR

    Box(modifier.fillMaxWidth().then(onScreen.modifier)) {
        Box(
            cardPlate,
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .focusRing(press, artShape).pressGraphics(press)
                    .focusRequester(openR).focusProperties { right = afterOpen }
                    .pressable(press, label = label, onClick = details).testTag("hrow-open-${item.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(d.r(1.1f)),
            ) {
                Box(artBox) {
                    ArtImage(image, texts.first, Modifier.fillMaxHeight().fillMaxWidth())
                    if (progress != null) {
                        Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = d.r(0.4f), vertical = d.r(0.4f)).fillMaxWidth().height(d.r(0.25f)).clip(CircleShape).background(Color.White.copy(alpha = 0.3f)).testTag("hrow-bar")) {
                            Box(Modifier.fillMaxWidth(progress.toFloat()).fillMaxHeight().clip(CircleShape).background(Color.White))
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.r(0.12f))) {
                    Text(texts.first, weight = FontWeight.Bold, maxLines = 1)
                    if (texts.second != null) Text(texts.second!!, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
                    if (meta != null) Text(meta, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
                    else if (historical) {
                        val first = remaining ?: if (item.userData?.played == true) "已看完" else ""
                        if (first.isNotEmpty()) Text(first, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
                        if (whenText.isNotEmpty()) Text(whenText, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
                    }
                }
            }

            Box(Modifier.size(artW, artH)) {
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 8.dp).testTag("hrow-actions-${item.id}"),
                    horizontalArrangement = Arrangement.spacedBy(maxOf(ROW_ACTION_GAP, d.r(0.75f))),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (playable) IconButton(
                        GuguIcon.Play, if (progress != null) "继续播放" else "播放", { play() },
                        Modifier.focusRequester(playR).focusProperties { left = openR; right = moreR }.testTag("hrow-play-${item.id}"), size = ButtonSize.Sm, sizeOverride = TV_ROW_CIRCLE,
                    )
                    IconButton(
                        GuguIcon.Ellipsis, "更多操作", { menuOpen = !menuOpen },
                        Modifier.sceneAnchor(anchor).focusRequester(moreR).focusProperties { left = beforeMore }.testTag("hrow-more-${item.id}"), size = ButtonSize.Sm, sizeOverride = TV_ROW_CIRCLE, pressed = menuOpen,
                    )
                }
            }
        }
        Menu(open = menuOpen, anchor = anchor, onDismiss = { menuOpen = false }, items = menu)
    }
}
