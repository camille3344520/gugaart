package com.gugaart.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.AppTip
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.LocalBackDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


fun lockPrompt(task: LockTask, step: Int, forPrivate: Boolean = false): String = when (task) {
    LockTask.Unlock -> "输入密码"
    LockTask.Set -> if (step != 0) "再次输入密码" else if (forPrivate) "私密内容需要应用锁，请设置 4 位密码" else "设置 4 位密码"
    LockTask.Disable -> "输入密码以关闭应用锁"
    LockTask.Change -> when (step) {
        0 -> "输入当前密码"
        1 -> "输入新密码"
        else -> "再次输入密码"
    }
    LockTask.Private -> "输入密码以打开私密内容"
}


private const val KEY_BIO = "bio"
private const val KEY_CANCEL = "cancel"
private const val KEY_DEL = "del"

private fun keys(left: String?): List<String?> = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", left, "0", KEY_DEL)





@Composable
fun AppLockHost(tv: Boolean) {
    val store = rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val g = LocalGraph.current
    LaunchedEffect(prefs.appLock, prefs.appLockAfterMin) { AppLock.start(prefs.appLock, prefs.appLockAfterMin) }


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
            AppTip.show("无法读取应用锁密码，本次未锁定，请在设置中重设")
        }
    }

    val task = AppLock.task ?: if (prefs.appLock && !AppLock.started) LockTask.Unlock else null
    if (task == null) return
    LockPad(task, tv, prefs.appLockBio)
}

