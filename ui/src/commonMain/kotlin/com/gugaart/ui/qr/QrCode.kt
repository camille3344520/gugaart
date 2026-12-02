/*
 * Pure Kotlin QR Code encoder (UTF-8 Byte mode, versions 1–40, ECC L/M/Q/H, automatic mask selection).
 *
 * Ported from Project Nayuki's QR Code generator library (Java):
 * https://github.com/nayuki/QR-Code-generator
 * https://www.nayuki.io/page/qr-code-generator-library
 *
 * Copyright (c) Project Nayuki. (MIT License)
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of
 * this software and associated documentation files (the "Software"), to deal in
 * the Software without restriction, including without limitation the rights to
 * use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of
 * the Software, and to permit persons to whom the Software is furnished to do so,
 * subject to the following conditions:
 * - The above copyright notice and this permission notice shall be included in
 *   all copies or substantial portions of the Software.
 * - The Software is provided "as is", without warranty of any kind, express or
 *   implied, including but not limited to the warranties of merchantability,
 *   fitness for a particular purpose and noninfringement. In no event shall the
 *   authors or copyright holders be liable for any claim, damages or other
 *   liability, whether in an action of contract, tort or otherwise, arising from,
 *   out of or in connection with the software or the use or other dealings in the
 *   software.
 */

package com.gugaart.ui.qr

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class QrEcc { L, M, Q, H }

class QrMatrix(val size: Int, private val modules: BooleanArray) {
    init {
        require(size > 0) { "QR matrix size must be positive: $size" }
        require(modules.size == size * size) {
            "Expected ${size * size} modules for size $size, got ${modules.size}"
        }
    }

    /** Returns `true` for a dark module, `false` for a light module. */
    operator fun get(x: Int, y: Int): Boolean {
        if (x !in 0 until size || y !in 0 until size) {
            throw IndexOutOfBoundsException("Module ($x, $y) out of bounds for size $size")
        }
        return modules[y * size + x]
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is QrMatrix && size == other.size && modules.contentEquals(other.modules))

    override fun hashCode(): Int = 31 * size + modules.contentHashCode()
}

object QrCode {
    private const val MIN_VERSION = 1
    private const val MAX_VERSION = 40
    private const val BYTE_MODE_INDICATOR = 0x4

    private const val PENALTY_N1 = 3
    private const val PENALTY_N2 = 3
    private const val PENALTY_N3 = 40
    private const val PENALTY_N4 = 10

    fun encode(text: String, ecc: QrEcc = QrEcc.M): QrMatrix {
        val bytes = text.encodeToByteArray()

        var version = -1
        for (v in MIN_VERSION..MAX_VERSION) {
            val ccBits = charCountBits(v)
            val dataCapacityBits = getNumDataCodewords(v, ecc) * 8
            val maxBytesInField = 1 shl ccBits
            if (bytes.size < maxBytesInField) {
                val dataUsedBits = 4L + ccBits + bytes.size.toLong() * 8L
                if (dataUsedBits <= dataCapacityBits.toLong()) {
                    version = v
                    break
                }
            }
        }
        if (version == -1) {
            throw IllegalArgumentException("Data too long for QR code (${bytes.size} UTF-8 bytes, ecc=$ecc)")
        }

        val dataCapacityCodewords = getNumDataCodewords(version, ecc)
        val dataCapacityBits = dataCapacityCodewords * 8
        val bb = BitBuffer(dataCapacityBits)
        bb.appendBits(BYTE_MODE_INDICATOR, 4)
        bb.appendBits(bytes.size, charCountBits(version))
        for (b in bytes) {
            bb.appendBits(b.toInt() and 0xFF, 8)
        }

        // Terminator and padding codewords
        bb.appendBits(0, min(4, dataCapacityBits - bb.bitLength))
        val rem = bb.bitLength % 8
        if (rem != 0) {
            bb.appendBits(0, 8 - rem)
        }
        var padByte = 0xEC
        while (bb.bitLength < dataCapacityBits) {
            bb.appendBits(padByte, 8)
            padByte = padByte xor (0xEC xor 0x11)
        }

        val dataCodewords = bb.toByteArray()
        val allCodewords = addEccAndInterleave(dataCodewords, version, ecc)

        val size = version * 4 + 17
        val modules = BooleanArray(size * size)
        val isFunction = BooleanArray(size * size)

        drawFunctionPatterns(version, size, ecc, modules, isFunction)
        drawCodewords(size, allCodewords, modules, isFunction)

        var minPenalty = Int.MAX_VALUE
        var bestMask = 0
        for (mask in 0 until 8) {
            applyMask(size, mask, modules, isFunction)
            drawFormatBits(size, ecc, mask, modules, isFunction)
            val penalty = getPenaltyScore(size, modules)
            if (penalty < minPenalty) {
                minPenalty = penalty
                bestMask = mask
            }
            applyMask(size, mask, modules, isFunction) // Undo mask via XOR
        }

        applyMask(size, bestMask, modules, isFunction)
        drawFormatBits(size, ecc, bestMask, modules, isFunction)
        return QrMatrix(size, modules)
    }

