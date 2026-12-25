package com.gugaart.desktop.mac

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch









internal class TrailingRefresh(
    private val scope: CoroutineScope,
    private val waitMs: Long = 120L,
    private val refresh: () -> Unit,
) {
    private var job: Job? = null

    fun request() {
        job?.cancel()
        job = scope.launch(Dispatchers.IO) {
            delay(waitMs)
            runCatching { refresh() }
        }
    }
}







internal class BindOnce<T : Any>(private val act: (T) -> Unit) {
    private var last: T? = null

    fun call(value: T) {
        if (last === value) return
        last = value
        act(value)
    }
}