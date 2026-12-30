package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.LocalTvLane
import com.gugaart.ui.tv.LocalTvRegister
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvKitSpec
import com.gugaart.ui.tv.TvRegisterMark
import com.gugaart.ui.tv.tv
import com.gugaart.ui.tv.tvCardFrame
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.delay






internal object TvBoxCardSpec {

    val CAPTION_H = 68.dp
    val LINE_GAP = 4.dp
    const val LEADING = 1.3f


    const val WHOLE = 0.86f


    val CARD = Color(0xFF1C1914)

    val MONOGRAM = 88.sp
    val MONOGRAM_RULE_W = 40.dp
    val MONOGRAM_RULE_H = 3.dp


    const val MONOGRAM_LATE_MS = 300L
}


@Immutable
internal data class TvBoxCardText(val name: String, val season: String?)

private val SEASON_IN_NAME = Regex("""第\s*[0-9一二三四五六七八九十]+\s*[季部]|(?<![A-Za-z0-9])[Ss]\d{1,2}(?![A-Za-z0-9])""")


private val FILE_NAME = Regex("""\.(?:mp4|mkv|ts|avi|mov|flv|m2ts|webm|rmvb|wmv|mpg|mpeg|vob|iso|strm|mp3)\s*$""", RegexOption.IGNORE_CASE)
private val SQUARE = Regex("""\[[^\]]*\]|【[^】]*】""")
private val ROUND = Regex("""[（(]([^）)]*)[）)]""")


private val PART = Regex("""[上中下][部集卷篇]?|\d{1,2}|[一二三四五六七八九十]{1,3}""")


