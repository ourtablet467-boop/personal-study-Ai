package com.example.security

/**
 * Pure-Kotlin deterministic ISO/IEC 18004 QR Code matrix encoder (Byte mode, ECC Level L, Versions 1..10).
 * Zero external dependencies — produces a scannable binary grid `[y][x]` for pairing QR rendering.
 */
object QrCodeEncoder {

    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val dataCodewords: Int,
        val ecPerBlock: Int,
        val blocks: Int,
        val alignCoords: IntArray
    )

    private val VERSIONS = listOf(
        VersionSpec(1, 26, 19, 7, 1, intArrayOf()),
        VersionSpec(2, 44, 34, 10, 1, intArrayOf(6, 18)),
        VersionSpec(3, 70, 55, 15, 1, intArrayOf(6, 22)),
        VersionSpec(4, 100, 80, 20, 1, intArrayOf(6, 26)),
        VersionSpec(5, 134, 108, 26, 1, intArrayOf(6, 30)),
        VersionSpec(6, 172, 136, 18, 2, intArrayOf(6, 34)),
        VersionSpec(7, 196, 156, 20, 2, intArrayOf(6, 22, 38)),
        VersionSpec(8, 242, 194, 24, 2, intArrayOf(6, 24, 42)),
        VersionSpec(9, 292, 232, 30, 2, intArrayOf(6, 26, 46)),
        VersionSpec(10, 346, 274, 18, 4, intArrayOf(6, 28, 50))
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    fun encodeText(text: String): Array<BooleanArray> {
        val dataBytes = text.toByteArray(Charsets.UTF_8)
        val spec = VERSIONS.firstOrNull { spec ->
            val maxBytes = spec.dataCodewords - if (spec.version <= 9) 2 else 3
            dataBytes.size <= maxBytes
        } ?: VERSIONS.last()

        val truncatedBytes = if (dataBytes.size > spec.dataCodewords - 3) {
            dataBytes.copyOf(spec.dataCodewords - 3)
        } else {
            dataBytes
        }

        val size = 17 + 4 * spec.version
        val bits = ArrayList<Int>(spec.dataCodewords * 8)

        fun appendBits(value: Int, count: Int) {
            for (i in (count - 1) downTo 0) {
                bits.add((value ushr i) and 1)
            }
        }

        // Byte mode indicator = 0100
        appendBits(0b0100, 4)
        appendBits(truncatedBytes.size, if (spec.version <= 9) 8 else 16)
        for (b in truncatedBytes) {
            appendBits(b.toInt() and 0xFF, 8)
        }

        val maxDataBits = spec.dataCodewords * 8
        val terminator = minOf(4, maxDataBits - bits.size)
        repeat(terminator) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)

        var padToggle = true
        while (bits.size < maxDataBits) {
            appendBits(if (padToggle) 0xEC else 0x11, 8)
            padToggle = !padToggle
        }

        val dataCodewords = IntArray(spec.dataCodewords) { idx ->
            var v = 0
            for (b in 0 until 8) {
                v = (v shl 1) or bits[idx * 8 + b]
            }
            v
        }

        // Split into blocks & compute RS ECC
        val blockSize = spec.dataCodewords / spec.blocks
        val dataBlocks = Array(spec.blocks) { blk ->
            val start = blk * blockSize
            dataCodewords.copyOfRange(start, start + blockSize)
        }
        val ecBlocks = Array(spec.blocks) { blk ->
            reedSolomonEc(dataBlocks[blk], spec.ecPerBlock)
        }

        val finalStream = ArrayList<Int>(spec.totalCodewords)
        for (i in 0 until blockSize) {
            for (blk in 0 until spec.blocks) {
                finalStream.add(dataBlocks[blk][i])
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (blk in 0 until spec.blocks) {
                finalStream.add(ecBlocks[blk][i])
            }
        }

        val matrix = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        fun setModule(r: Int, c: Int, dark: Boolean, func: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                matrix[r][c] = dark
                if (func) isFunction[r][c] = true
            }
        }

        fun drawFinder(top: Int, left: Int) {
            for (r in -1..7) {
                for (c in -1..7) {
                    val rr = top + r
                    val cc = left + c
                    if (rr !in 0 until size || cc !in 0 until size) continue
                    val dark = r in 0..6 && c in 0..6 && (
                        r == 0 || r == 6 || c == 0 || c == 6 || (r in 2..4 && c in 2..4)
                        )
                    setModule(rr, cc, dark, true)
                }
            }
        }

        fun drawAlign(centerR: Int, centerC: Int) {
            for (r in -2..2) {
                for (c in -2..2) {
                    val dark = r == -2 || r == 2 || c == -2 || c == 2 || (r == 0 && c == 0)
                    setModule(centerR + r, centerC + c, dark, true)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = i % 2 == 0
            setModule(6, i, dark, true)
            setModule(i, 6, dark, true)
        }

        // Alignment patterns
        val coords = spec.alignCoords
        for (r in coords) {
            for (c in coords) {
                val overlapsFinder =
                    (r <= 8 && c <= 8) || (r <= 8 && c >= size - 9) || (r >= size - 9 && c <= 8)
                if (!overlapsFinder) drawAlign(r, c)
            }
        }

        // Dark module & reserve format info areas
        setModule(size - 8, 8, dark = true, func = true)
        for (i in 0 until 9) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in 0 until 8) {
            isFunction[8][size - 1 - i] = true
            isFunction[size - 1 - i][8] = true
        }
        if (spec.version >= 7) {
            val versionBits = computeVersionInfoBits(spec.version)
            for (i in 0 until 18) {
                val bit = ((versionBits ushr i) and 1) == 1
                val a = size - 11 + (i % 3)
                val b = i / 3
                setModule(a, b, bit, true)
                setModule(b, a, bit, true)
            }
        }

        // Zig-zag place codewords
        var bitIdx = 0
        val totalBits = finalStream.size * 8
        var up = true
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until size) {
                val r = if (up) size - 1 - vert else vert
                for (dx in 0..1) {
                    val c = right - dx
                    if (!isFunction[r][c]) {
                        val bit = if (bitIdx < totalBits) {
                            val cw = finalStream[bitIdx ushr 3]
                            ((cw ushr (7 - (bitIdx and 7))) and 1) == 1
                        } else {
                            false
                        }
                        bitIdx++
                        matrix[r][c] = bit
                    }
                }
            }
            up = !up
            right -= 2
        }

        // Apply Mask 0 ((r + c) % 2 == 0) + Format Info (ECC L = 01, Mask 0 = 000)
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (!isFunction[r][c] && ((r + c) % 2 == 0)) {
                    matrix[r][c] = !matrix[r][c]
                }
            }
        }

        val formatBits = computeFormatInfoBits(mask = 0)
        for (i in 0..5) {
            val b = ((formatBits ushr i) and 1) == 1
            matrix[8][i] = b
            matrix[size - 1 - i][8] = b
        }
        val b6 = ((formatBits ushr 6) and 1) == 1
        val b7 = ((formatBits ushr 7) and 1) == 1
        val b8 = ((formatBits ushr 8) and 1) == 1
        matrix[8][7] = b6
        matrix[8][8] = b7
        matrix[7][8] = b8
        matrix[size - 7][8] = b6
        matrix[8][size - 8] = b7
        matrix[8][size - 7] = b8
        for (i in 9..14) {
            val b = ((formatBits ushr i) and 1) == 1
            matrix[14 - i][8] = b
            matrix[8][size - 15 + i] = b
        }

        return matrix
    }

    private fun reedSolomonEc(data: IntArray, ecCount: Int): IntArray {
        var gen = intArrayOf(1)
        for (i in 0 until ecCount) {
            gen = gfPolyMul(gen, intArrayOf(1, GF_EXP[i]))
        }
        val res = IntArray(ecCount)
        for (d in data) {
            val factor = d xor res[0]
            System.arraycopy(res, 1, res, 0, ecCount - 1)
            res[ecCount - 1] = 0
            if (factor != 0) {
                for (j in 0 until ecCount) {
                    res[j] = res[j] xor gfMul(gen[j + 1], factor)
                }
            }
        }
        return res
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun gfPolyMul(p: IntArray, q: IntArray): IntArray {
        val out = IntArray(p.size + q.size - 1)
        for (i in p.indices) {
            for (j in q.indices) {
                out[i + j] = out[i + j] xor gfMul(p[i], q[j])
            }
        }
        return out
    }

    private fun computeFormatInfoBits(mask: Int): Int {
        // ECC Level L = 01
        val data = (0b01 shl 3) or mask
        var rem = data shl 10
        val poly = 0b10100110111
        for (i in 4 downTo 0) {
            if ((rem and (1 shl (i + 10))) != 0) {
                rem = rem xor (poly shl i)
            }
        }
        return ((data shl 10) or rem) xor 0b101010000010010
    }

    private fun computeVersionInfoBits(version: Int): Int {
        var rem = version shl 12
        val poly = 0b1111100100101
        for (i in 5 downTo 0) {
            if ((rem and (1 shl (i + 12))) != 0) {
                rem = rem xor (poly shl i)
            }
        }
        return (version shl 12) or rem
    }
}
