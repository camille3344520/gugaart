package com.gugaart.ui.presswork

import androidx.compose.ui.geometry.Offset







object IssueBack {
    private var stage: IssueStage? = null
    private var ready: () -> Boolean = { false }
    private var holding = false

    internal fun attach(s: IssueStage, canGoBack: () -> Boolean) {
        stage = s
        ready = canGoBack
    }

    internal fun detach(s: IssueStage) {
        if (stage !== s) return
        stage = null
        ready = { false }
        holding = false
    }

    fun start(): Boolean {
        holding = ready() && stage?.beginBack(quiet = true) == true
        return holding
    }


    fun drag(fraction: Float, drag: Offset) {
        if (holding) stage?.dragBack(fraction, drag)
    }


    fun commit(onBack: () -> Unit): Boolean {
        if (!holding) return false
        holding = false
        stage?.endBack(true, onBack)
        return true
    }

    fun cancel() {
        if (holding) stage?.endBack(false) {}
        holding = false
    }
}
