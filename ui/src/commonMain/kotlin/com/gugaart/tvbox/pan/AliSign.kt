package com.gugaart.tvbox.pan

/** 阿里云盘「设备会话」签名；和 OpenList 的 aliyundrive 驱动是同一算法。 */






internal class AliDeviceKey(val deviceId: String, val publicKeyHex: String, val signatureHex: String) {
    override fun toString(): String = "AliDeviceKey(<redacted>)"
}


internal expect fun aliDeviceKey(userId: String): AliDeviceKey?

internal const val ALI_SIGN_APP_ID = "5dde4e1bdf9e4966b387ba58f4b3fdc3"
