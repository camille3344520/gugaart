package com.gugaart.ui.data

import androidx.compose.runtime.Immutable
import com.gugaart.ui.player.AvCaps
import com.gugaart.ui.player.AvKind
import com.gugaart.ui.player.DeviceAv
import com.gugaart.ui.player.formatBadges
import com.gugaart.ui.screens.detail.specLine
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.MediaStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map









enum class SourceKind { SameItem, Duplicate, OtherServer }


enum class Playable { Direct, Transcode, Unknown }





@Immutable
data class PlaySource(
    val serverId: String,
    val serverName: String,
    val itemId: String,
    val mediaSource: MediaSourceInfo,
    val kind: SourceKind,
    val latencyMs: Int? = null,
    val playable: Playable = Playable.Unknown,
)

private val HDR_KINDS = setOf(AvKind.DolbyVision, AvKind.Hdr10Plus, AvKind.Hdr10, AvKind.Hlg, AvKind.Hdr)
private val AUDIO_KINDS = setOf(AvKind.Atmos, AvKind.DtsX, AvKind.DtsHdMa, AvKind.TrueHd)







fun playSourceSpecLine(source: PlaySource, caps: AvCaps? = DeviceAv.caps): String {
    val badges = formatBadges(source.mediaSource, audioIndex = null, caps = caps)
    val res = specLine(source.mediaSource)?.substringBefore(" · ")
    val hdr = badges.firstOrNull { it.kind in HDR_KINDS }?.zh ?: "SDR".takeIf { res != null }
    val audio = badges.firstOrNull { it.kind in AUDIO_KINDS }?.zh
    val play = when (source.playable) {
        Playable.Direct -> "直连"
        Playable.Transcode -> "转码"
        Playable.Unknown -> null
    }
    val head = res ?: source.mediaSource.name?.trim()?.takeIf { it.isNotEmpty() }
    return listOfNotNull(head, hdr, audio, play).joinToString(" · ")
}


interface SourceRepository {
    suspend fun sourcesFor(item: BaseItemDto): List<PlaySource>





    fun search(item: BaseItemDto): Flow<SourceSearch> = flow { emit(SourceSearch(sourcesFor(item))) }
}


fun SourceRepository.sourcesFlow(item: BaseItemDto): Flow<List<PlaySource>> = search(item).map { it.sources }.distinctUntilChanged()




object FakeMedia {
    fun video(width: Int, height: Int, hdr: String? = null, codec: String = "hevc", profile7: Boolean = false): MediaStream =
        MediaStream(
            index = 0, type = "Video", codec = codec, width = width, height = height,
            videoRange = if (hdr != null) "HDR" else "SDR",
            extendedVideoType = when (hdr) {
                "Dolby Vision" -> "DolbyVision"
                "HDR10+" -> "Hdr10Plus"
                "HDR10" -> "Hdr10"
                "HLG" -> "HyperLogGamma"
                else -> null
            },
            extendedVideoSubType = if (profile7) "dovi profile 7" else null,
            isDefault = true,
        )

    fun audio(codec: String, title: String? = null, channels: Int = 6, profile: String? = null): MediaStream =
        MediaStream(index = 1, type = "Audio", codec = codec, title = title, profile = profile, channels = channels, isDefault = true)

    fun source(
        id: String,
        name: String,
        width: Int,
        height: Int,
        hdr: String? = null,
        audioCodec: String = "aac",
        audioTitle: String? = null,
        bitrate: Long? = null,
        audioProfile: String? = null,
        profile7: Boolean = false,
    ): MediaSourceInfo = MediaSourceInfo(
        id = id, name = name, container = "mkv", bitrate = bitrate,
        supportsDirectPlay = true, supportsDirectStream = true, supportsTranscoding = true,
        mediaStreams = listOf(video(width, height, hdr, profile7 = profile7), audio(audioCodec, audioTitle, profile = audioProfile)),
    )
}








