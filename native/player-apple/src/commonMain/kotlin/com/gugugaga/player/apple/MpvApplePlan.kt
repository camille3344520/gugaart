package com.gugugaga.player.apple












data class MpvApplePlan(val hwdec: String, val colorspaceHint: Boolean) {
    companion object {

        const val HW = "videotoolbox,videotoolbox-copy"
        const val SOFTWARE = "no"

        fun forLoad(isHdr: Boolean, isDolbyVision: Boolean, doviProfile: Int?, displayHdr: Boolean): MpvApplePlan {
            val hdr = isHdr || isDolbyVision
            return when {
                isDolbyVision && doviProfile != null && doviProfile / 10 == 5 -> MpvApplePlan(SOFTWARE, colorspaceHint = displayHdr)
                hdr -> MpvApplePlan(HW, colorspaceHint = displayHdr)
                else -> MpvApplePlan(HW, colorspaceHint = false)
            }
        }
    }
}
