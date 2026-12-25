package com.gugugaga.ds.glass

/*
 * Adapted from liquid_glass_widgets (MIT, Copyright (c) 2024-2026 Sebastian Degenaar), https://github.com/sdegenaar/liquid_glass_widgets
 * @ 62cca469, shaders/liquid_glass_render.frag, shaders/render.glsl, shaders/liquid_glass_geometry_blended.frag; see native/NOTICE.
 */

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil




















@Composable
fun ControlledGlLayer(
    host: GlassHost,
    @Suppress("UNUSED_PARAMETER") modifier: Modifier,
    forceFailure: Boolean = false,

    skipSurface: Boolean = false,
    onFailure: (String) -> Unit = {},
) {
    DisposableEffect(host) {
        val main = Handler(Looper.getMainLooper())
        val engine = GlBodyEngine(
            forceFailure, skipSurface,
            reportFailure = { msg -> main.post { onFailure(msg) } },
            deliver = { id, bmp -> main.post { host.onGlBody(id, bmp.asImageBitmap()) } },
        )
        host.glSink = engine
        engine.start()
        onDispose {
            if (host.glSink === engine) host.glSink = null
            engine.stop()
        }
    }
}






internal class GlBodyEngine(
    private val forceFailure: Boolean,

    private val skipSurface: Boolean,
    private val reportFailure: (String) -> Unit,
    private val deliver: (Long, Bitmap) -> Unit,
) : ControlledGlSink {
    private val specs = ConcurrentHashMap<Long, GlassShapeSpec>()
    private val dirty = ConcurrentHashMap.newKeySet<Long>()

    @Volatile private var bitmap: Bitmap? = null
    @Volatile private var frostBitmaps: Map<FrostKey, Bitmap> = emptyMap()
    @Volatile private var dst = Rect.Zero
    @Volatile private var texDirty = true

    private var renderNs = 0L


    @Volatile var bodies = 0
        private set

    private val clock = GlFrameClock()
    private val startup = GlStartupWatch()
    private val egl = GlEgl()
    private val gl = GlBodyRenderer()
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var ready = false
    private var failed = false
    private var started = false



    override fun setBackdrop(image: ImageBitmap, frost: Map<FrostKey, ImageBitmap>, dst: Rect, density: Float) {
        bitmap = image.asAndroidBitmap()
        frostBitmaps = frost.mapValues { it.value.asAndroidBitmap() }
        this.dst = dst
        texDirty = true
        dirty.addAll(specs.keys)
        invalidate()
    }

    override fun setBackdropFor(image: ImageBitmap, frost: Map<FrostKey, ImageBitmap>, dst: Rect, density: Float, ids: Set<Long>) {
        bitmap = image.asAndroidBitmap()
        frostBitmaps = frost.mapValues { it.value.asAndroidBitmap() }
        this.dst = dst
        texDirty = true
        for (id in ids) if (specs.containsKey(id)) dirty.add(id)
        invalidate()
    }

    override fun upsert(shape: GlassShapeSpec) {
        if (specs.put(shape.id, shape) != shape) {
            dirty.add(shape.id)
            invalidate()
        }
    }

    override fun remove(id: Long) {
        specs.remove(id)
        dirty.remove(id)
    }



    private val startupCheck = Runnable {
        if (failed) return@Runnable
        val reason = startup.expired(SystemClock.uptimeMillis())
        if (reason != null) failure(reason)
    }

    fun start() {
        if (started) return
        started = true
        startup.reset()
        val t = HandlerThread("GuguGlass")
        t.start()
        val h = Handler(t.looper)
        thread = t
        handler = h
        h.post {
            startup.mount(SystemClock.uptimeMillis())
            h.postDelayed(startupCheck, startup.timeoutMs)
            egl.createDisplay()?.let { return@post failure(it) }
            egl.createContext()?.let { return@post failure(it) }
            if (skipSurface) return@post
            egl.createSurface()?.let { return@post failure(it) }
            startup.surfaceArrived()
            if (!egl.makeCurrent()) return@post failure("EGL makeCurrent failed (0x${Integer.toHexString(EGL14.eglGetError())})")
            gl.createProgram(forceFailure)?.let { return@post failure("着色器编译失败: $it") }
            Log.i(TAG, "GL bodies ready: ${GLES20.glGetString(GLES20.GL_RENDERER)}")
            ready = true
            startup.firstFrameDrawn()
            invalidate()
        }
    }

    fun stop() {
        val h = handler
        thread = null
        handler = null
        started = false
        if (h == null) return
        h.post {
            h.removeCallbacks(startupCheck)
            gl.release()
            egl.release()
            Looper.myLooper()?.quitSafely()
        }
    }


    private fun invalidate() {
        val h = handler ?: return
        h.post {
            if (failed) return@post
            if (clock.invalidate()) h.post { pass() }
        }
    }

    private fun pass() {
        if (failed || !ready) {
            clock.postpone()
            return
        }
        if (!clock.onVsync()) return
        if (!egl.makeCurrent()) return failure("EGL makeCurrent failed (0x${Integer.toHexString(EGL14.eglGetError())})")
        val bmp = bitmap
        if (bmp != null) {
            if (texDirty) {
                gl.uploadBackdrop(bmp, frostBitmaps)
                texDirty = false
            }
            val ids = dirty.toList()
            dirty.removeAll(ids.toSet())
            val img = if (dst.width > 0f) dst else Rect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat())
            for (id in ids) {
                val spec = specs[id] ?: continue
                val t0 = SystemClock.elapsedRealtimeNanos()
                val body = gl.render(spec, img) ?: continue
                bodies++
                renderNs += SystemClock.elapsedRealtimeNanos() - t0
                if (bodies % 64 == 0) {

                    Log.i(TAG, "64 bodies: avg ${renderNs / 64 / 1000} us per body (render + readback)")
                    renderNs = 0
                }
                deliver(id, body)
            }
        }
        if (clock.afterFrame()) handler?.post { pass() }
    }

    private fun failure(message: String) {
        if (failed) return
        failed = true
        Log.e(TAG, "GLES glass failed: $message")
        reportFailure(message)
    }

    private companion object {
        const val TAG = "GuguGlass"
    }
}





