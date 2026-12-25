package com.gugugaga.ds.glass

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Adapted from liquid_glass_widgets (MIT, Copyright (c) 2024-2026 Sebastian Degenaar), https://github.com/sdegenaar/liquid_glass_widgets
 * @ v1.16.0; see native/NOTICE.
 */

















data class GlassMaterial(

    val glassR: Float,
    val glassG: Float,
    val glassB: Float,
    val glassA: Float,

    val saturation: Float,

    val blur: Float,

    val thickness: Float,
    val refractiveIndex: Float,

    val chromatic: Float,

    val lightIntensity: Float,

    val ambient: Float,

    val fresnel: Float,

    val lightAngle: Float,

    val isLens: Boolean,

    val opacity: Float,

    val legibility: BackerCurve?,
) {

    val hasBlur: Boolean get() = blur > 0.05f
}

enum class MaterialName { Clear, Bar, Panel, Pop, Off, Thumb }

enum class GlassTheme { Dark, Light }










object LEGIBILITY_BACKER {
    const val PEAK = 0.50f
    const val FROM = 0.10f
    const val TO = 0.70f


    const val LIGHT_PEAK = 0.50f
    const val LIGHT_FROM = 0.35f
    const val LIGHT_TO = 0.85f


    const val PLATE_LUMA = 0.50f


    val DARK = BackerCurve(PEAK, FROM, TO)


    val LIGHT = BackerCurve(LIGHT_PEAK, LIGHT_FROM, LIGHT_TO, lighten = true)


    fun forTheme(dark: Boolean): BackerCurve? = if (dark) DARK else LIGHT.takeIf { it.peak > 0f }
}






data class BackerCurve(val peak: Float, val from: Float, val to: Float, val lighten: Boolean = false) {
    fun alpha(luma: Float): Float {
        val t = GlassModel.smoothstep(from, to, luma)
        return peak * (if (lighten) 1f - t else t)
    }
}

object GlassModel {



    val LIGHT_ANGLE: Float = (0.75 * PI).toFloat()







    val BAR = GlassMaterial(
        glassR = 1f, glassG = 1f, glassB = 1f, glassA = 0.12f,
        saturation = 0.7f, blur = 1.5f, thickness = 30f, refractiveIndex = 1.59f, chromatic = 0.3f,
        lightIntensity = 0.6f, ambient = 1f, fresnel = 1f, lightAngle = LIGHT_ANGLE,
        isLens = false, opacity = 1f, legibility = null,
    )






    val BUTTON = GlassMaterial(
        glassR = 1f, glassG = 1f, glassB = 1f, glassA = 0f,
        saturation = 1.5f, blur = 2.5f, thickness = 20f, refractiveIndex = 1.2f, chromatic = 0.01f,
        lightIntensity = 0.5f, ambient = 0f, fresnel = 1f, lightAngle = LIGHT_ANGLE,
        isLens = false, opacity = 1f, legibility = null,
    )






    val LENS = GlassMaterial(
        glassR = 1f, glassG = 1f, glassB = 1f, glassA = 0f,
        saturation = 1.5f, blur = 0f, thickness = 20f, refractiveIndex = 1.10f, chromatic = 0f,
        lightIntensity = 2f, ambient = 0f, fresnel = 1f, lightAngle = LIGHT_ANGLE,
        isLens = true, opacity = 1f, legibility = null,
    )






    fun restingLens(theme: GlassTheme = GlassTheme.Dark): GlassMaterial = LENS.copy(legibility = LEGIBILITY_BACKER.forTheme(theme == GlassTheme.Dark))








    val PANEL_DARK = GlassMaterial(
        glassR = 0.1f, glassG = 0.1f, glassB = 0.1f, glassA = 0.7f,
        saturation = 1.2f, blur = 20f, thickness = 30f, refractiveIndex = 1.2f, chromatic = 0.01f,
        lightIntensity = 0.7f, ambient = 0f, fresnel = 1f, lightAngle = LIGHT_ANGLE,
        isLens = false, opacity = 1f, legibility = null,
    )


    val PANEL_LIGHT = PANEL_DARK.copy(
        glassR = 0.97f, glassG = 0.97f, glassB = 0.97f, glassA = 0.72f,
        lightIntensity = 0.85f, ambient = 0.15f, chromatic = 0.02f,
    )


