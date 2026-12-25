package com.gugugaga.app.update








internal class Sha256 {
    private val h = intArrayOf(
        0x6a09e667.toInt(), 0xbb67ae85.toInt(), 0x3c6ef372.toInt(), 0xa54ff53a.toInt(),
        0x510e527f.toInt(), 0x9b05688c.toInt(), 0x1f83d9ab.toInt(), 0x5be0cd19.toInt(),
    )
    private val block = ByteArray(64)
    private var blockLen = 0
    private var totalBytes = 0L

    fun update(data: ByteArray, offset: Int = 0, length: Int = data.size) {
        var off = offset
        var left = length
        totalBytes += left.toLong()
        if (blockLen > 0) {
            val take = minOf(64 - blockLen, left)
            data.copyInto(block, blockLen, off, off + take)
            blockLen += take
            off += take
            left -= take
            if (blockLen == 64) {
                compress(block, 0)
                blockLen = 0
            }
        }
        while (left >= 64) {
            compress(data, off)
            off += 64
            left -= 64
        }
        if (left > 0) {
            data.copyInto(block, 0, off, off + left)
            blockLen = left
        }
    }


    fun digest(): ByteArray {
        val bitLength = totalBytes * 8
        block[blockLen++] = 0x80.toByte()
        if (blockLen > 56) {
            while (blockLen < 64) block[blockLen++] = 0
            compress(block, 0)
            blockLen = 0
        }
        while (blockLen < 56) block[blockLen++] = 0
        for (i in 0 until 8) block[56 + i] = (bitLength ushr (56 - 8 * i)).toByte()
        compress(block, 0)
        val out = ByteArray(32)
        for (i in 0 until 8) {
            val v = h[i]
            out[4 * i] = (v ushr 24).toByte()
            out[4 * i + 1] = (v ushr 16).toByte()
            out[4 * i + 2] = (v ushr 8).toByte()
            out[4 * i + 3] = v.toByte()
        }
        return out
    }

    private fun compress(b: ByteArray, at: Int) {
        val w = IntArray(64)
        for (i in 0 until 16) {
            val j = at + 4 * i
            w[i] = ((b[j].toInt() and 0xff) shl 24) or ((b[j + 1].toInt() and 0xff) shl 16) or
                ((b[j + 2].toInt() and 0xff) shl 8) or (b[j + 3].toInt() and 0xff)
        }
        for (i in 16 until 64) {
            val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
            val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
            w[i] = w[i - 16] + s0 + w[i - 7] + s1
        }
        var a = h[0]; var bb = h[1]; var c = h[2]; var d = h[3]
        var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
        for (i in 0 until 64) {
            val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
            val ch = (e and f) xor (e.inv() and g)
            val t1 = hh + s1 + ch + K[i] + w[i]
            val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
            val maj = (a and bb) xor (a and c) xor (bb and c)
            val t2 = s0 + maj
            hh = g; g = f; f = e; e = d + t1
            d = c; c = bb; bb = a; a = t1 + t2
        }
        h[0] += a; h[1] += bb; h[2] += c; h[3] += d
        h[4] += e; h[5] += f; h[6] += g; h[7] += hh
    }

    companion object {
        private val K = intArrayOf(
            0x428a2f98.toInt(), 0x71374491.toInt(), 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(),
            0x3956c25b.toInt(), 0x59f111f1.toInt(), 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
            0xd807aa98.toInt(), 0x12835b01.toInt(), 0x243185be.toInt(), 0x550c7dc3.toInt(),
            0x72be5d74.toInt(), 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
            0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6.toInt(), 0x240ca1cc.toInt(),
            0x2de92c6f.toInt(), 0x4a7484aa.toInt(), 0x5cb0a9dc.toInt(), 0x76f988da.toInt(),
            0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(),
            0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351.toInt(), 0x14292967.toInt(),
            0x27b70a85.toInt(), 0x2e1b2138.toInt(), 0x4d2c6dfc.toInt(), 0x53380d13.toInt(),
            0x650a7354.toInt(), 0x766a0abb.toInt(), 0x81c2c92e.toInt(), 0x92722c85.toInt(),
            0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(),
            0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070.toInt(),
            0x19a4c116.toInt(), 0x1e376c08.toInt(), 0x2748774c.toInt(), 0x34b0bcb5.toInt(),
            0x391c0cb3.toInt(), 0x4ed8aa4a.toInt(), 0x5b9cca4f.toInt(), 0x682e6ff3.toInt(),
            0x748f82ee.toInt(), 0x78a5636f.toInt(), 0x84c87814.toInt(), 0x8cc70208.toInt(),
            0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt(),
        )


        fun hex(bytes: ByteArray): String = Sha256().also { it.update(bytes) }.digest().toHex()
    }
}

private fun Int.rotateRight(n: Int): Int = (this ushr n) or (this shl (32 - n))


internal fun ByteArray.toHex(): String {
    val digits = "0123456789abcdef"
    val sb = StringBuilder(size * 2)
    for (b in this) {
        val v = b.toInt() and 0xff
        sb.append(digits[v ushr 4]).append(digits[v and 0xf])
    }
    return sb.toString()
}


internal fun sha256Hex(bytes: ByteArray): String = Sha256.hex(bytes)


internal class Sha256Digest {
    private val d = Sha256()
    fun update(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size) = d.update(bytes, offset, length)
    fun finishHex(): String = d.digest().toHex()
}