package com.gugugaga.ds.glass

import org.jetbrains.skiko.GraphicsApi







fun isSoftwareRenderApi(api: GraphicsApi): Boolean = api == GraphicsApi.SOFTWARE_FAST || api == GraphicsApi.SOFTWARE_COMPAT


fun desktopGlassCaps(renderApi: GraphicsApi): GlassCaps = platformGlassCaps().copy(lowEnd = isSoftwareRenderApi(renderApi))
