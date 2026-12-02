package com.gugaart.tvbox.pan

/**
 * 阿里云盘「设备会话」签名（网页版 / 安卓版客户端的做法；OpenList 的 aliyundrive 驱动同一算法）：
 * - 设备 id = SHA-256(user_id) 的十六进制；私钥就是这 32 字节（secp256k1）；
 * - 签名 = ECDSA-secp256k1( SHA-256("5dde4e1bdf9e4966b387ba58f4b3fdc3:<设备 id>:<user_id>:0") )，r ‖ s ‖ v 共 65 字节的十六进制（低 s，v = 恢复 id 0/1）；
 * - 公钥（`create_session` 要）= X ‖ Y 各 32 字节的十六进制。
 * 请求头 `X-Device-Id` / `X-Signature` 带上；服务端报 `DeviceSessionSignatureInvalid` 时先 `create_session` 再重试。
 */
internal class AliDeviceKey(val deviceId: String, val publicKeyHex: String, val signatureHex: String) {
    override fun toString(): String = "AliDeviceKey(<redacted>)"
}

/** null = 这个平台没有实现（iOS 暂不支持：阿里「我的网盘」的取流会因签名失败而报错，分享的流不受影响）。 */
internal expect fun aliDeviceKey(userId: String): AliDeviceKey?

internal const val ALI_SIGN_APP_ID = "5dde4e1bdf9e4966b387ba58f4b3fdc3"