internal class GlEgl {
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var config: EGLConfig? = null


    fun createDisplay(): String? {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return "eglGetDisplay failed"
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            val code = EGL14.eglGetError()
            display = EGL14.EGL_NO_DISPLAY
            return "eglInitialize failed (0x${Integer.toHexString(code)})"
        }
        val attribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 0,
            EGL14.EGL_STENCIL_SIZE, 0,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, count, 0) || count[0] < 1) {
            return "no EGL pbuffer config for GLES 2 (0x${Integer.toHexString(EGL14.eglGetError())})"
        }
        config = configs[0]
        return null
    }

    fun createContext(): String? {
        val cfg = config ?: return "no EGL config"
        val attribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        context = EGL14.eglCreateContext(display, cfg, EGL14.EGL_NO_CONTEXT, attribs, 0)
        if (context == EGL14.EGL_NO_CONTEXT) return "eglCreateContext failed (0x${Integer.toHexString(EGL14.eglGetError())})"
        return null
    }

    fun createSurface(): String? {
        val cfg = config ?: return "no EGL config"
        if (display == EGL14.EGL_NO_DISPLAY) return "no EGL display"
        val created = EGL14.eglCreatePbufferSurface(display, cfg, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        if (created == null || created == EGL14.EGL_NO_SURFACE) return "eglCreatePbufferSurface failed (0x${Integer.toHexString(EGL14.eglGetError())})"
        surface = created
        return null
    }

    fun makeCurrent(): Boolean {
        if (display == EGL14.EGL_NO_DISPLAY || surface == EGL14.EGL_NO_SURFACE) return false
        return EGL14.eglMakeCurrent(display, surface, surface, context)
    }

    fun release() {
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }
        surface = EGL14.EGL_NO_SURFACE
        context = EGL14.EGL_NO_CONTEXT
        display = EGL14.EGL_NO_DISPLAY
        config = null
    }
}





