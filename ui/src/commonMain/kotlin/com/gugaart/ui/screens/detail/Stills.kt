package com.gugaart.ui.screens.detail

import com.gugaart.ui.presswork.meltingRail
import androidx.compose.foundation.Canvas
import com.gugaart.ui.components.ScrollArrows
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.getItemShared
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.model.Still
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt













@Composable
fun rememberItemStills(id: String): List<Still> {
    val load = rememberLoad("stills", id) { it.getItemShared(id) }
    val item = load.value ?: return emptyList()

    val client = com.gugaart.ui.data.LocalBrowseServer.current?.client ?: com.gugugaga.app.ui.LocalGraph.current.session.session.value?.client
    val secret = com.gugaart.ui.data.Privacy.hides(client, item.id, item.seriesId) != false
    return com.gugugaga.app.ui.rememberStills(if (secret) remember(item) { item.copy(providerIds = emptyMap()) } else item)
}





fun episodeStillFallback(episodeNo: Int?, stills: List<Still>, seriesImage: String?): String? {
    if (stills.isEmpty()) return seriesImage
    val n = ((episodeNo ?: 1) - 1).mod(stills.size)
    return stills[n].thumb
}


const val MIN_STILLS = 2

fun showStills(stills: List<Still>): Boolean = stills.size >= MIN_STILLS





@Composable
fun StillsBand(stills: List<Still>, onOpen: (Int) -> Unit, modifier: Modifier = Modifier, cardWidth: Dp = 232.dp, margin: Dp = Guga.dimens.margin, header: Boolean = true, arrows: Boolean = false) {
    if (!showStills(stills)) return
    val colors = Guga.colors
    Column(modifier.testTag("detail-stills")) {
        if (header) SectionHeader("剧照", "STILLS", Modifier.padding(horizontal = margin), trailing = "${stills.size} 张")
        val scroll = rememberScrollState()
        Box(Modifier.padding(top = if (header) 16.dp else 0.dp).fillMaxWidth()) {
            Row(Modifier.meltingRail(scroll).padding(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                stills.forEachIndexed { i, s ->
                    val press = rememberPressState()
                    Box(
                        Modifier.width(cardWidth).aspectRatio(16f / 9f)
                            .pressGraphics(press)
                            .pressable(press, label = "剧照 ${i + 1}", onClick = { onOpen(i) })
                            .background(colors.inkWell)
                            .testTag("still-$i"),
                    ) {
                        CoverImage(s.thumb, Modifier.fillMaxSize())
                    }
                }
            }
            if (arrows) {
                val page = with(androidx.compose.ui.platform.LocalDensity.current) { (cardWidth + 10.dp).toPx() * 3 }
                ScrollArrows(scroll, page, top = cardWidth * (9f / 16f) / 2 - cardWidth * 0.09f, inset = margin / 2, size = cardWidth * 0.18f, tag = "d-stills")
            }
        }
    }
}





@Composable
fun StillsViewer(stills: List<Still>, start: Int, onClose: () -> Unit) {
    if (stills.isEmpty()) return
    val colors = Guga.colors
    val type = Guga.type
    val pager = rememberPagerState(initialPage = start.coerceIn(0, stills.size - 1)) { stills.size }
    val scope = rememberCoroutineScope()
    val close = rememberUpdatedState(onClose)
    val back = LocalBackDispatcher.current
    DisposableEffect(back) {
        val off = back.push {
            close.value()
            true
        }
        onDispose { off() }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun go(delta: Int) {
        val to = (pager.currentPage + delta).coerceIn(0, stills.size - 1)
        if (to != pager.currentPage) scope.launch { pager.animateScrollToPage(to) }
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(focus)
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionLeft -> { go(-1); true }
                    Key.DirectionRight -> { go(1); true }

                    Key.DirectionUp, Key.DirectionDown -> true
                    Key.Escape -> { close.value(); true }
                    else -> false
                }
            }
            .focusable()
            .testTag("stills-viewer"),
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { stills[it].key }) { page ->
            val s = stills[page]
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close.value() } }) {
                StillPicture(s)
            }
        }

        val press = rememberPressState()
        Box(
            Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = Guga.dimens.statusBar + 12.dp)
                .pressGraphics(press)
                .pressable(press, label = "关闭剧照", onClick = { close.value() })
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("stills-close"),
        ) {
            BasicText("‹ 返回", style = Guga.song(type.caption, FontWeight.Bold, colors.ink), maxLines = 1)
        }

        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp)) {
            val s = stills[pager.currentPage]
            BasicText(
                "${(pager.currentPage + 1).toString().padStart(2, '0')} / ${stills.size.toString().padStart(2, '0')}  ·  剧照 STILLS",
                style = Guga.note(type.caption, colors.dim),
                maxLines = 1,
            )
            s.caption?.takeIf { it.isNotBlank() }?.let {
                BasicText(it, Modifier.padding(top = 4.dp), style = Guga.song(type.caption, color = colors.ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}


@Composable
private fun StillPicture(still: Still) {
    val small = rememberImage(still.thumb, keepPrevious = true)
    val large = rememberImage(still.src, keepPrevious = true)
    val img = large ?: small
    Canvas(Modifier.fillMaxSize()) { img?.let { drawFit(it) } }
}


fun DrawScope.drawFit(image: ImageBitmap) {
    val iw = image.width.toFloat()
    val ih = image.height.toFloat()
    if (iw <= 0f || ih <= 0f) return
    val scale = min(size.width / iw, size.height / ih)
    val w = (iw * scale).roundToInt()
    val h = (ih * scale).roundToInt()
    val x = ((size.width - w) / 2f).roundToInt()
    val y = ((size.height - h) / 2f).roundToInt()
    drawImage(image, dstOffset = IntOffset(x, y), dstSize = IntSize(w, h), filterQuality = FilterQuality.Medium)
}


fun fitRect(w: Float, h: Float, box: Size): Pair<Offset, Size> {
    val scale = min(box.width / w, box.height / h)
    val s = Size(w * scale, h * scale)
    return Offset((box.width - s.width) / 2f, (box.height - s.height) / 2f) to s
}





object StillsOverlay {
    var stills: List<Still> by androidx.compose.runtime.mutableStateOf(emptyList())
        private set
    var start: Int? by androidx.compose.runtime.mutableStateOf(null)
        private set

    fun open(list: List<Still>, index: Int) {
        stills = list
        start = index
    }

    fun close() {
        start = null
    }

    @Composable
    fun Host() {
        val s = start ?: return
        StillsViewer(stills, s) { close() }
    }
}


val LocalAutoOpenStill = androidx.compose.runtime.compositionLocalOf<Int?> { null }
