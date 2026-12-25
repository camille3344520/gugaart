package com.gugugaga.core


data class TimeRange(
    val startMs: Long,

    val endMs: Long,
) {
    val isBounded: Boolean get() = endMs != UNBOUNDED

    companion object {

        const val UNBOUNDED = Long.MAX_VALUE
    }
}

data class ChapterEntry(

    val index: Int,

    val sourceIndex: Int,
    val name: String,
    val startMs: Long,
    val endMs: Long,
    val imageTag: String? = null,
)

data class SkipMarkers(
    val intro: TimeRange? = null,
    val credits: TimeRange? = null,

    val chapters: List<ChapterEntry> = emptyList(),

    val recap: TimeRange? = null,

    val preview: TimeRange? = null,
)

private val INTRO_NAME = Regex("^\\s*(intro(duction)?|opening|op\\s*\\d*|title\\s*sequence|片头|开场|序章|オープニング)\\s*$", RegexOption.IGNORE_CASE)
private val CREDITS_NAME = Regex("^\\s*((end\\s*)?credits?|ending|ed\\s*\\d*|outro|片尾|结尾|スタッフロール|エンディング)\\s*$", RegexOption.IGNORE_CASE)

private class Sorted(val c: ChapterInfo, val sourceIndex: Int, val ms: Long)






fun extractSkipMarkers(chapters: List<ChapterInfo>?, runTimeTicks: Long? = null, inferFromNames: Boolean = false): SkipMarkers {
    val list = chapters ?: emptyList()
    val runtimeMs = ticksToMs(runTimeTicks)

    val sorted = list.mapIndexed { i, c -> Sorted(c, i, ticksToMs(c.startPositionTicks)) }.sortedBy { it.ms }
    val visible = sorted.filter { it.c.markerType.isNullOrEmpty() || it.c.markerType == MarkerType.Chapter }
    val entries = visible.mapIndexed { i, v ->
        val next = visible.getOrNull(i + 1)
        ChapterEntry(
            index = i,
            sourceIndex = v.sourceIndex,
            name = jsTrim(v.c.name ?: "").ifEmpty { "Chapter ${i + 1}" },
            startMs = v.ms,
            endMs = if (next != null) next.ms else if (runtimeMs > v.ms) runtimeMs else v.ms,
            imageTag = v.c.imageTag?.takeIf { it.isNotEmpty() },
        )
    }

    var intro: TimeRange? = null
    var credits: TimeRange? = null

    val introStart = sorted.firstOrNull { it.c.markerType == MarkerType.IntroStart }
    val introEnd = sorted.firstOrNull { it.c.markerType == MarkerType.IntroEnd && (introStart == null || it.ms > introStart.ms) }
    if (introEnd != null) intro = TimeRange(introStart?.ms ?: 0, introEnd.ms)

    val creditsStart = sorted.firstOrNull { it.c.markerType == MarkerType.CreditsStart }
    if (creditsStart != null) credits = TimeRange(creditsStart.ms, if (runtimeMs > creditsStart.ms) runtimeMs else TimeRange.UNBOUNDED)

    if (inferFromNames && (intro == null || credits == null)) {
        for (e in entries) {
            if (intro == null && INTRO_NAME.matches(e.name) && e.endMs > e.startMs) {
                intro = TimeRange(e.startMs, e.endMs)
            } else if (credits == null && CREDITS_NAME.matches(e.name)) {
                credits = TimeRange(e.startMs, if (e.endMs > e.startMs) e.endMs else TimeRange.UNBOUNDED)
            }
        }
    }
    return SkipMarkers(intro, credits, entries)
}

enum class SkipKind { Recap, Intro, Credits, Preview }

data class ActiveSkip(
    val kind: SkipKind,
    val range: TimeRange,

    val seekToMs: Long?,
)





fun activeSkip(markers: SkipMarkers, positionMs: Long, leadMs: Long = 0, minLengthMs: Long = 3000): ActiveSkip? {
    val recap = markers.recap
    val intro = markers.intro
    val credits = markers.credits
    val preview = markers.preview
    if (recap != null && recap.endMs - recap.startMs >= minLengthMs && positionMs >= recap.startMs - leadMs && positionMs < recap.endMs) {
        return ActiveSkip(SkipKind.Recap, recap, recap.endMs)
    }
    if (intro != null && intro.endMs - intro.startMs >= minLengthMs && positionMs >= intro.startMs - leadMs && positionMs < intro.endMs) {
        return ActiveSkip(SkipKind.Intro, intro, intro.endMs)
    }
    if (credits != null && (!credits.isBounded || credits.endMs - credits.startMs >= minLengthMs) && positionMs >= credits.startMs - leadMs && positionMs < credits.endMs) {
        return ActiveSkip(SkipKind.Credits, credits, if (credits.isBounded) credits.endMs else null)
    }
    if (preview != null && (!preview.isBounded || preview.endMs - preview.startMs >= minLengthMs) && positionMs >= preview.startMs - leadMs && positionMs < preview.endMs) {
        return ActiveSkip(SkipKind.Preview, preview, null)
    }
    return null
}


fun skipLabel(kind: SkipKind): String = when (kind) {
    SkipKind.Recap -> "跳过前情提要"
    SkipKind.Intro -> "跳过片头"
    SkipKind.Credits -> "跳过片尾"
    SkipKind.Preview -> "跳过预告"
}
