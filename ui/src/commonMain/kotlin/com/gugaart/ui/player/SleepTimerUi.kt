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


fun sleepBadgeText(left: String): String = if (left == "本集完") "定时 · 本集完" else "定时 $left"