@Composable
private fun LockPad(task: LockTask, tv: Boolean, bioOn: Boolean) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val store = rememberGugaStore()

    var old by remember(task) { mutableStateOf(if (task == LockTask.Set && Privacy.any) null else false) }
    if (old == null) LaunchedEffect(task) {
        old = try {
            AppLock.pinSaved(g.deps.secure)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
    val checksOld = task == LockTask.Change || old == true
    val bio = LocalBiometric.current?.takeIf { (task == LockTask.Unlock || task == LockTask.Private) && bioOn && it.available() }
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


    DisposableEffect(task) {
        val un = back.push {
            AppLock.cancel()
            true
        }
        onDispose { un() }
    }

    DisposableEffect(Unit) {
        val from = g.focus.lastFocusedPress
        onDispose { if (tv && from != null) runCatching { from.focusRequester.requestFocus() } }
    }
    LaunchedEffect(task) {
        repeat(10) {

            if (runCatching { focus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            delay(16)
        }
    }

    if (tv) com.gugaart.ui.tv.TvModal()
    DisposableEffect(Unit) {
        AppLock.shown = true
        onDispose { AppLock.shown = false }
    }

    LaunchedEffect(cooling > 0) {
        while (cooling > 0) {
            msg = "错误次数过多 · $cooling 秒后可重试"
            delay(1_000)
            cooling = AppLock.coolingSeconds()
        }
        if (msg?.startsWith("错误次数过多") == true) msg = null
    }
    fun runBio() {
        val b = bio ?: return
        if (task == LockTask.Private) {

            val ticket = PrivateGate.ticket
            scope.launch {
                val secure = g.deps.secure
                if (!AppLock.pinSaved(secure)) msg = PIN_LOST
                else if (b.authenticate("打开私密内容") && AppLock.pinSaved(secure)) {
                    PrivateGate.passed(ticket)
                    AppLock.saveTries(secure)
                }
            }
            return
        }
        scope.launch {
            if (b.authenticate("解锁 gugaart")) {
                PrivateSource.openedWithApp(g.deps.secure, g.session.session.value?.serverId, null)
                AppLock.unlockedByBiometric()
                AppLock.saveTries(g.deps.secure)
            }
        }
    }

    LaunchedEffect(task, bio != null) { if (bio != null) runBio() }

    fun finish(pin: String) {
        busy = true
        scope.launch {
            val secure = g.deps.secure
            try {
                when (task) {
                    LockTask.Unlock -> when (val r = withContext(Dispatchers.Default) { AppLock.check(secure, pin) }) {
                        PinResult.Ok -> {
                            PrivateSource.openedWithApp(secure, g.session.session.value?.serverId, pin)
                            AppLock.done()
                        }
                        is PinResult.Wrong -> msg = "密码错误 · 还可尝试 ${r.left} 次"
                        is PinResult.Cooling -> cooling = r.seconds
                    }
                    LockTask.Private -> when (val r = withContext(Dispatchers.Default) { PrivateGate.verify(secure, pin) }) {
                        null -> msg = PIN_LOST
                        PinResult.Ok -> PrivateGate.passed()
                        is PinResult.Wrong -> msg = "密码错误 · 还可尝试 ${r.left} 次"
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
                        is PinResult.Wrong -> msg = "密码错误 · 还可尝试 ${r.left} 次"
                        is PinResult.Cooling -> cooling = r.seconds
                    }
                    LockTask.Set, LockTask.Change -> {
                        val firstStep = if (checksOld) 1 else 0
                        when {
                            checksOld && step == 0 -> when (val r = withContext(Dispatchers.Default) { AppLock.check(secure, pin) }) {
                                PinResult.Ok -> { step = 1; msg = null }
                                is PinResult.Wrong -> msg = "密码错误 · 还可尝试 ${r.left} 次"
                                is PinResult.Cooling -> cooling = r.seconds
                            }
                            step == firstStep -> { first = pin; step = firstStep + 1; msg = null }
                            pin != first -> { step = firstStep; first = ""; msg = "两次输入不一致，请重新输入" }
                            else -> {
                                withContext(Dispatchers.Default) { AppLock.save(secure, pin) }
                                store.update { it.copy(appLock = true) }
                                AppLock.enabled = true
                                AppLock.done()
                                AppTip.show(if (task == LockTask.Set) "应用锁已开启" else "密码已修改")

                                if (task == LockTask.Set) PrivateGate.passed()
                            }
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {

                msg = "无法读写应用锁密码，请重试"
            } finally {
                entered = ""
                busy = false
            }
        }
    }

    fun press(k: String?) {
        if (busy || old == null || k == null) return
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

    val gap: Dp = if (tv) 20.dp else 12.dp
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(colors.paper)

            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .focusRequester(focus)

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

        val low = !tv && maxHeight < LockSpec.LOW

        val lowKey: Dp = minOf(
            (maxHeight - LockSpec.LOW_MARGIN * 2 - gap * 3) / 4,
            (maxWidth - LockSpec.LOW_MARGIN * 2 - LockSpec.LOW_GAP - LockSpec.LOW_SIDE_MIN - gap * 2) / 3,
        ).coerceIn(LockSpec.KEY_MIN, LockSpec.KEY)

        val lines = if (tv) 1 else if (low) 3 else 2

        val msgRoom = if (tv) 64.dp else with(LocalDensity.current) { maxOf(LockSpec.MSG, LockSpec.MSG.value.sp.toDp()) }
        val head: @Composable () -> Unit = {
            BasicText(if (task == LockTask.Unlock) "已锁定" else if (task == LockTask.Private) PrivateSettingsCopy.TITLE else "应用锁", style = Guga.song(if (tv) 44.sp else 26.sp, FontWeight.Black, letterSpacing = 0.12.em), maxLines = 1)
            BasicText(lockPrompt(if (checksOld) LockTask.Change else task, step, PrivateGate.asking), Modifier.padding(top = if (tv) 14.dp else 8.dp), style = Guga.song(if (tv) 26.sp else 15.sp, color = colors.dim).copy(textAlign = TextAlign.Center), maxLines = lines)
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
            Box(Modifier.height(msgRoom), contentAlignment = Alignment.Center) {
                msg?.let { BasicText(it, style = Guga.song(if (tv) 24.sp else 13.sp, FontWeight.Bold, colors.seal).copy(textAlign = TextAlign.Center), maxLines = lines, modifier = Modifier.testTag("lock-msg")) }
            }
        }
        val keyboard: @Composable (Dp) -> Unit = { keySize ->

            val density = LocalDensity.current
            val digit = if (tv) 44.sp else with(density) { minOf(LockSpec.DIGIT.value.sp.toDp(), keySize * LockSpec.DIGIT_MAX).toSp() }
            val word = if (tv) 22.sp else with(density) { minOf(LockSpec.WORD.value.sp.toDp(), keySize * LockSpec.WORD_MAX).toSp() }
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
                                    style = if (small) Guga.song(word, FontWeight.Bold, if (focused) colors.onInk else colors.ink) else Guga.numeral(digit, if (focused) colors.onInk else colors.ink),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        val forgot: @Composable (Modifier, Int) -> Unit = { m, lines ->
            if (task == LockTask.Unlock) {
                BasicText("忘记密码时，需清除应用数据并重新登录", m, style = Guga.note(if (tv) 20.sp else 11.sp, colors.faint).copy(textAlign = TextAlign.Center), maxLines = lines)
            } else if (task == LockTask.Private && bio != null) {

                com.gugaart.ui.components.TextLink("取消", { AppLock.cancel() }, m.testTag("lock-cancel"), color = colors.dim)
            }
        }
        if (low) {
            Row(Modifier.padding(horizontal = LockSpec.LOW_MARGIN), horizontalArrangement = Arrangement.spacedBy(LockSpec.LOW_GAP), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f, fill = false).width(LockSpec.LOW_SIDE), horizontalAlignment = Alignment.CenterHorizontally) {
                    head()
                    forgot(Modifier, lines)
                }
                keyboard(lowKey)
            }
        } else if (tv) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                head()
                keyboard(112.dp)
                forgot(Modifier.padding(top = 36.dp), lines)
            }
        } else {
            Column(Modifier.padding(LockSpec.LOW_MARGIN), horizontalAlignment = Alignment.CenterHorizontally) {
                head()

                BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                    keyboard(minOf((maxHeight - gap * 3) / 4, (maxWidth - gap * 2) / 3).coerceIn(LockSpec.KEY_MIN, LockSpec.KEY))
                }
                forgot(Modifier.padding(top = 22.dp), lines)
            }
        }
    }
}


private object LockSpec {
    val KEY = 68.dp
    val KEY_MIN = 32.dp


    val DIGIT = 26.dp
    const val DIGIT_MAX = 0.62f
    val WORD = 13.dp
    const val WORD_MAX = 0.4f


    val MSG = 40.dp


    val LOW = 520.dp


    val LOW_MARGIN = 24.dp
    val LOW_GAP = 40.dp
    val LOW_SIDE = 240.dp


    val LOW_SIDE_MIN = 150.dp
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
