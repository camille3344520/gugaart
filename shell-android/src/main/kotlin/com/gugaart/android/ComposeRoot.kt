package com.gugaart.android

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.platform.AbstractComposeView















internal class ComposeRoot(context: Context) : FrameLayout(context) {
    override fun onDescendantInvalidated(child: View, target: View) {
        if (isViewBackedLayer(target)) return
        super.onDescendantInvalidated(child, target)
    }
}


private fun isViewBackedLayer(v: View): Boolean {
    val holder = v.parent as? View ?: return false
    return holder.width == 0 && holder.height == 0 && holder.parent?.parent is AbstractComposeView
}
