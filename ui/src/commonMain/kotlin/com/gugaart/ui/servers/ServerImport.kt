package com.gugaart.ui.servers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue





object ServerImport {
    var pending by mutableStateOf<ServerDraft?>(null)
        private set


    fun openLink(url: String?): Boolean {
        val u = url?.trim().orEmpty()
        if (u.length > MAX_SERVER_TEXT || !u.startsWith("gugaart://add", ignoreCase = true)) return false
        pending = readServerText(u) ?: return false
        return true
    }


    fun take(): ServerDraft? = pending.also { pending = null }
}
