package com.gugaart.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext







internal suspend fun restoreSessionOffMain(seed: suspend () -> Unit, restore: suspend () -> Unit) = withContext(Dispatchers.Default) {
    seed()
    restore()
}
