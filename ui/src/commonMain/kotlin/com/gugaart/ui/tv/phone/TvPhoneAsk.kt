package com.gugaart.ui.tv.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.qr.QrImage
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvManageRow
import com.gugaart.ui.tv.TvModal
import com.gugaart.ui.tv.TvServerSpec
import com.gugaart.ui.tv.TvSidePanel
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.tvTrap
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.FocusZoneScope
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive


const val TV_PHONE_ZONE = "tv-phone"


internal object TvPhoneSpec {

    val TOP = 40.dp


    val QR = 188.dp
    val QR_BIG = 212.dp
    val QUIET_BIG = 10.dp
    val GAP = 28.dp
    val TITLE = 28.sp
    val TITLE_BIG = 30.sp
    val TITLE_LINE = 38.sp
    val TIP = 22.sp
    val TIP_LINE = 30.sp
    val TIP_TOP = 10.dp
    val HOST = 20.sp
    val HOST_TOP = 6.dp


    val HEAD_AIR = 30.dp
    val FOOT_AIR = 26.dp
}


@Composable
internal fun TvPhoneCode(url: String, lead: String, modifier: Modifier = Modifier, big: Boolean = false) {
    val colors = Guga.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(if (big) TvPhoneSpec.QR_BIG else TvPhoneSpec.QR).background(Color.White).padding(if (big) TvPhoneSpec.QUIET_BIG else 0.dp)) { QrImage(url, Modifier.fillMaxSize()) }
        Column(Modifier.padding(start = TvPhoneSpec.GAP)) {
            BasicText(lead, style = Guga.song(if (big) TvPhoneSpec.TITLE_BIG else TvPhoneSpec.TITLE, FontWeight.Bold, lineHeight = TvPhoneSpec.TITLE_LINE), maxLines = 2)
            BasicText("手机与电视需连接同一网络", Modifier.padding(top = TvPhoneSpec.TIP_TOP), style = Guga.song(TvPhoneSpec.TIP, color = colors.dim, lineHeight = TvPhoneSpec.TIP_LINE), maxLines = 2)
            BasicText(url.removePrefix("http://").substringBefore('/'), Modifier.padding(top = TvPhoneSpec.HOST_TOP), style = Guga.numeral(TvPhoneSpec.HOST, colors.faint), maxLines = 1)
        }
    }
}


@Stable
internal class PhoneHostState {
    var host: PhoneFormHost? by mutableStateOf(null)
    var failed: Boolean by mutableStateOf(false)
}





@Composable
internal fun rememberPhoneHost(key: Any?, start: (live: () -> Boolean) -> PhoneFormHost?): PhoneHostState {
    val held = remember(key) { PhoneHostState() }
    val allowed = PhoneSites.allowed
    DisposableEffect(key, PhoneSites.turn, allowed) {
        var h: PhoneFormHost? = null
        if (allowed) h = start { h?.live != false }
        held.host = h
        held.failed = allowed && h == null
        onDispose { h?.stop() }
    }
    return held
}





@Composable
internal fun TvPhoneAsk(ask: PhoneAsk, modifier: Modifier = Modifier, submit: suspend (Map<String, String>) -> String?) {
    val take by rememberUpdatedState(submit)

    val scope = rememberCoroutineScope()
    val held = rememberPhoneHost(ask) { live ->
        startPhoneAsk(ask) { v ->
            try {
                scope.async { if (live()) take(v) else PhoneSites.CLOSED }.await()
            } catch (_: CancellationException) {
                currentCoroutineContext().ensureActive()
                PhoneSites.CLOSED
            }
        }
    }
    val host = held.host
    val failed = held.failed

    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(host) { if (host != null) view.bringIntoView() }
    Box(modifier.heightIn(min = if (failed) 0.dp else TvPhoneSpec.QR).bringIntoViewRequester(view).testTag("tv-phone-ask"), contentAlignment = Alignment.CenterStart) {
        host?.let { TvPhoneCode(it.url, ask.lead) }
        if (failed) BasicText("无法创建扫码页面，请使用遥控器输入", style = Guga.song(TvPhoneSpec.TIP, color = Guga.colors.dim, lineHeight = TvPhoneSpec.TIP_LINE), maxLines = 2)
    }
}


@Composable
internal fun BoxScope.TvPhonePanel(open: Boolean, ask: PhoneAsk, onClose: () -> Unit, submit: suspend (Map<String, String>) -> String?) {
    if (open) {
        TvModal()
        TvBack { onClose() }
    }
    TvSidePanel(open, scrim = true) {
        val g = LocalGraph.current

        LaunchedEffect(Unit) {
            var steady = 0
            repeat(80) {
                if (g.focus.lastFocusedKey == "$TV_PHONE_ZONE/$CLOSE") {
                    if (++steady >= 4) return@LaunchedEffect
                } else {
                    steady = 0
                    g.focus.request("$TV_PHONE_ZONE/$CLOSE")
                }
                delay(16)
            }
        }
        FocusZoneScope(TV_PHONE_ZONE) {
            Column(
                Modifier
                    .fillMaxSize()
                    .tvTrap(TV_PHONE_ZONE) { open }
                    .onPreviewKeyEvent { e ->
                        if (e.key != Key.DirectionLeft) return@onPreviewKeyEvent false
                        if (e.type == KeyEventType.KeyDown) onClose()
                        true
                    }
                    .padding(start = TvServerSpec.PAD, end = TvSpec.RIGHT, top = TvServerSpec.TOP, bottom = TvSpec.BOTTOM)
                    .testTag("tv-phone-panel"),
            ) {
                TvSecHead("手机输入", "PHONE")
                TvPhoneAsk(ask, Modifier.fillMaxWidth().padding(top = TvPhoneSpec.HEAD_AIR), submit)
                Spacer(Modifier.height(TvPhoneSpec.FOOT_AIR))
                TvManageRow(CLOSE, GuguIcon.X, "取消") { onClose() }
            }
        }
    }
}

private const val CLOSE = "close"


internal const val PHONE_WORD = "word"
internal val PHONE_SEARCH = PhoneAsk("搜索", listOf(PhoneField(PHONE_WORD, "片名")), "在电视上搜索", lead = "扫码后输入片名")