    private fun charCountBits(version: Int): Int = if (version <= 9) 8 else 16

    private fun formatBitsOf(ecc: QrEcc): Int = when (ecc) {
        QrEcc.L -> 1
        QrEcc.M -> 0
        QrEcc.Q -> 3
        QrEcc.H -> 2
    }

    private fun getNumRawDataModules(ver: Int): Int {
        var result = (16 * ver + 128) * ver + 64
        if (ver >= 2) {
            val numAlign = ver / 7 + 2
            result -= (25 * numAlign - 10) * numAlign - 55
            if (ver >= 7) {
                result -= 36
            }
        }
        return result
    }

    private fun getNumDataCodewords(ver: Int, ecc: QrEcc): Int =
        getNumRawDataModules(ver) / 8 -
            ECC_CODEWORDS_PER_BLOCK[ecc.ordinal][ver] * NUM_ERROR_CORRECTION_BLOCKS[ecc.ordinal][ver]

    private fun addEccAndInterleave(data: ByteArray, version: Int, ecc: QrEcc): ByteArray {
        val numBlocks = NUM_ERROR_CORRECTION_BLOCKS[ecc.ordinal][version]
        val blockEccLen = ECC_CODEWORDS_PER_BLOCK[ecc.ordinal][version]
        val rawCodewords = getNumRawDataModules(version) / 8
        val numShortBlocks = numBlocks - rawCodewords % numBlocks
        val shortBlockLen = rawCodewords / numBlocks
        val shortDataLen = shortBlockLen - blockEccLen

        val rsDiv = reedSolomonComputeDivisor(blockEccLen)
        val dataBlocks = Array(numBlocks) { ByteArray(0) }
        val eccBlocks = Array(numBlocks) { ByteArray(0) }
        var k = 0
        for (i in 0 until numBlocks) {
            val datLen = shortDataLen + if (i < numShortBlocks) 0 else 1
            val dat = data.copyOfRange(k, k + datLen)
            k += datLen
            dataBlocks[i] = dat
            eccBlocks[i] = reedSolomonComputeRemainder(dat, rsDiv)
        }

        val result = ByteArray(rawCodewords)
        var out = 0
        for (col in 0 until shortDataLen) {
            for (b in 0 until numBlocks) {
                result[out++] = dataBlocks[b][col]
            }
        }
        if (numShortBlocks < numBlocks) {
            for (b in numShortBlocks until numBlocks) {
                result[out++] = dataBlocks[b][shortDataLen]
            }
        }
        for (col in 0 until blockEccLen) {
            for (b in 0 until numBlocks) {
                result[out++] = eccBlocks[b][col]
            }
        }
        return result
    }

