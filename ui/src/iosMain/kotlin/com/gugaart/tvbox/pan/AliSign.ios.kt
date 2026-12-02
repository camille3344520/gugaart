package com.gugaart.tvbox.pan

/** iOS 暂不支持阿里的设备签名（没有现成的 secp256k1；要时把 JVM 那份换成纯 Kotlin 的大数实现）。 */
internal actual fun aliDeviceKey(userId: String): AliDeviceKey? = null
