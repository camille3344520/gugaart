package com.gugugaga.app.ui.mascot




data class MascotFrame(

    val now: Double,

    val dt: Double,

    val size: Double,

    val gaze: Vec2,

    val hover: Boolean,

    val motion: Boolean,

    val hands: Boolean,
)


data class MascotPose(
    val irisL: Vec2,
    val pupilL: Vec2,
    val hlL: Vec2,
    val irisR: Vec2,
    val pupilR: Vec2,
    val hlR: Vec2,
    val pen: Vec2,

    val wingL: Double,
    val wingR: Double,
    val blink: Double,
    val surprise: Double,
) {
    companion object {
        val REST = MascotPose(Vec2.ZERO, Vec2.ZERO, Vec2.ZERO, Vec2.ZERO, Vec2.ZERO, Vec2.ZERO, Vec2.ZERO, 0.0, 0.0, 0.0, 0.0)
    }
}







class MascotRig {
    private val gx = SpringState()
    private val gy = SpringState()
    private val cross = SpringState()
    private val handL = SpringState()
    private val handR = SpringState()
    private var blinkAt = Double.NEGATIVE_INFINITY
    private var surpriseAt = Double.NEGATIVE_INFINITY
    private var lastTargetGx = 0.0
    private var lastTargetGy = 0.0
    private var lastTargetCross = 0.0
    private var lastTargetHl = 0.0
    private var lastTargetHr = 0.0

    var pose: MascotPose = MascotPose.REST
        private set


    fun press(now: Double) {
        handL.v += MascotMath.FLAP_VELOCITY
        handR.v -= MascotMath.FLAP_VELOCITY
        surpriseAt = now
    }

    fun blink(now: Double) {
        if (now - surpriseAt < MascotMath.SURPRISE_MS) return
        blinkAt = now
    }


    fun reset() {
        for (s in listOf(gx, gy, cross, handL, handR)) { s.x = 0.0; s.v = 0.0 }
        blinkAt = Double.NEGATIVE_INFINITY
        surpriseAt = Double.NEGATIVE_INFINITY
        lastTargetGx = 0.0; lastTargetGy = 0.0; lastTargetCross = 0.0; lastTargetHl = 0.0; lastTargetHr = 0.0
        pose = write(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0)
    }


    fun update(fr: MascotFrame): Boolean {
        val scale = MascotMath.motionScale(fr.size)
        val gaze = if (fr.motion) fr.gaze else Vec2.ZERO
        val hands = if (fr.motion && fr.hands) MascotMath.handTargets(gaze, scale) else MascotMath.HandTargets(0.0, 0.0)
        val crossTarget = if (fr.motion && fr.hover) 1.0 else 0.0
        lastTargetGx = gaze.x; lastTargetGy = gaze.y; lastTargetCross = crossTarget; lastTargetHl = hands.l; lastTargetHr = hands.r

        MascotMath.stepSpring(gx, gaze.x, MascotMath.EYE_SPRING, fr.dt)
        MascotMath.stepSpring(gy, gaze.y, MascotMath.EYE_SPRING, fr.dt)
        MascotMath.stepSpring(cross, crossTarget, MascotMath.CROSS_SPRING, fr.dt)
        MascotMath.stepSpring(handL, hands.l, MascotMath.HAND_SPRING, fr.dt)
        MascotMath.stepSpring(handR, hands.r, MascotMath.HAND_SPRING, fr.dt)

        snap(gx, gaze.x, 0.012, 0.06)
        snap(gy, gaze.y, 0.012, 0.06)
        snap(cross, crossTarget, 0.01, 0.06)
        snap(handL, hands.l, 0.05, 0.3)
        snap(handR, hands.r, 0.05, 0.3)

        val bl = if (fr.motion) MascotMath.blinkOpacity(fr.now - blinkAt) else 0.0
        val su = if (fr.motion) MascotMath.surpriseOpacity(fr.now - surpriseAt) else 0.0
        pose = write(gx.x, gy.x, cross.x, handL.x, handR.x, if (su > 0) 0.0 else bl, su, scale)
        return moving(fr.now)
    }


    fun moving(now: Double): Boolean =
        !MascotMath.springSettled(gx, lastTargetGx) || !MascotMath.springSettled(gy, lastTargetGy) ||
            !MascotMath.springSettled(cross, lastTargetCross, 0.01) ||
            !MascotMath.springSettled(handL, lastTargetHl, 0.05, 0.3) || !MascotMath.springSettled(handR, lastTargetHr, 0.05, 0.3) ||
            now - blinkAt < MascotMath.BLINK_MS || now - surpriseAt < MascotMath.SURPRISE_MS

    private fun snap(s: SpringState, target: Double, eps: Double, veps: Double) {
        if (MascotMath.springSettled(s, target, eps, veps)) { s.x = target; s.v = 0.0 }
    }

    private fun write(gxv: Double, gyv: Double, crossv: Double, al: Double, ar: Double, blink: Double, surprise: Double, scale: Double): MascotPose {
        val gaze = Vec2(gxv, gyv)
        val l = MascotMath.eyeOffsets(gaze, crossv, 1, scale)
        val r = MascotMath.eyeOffsets(gaze, crossv, -1, scale)
        val pen = MascotMath.penguinOffset(gaze, scale)
        return MascotPose(
            irisL = l.iris, pupilL = l.pupil, hlL = l.highlight,
            irisR = r.iris, pupilR = r.pupil, hlR = r.highlight,
            pen = pen, wingL = al, wingR = ar, blink = blink, surprise = surprise,
        )
    }
}
