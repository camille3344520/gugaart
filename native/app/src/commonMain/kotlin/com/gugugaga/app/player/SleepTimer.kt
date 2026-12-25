package com.gugugaga.app.player





sealed interface SleepChoice {
    data object Off : SleepChoice
    data class Minutes(val minutes: Int) : SleepChoice

    data object EndOfItem : SleepChoice
}


val SLEEP_CHOICES: List<SleepChoice> = listOf(SleepChoice.Off) + listOf(15, 30, 45, 60, 90).map { SleepChoice.Minutes(it) } + SleepChoice.EndOfItem


fun sleepChoiceLabel(c: SleepChoice): String = when (c) {
    SleepChoice.Off -> "关"
    is SleepChoice.Minutes -> "${c.minutes} 分钟"
    SleepChoice.EndOfItem -> "播完这一集"
}


data class SleepState(val choice: SleepChoice, val deadlineMs: Double?)


fun sleepLeftText(ms: Double): String {
    val s = (ms / 1000).toLong().coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    fun two(n: Long) = n.toString().padStart(2, '0')
    return if (h > 0) "$h:${two(m)}:${two(sec)}" else "$m:${two(sec)}"
}


const val PLAYBACK_STILL_WATCHING_KEY = "stillWatchingAfter"


val PLAYBACK_STILL_WATCHING_CHOICES: List<Int> = listOf(0, 2, 3, 5)


const val PLAYBACK_STILL_WATCHING_DEFAULT = 3


fun stillWatchingLabel(n: Int): String = if (n <= 0) "关" else "连播 $n 集后"
