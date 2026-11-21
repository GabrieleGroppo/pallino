package com.gabriele.pallino.logic.sharing

import kotlin.math.abs

/**
 * A QR code (ISO/IEC 18004, model 2) of a text, made here: the invitations to a shared space are shown as one, and
 * nothing else in the app needs a library for it. Byte mode (UTF-8), error correction M (about 15% of the code can be
 * lost), the smallest version from 1 to 40 that holds the text, and the mask with the lowest penalty unless one is
 * asked for. [size] modules a side, without the quiet zone of four that a reader needs around it.
 */
class QrCode private constructor(val size: Int, private val dark: BooleanArray) {
    /** Whether the module at column [x], row [y] is dark. */
    operator fun get(x: Int, y: Int): Boolean = dark[y * size + x]

    /** The version, 1 to 40: the size is 17 + 4 × version. */
    val version: Int get() = (size - 17) / 4

    companion object {
        /** The longest text in bytes (UTF-8) a code can hold: version 40 at level M. */
        val MAX_BYTES: Int get() = dataCodewords(40) - 3

        /**
         * The code of [text]. [mask] (0–7) forces a mask, for tests; null chooses the best. Throws
         * IllegalArgumentException for a text over [MAX_BYTES].
         */
        fun of(text: String, mask: Int? = null): QrCode {
            require(mask == null || mask in 0..7) { "a mask is 0 to 7" }
            val bytes = text.toByteArray(Charsets.UTF_8)
            val version = (1..40).firstOrNull { bitsFor(bytes.size, it) <= dataCodewords(it) * 8 }
                ?: throw IllegalArgumentException("${bytes.size} bytes don't fit in a QR code")
            val codewords = withCorrection(dataOf(bytes, version), version)
            val grid = Grid(version)
            grid.drawFunctionPatterns()
            grid.drawCodewords(codewords)
            val chosen = mask ?: (0..7).minBy { m ->
                grid.applyMask(m)
                grid.drawFormat(m)
                grid.penalty().also { grid.applyMask(m) }
            }
            grid.applyMask(chosen)
            grid.drawFormat(chosen)
            return QrCode(grid.size, grid.dark)
        }

        // Error correction M: codewords of correction in each block, and blocks, by version (index 0 unused).
        private val ECC_PER_BLOCK = intArrayOf(
            -1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26,
            26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28,
        )
        private val BLOCKS = intArrayOf(
            -1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16,
            17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49,
        )

        /** Modules that carry codewords (data and correction): all but the patterns, format and version. */
        private fun rawModules(version: Int): Int {
            var result = (16 * version + 128) * version + 64
            if (version >= 2) {
                val align = version / 7 + 2
                result -= (25 * align - 10) * align - 55
                if (version >= 7) result -= 36
            }
            return result
        }

        private fun dataCodewords(version: Int) = rawModules(version) / 8 - ECC_PER_BLOCK[version] * BLOCKS[version]

        /** Bits of a text of [length] bytes: mode, count, the bytes. */
        private fun bitsFor(length: Int, version: Int) = 4 + countBits(version) + 8 * length

        private fun countBits(version: Int) = if (version <= 9) 8 else 16

        /** The data codewords: byte mode, the count, the bytes, the terminator, then padding to the capacity. */
        private fun dataOf(bytes: ByteArray, version: Int): IntArray {
            val capacity = dataCodewords(version) * 8
            val bits = Bits()
            bits.add(0b0100, 4)
            bits.add(bytes.size, countBits(version))
            bytes.forEach { bits.add(it.toInt() and 0xFF, 8) }
            bits.add(0, minOf(4, capacity - bits.length))
            bits.add(0, (8 - bits.length % 8) % 8)
            var pad = 0xEC
            while (bits.length < capacity) {
                bits.add(pad, 8)
                pad = pad xor 0xEC xor 0x11
            }
            return IntArray(bits.length / 8) { i -> (0 until 8).fold(0) { acc, b -> (acc shl 1) or bits[i * 8 + b] } }
        }

        /** The codewords as they are placed: the data in blocks, each with its Reed–Solomon correction, interleaved. */
        private fun withCorrection(data: IntArray, version: Int): IntArray {
            val blocks = BLOCKS[version]
            val ecc = ECC_PER_BLOCK[version]
            val raw = rawModules(version) / 8
            val shortBlocks = blocks - raw % blocks
            val shortLength = raw / blocks
            val divisor = divisor(ecc)
            var k = 0
            val all = List(blocks) { i ->
                val length = shortLength - ecc + if (i < shortBlocks) 0 else 1
                val block = data.copyOfRange(k, k + length).also { k += length }
                // a short block gets a placeholder where the long ones have one more byte, left out when interleaving
                (if (i < shortBlocks) block + 0 else block) + remainder(block, divisor)
            }
            val out = ArrayList<Int>(raw)
            for (i in all[0].indices) for ((j, block) in all.withIndex()) {
                if (i != shortLength - ecc || j >= shortBlocks) out += block[i]
            }
            return out.toIntArray()
        }

        /** The generator polynomial of [degree] in GF(256), highest term left out. */
        private fun divisor(degree: Int): IntArray {
            val result = IntArray(degree).also { it[degree - 1] = 1 }
            var root = 1
            repeat(degree) {
                for (j in 0 until degree) {
                    result[j] = multiply(result[j], root)
                    if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
                }
                root = multiply(root, 0x02)
            }
            return result
        }

        private fun remainder(data: IntArray, divisor: IntArray): IntArray {
            val result = IntArray(divisor.size)
            for (b in data) {
                val factor = b xor result[0]
                System.arraycopy(result, 1, result, 0, result.size - 1)
                result[result.size - 1] = 0
                for (i in result.indices) result[i] = result[i] xor multiply(divisor[i], factor)
            }
            return result
        }

        /** Multiplication in GF(2^8) modulo x^8 + x^4 + x^3 + x^2 + 1. */
        private fun multiply(x: Int, y: Int): Int {
            var z = 0
            for (i in 7 downTo 0) {
                z = (z shl 1) xor ((z ushr 7) * 0x11D)
                z = z xor (((y ushr i) and 1) * x)
            }
            return z
        }
    }

