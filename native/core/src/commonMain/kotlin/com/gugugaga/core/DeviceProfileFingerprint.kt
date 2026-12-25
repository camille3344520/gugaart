package com.gugugaga.core

import kotlinx.serialization.json.Json












private val fingerprintJson = Json { encodeDefaults = true }

fun deviceProfileFingerprint(profile: DeviceProfile): String {
    val text = fingerprintJson.encodeToString(DeviceProfile.serializer(), profile)
    return fnv1a64(text).toULong().toString(16)
}


private fun fnv1a64(s: String): Long {
    var hash = -3750763034362895579L
    val prime = 1099511628211L
    for (b in s.encodeToByteArray()) {
        hash = hash xor (b.toLong() and 0xff)
        hash *= prime
    }
    return hash
}