internal class GlBodyRenderer {
    private var program = 0
    private var tex = 0
    private val frostTex = HashMap<FrostKey, Int>()
    private var fbo = 0
    private var target = 0
    private var targetW = 0
    private var targetH = 0
    private var readBuf: ByteBuffer? = null
    private val quad: FloatBuffer = quadBuffer()


    fun createProgram(forceFailure: Boolean): String? = try {
        program = program(VS_GLASS, if (forceFailure) FORCE_FAIL_FS else FS_GLASS)
        null
    } catch (e: RuntimeException) {
        program = 0
        e.message ?: "shader program failed"
    }

    fun uploadBackdrop(bmp: Bitmap, frost: Map<FrostKey, Bitmap>) {
        tex = upload(bmp, tex)
        for ((k, b) in frost) frostTex[k] = upload(b, frostTex[k] ?: 0)
    }






    fun render(s: GlassShapeSpec, img: Rect): Bitmap? {
        if (program == 0 || tex == 0) return null
        val w = ceil(s.rect.width).toInt() + 2 * MARGIN
        val h = ceil(s.rect.height).toInt() + 2 * MARGIN
        if (w <= 0 || h <= 0 || w > MAX_SIDE || h > MAX_SIDE) return null
        if (!ensureTarget(w, h)) return null
        val m = s.material
        val d = s.density
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glViewport(0, 0, w, h)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        val ox = s.rect.left - MARGIN
        val oy = s.rect.top - MARGIN
        u4("uBox", 0f, 0f, w.toFloat(), h.toFloat())
        u2("uView", w.toFloat(), h.toFloat())
        u4("uImg", img.left - ox, img.top - oy, img.width, img.height)
        u4("uRect", MARGIN + s.rect.width / 2f, MARGIN + s.rect.height / 2f, s.rect.width / 2f, s.rect.height / 2f)
        bindTex("uTex", 0, tex)


        val cloud = cloudFor(frostTex, m.blur)
        bindTex("uCloud", 1, cloud ?: tex)
        u4("uGeo", s.radiusPx, GlassModel.bevelPx(m, d), d, if (cloud != null) 1f else 0f)
        u4("uOpt", m.refractiveIndex, m.chromatic, m.saturation, m.opacity)
        u4("uTint", m.glassR, m.glassG, m.glassB, m.glassA)
        u4("uLit", m.lightIntensity, m.ambient, m.fresnel, 0f)
        val light = GlassModel.lightVector(m.lightAngle)
        u4("uMisc", light.first, light.second, 0f, 0f)
        val bk = m.legibility
        u4("uBacker", bk?.peak ?: 0f, bk?.from ?: 0f, bk?.to ?: 1f, if (bk == null) 0f else if (bk.lighten) -1f else 1f)
        val loc = GLES20.glGetAttribLocation(program, "aPos")
        GLES20.glEnableVertexAttribArray(loc)
        GLES20.glVertexAttribPointer(loc, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        val need = w * h * 4
        var buf = readBuf
        if (buf == null || buf.capacity() < need) {
            buf = ByteBuffer.allocateDirect(need).order(ByteOrder.nativeOrder())
            readBuf = buf
        }
        buf.clear()
        GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (GLES20.glGetError() != GLES20.GL_NO_ERROR) return null
        buf.rewind()
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.copyPixelsFromBuffer(buf) }
    }