object FakeSources {
    const val SERVER_ID = "fake-server-home"
    const val SERVER_NAME = "家里 NAS"
    const val ITEM_SINGLE = "fake-single"
    const val ITEM_MERGED = "fake-merged"
    const val ITEM_DUPLICATES = "fake-duplicates"
    const val ITEM_TRANSCODE = "fake-transcode"


    const val DUP_OTHER_ITEM = "fake-duplicates-other"

    val single: List<PlaySource> = listOf(
        PlaySource(SERVER_ID, SERVER_NAME, ITEM_SINGLE, FakeMedia.source("fs-1", "1080p", 1920, 1080, audioCodec = "ac3", bitrate = 8_000_000), SourceKind.SameItem, latencyMs = 12, playable = Playable.Direct),
    )

    val merged: List<PlaySource> = listOf(
        PlaySource(SERVER_ID, SERVER_NAME, ITEM_MERGED, FakeMedia.source("fm-dv", "4K 杜比视界", 3840, 2160, hdr = "Dolby Vision", audioCodec = "truehd", audioTitle = "TrueHD 7.1 Atmos", bitrate = 45_000_000), SourceKind.SameItem, 12, Playable.Direct),
        PlaySource(SERVER_ID, SERVER_NAME, ITEM_MERGED, FakeMedia.source("fm-hdr10", "4K HDR10", 3840, 2160, hdr = "HDR10", audioCodec = "dts", audioTitle = "DTS-HD MA 5.1", audioProfile = "DTS-HD MA", bitrate = 30_000_000), SourceKind.SameItem, 12, Playable.Direct),
        PlaySource(SERVER_ID, SERVER_NAME, ITEM_MERGED, FakeMedia.source("fm-1080", "1080p", 1920, 1080, audioCodec = "aac", bitrate = 8_000_000), SourceKind.SameItem, 12, Playable.Direct),
    )

    val duplicates: List<PlaySource> = listOf(
        PlaySource(SERVER_ID, SERVER_NAME, ITEM_DUPLICATES, FakeMedia.source("fd-4k", "4K HDR10", 3840, 2160, hdr = "HDR10", audioCodec = "dts", audioTitle = "DTS-HD MA 5.1", audioProfile = "DTS-HD MA", bitrate = 30_000_000), SourceKind.SameItem, 12, Playable.Direct),
        PlaySource(SERVER_ID, SERVER_NAME, DUP_OTHER_ITEM, FakeMedia.source("fd-1080", "1080p", 1920, 1080, audioCodec = "aac", bitrate = 8_000_000), SourceKind.Duplicate, 12, Playable.Direct),
    )

    val transcode: List<PlaySource> = listOf(
        PlaySource(SERVER_ID, SERVER_NAME, ITEM_TRANSCODE, FakeMedia.source("ft-1", "4K HDR10", 3840, 2160, hdr = "HDR10", audioCodec = "truehd", bitrate = 40_000_000), SourceKind.SameItem, 12, Playable.Transcode),
    )

    val table: Map<String, List<PlaySource>> = mapOf(
        ITEM_SINGLE to single,
        ITEM_MERGED to merged,
        ITEM_DUPLICATES to duplicates,
        ITEM_TRANSCODE to transcode,
    )

    private fun item(id: String, name: String, sources: List<PlaySource>, tmdb: String? = null): BaseItemDto = BaseItemDto(
        id = id, name = name, type = "Movie",
        mediaSources = sources.filter { it.itemId == id }.map { it.mediaSource },
        providerIds = tmdb?.let { mapOf("Tmdb" to it) } ?: emptyMap(),
    )


    val items: List<BaseItemDto> = listOf(
        item(ITEM_SINGLE, "单源电影", single),
        item(ITEM_MERGED, "合并多版本电影", merged, tmdb = "100001"),
        item(ITEM_DUPLICATES, "两份文件的电影", duplicates, tmdb = "100002"),
        item(ITEM_TRANSCODE, "要转码的电影", transcode),
    )
}


class FakeSourceRepository(private val table: Map<String, List<PlaySource>> = FakeSources.table) : SourceRepository {
    override suspend fun sourcesFor(item: BaseItemDto): List<PlaySource> = table[item.id].orEmpty()
}