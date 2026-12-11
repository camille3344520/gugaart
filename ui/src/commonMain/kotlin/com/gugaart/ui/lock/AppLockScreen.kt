package com.gugaart.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.AppTip
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.LocalBackDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 锁屏上的一行字：标题 + 说明。纯函数，有单测。 */
fun lockPrompt(task: LockTask, step: Int): String = when (task) {
    LockTask.Unlock -> "输入密码"
    LockTask.Set -> if (step == 0) "设一个 4 位密码" else "再输一遍"
    LockTask.Disable -> "输入密码，关掉应用锁"
    LockTask.Change -> when (step) {
        0 -> "输入现在的密码"
        1 -> "新密码"
        else -> "再输一遍"
    }
}

/** 键盘的 12 个键（3 × 4）：数字、左下 = 指纹 / 取消（没有就空着）、右下 = 退格。 */
private const val KEY_BIO = "bio"
private const val KEY_CANCEL = "cancel"
private const val KEY_DEL = "del"

private fun keys(left: String?): List<String?> = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", left, "0", KEY_DEL)

/**
 * 锁屏（根上画一次，盖住一切）：启动时开着锁就第一帧盖住；[AppLock.task] 不为 null 时出现。
 * 手机 / 电脑点键盘或按数字键；电视用方向键在键盘上走、确定按下，遥控器的数字键也行。
 */
@Composable
fun AppLockHost(tv: Boolean) {
    val store = rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val g = LocalGraph.current
    LaunchedEffect(prefs.appLock, prefs.appLockAfterMin) { AppLock.start(prefs.appLock, prefs.appLockAfterMin) }
    // 开着锁、密码却不在了（安卓密钥库重置；电脑 / iPhone 上存储一时读不到）：这一次不上锁、说一句，设置不动——
    // 存储一时的读不到不能把锁永久关掉（2.2 修正审查）；真丢了，用户在设置里关掉或重设
    LaunchedEffect(prefs.appLock) {
        if (!prefs.appLock) return@LaunchedEffect
        val secure = g.deps.secure
        AppLock.loadTries(secure)
        val saved = try {
            AppLock.pinSaved(secure)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!saved) {
            AppLock.dropLostPin()
            AppTip.show("应用锁的密码读不到，这次没上锁；到设置里重设")
        }
    }
    // 第一帧：设置里开着就先盖住（[AppLock.start] 在效果里跑，晚一帧）
    val task = AppLock.task ?: if (prefs.appLock && !AppLock.started) LockTask.Unlock else null
    if (task == null) return
    LockPad(task, tv, prefs.appLockBio)
}