    private fun ensureTarget(w: Int, h: Int): Boolean {
        if (fbo == 0) {
            val ids = IntArray(1)
            GLES20.glGenFramebuffers(1, ids, 0)
            fbo = ids[0]
        }
        if (target == 0 || w > targetW || h > targetH) {
            val nw = maxOf(targetW, (w + 63) / 64 * 64)
            val nh = maxOf(targetH, (h + 63) / 64 * 64)
            if (target == 0) {
                val ids = IntArray(1)
                GLES20.glGenTextures(1, ids, 0)
                target = ids[0]
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, target)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, nw, nh, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            targetW = nw
            targetH = nh
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, target, 0)
            val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                Log.e("GuguGlass", "framebuffer incomplete: 0x${Integer.toHexString(status)}")
                target = 0
                targetW = 0
                targetH = 0
                return false
            }
        }
        return true
    }

    fun release() {

        program = 0; tex = 0; fbo = 0; target = 0
        frostTex.clear()
    }

    private fun bindTex(name: String, unit: Int, t: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, name), unit)
    }

    private fun u2(n: String, a: Float, b: Float) = GLES20.glUniform2f(GLES20.glGetUniformLocation(program, n), a, b)
    private fun u4(n: String, a: Float, b: Float, c: Float, d: Float) = GLES20.glUniform4f(GLES20.glGetUniformLocation(program, n), a, b, c, d)

    private fun upload(bmp: Bitmap, existing: Int): Int {
        val ids = IntArray(1)
        val id = if (existing != 0) existing else { GLES20.glGenTextures(1, ids, 0); ids[0] }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        return id
    }

    private fun shader(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("shader: " + GLES20.glGetShaderInfoLog(s))
        return s
    }

    private fun program(vs: String, fs: String): Int {
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) throw RuntimeException("link: " + GLES20.glGetProgramInfoLog(p))
        return p
    }

    companion object {

        const val MARGIN = GL_BODY_MARGIN


        const val MAX_SIDE = 4096

        fun quadBuffer(): FloatBuffer =
            ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))
                position(0)
            }








        const val VS_GLASS = """
attribute vec2 aPos;
uniform vec4 uBox;
uniform vec2 uView;
uniform vec4 uImg;
uniform vec4 uRect;
varying vec2 vLocal;
varying vec2 vUv;
varying vec2 vHalf;
varying vec2 vInvImg;
void main() {
  vec2 p = mix(uBox.xy, uBox.zw, aPos);
  vLocal = p - uRect.xy;
  vUv = (p - uImg.xy) / uImg.zw;
  vHalf = uRect.zw;
  vInvImg = 1.0 / uImg.zw;
  gl_Position = vec4(p.x / uView.x * 2.0 - 1.0, p.y / uView.y * 2.0 - 1.0, 0.0, 1.0);
}"""

        const val PREC = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
"""


        const val FORCE_FAIL_FS = PREC + """
void main() { this is the forced glass failure (adb -e glassfail 1); }
"""



        const val FS_GLASS = PREC + """
uniform sampler2D uTex;
uniform sampler2D uCloud;
uniform vec4 uGeo;
uniform vec4 uOpt;
uniform vec4 uTint;
uniform vec4 uLit;
uniform vec4 uMisc;
uniform vec4 uBacker;
varying vec2 vLocal;
varying vec2 vUv;
varying vec2 vHalf;
varying vec2 vInvImg;

float sdBox(vec2 p, vec2 hb, float r) {
  vec2 q = abs(p) - hb + r;
  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}