    private class Bits {
        private val bits = ArrayList<Int>()
        val length get() = bits.size
        operator fun get(i: Int) = bits[i]
        fun add(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits += (value ushr i) and 1
        }
    }

    /** The modules while the code is made, and which of them are patterns rather than codewords. */
    private class Grid(val version: Int) {
        val size = version * 4 + 17
        val dark = BooleanArray(size * size)
        private val function = BooleanArray(size * size)

        private fun set(x: Int, y: Int, on: Boolean) {
            dark[y * size + x] = on
            function[y * size + x] = true
        }

        fun drawFunctionPatterns() {
            for (i in 0 until size) {
                set(6, i, i % 2 == 0)
                set(i, 6, i % 2 == 0)
            }
            finder(3, 3)
            finder(size - 4, 3)
            finder(3, size - 4)
            val positions = alignmentPositions()
            val last = positions.size - 1
            for (i in positions.indices) for (j in positions.indices) {
                // not over the finders
                if (!(i == 0 && j == 0 || i == 0 && j == last || i == last && j == 0)) alignment(positions[i], positions[j])
            }
            drawFormat(0)
            drawVersion()
        }

        private fun finder(x: Int, y: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val distance = maxOf(abs(dx), abs(dy))
                val xx = x + dx
                val yy = y + dy
                if (xx in 0 until size && yy in 0 until size) set(xx, yy, distance != 2 && distance != 4)
            }
        }

        private fun alignment(x: Int, y: Int) {
            for (dy in -2..2) for (dx in -2..2) set(x + dx, y + dy, maxOf(abs(dx), abs(dy)) != 1)
        }

