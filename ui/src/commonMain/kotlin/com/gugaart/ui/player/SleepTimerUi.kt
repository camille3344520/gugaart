package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.SleepChoice
import com.gugugaga.app.player.sleepLeftText
import kotlinx.coroutines.delay

/**
 * 定时关闭（2.2）在控件上的一小行：「定时 23:41」（每秒走）/「定时 · 本集完」；没开 = null。
 * 倍速面板里那一节、电视页边「定时关闭」一行的「剩 23:41」也用它。
 */
@Composable
fun rememberSleepLeft(play: PlaySession, snap: PlayerSnapshot): String? {
    val sleep = snap.sleep
    var text by remember(sleep) { mutableStateOf(play.controller.sleepLeftMs()?.let(::sleepLeftText)) }
    LaunchedEffect(sleep) {
        if (sleep?.deadlineMs == null) return@LaunchedEffect
        while (true) {
            text = play.controller.sleepLeftMs()?.let(::sleepLeftText)
            delay(1_000)
        }
    }
    return when {
        sleep == null -> null
        sleep.choice == SleepChoice.EndOfItem -> "本集完"
        else -> text
    }
}

/** 控件上那一行的字：「定时 23:41」/「定时 · 本集完」。 */
fun sleepBadgeText(left: String): String = if (left == "本集完") "定时 · 本集完" else "定时 $left"
