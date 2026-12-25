package com.gugugaga.nativeapp.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import java.io.File
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.gugugaga.app.player.SubtitleStyle
import com.gugugaga.app.player.AspectMode
import com.gugugaga.app.player.VideoRect
import org.videolan.libvlc.util.VLCVideoLayout








@OptIn(UnstableApi::class)
class VideoLayer(private val context: Context) {

    val root = FrameLayout(context).apply {
        setBackgroundColor(Color.BLACK)
        visibility = View.GONE
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }


    val frame = FrameLayout(context).apply {
        setBackgroundColor(Color.BLACK)
        isFocusable = false
    }

    private var exoView: PlayerView? = null
    private var mpvView: SurfaceView? = null
    private var vlcView: VLCVideoLayout? = null
    private var viewport: VideoRect? = null
    private var aspect: AspectMode = AspectMode.Contain
    private val density: Float get() = context.resources.displayMetrics.density
    private var subStyle = SubtitleStyle()
    private var typefaceKey: Pair<String?, Boolean>? = null
    private companion object {
        const val TAG = "GuguVideoLayer"
        const val INK_W = 112
        const val INK_H = 48
        const val INK_SAMPLE = "字幕Ab"
    }
    private var typeface: Typeface? = null

    init {
        root.addView(frame, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        frame.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) applyAspect() }
    }


    fun install(parent: ViewGroup) {
        if (root.parent == null) parent.addView(root, 0, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }


    fun exoPlayerView(): PlayerView {
        exoView?.let { return it }
        val v = PlayerView(context).apply {
            useController = false
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)

            setKeepContentOnPlayerReset(true)
            setShutterBackgroundColor(Color.TRANSPARENT)
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            isFocusable = false
            isFocusableInTouchMode = false
            setBackgroundColor(Color.BLACK)
            subtitleView?.setApplyEmbeddedStyles(true)
            subtitleView?.setApplyEmbeddedFontSizes(true)




            run {
                val spec = SubtitleStyleSpec.from()
                subtitleView?.setStyle(CaptionStyleCompat(spec.foreground, spec.background, spec.window, spec.edgeType, spec.edgeColor, null))
            }
        }
        exoView = v
        if (!subStyle.isDefault) applySubtitleStyle()
        frame.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        applyAspect()
        return v
    }






    fun setSubtitleStyle(style: SubtitleStyle) {
        subStyle = style
        applySubtitleStyle()
    }

    private fun applySubtitleStyle() {
        val view = exoView?.subtitleView ?: return
        val s = subStyle

        val key = s.fontFile?.let { p -> File(p).let { f -> "$p|${f.length()}|${f.lastModified()}" } } to s.bold
        if (key != typefaceKey) {
            val file = s.fontFile?.let { loadSubtitleTypeface(it) }
            typeface = if (s.bold) Typeface.create(file ?: Typeface.DEFAULT, Typeface.BOLD) else file
            typefaceKey = key
        }
        val spec = SubtitleStyleSpec.from()

        val fg = if (s.brightness < 1.0) SubtitleStyleSpec.gray(s.brightness) else spec.foreground
        view.setStyle(CaptionStyleCompat(fg, spec.background, spec.window, SubtitleStyleSpec.edgeType(s.outline, s.shadow), spec.edgeColor, typeface))
        view.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * SubtitleStyleSpec.scale(s.scale))
        view.setBottomPaddingFraction(s.marginY?.takeIf { it.isFinite() }?.coerceIn(0.0, 0.5)?.toFloat() ?: SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION)
        view.setApplyEmbeddedStyles(!s.overrideAss)
        view.setApplyEmbeddedFontSizes(!s.overrideAss)
    }







    private fun loadSubtitleTypeface(path: String): Typeface? {
        val f = File(path)
        val tf = runCatching { Typeface.createFromFile(f) }.getOrNull()
        val ink = tf?.takeIf { it != Typeface.DEFAULT }?.let { drawsInk(it) } ?: false
        return if (ink) {
            Log.i(TAG, "subtitle font ${f.name} (${f.length()} B) loaded")
            tf
        } else {
            Log.w(TAG, "subtitle font ${f.name} (${f.length()} B, exists=${f.exists()}) ${if (tf == null) "could not be loaded" else "draws nothing"}: system font instead")
            null
        }
    }


    private fun drawsInk(tf: Typeface): Boolean = runCatching {
        val bmp = Bitmap.createBitmap(INK_W, INK_H, Bitmap.Config.ARGB_8888)
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = INK_H * 0.6f; color = Color.WHITE }
            Canvas(bmp).drawText(INK_SAMPLE, 2f, INK_H * 0.75f, paint)
            val px = IntArray(INK_W * INK_H)
            bmp.getPixels(px, 0, INK_W, 0, 0, INK_W, INK_H)
            px.any { (it ushr 24) != 0 }
        } finally {
            bmp.recycle()
        }
    }.getOrDefault(true)


    fun mpvSurfaceView(): SurfaceView {
        mpvView?.let { return it }
        val v = SurfaceView(context).apply { isFocusable = false }
        mpvView = v
        frame.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return v
        return v
    }








    fun vlcVideoLayout(): VLCVideoLayout {
        vlcView?.let { return it }
        val v = VLCVideoLayout(context).apply { isFocusable = false }
        vlcView = v
        frame.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return v
    }


    fun show(engine: String?) {
        exoView?.visibility = if (engine == "exoplayer") View.VISIBLE else View.GONE
        mpvView?.visibility = if (engine == "mpv") View.VISIBLE else View.GONE
        vlcView?.visibility = if (engine == "vlc") View.VISIBLE else View.GONE
        root.visibility = if (engine == null) View.GONE else View.VISIBLE
    }

    val visible: Boolean get() = root.visibility == View.VISIBLE


    fun setViewport(rect: VideoRect?) {
        viewport = rect
        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        if (rect != null) {
            val px = LayoutMath.viewportPx(rect.x, rect.y, rect.w, rect.h, density)
            lp.width = px.w
            lp.height = px.h
            lp.leftMargin = px.x
            lp.topMargin = px.y
        }
        frame.layoutParams = lp
        frame.requestLayout()
    }





    fun setAspect(mode: AspectMode) {
        aspect = mode
        applyAspect()
    }

    private fun applyAspect() {
        val v = exoView ?: return
        val ratio = LayoutMath.forcedRatio(aspect)
        v.resizeMode = when {
            ratio != null -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            aspect == AspectMode.Cover -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            aspect == AspectMode.Fill -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        if (ratio != null && frame.width > 0 && frame.height > 0) {
            val box = LayoutMath.fitRatio(frame.width, frame.height, ratio)
            lp.width = box.w
            lp.height = box.h
            lp.leftMargin = box.x
            lp.topMargin = box.y
        }
        val cur = v.layoutParams as? FrameLayout.LayoutParams
        if (cur == null || cur.width != lp.width || cur.height != lp.height || cur.leftMargin != lp.leftMargin || cur.topMargin != lp.topMargin) {

            v.post { v.layoutParams = lp }
        }
    }
}
