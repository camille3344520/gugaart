package com.gugugaga.app.update

import java.math.BigInteger
import java.security.MessageDigest










internal actual fun ed25519Verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean = try {
    verify(publicKey, message, signature)
} catch (_: StackOverflowError) {

    false
}

private fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
    if (publicKey.size != 32 || signature.size != 64) return false
    val a = decodePoint(publicKey) ?: return false
    val rBytes = signature.copyOfRange(0, 32)
    val r = decodePoint(rBytes) ?: return false
    val s = littleEndian(signature, 32, 32)
    if (s >= L) return false

    val k = littleEndian(sha512(rBytes + publicKey + message), 0, 64).mod(L)

    val left = encode(multiply(BASE, s))
    val right = encode(add(r, multiply(a, k)))
    return left.contentEquals(right)
}



private val P: BigInteger = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
private val L: BigInteger = BigInteger.ONE.shiftLeft(252)
    .add(BigInteger("27742317777372353535851937790883648493"))
private val D: BigInteger = BigInteger.valueOf(-121665).multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P)
private val D2: BigInteger = D.shiftLeft(1).mod(P)
private val SQRT_M1: BigInteger = BigInteger.valueOf(2).modPow(P.subtract(BigInteger.ONE).shiftRight(2), P)


private val BASE: Point by lazy { decodePoint(ByteArray(32) { if (it == 0) 0x58.toByte() else 0x66.toByte() })!! }

private class Point(val x: BigInteger, val y: BigInteger, val z: BigInteger, val t: BigInteger)

private fun add(p: Point, q: Point): Point {

    val a = p.y.subtract(p.x).multiply(q.y.subtract(q.x)).mod(P)
    val b = p.y.add(p.x).multiply(q.y.add(q.x)).mod(P)
    val c = p.t.multiply(D2).multiply(q.t).mod(P)
    val d = p.z.multiply(q.z).shiftLeft(1).mod(P)
    val e = b.subtract(a)
    val f = d.subtract(c)
    val g = d.add(c)
    val h = b.add(a)
    return Point(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P))
}


private fun multiply(p: Point, k: BigInteger): Point {
    var r = Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)
    var acc = p
    var n = k
    while (n.signum() > 0) {
        if (n.testBit(0)) r = add(r, acc)
        acc = add(acc, acc)
        n = n.shiftRight(1)
    }
    return r
}


private fun decodePoint(bytes: ByteArray): Point? {
    if (bytes.size != 32) return null
    val copy = bytes.copyOf()
    val sign = (copy[31].toInt() ushr 7) and 1
    copy[31] = (copy[31].toInt() and 0x7f).toByte()
    val y = littleEndian(copy, 0, 32)
    if (y >= P) return null
    val y2 = y.multiply(y).mod(P)
    val u = y2.subtract(BigInteger.ONE).mod(P)
    val v = D.multiply(y2).add(BigInteger.ONE).mod(P)

    var x = u.multiply(v.modPow(BigInteger.valueOf(3), P)).multiply(
        u.multiply(v.modPow(BigInteger.valueOf(7), P)).mod(P).modPow(P.subtract(BigInteger.valueOf(5)).shiftRight(3), P),
    ).mod(P)
    val vx2 = v.multiply(x).multiply(x).mod(P)
    if (vx2 != u) {
        if (vx2 == u.negate().mod(P)) x = x.multiply(SQRT_M1).mod(P)
        else return null
    }
    if (x.signum() == 0 && sign == 1) return null
    if (x.testBit(0) != (sign == 1)) x = P.subtract(x)
    return Point(x, y, BigInteger.ONE, x.multiply(y).mod(P))
}


private fun encode(p: Point): ByteArray {
    val zInv = p.z.modInverse(P)
    val x = p.x.multiply(zInv).mod(P)
    val y = p.y.multiply(zInv).mod(P)
    val out = ByteArray(32)
    var v = y
    for (i in 0 until 32) {
        out[i] = v.and(BigInteger.valueOf(0xff)).toInt().toByte()
        v = v.shiftRight(8)
    }
    if (x.testBit(0)) out[31] = (out[31].toInt() or 0x80).toByte()
    return out
}

private fun littleEndian(bytes: ByteArray, offset: Int, length: Int): BigInteger {
    val le = ByteArray(length)
    for (i in 0 until length) le[i] = bytes[offset + length - 1 - i]
    return BigInteger(1, le)
}

private fun sha512(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-512").digest(bytes)