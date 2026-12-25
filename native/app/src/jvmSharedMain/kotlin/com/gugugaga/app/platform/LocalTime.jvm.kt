package com.gugugaga.app.platform

actual fun localUtcOffsetMs(epochMs: Long): Long = java.util.TimeZone.getDefault().getOffset(epochMs).toLong()
