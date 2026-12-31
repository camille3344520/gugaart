package com.gugaart.ui.player

import com.gugugaga.app.player.PLAYBACK_CACHE_CHOICES
import kotlin.concurrent.Volatile







object PlaybackCache {
    @Volatile
    var maxMiB: Int = Int.MAX_VALUE
}





fun androidPlaybackCacheMax(heapMiB: Long, ramMiB: Long): Int = minOf(heapMiB / 2, ramMiB / 6).coerceIn(0, 1024).toInt()


fun playbackCacheChoices(max: Int = PlaybackCache.maxMiB): List<Int> = PLAYBACK_CACHE_CHOICES.filter { it <= max.coerceAtLeast(0) }


fun playbackCacheInUse(stored: Int?, max: Int = PlaybackCache.maxMiB): Int = playbackCacheChoices(max).lastOrNull { it <= (stored ?: 0) } ?: 0
