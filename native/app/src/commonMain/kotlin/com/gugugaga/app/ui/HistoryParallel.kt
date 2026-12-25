package com.gugugaga.app.ui

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope










internal suspend fun <A, B> bothAtOnce(first: suspend () -> A, second: suspend () -> B): Pair<A, B> = coroutineScope {
    val a = async { first() }
    val b = async { second() }
    a.await() to b.await()
}