        private fun alignmentPositions(): IntArray {
            if (version == 1) return IntArray(0)
            val count = version / 7 + 2
            val step = (version * 8 + count * 3 + 5) / (count * 4 - 4) * 2
            val result = IntArray(count)
            result[0] = 6
            var position = size - 7
            for (i in count - 1 downTo 1) {
                result[i] = position
                position -= step
            }
            return result
        }

        /** The level (M) and the mask, with their BCH correction, in both places, and the dark module. */
        fun drawFormat(mask: Int) {
            val data = (0b00 shl 3) or mask
            var rem = data
            repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
            val bits = ((data shl 10) or rem) xor 0x5412
            fun bit(i: Int) = ((bits ushr i) and 1) != 0
            for (i in 0..5) set(8, i, bit(i))
            set(8, 7, bit(6))
            set(8, 8, bit(7))
            set(7, 8, bit(8))
            for (i in 9..14) set(14 - i, 8, bit(i))
            for (i in 0..7) set(size - 1 - i, 8, bit(i))
            for (i in 8..14) set(8, size - 15 + i, bit(i))
            set(8, size - 8, true)
        }

        private fun drawVersion() {
            if (version < 7) return
            var rem = version
            repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
            val bits = (version shl 12) or rem
            for (i in 0 until 18) {
                val on = ((bits ushr i) and 1) != 0
                val a = size - 11 + i % 3
                val b = i / 3
                set(a, b, on)
                set(b, a, on)
            }
        }

        /** The codewords, two columns at a time from the right, up and down in turn, round the patterns. */
        fun drawCodewords(codewords: IntArray) {
            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (vertical in 0 until size) for (j in 0..1) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vertical else vertical
                    if (!function[y * size + x] && i < codewords.size * 8) {
                        dark[y * size + x] = ((codewords[i ushr 3] ushr (7 - (i and 7))) and 1) != 0
                        i++
                    }
                }
                right -= 2
            }
        }

        /** Mask [mask] over the codewords: applied twice, it is taken away. */
        fun applyMask(mask: Int) {
            for (y in 0 until size) for (x in 0 until size) {
                val flip = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                val k = y * size + x
                if (flip && !function[k]) dark[k] = !dark[k]
            }
        }

        /** The standard's penalty: long runs, 2×2 blocks, finder-like patterns, and how far from half dark it is. */
        fun penalty(): Int {
            var result = 0
            fun at(x: Int, y: Int) = dark[y * size + x]
            for (horizontal in listOf(true, false)) for (a in 0 until size) {
                var run = 1
                for (b in 1 until size) {
                    val same = if (horizontal) at(b, a) == at(b - 1, a) else at(a, b) == at(a, b - 1)
                    if (same) run++ else {
                        if (run >= 5) result += run - 2
                        run = 1
                    }
                }
                if (run >= 5) result += run - 2
                // dark-light-dark×3-light-dark with four light before or after
                val line = BooleanArray(size) { b -> if (horizontal) at(b, a) else at(a, b) }
                for (b in 0..size - 7) {
                    if (line[b] && !line[b + 1] && line[b + 2] && line[b + 3] && line[b + 4] && !line[b + 5] && line[b + 6]) {
                        val before = (b - 4 until b).all { it < 0 || !line[it] }
                        val after = (b + 7 until b + 11).all { it >= size || !line[it] }
                        if (before) result += 40
                        if (after) result += 40
                    }
                }
            }
            for (y in 0 until size - 1) for (x in 0 until size - 1) {
                val c = at(x, y)
                if (c == at(x + 1, y) && c == at(x, y + 1) && c == at(x + 1, y + 1)) result += 3
            }
            val total = size * size
            val darkCount = dark.count { it }
            val k = ((abs(darkCount * 20L - total * 10L) + total - 1) / total - 1).toInt()
            return result + k * 10
        }
    }
}
