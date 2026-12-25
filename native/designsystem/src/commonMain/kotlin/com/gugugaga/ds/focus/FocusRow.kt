package com.gugugaga.ds.focus

import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester


















class FocusRowChain(count: Int) {
    private val members = List(count) { FocusRequester() }


    val size: Int get() = members.size





    fun modifier(index: Int): Modifier {
        require(index in members.indices) { "FocusRowChain($size) has no member $index" }
        return Modifier
            .focusRequester(members[index])
            .focusProperties {
                left = members.getOrNull(index - 1) ?: FocusRequester.Cancel
                right = members.getOrNull(index + 1) ?: FocusRequester.Cancel
            }
    }
}