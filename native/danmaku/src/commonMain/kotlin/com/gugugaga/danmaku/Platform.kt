package com.gugugaga.danmaku


internal expect fun nfkc(s: String): String


internal expect fun currentTimeMillis(): Long


internal expect fun jsToFixed(x: Double, digits: Int): String