    private fun reedSolomonComputeDivisor(degree: Int): ByteArray {
        val result = ByteArray(degree)
        result[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in 0 until degree) {
                var coeff = reedSolomonMultiply(result[j].toInt() and 0xFF, root)
                if (j + 1 < degree) {
                    coeff = coeff xor (result[j + 1].toInt() and 0xFF)
                }
                result[j] = coeff.toByte()
            }
            root = reedSolomonMultiply(root, 0x02)
        }
        return result
    }

    private fun reedSolomonComputeRemainder(data: ByteArray, divisor: ByteArray): ByteArray {
        val result = ByteArray(divisor.size)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor (result[0].toInt() and 0xFF)
            for (i in 0 until result.size - 1) {
                val next = result[i + 1].toInt() and 0xFF
                result[i] = (next xor reedSolomonMultiply(divisor[i].toInt() and 0xFF, factor)).toByte()
            }
            result[result.size - 1] =
                reedSolomonMultiply(divisor[result.size - 1].toInt() and 0xFF, factor).toByte()
        }
        return result
    }

    private fun reedSolomonMultiply(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z
    }

    private fun drawFunctionPatterns(
        version: Int,
        size: Int,
        ecc: QrEcc,
        modules: BooleanArray,
        isFunction: BooleanArray,
    ) {
        // Timing patterns
        for (i in 0 until size) {
            setFunctionModule(size, 6, i, i % 2 == 0, modules, isFunction)
            setFunctionModule(size, i, 6, i % 2 == 0, modules, isFunction)
        }

        // Three finder patterns (including 1-module separators)
        drawFinderPattern(size, 3, 3, modules, isFunction)
        drawFinderPattern(size, size - 4, 3, modules, isFunction)
        drawFinderPattern(size, 3, size - 4, modules, isFunction)

        // Alignment patterns
        val alignPatPos = getAlignmentPatternPositions(version, size)
        val numAlign = alignPatPos.size
        for (i in 0 until numAlign) {
            for (j in 0 until numAlign) {
                val isFinderCorner =
                    (i == 0 && j == 0) ||
                        (i == 0 && j == numAlign - 1) ||
                        (i == numAlign - 1 && j == 0)
                if (!isFinderCorner) {
                    drawAlignmentPattern(size, alignPatPos[i], alignPatPos[j], modules, isFunction)
                }
            }
        }

        // Configuration data (dummy format bits before masking; actual version bits)
        drawFormatBits(size, ecc, 0, modules, isFunction)
        drawVersion(version, size, modules, isFunction)
    }

    private fun drawFinderPattern(
        size: Int,
        x: Int,
        y: Int,
        modules: BooleanArray,
        isFunction: BooleanArray,
    ) {
        for (dy in -4..4) {
            for (dx in -4..4) {
                val dist = max(abs(dx), abs(dy))
                val xx = x + dx
                val yy = y + dy
                if (xx in 0 until size && yy in 0 until size) {
                    setFunctionModule(size, xx, yy, dist != 2 && dist != 4, modules, isFunction)
                }
            }
        }
    }

    private fun drawAlignmentPattern(
        size: Int,
        x: Int,
        y: Int,
        modules: BooleanArray,
        isFunction: BooleanArray,
    ) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                setFunctionModule(size, x + dx, y + dy, max(abs(dx), abs(dy)) != 1, modules, isFunction)
            }
        }
    }

    private fun getAlignmentPatternPositions(version: Int, size: Int): IntArray {
        if (version == 1) return IntArray(0)
        val numAlign = version / 7 + 2
        val step = if (version == 32) {
            26
        } else {
            (version * 4 + numAlign * 2 + 1) / (numAlign * 2 - 2) * 2
        }
        val result = IntArray(numAlign)
        result[0] = 6
        var pos = size - 7
        for (i in numAlign - 1 downTo 1) {
            result[i] = pos
            pos -= step
        }
        return result
    }

    private fun drawFormatBits(
        size: Int,
        ecc: QrEcc,
        mask: Int,
        modules: BooleanArray,
        isFunction: BooleanArray,
    ) {
        val data = (formatBitsOf(ecc) shl 3) or mask
        var rem = data
        for (i in 0 until 10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0..5) {
            setFunctionModule(size, 8, i, getBit(bits, i), modules, isFunction)
        }
        setFunctionModule(size, 8, 7, getBit(bits, 6), modules, isFunction)
        setFunctionModule(size, 8, 8, getBit(bits, 7), modules, isFunction)
        setFunctionModule(size, 7, 8, getBit(bits, 8), modules, isFunction)
        for (i in 9..14) {
            setFunctionModule(size, 14 - i, 8, getBit(bits, i), modules, isFunction)
        }

        for (i in 0..7) {
            setFunctionModule(size, size - 1 - i, 8, getBit(bits, i), modules, isFunction)
        }
        for (i in 8..14) {
            setFunctionModule(size, 8, size - 15 + i, getBit(bits, i), modules, isFunction)
        }
        setFunctionModule(size, 8, size - 8, true, modules, isFunction)
    }

    private fun drawVersion(
        version: Int,
        size: Int,
        modules: BooleanArray,
        isFunction: BooleanArray,
    ) {
        if (version < 7) return
        var rem = version
        for (i in 0 until 12) {
            rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
        }
        val bits = (version shl 12) or rem

        for (i in 0 until 18) {
            val bit = getBit(bits, i)
            val a = size - 11 + i % 3
            val b = i / 3
            setFunctionModule(size, a, b, bit, modules, isFunction)
            setFunctionModule(size, b, a, bit, modules, isFunction)
        }
    }

    private fun drawCodewords(
        size: Int,
        data: ByteArray,
        modules: BooleanArray,
        isFunction: BooleanArray,
    ) {
        var i = 0
        val totalBits = data.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                for (j in 0 until 2) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    val idx = y * size + x
                    if (!isFunction[idx] && i < totalBits) {
                        modules[idx] = getBit(data[i ushr 3].toInt() and 0xFF, 7 - (i and 7))
                        i++
                    }
                }
            }
            right -= 2
        }
    }

    private fun applyMask(
        size: Int,
        mask: Int,
        modules: BooleanArray,
        isFunction: BooleanArray,
    ) {
        for (y in 0 until size) {
            val rowOffset = y * size
            for (x in 0 until size) {
                val idx = rowOffset + x
                if (!isFunction[idx]) {
                    val invert = when (mask) {
                        0 -> (x + y) % 2 == 0
                        1 -> y % 2 == 0
                        2 -> x % 3 == 0
                        3 -> (x + y) % 3 == 0
                        4 -> (x / 3 + y / 2) % 2 == 0
                        5 -> x * y % 2 + x * y % 3 == 0
                        6 -> (x * y % 2 + x * y % 3) % 2 == 0
                        7 -> ((x + y) % 2 + x * y % 3) % 2 == 0
                        else -> throw IllegalArgumentException("Invalid mask: $mask")
                    }
                    if (invert) {
                        modules[idx] = !modules[idx]
                    }
                }
            }
        }
    }

    private fun getPenaltyScore(size: Int, modules: BooleanArray): Int {
        var result = 0
        val runHistory = IntArray(7)

        // Adjacent modules in row having same color, and finder-like patterns
        for (y in 0 until size) {
            var runColor = false
            var runX = 0
            runHistory.fill(0)
            val rowOffset = y * size
            for (x in 0 until size) {
                val m = modules[rowOffset + x]
                if (m == runColor) {
                    runX++
                    if (runX == 5) {
                        result += PENALTY_N1
                    } else if (runX > 5) {
                        result++
                    }
                } else {
                    finderPenaltyAddHistory(size, runX, runHistory)
                    if (!runColor) {
                        result += finderPenaltyCountPatterns(runHistory) * PENALTY_N3
                    }
                    runColor = m
                    runX = 1
                }
            }
            result += finderPenaltyTerminateAndCount(size, runColor, runX, runHistory) * PENALTY_N3
        }

        // Adjacent modules in column having same color, and finder-like patterns
        for (x in 0 until size) {
            var runColor = false
            var runY = 0
            runHistory.fill(0)
            for (y in 0 until size) {
                val m = modules[y * size + x]
                if (m == runColor) {
                    runY++
                    if (runY == 5) {
                        result += PENALTY_N1
                    } else if (runY > 5) {
                        result++
                    }
                } else {
                    finderPenaltyAddHistory(size, runY, runHistory)
                    if (!runColor) {
                        result += finderPenaltyCountPatterns(runHistory) * PENALTY_N3
                    }
                    runColor = m
                    runY = 1
                }
            }
            result += finderPenaltyTerminateAndCount(size, runColor, runY, runHistory) * PENALTY_N3
        }

        // 2*2 blocks of modules having same color
        for (y in 0 until size - 1) {
            val r0 = y * size
            val r1 = (y + 1) * size
            for (x in 0 until size - 1) {
                val color = modules[r0 + x]
                if (color == modules[r0 + x + 1] &&
                    color == modules[r1 + x] &&
                    color == modules[r1 + x + 1]
                ) {
                    result += PENALTY_N2
                }
            }
        }

        // Balance of dark and light modules
        var dark = 0
        for (m in modules) {
            if (m) dark++
        }
        val total = size * size
        val k = (abs(dark * 20 - total * 10) + total - 1) / total - 1
        result += max(0, k) * PENALTY_N4
        return result
    }

    private fun finderPenaltyCountPatterns(runHistory: IntArray): Int {
        val n = runHistory[1]
        val core = n > 0 &&
            runHistory[2] == n &&
            runHistory[3] == n * 3 &&
            runHistory[4] == n &&
            runHistory[5] == n
        val left = if (core && runHistory[0] >= n * 4 && runHistory[6] >= n) 1 else 0
        val right = if (core && runHistory[6] >= n * 4 && runHistory[0] >= n) 1 else 0
        return left + right
    }

    private fun finderPenaltyTerminateAndCount(
        size: Int,
        currentRunColor: Boolean,
        currentRunLength: Int,
        runHistory: IntArray,
    ): Int {
        var len = currentRunLength
        if (currentRunColor) {
            finderPenaltyAddHistory(size, len, runHistory)
            len = 0
        }
        len += size
        finderPenaltyAddHistory(size, len, runHistory)
        return finderPenaltyCountPatterns(runHistory)
    }

    private fun finderPenaltyAddHistory(size: Int, currentRunLength: Int, runHistory: IntArray) {
        var len = currentRunLength
        if (runHistory[0] == 0) {
            len += size
        }
        for (i in runHistory.size - 1 downTo 1) {
            runHistory[i] = runHistory[i - 1]
        }
        runHistory[0] = len
    }

    private fun setFunctionModule(
        size: Int,
        x: Int,
        y: Int,
        isDark: Boolean,
        modules: BooleanArray,
        isFunction: BooleanArray,
    ) {
        val idx = y * size + x
        modules[idx] = isDark
        isFunction[idx] = true
    }

    private fun getBit(x: Int, i: Int): Boolean = ((x ushr i) and 1) != 0

    private class BitBuffer(capacityBits: Int) {
        private val bytes = ByteArray(capacityBits / 8)
        var bitLength: Int = 0
            private set

        fun appendBits(value: Int, len: Int) {
            for (i in len - 1 downTo 0) {
                if (((value ushr i) and 1) != 0) {
                    val idx = bitLength ushr 3
                    bytes[idx] = (bytes[idx].toInt() or (1 shl (7 - (bitLength and 7)))).toByte()
                }
                bitLength++
            }
        }

        fun toByteArray(): ByteArray = bytes
    }

    private val ECC_CODEWORDS_PER_BLOCK = arrayOf(
        // L, M, Q, H for versions 1..40 (index 0 unused)
        intArrayOf(-1,  7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
        intArrayOf(-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28),
        intArrayOf(-1, 13, 22, 18, 26, 18, 24, 18, 22, 20, 24, 28, 26, 24, 20, 30, 24, 28, 28, 26, 30, 28, 30, 30, 30, 30, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
        intArrayOf(-1, 17, 28, 22, 16, 22, 28, 26, 26, 24, 28, 24, 28, 22, 24, 24, 30, 28, 28, 26, 28, 30, 24, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
    )

    private val NUM_ERROR_CORRECTION_BLOCKS = arrayOf(
        // L, M, Q, H for versions 1..40 (index 0 unused)
        intArrayOf(-1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4,  4,  4,  4,  4,  6,  6,  6,  6,  7,  8,  8,  9,  9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25),
        intArrayOf(-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5,  5,  8,  9,  9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49),
        intArrayOf(-1, 1, 1, 2, 2, 4, 4, 6, 6, 8, 8,  8, 10, 12, 16, 12, 17, 16, 18, 21, 20, 23, 23, 25, 27, 29, 34, 34, 35, 38, 40, 43, 45, 48, 51, 53, 56, 59, 62, 65, 68),
        intArrayOf(-1, 1, 1, 2, 4, 4, 4, 5, 6, 8, 8, 11, 11, 16, 16, 18, 16, 19, 21, 25, 25, 25, 34, 30, 32, 35, 37, 40, 42, 45, 48, 51, 54, 57, 60, 63, 66, 70, 74, 77, 81),
    )
}