@Composable
private fun LockPad(task: LockTask, tv: Boolean, bioOn: Boolean) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val store = rememberGugaStore()
    val bio = LocalBiometric.current?.takeIf { task == LockTask.Unlock && bioOn && it.available() }
    val scope = rememberCoroutineScope()
    var entered by remember(task) { mutableStateOf("") }
    var step by remember(task) { mutableIntStateOf(0) }
    var first by remember(task) { mutableStateOf("") }
    var msg by remember(task) { mutableStateOf<String?>(null) }
    var busy by remember(task) { mutableStateOf(false) }
    var cooling by remember(task) { mutableIntStateOf(AppLock.coolingSeconds()) }
    var sel by remember(task) { mutableIntStateOf(4) }
    val focus = remember { FocusRequester() }
    val back = LocalBackDispatcher.current
    val left = when {
        bio != null -> KEY_BIO
        task != LockTask.Unlock -> KEY_CANCEL
        else -> null
    }
    val pad = keys(left)

    // 返回键：锁屏吞掉；设置里的几种 = 取消
    DisposableEffect(task) {
        val un = back.push {
            AppLock.cancel()
            true
        }
        onDispose { un() }
    }
    // 拿住焦点（电视的方向键、电脑的数字键都进这里）；收起后焦点还给原来的地方
    DisposableEffect(Unit) {
        val from = g.focus.lastFocusedPress
        onDispose { if (tv && from != null) runCatching { from.focusRequester.requestFocus() } }
    }
    LaunchedEffect(task) {
        repeat(10) {
            if (runCatching { focus.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(16)
        }
    }
    // 电视（2.2 审查）：锁屏算一层浮层，页面的进页焦点、找回焦点都先等着；菜单键不开服务器面板（[AppLock.shown]）
    if (tv) com.gugaart.ui.tv.TvModal()
    DisposableEffect(Unit) {
        AppLock.shown = true
        onDispose { AppLock.shown = false }
    }
    // 冷却倒计时：按秒走到 0（不靠值变化重启——两次读到同一个数也接着走）
    LaunchedEffect(cooling > 0) {
        while (cooling > 0) {
            msg = "错太多次 · $cooling 秒后再试"
            delay(1_000)
            cooling = AppLock.coolingSeconds()
        }
        if (msg?.startsWith("错太多次") == true) msg = null
    }
    fun runBio() {
        val b = bio ?: return
        scope.launch {
            if (b.authenticate("解锁咕咕嘎嘎")) {
                AppLock.unlockedByBiometric()
                AppLock.saveTries(g.deps.secure)
            }
        }
    }
    // 锁屏一出来就问一次指纹 / 面容
    LaunchedEffect(task, bio != null) { if (bio != null) runBio() }

    fun finish(pin: String) {
        busy = true
        scope.launch {
            val secure = g.deps.secure
            try {
                when (task) {
                    LockTask.Unlock -> when (val r = withContext(Dispatchers.Default) { AppLock.check(secure, pin) }) {
                        PinResult.Ok -> AppLock.done()
                        is PinResult.Wrong -> msg = "密码不对 · 还能试 ${r.left} 次"
                        is PinResult.Cooling -> cooling = r.seconds
                    }
                    LockTask.Disable -> when (val r = withContext(Dispatchers.Default) { AppLock.check(secure, pin) }) {
                        PinResult.Ok -> {
                            AppLock.clear(secure)
                            store.update { it.copy(appLock = false) }
                            AppLock.enabled = false
                            AppLock.done()
                            AppTip.show("应用锁已关闭")
                        }
                        is PinResult.Wrong -> msg = "密码不对 · 还能试 ${r.left} 次"
                        is PinResult.Cooling -> cooling = r.seconds
                    }
                    LockTask.Set, LockTask.Change -> {
                        val firstStep = if (task == LockTask.Change) 1 else 0
                        when {
                            task == LockTask.Change && step == 0 -> when (val r = withContext(Dispatchers.Default) { AppLock.check(secure, pin) }) {
                                PinResult.Ok -> { step = 1; msg = null }
                                is PinResult.Wrong -> msg = "密码不对 · 还能试 ${r.left} 次"
                                is PinResult.Cooling -> cooling = r.seconds
                            }
                            step == firstStep -> { first = pin; step = firstStep + 1; msg = null }
                            pin != first -> { step = firstStep; first = ""; msg = "两次不一样，重新输" }
                            else -> {
                                withContext(Dispatchers.Default) { AppLock.save(secure, pin) }
                                store.update { it.copy(appLock = true) }
                                AppLock.enabled = true
                                AppLock.done()
                                AppTip.show(if (task == LockTask.Set) "应用锁已打开" else "密码已改")
                            }
                        }
                    }
                }
            } finally {
                entered = ""
                busy = false
            }
        }
    }

    fun press(k: String?) {
        if (busy || k == null) return
        when (k) {
            KEY_BIO -> runBio()
            KEY_CANCEL -> AppLock.cancel()
            KEY_DEL -> entered = entered.dropLast(1)
            else -> {
                if (cooling > 0 || entered.length >= AppLock.LENGTH) return
                entered += k
                if (entered.length == AppLock.LENGTH) finish(entered)
            }
        }
    }

    val keySize: Dp = if (tv) 112.dp else 68.dp
    val gap: Dp = if (tv) 20.dp else 12.dp
    val digit: TextUnit = if (tv) 44.sp else 26.sp
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.paper)
            // 下面的界面一下也点不到
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .focusRequester(focus)
            // 电视：焦点被下面的页面 / 播放器拿走了（它们自己的 requestFocus）就拿回来，不然遥控器输不了密码
            .onFocusChanged { st ->
                if (tv && !st.hasFocus) scope.launch {
                    delay(16)
                    if (AppLock.task != null || AppLock.shown) runCatching { focus.requestFocus() }
                }
            }
            .onPreviewKeyEvent { e ->
                val down = e.type == KeyEventType.KeyDown
                val digitKey = digitOf(e.key)
                when {
                    digitKey != null -> { if (down) press(digitKey); true }
                    e.key == Key.Backspace || e.key == Key.Delete -> { if (down) press(KEY_DEL); true }
                    e.key == Key.Escape -> { if (down) AppLock.cancel(); true }
                    e.key == Key.DirectionLeft -> { if (down && sel % 3 > 0) sel--; true }
                    e.key == Key.DirectionRight -> { if (down && sel % 3 < 2) sel++; true }
                    e.key == Key.DirectionUp -> { if (down && sel >= 3) sel -= 3; true }
                    e.key == Key.DirectionDown -> { if (down && sel < 9) sel += 3; true }
                    e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.DirectionCenter -> { if (down) press(pad[sel]); true }
                    e.key == Key.Tab -> true
                    else -> false
                }
            }
            .focusable()
            .testTag("app-lock"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(if (task == LockTask.Unlock) "已锁定" else "应用锁", style = Guga.song(if (tv) 44.sp else 26.sp, FontWeight.Black, letterSpacing = 0.12.em), maxLines = 1)
            BasicText(lockPrompt(task, step), Modifier.padding(top = if (tv) 14.dp else 8.dp), style = Guga.song(if (tv) 26.sp else 15.sp, color = colors.dim), maxLines = 1)
            Row(Modifier.padding(top = if (tv) 40.dp else 26.dp), horizontalArrangement = Arrangement.spacedBy(if (tv) 26.dp else 16.dp)) {
                repeat(AppLock.LENGTH) { i ->
                    val filled = i < entered.length
                    Box(
                        Modifier.size(if (tv) 26.dp else 15.dp)
                            .then(if (filled) Modifier.background(colors.ink) else Modifier.border(if (tv) 2.dp else 1.5.dp, colors.ink.copy(alpha = 0.6f)))
                            .testTag(if (filled) "lock-dot-on" else "lock-dot"),
                    )
                }
            }
            Box(Modifier.height(if (tv) 64.dp else 40.dp), contentAlignment = Alignment.Center) {
                msg?.let { BasicText(it, style = Guga.song(if (tv) 24.sp else 13.sp, FontWeight.Bold, colors.seal), maxLines = 1, modifier = Modifier.testTag("lock-msg")) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                for (r in 0 until 4) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (c in 0 until 3) {
                            val i = r * 3 + c
                            val k = pad[i]
                            val focused = tv && sel == i
                            val label = when (k) {
                                null -> ""
                                KEY_BIO -> bio?.label ?: ""
                                KEY_CANCEL -> "取消"
                                KEY_DEL -> "⌫"
                                else -> k
                            }
                            Box(
                                Modifier.size(keySize)
                                    .then(if (k == null) Modifier else Modifier.background(if (focused) colors.ink else colors.ink.copy(alpha = 0.07f)))
                                    .then(if (k == null) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { sel = i; press(k) })
                                    .testTag("lock-key-${k ?: "none"}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                val small = k == KEY_BIO || k == KEY_CANCEL
                                BasicText(
                                    label,
                                    style = if (small) Guga.song(if (tv) 22.sp else 13.sp, FontWeight.Bold, if (focused) colors.onInk else colors.ink) else Guga.numeral(digit, if (focused) colors.onInk else colors.ink),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            if (task == LockTask.Unlock) {
                BasicText("忘了密码：只能清除应用数据后重新登录", Modifier.padding(top = if (tv) 36.dp else 22.dp), style = Guga.note(if (tv) 20.sp else 11.sp, colors.faint), maxLines = 1)
            }
        }
    }
}

private fun digitOf(k: Key): String? = when (k) {
    Key.Zero, Key.NumPad0 -> "0"
    Key.One, Key.NumPad1 -> "1"
    Key.Two, Key.NumPad2 -> "2"
    Key.Three, Key.NumPad3 -> "3"
    Key.Four, Key.NumPad4 -> "4"
    Key.Five, Key.NumPad5 -> "5"
    Key.Six, Key.NumPad6 -> "6"
    Key.Seven, Key.NumPad7 -> "7"
    Key.Eight, Key.NumPad8 -> "8"
    Key.Nine, Key.NumPad9 -> "9"
    else -> null
}
