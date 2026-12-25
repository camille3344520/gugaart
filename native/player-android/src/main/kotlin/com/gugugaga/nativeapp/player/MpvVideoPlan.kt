package com.gugugaga.nativeapp.player

import androidx.media3.common.C




















data class MpvVideoPlan(val vo: String, val hwdec: String, val colorspaceHint: Boolean) {
    companion object {
        const val VO_DEFAULT = "gpu"
        const val VO_LIBPLACEBO = "gpu-next,gpu"
        private const val HW_DIRECT = "mediacodec,mediacodec-copy"
        private const val HW_COPY = "mediacodec-copy"











        fun forLoad(
            isHdr: Boolean,
            isDolbyVision: Boolean,
            doviProfile: Int?,
            displayHdr: Boolean,
            h264HighBitDepth: Boolean = false,
            isTv: Boolean = false,
        ): MpvVideoPlan {
            val hdr = isHdr || isDolbyVision
            val plan = when {
                isDolbyVision && doviProfile != null && doviProfile / 10 == 5 -> MpvVideoPlan(VO_LIBPLACEBO, "no", colorspaceHint = displayHdr)
                hdr && !displayHdr -> MpvVideoPlan(VO_LIBPLACEBO, HW_COPY, colorspaceHint = false)
                displayHdr -> MpvVideoPlan(VO_DEFAULT, HW_DIRECT, colorspaceHint = true)
                else -> MpvVideoPlan(VO_DEFAULT, HW_DIRECT, colorspaceHint = false)
            }
            return when {
                h264HighBitDepth && isTv && !hdr -> plan.copy(vo = VO_LIBPLACEBO, hwdec = "no")
                h264HighBitDepth -> plan.copy(hwdec = "no")
                isTv && !hdr && plan.hwdec == HW_DIRECT -> plan.copy(vo = VO_LIBPLACEBO, hwdec = HW_COPY)
                else -> plan
            }
        }





        fun spdifCodecs(passthrough: Boolean, supports: (Int) -> Boolean): String {
            if (!passthrough) return ""
            return SPDIF.filter { (enc, _) -> supports(enc) }.joinToString(",") { it.second }
        }


        private val SPDIF = listOf(
            C.ENCODING_AC3 to "ac3",
            C.ENCODING_E_AC3 to "eac3",
            C.ENCODING_DTS to "dts",
            C.ENCODING_DTS_HD to "dts-hd",
            C.ENCODING_DOLBY_TRUEHD to "truehd",
        )
    }
}
