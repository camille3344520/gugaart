package com.gugugaga.ds.glass





enum class GlassBackend {

    Live,




    ControlledGl,



    Plates,


    Solid,
}


data class GlassCaps(
    val platform: Platform,
    val apiLevel: Int,

    val runtimeShaders: Boolean,

    val gles2: Boolean,
    val lowEnd: Boolean = false,
    val reduceTransparency: Boolean = false,
) {
    enum class Platform { Desktop, Phone, Tv }
}











fun chooseGlassBackend(caps: GlassCaps, override: GlassBackend? = null): GlassBackend {
    if (override != null) {
        return when (override) {
            GlassBackend.Live -> if (caps.runtimeShaders) GlassBackend.Live else GlassBackend.Plates
            GlassBackend.ControlledGl -> if (caps.gles2 && caps.platform != GlassCaps.Platform.Desktop) GlassBackend.ControlledGl else GlassBackend.Plates
            else -> override
        }
    }
    if (caps.reduceTransparency) return GlassBackend.Solid
    if (caps.lowEnd) return GlassBackend.Plates
    return when {
        caps.runtimeShaders -> GlassBackend.Live
        caps.platform == GlassCaps.Platform.Tv && caps.gles2 -> GlassBackend.ControlledGl
        caps.platform != GlassCaps.Platform.Desktop && caps.gles2 -> GlassBackend.ControlledGl
        else -> GlassBackend.Plates
    }
}


expect fun platformGlassCaps(): GlassCaps
