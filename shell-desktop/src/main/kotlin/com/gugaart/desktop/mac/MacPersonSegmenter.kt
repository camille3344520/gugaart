package com.gugaart.desktop.mac

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import com.gugaart.ui.player.PersonMaskData
import com.gugaart.ui.player.PersonSegmenter
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

/*
 * 弹幕避开人物（2.2，Mac）：系统 Vision 的 VNGeneratePersonSegmentationRequest（macOS 12+，快档），经 JNA 调 Objective-C；
 * 小帧先用 CoreGraphics 包成 CGImage，结果是一张单通道 8 位的 CVPixelBuffer。读不到框架 / 系统太老 = 不装。
 */
internal object MacPersonSegmenter : PersonSegmenter {
    private const val QUALITY_FAST = 2L
    private const val ONE_COMPONENT_8 = 0x4C303038 // 'L008'
    private const val ALPHA_PREMULTIPLIED_LAST = 1
    private const val LOCK_READ_ONLY = 1L

    private val objc by lazy { NativeLibrary.getInstance("objc") }
    private val cg by lazy { NativeLibrary.getInstance("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics") }
    private val cv by lazy { NativeLibrary.getInstance("/System/Library/Frameworks/CoreVideo.framework/CoreVideo") }
    private val vision by lazy { NativeLibrary.getInstance("/System/Library/Frameworks/Vision.framework/Vision") }
    private val msgSend: Function by lazy { objc.getFunction("objc_msgSend") }
    private val busy = Mutex()

    private fun clsOrNull(name: String): Pointer? = objc.getFunction("objc_getClass").invokePointer(arrayOf<Any>(name))
    private fun cls(name: String): Pointer = clsOrNull(name) ?: error("no Objective-C class $name")
    private fun sel(name: String): Pointer = objc.getFunction("sel_registerName").invokePointer(arrayOf<Any>(name))
    private fun pack(target: Pointer, selector: String, args: Array<out Any?>): Array<Any?> =
        arrayOfNulls<Any?>(args.size + 2).also { it[0] = target; it[1] = sel(selector); args.copyInto(it, 2) }
    private fun msg(target: Pointer, selector: String, vararg args: Any?): Pointer? = msgSend.invokePointer(pack(target, selector, args))
    private fun msgVoid(target: Pointer, selector: String, vararg args: Any?) = msgSend.invokeVoid(pack(target, selector, args))
    private fun msgBool(target: Pointer, selector: String, vararg args: Any?): Boolean = (msgSend.invokeInt(pack(target, selector, args)) and 0xFF) != 0

    /** 系统版本够（macOS 12+）；不装框架，启动时用。 */
    fun systemSupports(): Boolean = System.getProperty("os.version").orEmpty().substringBefore('.').toIntOrNull()?.let { it >= 12 } == true

    /** 这台 Mac 真有人像分割（装框架、查类；验收用）。 */
    fun available(): Boolean = runCatching {
        vision // 框架先装进来，类才查得到
        cg
        cv
        clsOrNull("VNGeneratePersonSegmentationRequest") != null
    }.getOrDefault(false)

    override suspend fun segment(frame: ImageBitmap): PersonMaskData? = withContext(Dispatchers.IO) {
        busy.withLock { runCatching { run(frame) }.getOrNull() }
    }

    private fun run(frame: ImageBitmap): PersonMaskData? {
        val w = frame.width
        val h = frame.height
        if (w <= 0 || h <= 0) return null
        val rgba = frame.asSkiaBitmap().readPixels(ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL), w * 4, 0, 0) ?: return null
        val pixels = Memory(rgba.size.toLong()).apply { write(0, rgba, 0, rgba.size) }
        val pool = objc.getFunction("objc_autoreleasePoolPush").invokePointer(emptyArray())
        val space = cg.getFunction("CGColorSpaceCreateDeviceRGB").invokePointer(emptyArray()) ?: return null
        var ctx: Pointer? = null
        var image: Pointer? = null
        var req: Pointer? = null
        var handler: Pointer? = null
        try {
            ctx = cg.getFunction("CGBitmapContextCreate").invokePointer(arrayOf(pixels, w.toLong(), h.toLong(), 8L, (w * 4).toLong(), space, ALPHA_PREMULTIPLIED_LAST)) ?: return null
            image = cg.getFunction("CGBitmapContextCreateImage").invokePointer(arrayOf(ctx)) ?: return null
            req = msg(msg(cls("VNGeneratePersonSegmentationRequest"), "alloc")!!, "init") ?: return null
            msgVoid(req, "setQualityLevel:", QUALITY_FAST)
            msgVoid(req, "setOutputPixelFormat:", ONE_COMPONENT_8)
            val options = msg(cls("NSDictionary"), "dictionary")
            handler = msg(msg(cls("VNImageRequestHandler"), "alloc")!!, "initWithCGImage:options:", image, options) ?: return null
            val list = msg(cls("NSArray"), "arrayWithObject:", req) ?: return null
            if (!msgBool(handler, "performRequests:error:", list, Pointer.NULL)) return null
            val results = msg(req, "results") ?: return null
            val obs = msg(results, "firstObject") ?: return null
            val pb = msg(obs, "pixelBuffer") ?: return null
            return readMask(pb)
        } finally {
            handler?.let { msgVoid(it, "release") }
            req?.let { msgVoid(it, "release") }
            image?.let { cg.getFunction("CGImageRelease").invokeVoid(arrayOf(it)) }
            ctx?.let { cg.getFunction("CGContextRelease").invokeVoid(arrayOf(it)) }
            cg.getFunction("CGColorSpaceRelease").invokeVoid(arrayOf(space))
            if (pool != null) objc.getFunction("objc_autoreleasePoolPop").invokeVoid(arrayOf(pool))
        }
    }

    private fun readMask(pb: Pointer): PersonMaskData? {
        if (cv.getFunction("CVPixelBufferLockBaseAddress").invokeInt(arrayOf(pb, LOCK_READ_ONLY)) != 0) return null
        try {
            val base = cv.getFunction("CVPixelBufferGetBaseAddress").invokePointer(arrayOf(pb)) ?: return null
            val bw = cv.getFunction("CVPixelBufferGetWidth").invokeLong(arrayOf(pb)).toInt()
            val bh = cv.getFunction("CVPixelBufferGetHeight").invokeLong(arrayOf(pb)).toInt()
            val stride = cv.getFunction("CVPixelBufferGetBytesPerRow").invokeLong(arrayOf(pb)).toInt()
            if (bw <= 0 || bh <= 0 || stride < bw) return null
            val out = ByteArray(bw * bh)
            for (y in 0 until bh) base.read(y.toLong() * stride, out, y * bw, bw)
            return PersonMaskData(bw, bh, out)
        } finally {
            cv.getFunction("CVPixelBufferUnlockBaseAddress").invokeInt(arrayOf(pb, LOCK_READ_ONLY))
        }
    }
}
