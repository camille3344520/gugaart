package com.gugaart.ui.data

import androidx.compose.runtime.mutableStateMapOf





object ItemRevisions {
    private val revs = mutableStateMapOf<String, Int>()

    fun of(itemId: String): Int = revs[itemId] ?: 0

    fun bump(itemId: String) {
        revs[itemId] = of(itemId) + 1

        ItemFetch.clear()
    }
}
