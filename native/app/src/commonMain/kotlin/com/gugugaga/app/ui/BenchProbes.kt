package com.gugugaga.app.ui

import kotlin.concurrent.Volatile








object ScrollProbe {

    @Volatile
    var lastPx: Int = 0
        internal set

    internal fun report(px: Int) {
        lastPx = px
    }
}