    private const val POP_BLUR = 24f







    fun resolve(name: MaterialName, theme: GlassTheme = GlassTheme.Dark): GlassMaterial {
        val dark = theme == GlassTheme.Dark
        val backer = LEGIBILITY_BACKER.forTheme(dark)
        val panel = (if (dark) PANEL_DARK else PANEL_LIGHT).copy(legibility = backer)
        return when (name) {
            MaterialName.Clear -> BUTTON
            MaterialName.Bar -> BAR.copy(legibility = backer)
            MaterialName.Panel -> panel
            MaterialName.Pop -> panel.copy(blur = POP_BLUR)
            MaterialName.Off -> BUTTON.copy(opacity = 0.5f)
            MaterialName.Thumb -> LENS
        }
    }











    fun lerp(a: GlassMaterial, b: GlassMaterial, t: Float): GlassMaterial {
        if (t <= 0f) return a
        if (t >= 1f) return b
        fun mix(x: Float, y: Float) = x * (1f - t) + y * t
        val la = a.legibility
        val lb = b.legibility
        val legibility = if (la == null && lb == null) null else BackerCurve(
            peak = mix(la?.peak ?: 0f, lb?.peak ?: 0f),
            from = mix(la?.from ?: lb!!.from, lb?.from ?: la!!.from),
            to = mix(la?.to ?: lb!!.to, lb?.to ?: la!!.to),
            lighten = (la ?: lb!!).lighten,
        )
        return GlassMaterial(
            glassR = mix(a.glassR, b.glassR),
            glassG = mix(a.glassG, b.glassG),
            glassB = mix(a.glassB, b.glassB),
            glassA = mix(a.glassA, b.glassA),
            saturation = mix(a.saturation, b.saturation),
            blur = mix(a.blur, b.blur),
            thickness = mix(a.thickness, b.thickness),
            refractiveIndex = mix(a.refractiveIndex, b.refractiveIndex),
            chromatic = mix(a.chromatic, b.chromatic),
            lightIntensity = mix(a.lightIntensity, b.lightIntensity),
            ambient = mix(a.ambient, b.ambient),
            fresnel = mix(a.fresnel, b.fresnel),
            lightAngle = mix(a.lightAngle, b.lightAngle),
            isLens = if (t < 0.5f) a.isLens else b.isLens,
            opacity = mix(a.opacity, b.opacity),
            legibility = legibility,
        )
    }




    const val LUMA_R = 0.2126f
    const val LUMA_G = 0.7152f
    const val LUMA_B = 0.0722f

    fun luma(r: Float, g: Float, b: Float): Float = LUMA_R * r + LUMA_G * g + LUMA_B * b

    fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }


    fun lightVector(angle: Float): Pair<Float, Float> = cos(angle) to -sin(angle)


    fun scale(density: Float): Float = density / 3f


    fun bevelPx(m: GlassMaterial, density: Float): Float = m.thickness * scale(density)

    fun bevelDp(m: GlassMaterial): Float = m.thickness / 3f






    data class Bevel(val nxy: Float, val nz: Float, val height: Float, val nh: Float)

    fun bevel(depth: Float, t: Float): Bevel {
        val d = max(depth, 0f)
        val c = (max(t - d, 0f) / t).coerceIn(0f, 1f)
        val nz = sqrt(max(0f, 1f - c * c))
        val h = if (d >= t) t else sqrt(max(0f, t * t - (t - d) * (t - d)))
        return Bevel(nxy = c, nz = nz, height = h, nh = h / t)
    }





    fun sphericalDisplacement(depth: Float, t: Float, n: Float, maxReach: Float = Float.MAX_VALUE): Float {
        val b = bevel(depth, t)
        if (b.nxy <= 1e-4f) return 0f
        val eta = 1f / max(n, 0.001f)
        val k = 1f - eta * eta * (1f - b.nz * b.nz)
        if (k < 0f) return 0f
        val coef = sqrt(k) - eta * b.nz
        val rxy = coef * b.nxy
        val rz = -eta - coef * b.nz
        val len = (b.height + 8f * t) / max(0.001f, abs(rz))
        return min(rxy * len, maxReach)
    }


    fun thicknessScale(t: Float, density: Float): Float = (40f * scale(density) / max(t, 1f)).coerceIn(1f, 4f)


    fun edgeFactor(nh: Float, thicknessScale: Float): Float {
        val threshold = 0.8f + (0.5f - 0.8f) * (1f / thicknessScale)
        return 1f - smoothstep(0f, threshold, nh)
    }






    fun highlightMix(along: Float, m: GlassMaterial, edge: Float, thicknessScale: Float): Float {
        if (edge <= 0.01f || (m.lightIntensity <= 0f && m.ambient <= 0f)) return 0f
        val tot = max(0f, along) + max(0f, -along) * 0.8f
        val raw = (tot * sqrt(tot) * m.lightIntensity * 3f + m.ambient * 0.5f) * edge * thicknessScale * 0.8f
        return raw / (1f + raw)
    }


    fun fresnelAdd(nz: Float, edge: Float, m: GlassMaterial): Float = (1f - nz) * edge * 0.12f * m.fresnel


    fun highlightColor(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val l = luma(r, g, b)
        val mx = max(max(r, g), b)
        val lf = (l * 2.5f).let { it / (1f + it) }
        val sf = (mx * 2.5f).let { it / (1f + it) }
        val ci = lf * sf
        val inv = 1f / max(l, 0.001f)
        fun ch(c: Float) = 1f + (c * inv - 1f) * ci
        return Triple(ch(r), ch(g), ch(b))
    }


    fun adaptiveStrength(luma: Float): Float = 1.2f + (0.8f - 1.2f) * luma.coerceIn(0f, 1f)






    fun interiorTone(rc: Triple<Float, Float, Float>, m: GlassMaterial): Triple<Float, Float, Float> {
        val lrc = luma(rc.first, rc.second, rc.third)
        val a = m.glassA

        val chroma = max(max(m.glassR, m.glassG), m.glassB) - min(min(m.glassR, m.glassG), m.glassB)
        val cw = (chroma * 8f).coerceIn(0f, 1f)
        val gl = luma(m.glassR, m.glassG, m.glassB)
        fun tone(c: Float, gc: Float): Float {
            val direct = c + (gc - c) * a
            val tinted = (gc + (lrc - gl)).coerceIn(0f, 1f)
            val lum = c + (tinted - c) * a
            return direct + (lum - direct) * cw
        }
        var r = tone(rc.first, m.glassR)
        var g = tone(rc.second, m.glassG)
        var b = tone(rc.third, m.glassB)
        val adapt = adaptiveStrength(lrc)
        val sat = m.saturation * adapt
        val l0 = luma(r, g, b)
        r = (l0 + (r - l0) * sat).coerceIn(0f, 1f)
        g = (l0 + (g - l0) * sat).coerceIn(0f, 1f)
        b = (l0 + (b - l0) * sat).coerceIn(0f, 1f)
        val w = a * 0.12f * (adapt - 1f)
        r += (m.glassR - r) * w
        g += (m.glassG - g) * w
        b += (m.glassB - b) * w
        if (m.legibility != null) {
            val k = m.legibility.alpha(lrc)
            if (m.legibility.lighten) {
                r += (1f - r) * k; g += (1f - g) * k; b += (1f - b) * k
            } else {
                r *= 1f - k; g *= 1f - k; b *= 1f - k
            }
        }
        return Triple(r, g, b)
    }


    const val PLATE_BODY_LUMA = 0.45f






    fun toneMatrix(m: GlassMaterial): FloatArray {
        val s = m.saturation * adaptiveStrength(0.5f)
        val curve = m.legibility
        val backer = curve?.alpha(LEGIBILITY_BACKER.PLATE_LUMA) ?: 0f
        val darken = if (curve != null && !curve.lighten) backer else 0f
        val lighten = if (curve != null && curve.lighten) backer else 0f
        val b = (1f - darken) * (1f - lighten)
        val k = (1f - m.glassA) * b
        val lr = LUMA_R * (1 - s)
        val lg = LUMA_G * (1 - s)
        val lb = LUMA_B * (1 - s)
        fun off(gc: Float) = (m.glassA * gc * b + lighten) * 255f
        return floatArrayOf(
            (lr + s) * k, lg * k, lb * k, 0f, off(m.glassR),
            lr * k, (lg + s) * k, lb * k, 0f, off(m.glassG),
            lr * k, lg * k, (lb + s) * k, 0f, off(m.glassB),
            0f, 0f, 0f, 1f, 0f,
        )
    }
}
