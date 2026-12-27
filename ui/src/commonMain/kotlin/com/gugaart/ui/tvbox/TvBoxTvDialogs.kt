package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.pan.PanKind
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvButton
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvModal
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.system.TvEditText
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.FocusZoneScope
import com.gugugaga.ds.focus.ZoneRestore
import com.gugugaga.ds.focus.focusZone
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.launch




@Composable
internal fun QrLoginBlock(k: PanKind, onSignedIn: () -> Unit) {
    val colors = Guga.colors
    val state = rememberQrLogin(k, onSignedIn)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(360.dp).background(Color.White), contentAlignment = Alignment.Center) {
            val q = state.qr
            if (q != null && state.problem == null) com.gugaart.ui.qr.QrImage(q.content, Modifier.size(340.dp))
            else if (state.problem == null) BasicText("正在加载二维码", style = Guga.song(22.sp, color = Color(0xFF555555)))
        }
        Column(Modifier.padding(start = 40.dp)) {
            BasicText(state.line(k), style = Guga.song(34.sp, FontWeight.Black), maxLines = 2)
            BasicText("请使用手机扫描二维码；登录信息仅保存在本设备", Modifier.padding(top = 14.dp), style = Guga.note(22.sp, colors.faint), maxLines = 2)
            if (state.canRetry) {
                Spacer(Modifier.height(20.dp))
                TvButton("刷新二维码", { state.retry() }, key = "qr-retry", icon = GuguIcon.RotateCw)
            }
        }
    }
}


@Composable
fun TvPanLoginHost() {
    val k = PanLoginPrompt.kind ?: return
    val colors = Guga.colors
    TvModal()
    TvBack { PanLoginPrompt.cancel() }
    Box(Modifier.fillMaxSize().background(colors.paper.copy(alpha = TvSpec.SCRIM_ALPHA)).testTag("tvbox-tv-pan-login"), contentAlignment = Alignment.Center) {
        FocusZoneScope("tv-pan-login") {
            Column(Modifier.background(colors.paper).border(1.dp, colors.ink.copy(alpha = 0.6f)).focusZone("tv-pan-login", ZoneRestore.Nearest, trap = true, trapActive = { PanLoginPrompt.kind != null }).padding(48.dp)) {
                BasicText("登录${panName(k)}后播放", style = Guga.song(44.sp, FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
                Spacer(Modifier.height(32.dp))
                QrLoginBlock(k) { PanLoginPrompt.done() }
                Spacer(Modifier.height(32.dp))
                TvButton("取消", { PanLoginPrompt.cancel() }, key = "pan-login-cancel", default = true)
            }
        }
    }
}


@Composable
fun TvBoxTmdbPromptHost() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val g = LocalGraph.current
    val active = TvBoxHub.active
    LaunchedEffect(active != null) { if (active != null) TvBoxTmdbPrompt.maybeShow(g) }
    if (!TvBoxTmdbPrompt.open) return
    val colors = Guga.colors
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun save() {
        if (busy) return
        busy = true
        note = "正在验证"
        scope.launch {
            val ok = TvBoxTmdbPrompt.save(g, key)
            busy = false
            note = if (ok) null else "验证失败，请检查令牌和网络"
        }
    }
    TvModal()
    TvBack { if (editing) editing = false else TvBoxTmdbPrompt.later() }


    LaunchedEffect(adding, editing) {
        val k = com.gugugaga.ds.focus.fullFocusKey("tv-tmdb", if (adding) "tmdb-key" else "tmdb-add")
        while (TvBoxTmdbPrompt.open) {
            val at = g.focus.lastFocusedKey
            if ((at == null || !at.startsWith("tv-tmdb/")) && g.focus.isAttached(k)) g.focus.request(k)
            kotlinx.coroutines.delay(300)
        }
    }
    Box(Modifier.fillMaxSize().background(colors.paper.copy(alpha = TvSpec.SCRIM_ALPHA)).testTag("tvbox-tv-tmdb"), contentAlignment = Alignment.Center) {
        FocusZoneScope("tv-tmdb") {
            Column(Modifier.width(1040.dp).background(colors.paper).border(1.dp, colors.ink.copy(alpha = 0.6f)).focusZone("tv-tmdb", ZoneRestore.Nearest, trap = true, trapActive = { TvBoxTmdbPrompt.open }).padding(48.dp)) {
                BasicText("添加 TMDB 令牌", style = Guga.song(44.sp, FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
                BasicText(
                    "提高搜索、集数、弹幕和字幕的匹配准确度",
                    Modifier.padding(top = 18.dp),
                    style = Guga.song(26.sp, color = colors.dim, lineHeight = 40.sp),
                    maxLines = 2,
                )
                Spacer(Modifier.height(32.dp))
                if (adding) {
                    TvFocusable(onClick = { editing = !editing }, modifier = Modifier.fillMaxWidth().then(if (editing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier.border(1.dp, colors.line)), key = "tmdb-key", label = "TMDB 令牌", default = true) { focused ->
                        Box(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
                            if (editing) {
                                TvEditText(key, { key = it; note = null }, false, KeyboardType.Ascii, ImeAction.Done, { editing = false; save() }) { editing = false }
                            } else {
                                BasicText(key.ifEmpty { "TMDB 令牌" }, style = Guga.song(26.sp, FontWeight.Black, if (focused) colors.onInk else if (key.isEmpty()) colors.faint else colors.ink), maxLines = 1)
                            }
                        }
                    }
                    note?.let { BasicText(it, Modifier.padding(top = 12.dp), style = Guga.song(22.sp, color = if (busy) colors.dim else colors.seal), maxLines = 1) }
                    Spacer(Modifier.height(28.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                        TvButton("保存", { save() }, key = "tmdb-save")
                        TvButton("取消", { adding = false; note = null }, key = "tmdb-cancel")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                        TvButton("添加", { adding = true }, key = "tmdb-add", default = true)
                        TvButton("忽略", { TvBoxTmdbPrompt.ignore(g) }, key = "tmdb-ignore")
                    }
                }
            }
        }
    }
}
