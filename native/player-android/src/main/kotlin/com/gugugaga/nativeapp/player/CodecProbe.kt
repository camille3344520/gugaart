package com.gugugaga.nativeapp.player

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.os.Build
import android.util.Log
import android.view.Display


class CodecProbe(private val context: Context) {
    fun decoders(): List<DecoderFacts> {
        val wanted = DecoderCaps.probedMimes.map { it.lowercase() }.toSet()
        val out = ArrayList<DecoderFacts>()
        val list = try {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        } catch (t: Throwable) {
            Log.w(PLAYER_TAG, "MediaCodecList unavailable: ${t.javaClass.simpleName}")
            return out
        }
        for (info in list) {
            if (info.isEncoder) continue
            for (type in info.supportedTypes) {
                if (type.lowercase() !in wanted) continue
                try {
                    val caps = info.getCapabilitiesForType(type)
                    val v = caps.videoCapabilities
                    out += DecoderFacts(
                        name = info.name,
                        mime = type,
                        hardware = if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated else !DecoderCaps.isSoftwareDecoderName(info.name),
                        secure = info.name.endsWith(".secure", ignoreCase = true),
                        maxWidth = v?.supportedWidths?.upper ?: 0,
                        maxHeight = v?.supportedHeights?.upper ?: 0,
                        profiles = caps.profileLevels.map { it.profile },
                    )
                } catch (t: Throwable) {
                    Log.w(PLAYER_TAG, "capabilities of ${info.name} / $type unavailable")
                }
            }
        }
        return out
    }

    @Suppress("DEPRECATION")
    fun displayHdrTypes(): List<Int> = try {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        dm.getDisplay(Display.DEFAULT_DISPLAY)?.hdrCapabilities?.supportedHdrTypes?.toList().orEmpty()
    } catch (_: Throwable) {
        emptyList()
    }
}
