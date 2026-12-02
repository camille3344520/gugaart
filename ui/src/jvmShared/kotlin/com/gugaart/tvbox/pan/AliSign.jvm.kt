package com.gugaart.tvbox.pan

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom

internal actual fun aliDeviceKey(userId: String): AliDeviceKey? =
    try {
        if (userId.isEmpty()) null else Secp256k1.deviceKey(userId)
    } catch (_: Exception) {
        null
    }

/**
 * 最小的 secp256k1（JDK 17 起自带的 EC 不再有这条曲线；不为它加依赖）：仿射坐标的点加 / 倍点、双倍加的标量乘、
 * 带恢复 id 的 ECDSA 签名（低 s）。只给阿里的设备签名用，一个账号一个进程算一次。
 */
internal object Secp256k1 {
    val P = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16)
    val N = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16)
    val G = Point(
        BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16),
        BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16),
    )
    private val HALF_N: BigInteger = N.shiftRight(1)
    private val THREE: BigInteger = BigInteger.valueOf(3)
    private val random = SecureRandom()

    data class Point(val x: BigInteger, val y: BigInteger)

    fun add(a: Point?, b: Point?): Point? {
        if (a == null) return b
        if (b == null) return a
        if (a.x == b.x) return if ((a.y + b.y).mod(P).signum() == 0) null else double(a)
        val l = (b.y - a.y).multiply((b.x - a.x).modInverse(P)).mod(P)
        val x = (l * l - a.x - b.x).mod(P)
        return Point(x, (l * (a.x - x) - a.y).mod(P))
    }

    fun double(a: Point?): Point? {
        if (a == null || a.y.signum() == 0) return null
        val l = (THREE * a.x * a.x).multiply((a.y.shiftLeft(1)).modInverse(P)).mod(P)
        val x = (l * l - a.x.shiftLeft(1)).mod(P)
        return Point(x, (l * (a.x - x) - a.y).mod(P))
    }

    fun multiply(k: BigInteger, p: Point): Point? {
        var result: Point? = null
        var addend: Point? = p
        val n = k.mod(N)
        for (i in 0 until n.bitLength()) {
            if (n.testBit(i)) result = add(result, addend)
            addend = double(addend)
        }
        return result
    }

    /** 签 32 字节的摘要，返回 r ‖ s ‖ v（65 字节）。[nonce] 只给测试用（固定 k）。 */
    fun sign(privateKey: BigInteger, digest: ByteArray, nonce: BigInteger? = null): ByteArray {
        val d = privateKey.mod(N)
        require(d.signum() != 0) { "zero private key" }
        val z = BigInteger(1, digest)
        while (true) {
            val k = nonce ?: BigInteger(256, random)
            if (k.signum() == 0 || k >= N) {
                require(nonce == null) { "bad nonce" }
                continue
            }
            val r1 = multiply(k, G) ?: continue
            val r = r1.x.mod(N)
            if (r.signum() == 0) continue
            var s = k.modInverse(N).multiply(z + r * d).mod(N)
            if (s.signum() == 0) continue
            var v = (if (r1.y.testBit(0)) 1 else 0) or (if (r1.x >= N) 2 else 0)
            if (s > HALF_N) {
                s = N - s
                v = v xor 1
            }
            return fixed32(r) + fixed32(s) + byteArrayOf(v.toByte())
        }
    }

    fun publicKey(privateKey: BigInteger): Point = multiply(privateKey, G)!!

    fun deviceKey(userId: String): AliDeviceKey {
        val deviceId = hex(sha256(userId.encodeToByteArray()))
        val d = BigInteger(deviceId, 16)
        val pub = publicKey(d)
        val digest = sha256("$ALI_SIGN_APP_ID:$deviceId:$userId:0".encodeToByteArray())
        return AliDeviceKey(deviceId, hex(fixed32(pub.x) + fixed32(pub.y)), hex(sign(d, digest)))
    }

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    fun fixed32(v: BigInteger): ByteArray {
        val raw = v.toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32 - raw.size) + raw
        }
    }

    fun hex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xff
            sb.append(HEX[v shr 4]).append(HEX[v and 0xf])
        }
        return sb.toString()
    }

    private const val HEX = "0123456789abcdef"
}
