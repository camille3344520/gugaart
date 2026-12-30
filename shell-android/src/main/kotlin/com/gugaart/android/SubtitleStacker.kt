package com.gugaart.android

import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.OptIn
import androidx.core.view.children
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.text.ssa.SsaParser
import androidx.media3.extractor.text.subrip.SubripParser
import androidx.media3.ui.PlayerView
import com.gugaart.ui.player.PackedSubtitle
import com.gugaart.ui.player.PlayerSubtitleLift
import com.gugaart.ui.player.subtitleInset
import com.gugaart.ui.player.subtitleShift
import com.gugaart.ui.player.subtitleStackOrder
import com.gugaart.ui.subtitle.MkvLine
import com.gugugaga.nativeapp.player.VideoLayer














@OptIn(UnstableApi::class)
internal class SubtitleStacker(private val layer: VideoLayer) : ViewTreeObserver.OnPreDrawListener, Player.Listener {
    private var view: PlayerView? = null
    private var player: Player? = null
    private var seen: CueGroup? = null
    private var before = emptySet<String>()


    private var placed: List<Cue> = emptyList()
    private var lift = 0f

    private val clock = Handler(Looper.getMainLooper())
    private var ticking = false


    private var own: List<MkvLine>? = null
    private var parsed: Pair<ByteArray?, SubtitleParser>? = null
    private val cuesOf = LinkedHashMap<MkvLine, List<Cue>>()

    fun install() = layer.root.viewTreeObserver.addOnPreDrawListener(this)

    override fun onPreDraw(): Boolean {
        if (layer.root.visibility != View.VISIBLE) return true
        val v = view ?: layer.frame.children.filterIsInstance<PlayerView>().firstOrNull()?.also { view = it } ?: return true
        val p = v.player ?: return true
        if (p !== player) follow(p)
        fit(v)
        val group = p.currentCues
        val up = PlayerSubtitleLift.now.toFloat()
        val moved = up != lift
        lift = up
        if (group === seen) {

            if (moved && placed.isNotEmpty()) v.subtitleView?.setCues(raised(placed))
            return true
        }
        seen = group
        if (PackedSubtitle.shown != null) {
            own = null
            drawOwn()
            return true
        }
        if (group.cues.any { c -> c.text?.let(PackedSubtitle::looksPacked) == true }) {
            placed = emptyList()
            v.subtitleView?.setCues(emptyList())
            return true
        }
        placed = stack(group.cues) ?: group.cues
        before = group.cues.mapNotNullTo(HashSet()) { it.text?.toString()?.trim() }
        val out = raised(placed)
        if (out !== group.cues) v.subtitleView?.setCues(out)
        return true
    }


    private fun fit(v: PlayerView) {
        val s = v.subtitleView ?: return
        val x = subtitleInset(s.width, v.width)
        val y = subtitleInset(s.height, v.height)
        if (s.paddingLeft != x || s.paddingTop != y) s.setPadding(x, y, x, y)
    }


    private fun raised(cues: List<Cue>): List<Cue> {
        if (lift <= 0f) return cues
        val by = subtitleShift(cues.mapNotNull(::bottomOf), lift)
        return if (by <= 0f) cues else cues.map { c -> bottomOf(c)?.takeIf { it > 0.5f }?.let { move(c, by) } ?: c }
    }


    private fun bottomOf(c: Cue): Float? {
        if (c.line == Cue.DIMEN_UNSET || c.verticalType != Cue.TYPE_UNSET) return null

        if (c.lineType == Cue.LINE_TYPE_NUMBER) return if (c.line < 0f) 1f + (c.line + 1f) * LINE else null
        val h = if (c.bitmap != null) c.bitmapHeight.takeIf { it != Cue.DIMEN_UNSET } ?: LINE else (c.text?.count { it == '\n' } ?: 0).plus(1) * LINE
        return when (c.lineAnchor) {
            Cue.ANCHOR_TYPE_END -> c.line
            Cue.ANCHOR_TYPE_MIDDLE -> c.line + h / 2
            else -> c.line + h
        }
    }

    private fun move(c: Cue, by: Float): Cue = c.buildUpon().run {
        if (c.lineType == Cue.LINE_TYPE_NUMBER) setLine((bottomOf(c) ?: 1f) - by, Cue.LINE_TYPE_FRACTION).setLineAnchor(Cue.ANCHOR_TYPE_END)
        else setLine((c.line - by).coerceAtLeast(0f), Cue.LINE_TYPE_FRACTION)
    }.build()

