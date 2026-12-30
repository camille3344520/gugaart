package com.gugaart.ui.subtitle

import com.gugaart.ui.data.PickedFont
import com.gugaart.ui.player.PlaySession





object LocalSubtitleFile {
    const val MAX_BYTES = 16L shl 20


    fun read(picked: PickedFont, season: Int?, episode: Int?): Result<List<ArchiveSub>> {
        if (picked.tooLarge) return Result.failure(ArchiveException("文件过大"))
        val b = picked.bytes
        if (b.isEmpty()) return Result.failure(ArchiveException("文件为空"))
        if (SubtitleArchive.isZip(b) || SubtitleArchive.unsupportedKind(b) != null) {
            return try {
                Result.success(SubtitleArchive.rank(SubtitleArchive.subtitles(b), season, episode))
            } catch (e: ArchiveException) {
                Result.failure(e)
            }
        }
        val format = SubFormat.of(picked.fileName.substringAfterLast('.', "")) ?: return Result.failure(ArchiveException("仅支持 srt / ass / ssa / zip"))
        val text = (SubtitleText.decode(b, format) as? DecodedSubtitle.Ok)?.text ?: return Result.failure(ArchiveException("无法读取字幕文本"))
        return Result.success(listOf(ArchiveSub(picked.fileName, text, format)))
    }


    fun load(play: PlaySession, picked: PickedFont): String {
        val snap = play.controller.snapshot.value
        val item = snap.item
        val subs = read(picked, item?.parentIndexNumber, item?.indexNumber.takeIf { item?.type == "Episode" }).getOrElse { return it.message ?: "加载失败" }
        val added = subs.map { a -> LocalSubtitles.add(snap.itemId, a.text, a.format, "本地 · ${a.name.substringBeforeLast('.')} · 仅本次", null) }
        val first = added.first()
        if (LocalSubtitles.urlOf(first) == null) return "加载失败"
        SubtitleSearchBoard.pick(play, snap.itemId, first.index, "本地字幕")

        play.subtitleWhy = "手动"
        return if (added.size > 1) "已加载 ${added.size} 份字幕 · 可在字幕列表中切换" else "已加载 · 仅本次"
    }
}
