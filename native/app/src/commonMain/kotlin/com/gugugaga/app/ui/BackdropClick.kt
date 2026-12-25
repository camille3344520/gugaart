package com.gugugaga.app.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics







val BackdropClickKey = SemanticsPropertyKey<Unit>("BackdropClick")

fun Modifier.backdropClick(): Modifier = semantics { this[BackdropClickKey] = Unit }