    private fun follow(p: Player) {
        player?.removeListener(this)
        player = p
        seen = null
        p.addListener(this)
        onTracksChanged(p.currentTracks)
    }


    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY) player?.let { onTracksChanged(it.currentTracks) }
    }


    override fun onTracksChanged(tracks: Tracks) {
        val group = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
        val at = (0 until (group?.length ?: 0)).firstOrNull { group!!.isTrackSelected(it) }
        PackedSubtitle.track = at?.let { group!!.getTrackFormat(it) }?.let(::numberOf)
        if (PackedSubtitle.track != null && !ticking) {
            ticking = true
            clock.post(tick)
        }
    }


    private fun numberOf(f: Format): Long? {
        if (f.sampleMimeType != MimeTypes.APPLICATION_MEDIA3_CUES || (f.codecs != MimeTypes.APPLICATION_SUBRIP && f.codecs != MimeTypes.TEXT_SSA)) return null
        val id = f.id ?: return null
        return if (':' in id && !id.startsWith("0:")) null else id.substringAfterLast(':').toLongOrNull()
    }


    private val tick = object : Runnable {
        override fun run() {

            if (player?.playbackState == Player.STATE_IDLE) PackedSubtitle.track = null
            drawOwn()
            if (PackedSubtitle.track == null && own == null) ticking = false
            else clock.postDelayed(this, if (PackedSubtitle.shown != null) 70 else 500)
        }
    }

    private fun drawOwn() {
        val p = player ?: return
        val out = view?.subtitleView ?: return
        val s = PackedSubtitle.shown
        if (s == null) {
            if (own != null) {
                own = null
                cuesOf.clear()
                placed = p.currentCues.cues.let { stack(it) ?: it }
                out.setCues(raised(placed))
            }
            return
        }
        val now = s.at(p.currentPosition)
        if (now == own) return
        own = now
        val cues = now.flatMap { l -> cuesOf.getOrPut(l) { parse(s, l) } }
        while (cuesOf.size > 200) cuesOf.remove(cuesOf.keys.first())
        placed = stack(cues) ?: cues
        out.setCues(raised(placed))
        before = cues.mapNotNullTo(HashSet()) { it.text?.toString()?.trim() }
    }


    private fun parse(s: PackedSubtitle.Shown, line: MkvLine): List<Cue> = try {
        val parser = parsed?.takeIf { it.first === s.header && (it.second is SsaParser) == s.ass }?.second
            ?: (if (s.ass) SsaParser(listOf(ASS_FORMAT.toByteArray(), s.header ?: ByteArray(0))) else SubripParser()).also { parsed = s.header to it }
        val out = ArrayList<Cue>()
        parser.parse((if (s.ass) ASS_PREFIX else SRT_PREFIX).toByteArray() + line.data, SubtitleParser.OutputOptions.allCues()) { out += it.cues }
        out
    } catch (_: Exception) {
        emptyList()
    }

    private companion object {

        const val LINE = 0.064f
        const val SRT_PREFIX = "1\n00:00:00,000 --> 00:00:10,000\n"
        const val ASS_PREFIX = "Dialogue: 0:00:00:00,0:00:10:00,"
        const val ASS_FORMAT = "Format: Start, End, ReadOrder, Layer, Style, Name, MarginL, MarginR, MarginV, Effect, Text"
    }


    private fun stack(cues: List<Cue>): List<Cue>? {
        if (cues.size < 2) return null
        val slots = cues.groupBy { c -> if (c.text == null) c else listOf(c.line, c.lineType, c.lineAnchor, c.position, c.positionAnchor, c.verticalType) }
        return if (slots.size == cues.size) null else slots.values.map { if (it.size == 1) it[0] else merge(it) }
    }

    private fun merge(cues: List<Cue>): Cue {
        val bottom = cues[0].line == Cue.DIMEN_UNSET || cues[0].lineAnchor == Cue.ANCHOR_TYPE_END
        val order = subtitleStackOrder(cues.map { it.text.toString() }, bottom, before)
        if (order.isEmpty()) return cues[0]

        val sized = cues.all { it.textSize != Cue.DIMEN_UNSET && it.textSizeType == cues[0].textSizeType }
        val most = if (sized) order.maxOf { cues[it].textSize } else 0f
        val text = SpannableStringBuilder()
        for (i in order) {
            if (text.isNotEmpty()) text.append('\n')
            val from = text.length
            text.append(cues[i].text)
            val ratio = if (sized && most > 0f) cues[i].textSize / most else 1f
            if (ratio < 0.98f) text.setSpan(RelativeSizeSpan(ratio), from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val base = cues[order.first()]
        return base.buildUpon().setText(text).apply { if (sized) setTextSize(most, base.textSizeType) }.build()
    }
}