private val QUALITY = Regex("""[._-]?(?<![A-Za-z])(?:(?<!\d)(?:4k|8k|(?:2160|1080|720|480)p)|uhd|fhd|hdr10\+?|hdr|bd|hd)+(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)


private val VERSION = Regex("""(?:国语|粤语|中字|双语|多语|无删减|未删减|导演剪辑版|剪辑版|真彩|臻彩|超清|蓝光|杜比视界|杜比|高码率|高码|纯净)+版?(?![\p{L}\p{N}])""")


private val FRAMES = Regex("""(?<![\p{L}\p{N}])(?:24|25|30|48|50|60|90|120|144)\s*(?:帧率?|fps)(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
private val STATUS = Regex("""更新?至\s*第?\s*\d+\s*集|全\s*\d+\s*集|(?:已完结|完结|更新中)(?![\p{L}\p{N}])""")
private val GAPS = Regex("""\s+""")







internal fun tvboxCardText(raw: String): TvBoxCardText {
    val whole = TvBoxCardText(raw.trim(), null)
    if (FILE_NAME.containsMatchIn(raw)) return whole
    val name = raw.replace(SQUARE, " ").replace(ROUND) { if (PART.matches(it.groupValues[1].trim())) it.value else " " }
        .replace(QUALITY, " ").replace(FRAMES, " ").replace(VERSION, " ").replace(STATUS, " ").replace(SEASON_IN_NAME, " ")
        .replace(GAPS, " ").trim { it in EDGES }
    if (name.replace(ROUND, "").none { it.isLetterOrDigit() }) return whole
    val season = SEASON_IN_NAME.find(raw)?.value?.replace(" ", "")
    return TvBoxCardText(name, season?.let { s -> if (s[0] == '第') s else "第 ${s.drop(1).toInt()} 季" })
}

private const val EDGES = " -·：:/|"





internal fun tvboxPosterQuery(raw: String): String = tvboxCardText(raw).name.let { n -> n.replace(ROUND, " ").trim().ifEmpty { n } }


internal fun tvboxMonogram(name: String): String {
    val words = name.split(NOT_LETTERS).filter { it.isNotEmpty() }
    val first = words.firstOrNull() ?: return ""
    if (first.any { it.isCjk() }) return words.joinToString("").take(2)
    val second = words.getOrNull(1)?.takeIf { w -> first[0].isLetter() && w.none { it.isCjk() } }
    return (if (second != null) "${first[0]}${second[0]}" else first.take(2)).uppercase()
}

private val NOT_LETTERS = Regex("""[^\p{L}\p{N}]+""")

private fun Char.isCjk() = code >= 0x2E80






@Composable
internal fun TvBoxPosterCard(
    title: Title,
    poster: String?,
    sub: String?,
    box: IntSize,
    key: String,
    onClick: () -> Unit,
    default: Boolean = false,
    raw: Boolean = title.kind == Kind.Other,
    onLongClick: (() -> Unit)? = null,
    onFocus: (() -> Unit)? = null,
) {
    val shown = if (title.kind == Kind.Other) poster else rememberStandInPoster(poster, title.name, title.year)
    val text = remember(title.name, raw) { if (raw) TvBoxCardText(title.name, null) else tvboxCardText(title.name) }
    val press = rememberPressState()
    val focused = remember(press) { { press.focused } }
    val tv = LocalWideNav.current.tv
    val picture = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val register = LocalTvRegister.current
    val lane = LocalTvLane.current
    val gotFocus = remember(tv, onFocus) {
        {
            picture[0]?.takeIf { it.isAttached }?.let { tv.focusedPicture = it.boundsInRoot() }
            onFocus?.invoke()
            Unit
        }
    }
    TvFocusable(onClick, Modifier.width(TvKitSpec.POSTER_W).testTag("tv-poster"), TvFocusKind.Card, key, default, title.name, onLongClick = onLongClick, press = press, origin = LIFT, onFocus = gotFocus, frame = false, leaf = true) { _ ->
        TvRegisterMark(press) { picture[0] }
        Column {
            Box(
                Modifier.fillMaxWidth().height(TvKitSpec.POSTER_H)
                    .onGloballyPositioned { c ->
                        picture[0] = c
                        if (focused()) {
                            tv.focusedPicture = c.boundsInRoot()
                            register?.nudge(c, lane)
                        }
                    }
                    .then(if (register == null) Modifier.tvCardFrame(focused) else Modifier)
                    .background(TvBoxCardSpec.CARD)
                    .border(1.dp, Guga.colors.ink.copy(alpha = 0.16f)),
            ) {
                CoverImage(shown, Modifier.fillMaxSize(), Framing(0.5f, 0.5f), knownSize = box, whole = TvBoxCardSpec.WHOLE, placeholder = { TvBoxMonogram(text.name, shown) })
            }
            TvBoxCaption(text, sub, focused)
        }
    }
}

private val LIFT = TransformOrigin(0.5f, 0.4f)
private val PAPER = listOf(Color(0xFF2A251C), Color(0xFF17140F))


@Composable
internal fun TvBoxMonogram(name: String, poster: String?, letters: TextUnit = TvBoxCardSpec.MONOGRAM) {
    val colors = Guga.colors
    var late by remember(poster) { mutableStateOf(poster == null) }
    if (!late) LaunchedEffect(poster) {
        delay(TvBoxCardSpec.MONOGRAM_LATE_MS)
        late = true
    }
    Box(
        Modifier.fillMaxSize().drawBehind { drawRect(Brush.linearGradient(PAPER, Offset.Zero, Offset(size.width * 0.5f, size.height))) }.testTag("tv-nopic"),
        contentAlignment = Alignment.Center,
    ) {
        if (!late) return@Box
        BasicText(remember(name) { tvboxMonogram(name) }, style = Guga.song(letters, FontWeight.Black, colors.faint), maxLines = 1, softWrap = false)
        Box(Modifier.align(Alignment.BottomStart).padding(18.dp).width(TvBoxCardSpec.MONOGRAM_RULE_W).height(TvBoxCardSpec.MONOGRAM_RULE_H).background(colors.line))
    }
}


@Composable
private fun TvBoxCaption(text: TvBoxCardText, sub: String?, focused: () -> Boolean) {
    val colors = Guga.colors
    val ink = colors.ink
    val dim = colors.dim
    val faint = colors.faint
    val second = listOfNotNull(text.season, sub?.trim()?.takeIf { it.isNotEmpty() }).joinToString(" · ")
    Layout(
        {

            BasicText(
                text.name,
                style = Guga.song(TvKitSpec.CAPTION, FontWeight.Bold, lineHeight = TvKitSpec.CAPTION * TvBoxCardSpec.LEADING),
                color = { if (focused()) ink else dim },
                maxLines = if (text.season != null) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(second, style = Guga.song(TvKitSpec.CAPTION_SUB, FontWeight.SemiBold), color = { if (focused()) dim else faint }, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        Modifier.padding(top = TvKitSpec.CAPTION_GAP).fillMaxWidth().height(TvBoxCardSpec.CAPTION_H),
    ) { (name, more), c ->
        val loose = Constraints(maxWidth = c.maxWidth)
        val a = name.measure(loose)
        val line = (TvKitSpec.CAPTION * TvBoxCardSpec.LEADING).toPx()
        val b = if (second.isNotEmpty() && a.height < line * 1.5f) more.measure(loose) else null
        layout(c.maxWidth, c.maxHeight) {
            a.place(0, 0)
            b?.place(0, a.height + TvBoxCardSpec.LINE_GAP.roundToPx())
        }
    }
}
