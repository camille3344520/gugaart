package com.gugugaga.ds.glass

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap


object GlassPlatform {
    @Volatile var isTv: Boolean = false
        private set
    @Volatile var glEsVersion: Int = 0
        private set

    fun init(context: Context) {
        val ui = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        isTv = ui.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            context.packageManager.hasSystemFeature("android.software.leanback")
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        glEsVersion = am.deviceConfigurationInfo.reqGlEsVersion
    }
}

actual fun platformGlassCaps(): GlassCaps = GlassCaps(
    platform = if (GlassPlatform.isTv) GlassCaps.Platform.Tv else GlassCaps.Platform.Phone,
    apiLevel = Build.VERSION.SDK_INT,
    runtimeShaders = Build.VERSION.SDK_INT >= 33,
    gles2 = GlassPlatform.glEsVersion >= 0x20000,
)

actual fun imageBitmapFromArgb(width: Int, height: Int, argb: IntArray): ImageBitmap =
    Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

internal actual fun currentTimeMs(): Long = android.os.SystemClock.uptimeMillis()

