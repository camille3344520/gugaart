package com.gugaart.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.THUMB_W
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.theme.Guga
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ImageType
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/*
 * 预告与花絮（2.2）：Emby 的本地预告片（`LocalTrailers`）和花絮 / 特辑（`SpecialFeatures`）。详情页在演职人员之后、剧照之前
 * 放一排 16:9 的卡（手机 / 电脑）；电视在动作行多一个「预告花絮」，页边列出来。点一个 = 直接播。网上的预告（YouTube 链接）不放。
 */

@Immutable
data class Extra(val id: String, val name: String, val trailer: Boolean, val runtimeSec: Long?, val image: String?)

/** 卡片下面那行小字：「预告 · 2:31」/「花絮」。纯函数，有单测。 */
fun extraNote(e: Extra): String = listOfNotNull(if (e.trailer) "预告" else "花絮", e.runtimeSec?.takeIf { it > 0 }?.let { Rules.clock(it * 1000).let { c -> if (c.length == 5 && c[0] == '0') c.drop(1) else c } }).joinToString(" · ")

/** 名字：服务器给的；预告片常常就叫片名，换成「预告片」。纯函数，有单测。 */
fun extraName(name: String, trailer: Boolean, title: String): String {
    val n = name.trim()
    return if (n.isEmpty() || n == title.trim()) (if (trailer) "预告片" else "花絮") else n
}

private fun EmbyClient.extraOf(item: BaseItemDto, trailer: Boolean, title: String): Extra = Extra(
    id = item.id,
    name = extraName(item.name, trailer, title),
    trailer = trailer,
    runtimeSec = item.runTimeTicks?.let { it / 10_000_000 },
    image = item.imageTags["Primary"]?.takeIf { it.isNotEmpty() }?.let { imageUrl(item.id, ImageType.Primary, ImageUrlOptions(tag = it, maxWidth = THUMB_W)) }
        ?: item.backdropImageTags.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { imageUrl(item.id, ImageType.Backdrop, ImageUrlOptions(tag = it, index = 0, maxWidth = THUMB_W)) },
)

/** 预告在前、花絮在后；某一样取失败就当没有。 */
suspend fun loadExtras(client: EmbyClient, t: Title): List<Extra> = coroutineScope {
    val trailers = async { runCatching { client.getLocalTrailers(t.id) }.getOrDefault(emptyList()) }
    val features = async { runCatching { client.getSpecialFeatures(t.id) }.getOrDefault(emptyList()) }
    trailers.await().map { client.extraOf(it, true, t.name) } + features.await().map { client.extraOf(it, false, t.name) }
}

/** 这部片的预告与花絮；服务器说没有就不取。 */
@Composable
fun rememberExtras(t: Title): List<Extra> {
    if (t.extras <= 0) return emptyList()
    return rememberLoad("extras", t.id) { loadExtras(it, t) }.value.orEmpty()
}

/** 一排卡（手机 / 电脑）。没有就什么都不画。 */
@Composable
fun ExtrasBand(extras: List<Extra>, onPlay: (Extra) -> Unit, modifier: Modifier = Modifier, cardWidth: Dp = 232.dp, margin: Dp = Guga.dimens.margin, header: Boolean = true) {
    if (extras.isEmpty()) return
    val colors = Guga.colors
    Column(modifier.testTag("detail-extras")) {
        if (header) SectionHeader("预告与花絮", "EXTRAS", Modifier.padding(horizontal = margin), trailing = "${extras.size} 个")
        Row(Modifier.padding(top = if (header) 16.dp else 0.dp).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            extras.forEachIndexed { i, e ->
                val press = rememberPressState()
                Column(Modifier.width(cardWidth).pressGraphics(press).pressable(press, label = e.name, onClick = { onPlay(e) }).testTag("extra-$i")) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(colors.inkWell)) {
                        CoverImage(e.image, Modifier.fillMaxSize())
                    }
                    BasicText(e.name, Modifier.padding(top = 8.dp), style = Guga.song(14.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(extraNote(e), Modifier.padding(top = 2.dp), style = Guga.numeral(11.sp, colors.dim), maxLines = 1)
                }
            }
        }
    }
}