vec2 outward(vec2 p, vec2 hb, float r) {
  vec2 q = abs(p) - hb + r;
  vec2 s = vec2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
  if (q.x > 0.0 && q.y > 0.0) return s * (q / max(length(q), 0.00001));
  return q.x > q.y ? vec2(s.x, 0.0) : vec2(0.0, s.y);
}
vec3 srcAt(vec2 d, vec2 hb) {
  vec2 q = clamp(vLocal + d, -hb + 0.5, hb - 0.5);
  vec2 uv = vUv + (q - vLocal) * vInvImg;
  return uGeo.w > 0.5 ? texture2D(uCloud, uv).rgb : texture2D(uTex, uv).rgb;
}
vec3 highlightColor(vec3 bg) {
  float l = dot(bg, vec3(0.2126, 0.7152, 0.0722));
  float mx = max(max(bg.r, bg.g), bg.b);
  float lf = l * 2.5; lf = lf / (1.0 + lf);
  float sf = mx * 2.5; sf = sf / (1.0 + sf);
  return mix(vec3(1.0), bg / max(l, 0.001), lf * sf);
}
void main() {
  vec2 hb = vHalf;
  vec2 p = vLocal;
  float r = min(uGeo.x, min(hb.x, hb.y));
  float sd = sdBox(p, hb, r);
  float cov = clamp(0.5 - sd, 0.0, 1.0);
  if (cov <= 0.0) discard;
  float T = max(uGeo.y, 0.5);
  float dpr = uGeo.z;
  float depth = max(-sd, 0.0);
  float c = clamp(1.0 - depth / T, 0.0, 1.0);
  float nz = sqrt(max(0.0, 1.0 - c * c));
  float height = depth >= T ? T : sqrt(max(0.0, T * T - (T - depth) * (T - depth)));
  float nh = height / T;
  vec2 g = outward(p, hb, r);
  vec2 disp = vec2(0.0);
  if (c > 0.0001) {
    float eta = 1.0 / max(uOpt.x, 0.001);
    float k = 1.0 - eta * eta * (1.0 - nz * nz);
    if (k > 0.0) {
      float coef = sqrt(k) - eta * nz;
      float rz = -eta - coef * nz;
      float len = (height + 8.0 * T) / max(0.001, abs(rz));
      disp = -g * (coef * c * len);
      float reach = length(disp);
      float maxReach = min(hb.x, hb.y);
      if (reach > maxReach) disp = disp * (maxReach / reach);
    }
  }
  vec3 rc;
  if (uOpt.y < 0.01) {
    rc = srcAt(disp, hb);
  } else {
    float ds = uOpt.y * 0.5;
    rc = vec3(srcAt(disp * (1.0 + ds), hb).r, srcAt(disp, hb).g, srcAt(disp * (1.0 - ds), hb).b);
  }
  float bl = dot(rc, vec3(0.2126, 0.7152, 0.0722));
  float tl = dot(uTint.rgb, vec3(0.2126, 0.7152, 0.0722));
  vec3 direct = mix(rc, uTint.rgb, uTint.a);
  vec3 lumMix = mix(rc, clamp(uTint.rgb + (bl - tl), 0.0, 1.0), uTint.a);
  float chroma = max(max(uTint.r, uTint.g), uTint.b) - min(min(uTint.r, uTint.g), uTint.b);
  vec3 col = mix(direct, lumMix, clamp(chroma * 8.0, 0.0, 1.0));
  float adapt = mix(1.2, 0.8, bl);
  float lc = dot(col, vec3(0.2126, 0.7152, 0.0722));
  col = clamp(vec3(lc) + (col - vec3(lc)) * (uOpt.z * adapt), 0.0, 1.0);
  col = mix(col, uTint.rgb, uTint.a * 0.12 * (adapt - 1.0));
  if (uBacker.w > 0.5) col = col * (1.0 - uBacker.x * smoothstep(uBacker.y, uBacker.z, bl));
  else if (uBacker.w < -0.5) col = mix(col, vec3(1.0), uBacker.x * (1.0 - smoothstep(uBacker.y, uBacker.z, bl)));
  float tS = clamp(40.0 * (dpr / 3.0) / max(T, 1.0), 1.0, 4.0);
  float eF = 1.0 - smoothstep(0.0, mix(0.8, 0.5, 1.0 / tS), nh);
  if (eF > 0.01 && (uLit.x > 0.0 || uLit.y > 0.0)) {
    float along = dot(g, uMisc.xy);
    float tot = max(0.0, along) + max(0.0, -along) * 0.8;
    float raw = (tot * sqrt(tot) * uLit.x * 3.0 + uLit.y * 0.5) * eF * tS * 0.8;
    col = mix(col, highlightColor(rc), raw / (1.0 + raw));
  }
  col = clamp(col + vec3((1.0 - nz) * eF * 0.12 * uLit.z), 0.0, 1.0);
  float a = uOpt.w * cov;
  gl_FragColor = vec4(col * a, a);
}"""
    }
}
