package dev.pocketrouter

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code matrix for Byte Mode (ECC Level L).
 */
class QrMatrix(
    val size: Int,
    val version: Int,
    val modules: BooleanArray,
) {
    operator fun get(x: Int, y: Int): Boolean = modules[y * size + x]
}

/**
 * Minimal dependency-free QR Code generator (ISO/IEC 18004, Byte mode, ECC-L, Versions 1..14).
 * Covers voucher codes, local Web Panel URLs, and full WireGuard client `.conf` payloads (~458 bytes max).
 */
object QrCodeGenerator {
    private const val ECC_L_FORMAT_BITS = 1 // 01 in ISO/IEC 18004 format information

    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecPerBlock: Int,
        val g1Blocks: Int,
        val g1Data: Int,
        val g2Blocks: Int,
        val g2Data: Int,
    ) {
        val totalDataCodewords: Int get() = g1Blocks * g1Data + g2Blocks * g2Data
        val size: Int get() = 17 + version * 4
    }

    private val VERSION_SPECS = arrayOf(
        VersionSpec(1, 26, 7, 1, 19, 0, 0),
        VersionSpec(2, 44, 10, 1, 34, 0, 0),
        VersionSpec(3, 70, 15, 1, 55, 0, 0),
        VersionSpec(4, 100, 20, 1, 80, 0, 0),
        VersionSpec(5, 134, 26, 1, 108, 0, 0),
        VersionSpec(6, 172, 18, 2, 68, 0, 0),
        VersionSpec(7, 196, 20, 2, 78, 0, 0),
        VersionSpec(8, 242, 24, 2, 97, 0, 0),
        VersionSpec(9, 292, 30, 2, 116, 0, 0),
        VersionSpec(10, 346, 18, 2, 68, 2, 69),
        VersionSpec(11, 404, 20, 4, 81, 0, 0),
        VersionSpec(12, 466, 24, 2, 92, 2, 93),
        VersionSpec(13, 532, 26, 4, 107, 0, 0),
        VersionSpec(14, 581, 30, 3, 115, 1, 116),
    )

    private val ALIGNMENT_COORDS: Array<IntArray> = arrayOf(
        intArrayOf(),
        intArrayOf(6, 18),
        intArrayOf(6, 22),
        intArrayOf(6, 26),
        intArrayOf(6, 30),
        intArrayOf(6, 34),
        intArrayOf(6, 22, 38),
        intArrayOf(6, 24, 42),
        intArrayOf(6, 26, 46),
        intArrayOf(6, 28, 50),
        intArrayOf(6, 30, 54),
        intArrayOf(6, 32, 58),
        intArrayOf(6, 34, 62),
        intArrayOf(6, 26, 46, 66),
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

    fun encode(text: String): QrMatrix? {
        if (text.isEmpty()) return null
        val payload = text.toByteArray(Charsets.UTF_8)
        val spec = VERSION_SPECS.firstOrNull { candidate ->
            val countBits = if (candidate.version <= 9) 8 else 16
            val neededBits = 4 + countBits + payload.size * 8
            neededBits <= candidate.totalDataCodewords * 8
        } ?: return null

        val dataCodewords = encodeDataCodewords(payload, spec)
        val interleaved = addErrorCorrectionAndInterleave(dataCodewords, spec)
        val size = spec.size
        val baseModules = BooleanArray(size * size)
        val isFunction = BooleanArray(size * size)

        drawFunctionPatterns(baseModules, isFunction, spec)
        drawCodewords(baseModules, isFunction, size, interleaved)

        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestModules = baseModules

        for (mask in 0..7) {
            val trial = baseModules.copyOf()
            applyMask(trial, isFunction, size, mask)
            drawFormatBits(trial, size, ECC_L_FORMAT_BITS, mask)
            val penalty = computePenalty(trial, size)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestModules = trial
            }
        }

        // Re-ensure format bits correspond to chosen mask (already written in trial).
        drawFormatBits(bestModules, size, ECC_L_FORMAT_BITS, bestMask)
        return QrMatrix(size = size, version = spec.version, modules = bestModules)
    }

    /** 15-bit BCH-encoded + masked ISO/IEC 18004 format information. */
    internal fun formatInfoBits(eccFormatBits: Int, mask: Int): Int {
        val data = ((eccFormatBits and 0x3) shl 3) or (mask and 0x7)
        var rem = data
        repeat(10) {
            rem = (rem shl 1) xor (((rem ushr 9) and 1) * 0x537)
        }
        return ((data shl 10) or rem) xor 0x5412
    }

    /** 18-bit BCH-encoded ISO/IEC 18004 version information (for versions >= 7). */
    internal fun versionInfoBits(version: Int): Int {
        var rem = version and 0x3F
        repeat(12) {
            rem = (rem shl 1) xor (((rem ushr 11) and 1) * 0x1F25)
        }
        return (version shl 12) or rem
    }

    private fun encodeDataCodewords(payload: ByteArray, spec: VersionSpec): ByteArray {
        val capacityBits = spec.totalDataCodewords * 8
        val bits = BitBuffer(capacityBits)
        // Byte mode indicator (0100)
        bits.append(0b0100, 4)
        // Character count indicator
        bits.append(payload.size, if (spec.version <= 9) 8 else 16)
        // Payload bytes
        for (b in payload) {
            bits.append(b.toInt() and 0xFF, 8)
        }
        // Terminator (up to 4 zero bits)
        val terminator = minOf(4, capacityBits - bits.length)
        bits.append(0, terminator)
        // Align to byte boundary
        val padToByte = (8 - (bits.length % 8)) % 8
        bits.append(0, padToByte)
        // Alternating pad codewords
        var toggle = true
        while (bits.length < capacityBits) {
            bits.append(if (toggle) 0xEC else 0x11, 8)
            toggle = !toggle
        }
        return bits.toByteArray()
    }

    private fun addErrorCorrectionAndInterleave(data: ByteArray, spec: VersionSpec): ByteArray {
        val totalBlocks = spec.g1Blocks + spec.g2Blocks
        val dataBlocks = ArrayList<ByteArray>(totalBlocks)
        val ecBlocks = ArrayList<ByteArray>(totalBlocks)
        val generator = rsGeneratorPoly(spec.ecPerBlock)

        var offset = 0
        repeat(spec.g1Blocks) {
            val block = data.copyOfRange(offset, offset + spec.g1Data)
            offset += spec.g1Data
            dataBlocks.add(block)
            ecBlocks.add(rsComputeRemainder(block, generator))
        }
        repeat(spec.g2Blocks) {
            val block = data.copyOfRange(offset, offset + spec.g2Data)
            offset += spec.g2Data
            dataBlocks.add(block)
            ecBlocks.add(rsComputeRemainder(block, generator))
        }

        val result = ByteArray(spec.totalCodewords)
        var outIdx = 0
        val maxDataLen = maxOf(spec.g1Data, spec.g2Data)
        for (i in 0 until maxDataLen) {
            for (block in dataBlocks) {
                if (i < block.size) result[outIdx++] = block[i]
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ec in ecBlocks) {
                result[outIdx++] = ec[i]
            }
        }
        return result
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = IntArray(degree) { 0 }
        poly[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            val next = IntArray(degree)
            for (j in 0 until degree) {
                next[j] = gfMul(poly[j], root)
                if (j + 1 < degree) {
                    next[j] = next[j] xor poly[j + 1]
                }
            }
            poly = next
            root = gfMul(root, 2)
        }
        return poly
    }

    private fun rsComputeRemainder(data: ByteArray, generator: IntArray): ByteArray {
        val rem = ByteArray(generator.size)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor (rem[0].toInt() and 0xFF)
            System.arraycopy(rem, 1, rem, 0, rem.size - 1)
            rem[rem.size - 1] = 0
            for (i in generator.indices) {
                rem[i] = ((rem[i].toInt() and 0xFF) xor gfMul(generator[i], factor)).toByte()
            }
        }
        return rem
    }

    private fun drawFunctionPatterns(modules: BooleanArray, isFunc: BooleanArray, spec: VersionSpec) {
        val size = spec.size

        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                val idx = y * size + x
                modules[idx] = dark
                isFunc[idx] = true
            }
        }

        // Finder patterns + 1-module white separator
        fun drawFinder(topLeftX: Int, topLeftY: Int) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val x = topLeftX + dx
                    val y = topLeftY + dy
                    if (x !in 0 until size || y !in 0 until size) continue
                    val inBox = dx in 0..6 && dy in 0..6
                    val dark = inBox && (
                        dx == 0 || dx == 6 || dy == 0 || dy == 6 ||
                            (dx in 2..4 && dy in 2..4)
                        )
                    setFunc(x, y, dark)
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(size - 7, 0)
        drawFinder(0, size - 7)

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = (i % 2) == 0
            setFunc(i, 6, dark)
            setFunc(6, i, dark)
        }

        // Alignment patterns
        val coords = ALIGNMENT_COORDS[spec.version - 1]
        for (cy in coords) {
            for (cx in coords) {
                val overlapsTopLeft = cx < 9 && cy < 9
                val overlapsTopRight = cx > size - 10 && cy < 9
                val overlapsBottomLeft = cx < 9 && cy > size - 10
                if (overlapsTopLeft || overlapsTopRight || overlapsBottomLeft) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFunc(cx + dx, cy + dy, dist != 1)
                    }
                }
            }
        }

        // Dark module
        setFunc(8, size - 8, true)

        // Reserve format information cells
        for (i in 0..5) setFunc(8, i, false)
        setFunc(8, 7, false)
        setFunc(8, 8, false)
        setFunc(7, 8, false)
        for (i in 9 until 15) setFunc(14 - i, 8, false)
        for (i in 0..7) setFunc(size - 1 - i, 8, false)
        for (i in 8 until 15) setFunc(8, size - 15 + i, false)

        // Version information (versions >= 7)
        if (spec.version >= 7) {
            val bits = versionInfoBits(spec.version)
            for (i in 0 until 18) {
                val dark = ((bits ushr i) and 1) != 0
                val a = size - 11 + (i % 3)
                val b = i / 3
                setFunc(a, b, dark)
                setFunc(b, a, dark)
            }
        }
    }

    private fun drawFormatBits(modules: BooleanArray, size: Int, eccFormatBits: Int, mask: Int) {
        val bits = formatInfoBits(eccFormatBits, mask)
        fun set(x: Int, y: Int, bitIndex: Int) {
            modules[y * size + x] = ((bits ushr bitIndex) and 1) != 0
        }
        // Copy 1: around top-left finder
        for (i in 0..5) set(8, i, i)
        set(8, 7, 6)
        set(8, 8, 7)
        set(7, 8, 8)
        for (i in 9 until 15) set(14 - i, 8, i)

        // Copy 2: top-right horizontal & bottom-left vertical
        for (i in 0..7) set(size - 1 - i, 8, i)
        for (i in 8 until 15) set(8, size - 15 + i, i)
        // Always dark module
        modules[(size - 8) * size + 8] = true
    }

    private fun drawCodewords(modules: BooleanArray, isFunc: BooleanArray, size: Int, codewords: ByteArray) {
        val totalBits = codewords.size * 8
        var bitIdx = 0
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5 // Skip vertical timing pattern column
            for (vert in 0 until size) {
                for (j in 0..1) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    val idx = y * size + x
                    if (!isFunc[idx] && bitIdx < totalBits) {
                        val byteVal = codewords[bitIdx ushr 3].toInt() and 0xFF
                        val shift = 7 - (bitIdx and 7)
                        modules[idx] = ((byteVal ushr shift) and 1) != 0
                        bitIdx++
                    }
                }
            }
            right -= 2
        }
    }

    private fun applyMask(modules: BooleanArray, isFunc: BooleanArray, size: Int, mask: Int) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                val idx = y * size + x
                if (isFunc[idx]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> ((y / 2) + (x / 3)) % 2 == 0
                    5 -> ((x * y) % 2) + ((x * y) % 3) == 0
                    6 -> (((x * y) % 2) + ((x * y) % 3)) % 2 == 0
                    else -> (((x + y) % 2) + ((x * y) % 3)) % 2 == 0
                }
                if (invert) modules[idx] = !modules[idx]
            }
        }
    }

    private fun computePenalty(modules: BooleanArray, size: Int): Int {
        var penalty = 0

        // Rule 1: runs of 5+ same-color modules in rows and columns
        for (y in 0 until size) {
            var runColor = modules[y * size]
            var runLen = 1
            for (x in 1 until size) {
                val c = modules[y * size + x]
                if (c == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (x in 0 until size) {
            var runColor = modules[x]
            var runLen = 1
            for (y in 1 until size) {
                val c = modules[y * size + x]
                if (c == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }

        // Rule 2: 2x2 blocks of same color
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = modules[y * size + x]
                if (c == modules[y * size + x + 1] &&
                    c == modules[(y + 1) * size + x] &&
                    c == modules[(y + 1) * size + x + 1]
                ) {
                    penalty += 3
                }
            }
        }

        // Rule 3: finder-like patterns 1011101 with 4 light either side
        fun matchesFinderLike(get: (Int) -> Boolean, start: Int): Boolean {
            val pattern = booleanArrayOf(true, false, true, true, true, false, true)
            for (i in 0..6) {
                if (get(start + i) != pattern[i]) return false
            }
            val lightBefore = start >= 4 && (1..4).all { !get(start - it) }
            val lightAfter = start + 10 < size && (7..10).all { !get(start + it) }
            return lightBefore || lightAfter
        }
        for (y in 0 until size) {
            val rowGetter: (Int) -> Boolean = { x -> modules[y * size + x] }
            for (x in 0..size - 7) {
                if (matchesFinderLike(rowGetter, x)) penalty += 40
            }
        }
        for (x in 0 until size) {
            val colGetter: (Int) -> Boolean = { y -> modules[y * size + x] }
            for (y in 0..size - 7) {
                if (matchesFinderLike(colGetter, y)) penalty += 40
            }
        }

        // Rule 4: dark module balance
        var darkCount = 0
        for (m in modules) if (m) darkCount++
        val total = modules.size
        val k = kotlin.math.abs(darkCount * 20 - total * 10) / total
        penalty += k * 10

        return penalty
    }

    private class BitBuffer(capacityBits: Int) {
        private val bytes = ByteArray((capacityBits + 7) / 8)
        var length: Int = 0
            private set

        fun append(value: Int, bitCount: Int) {
            for (i in bitCount - 1 downTo 0) {
                if (((value ushr i) and 1) != 0) {
                    bytes[length ushr 3] = (bytes[length ushr 3].toInt() or (1 shl (7 - (length and 7)))).toByte()
                }
                length++
            }
        }

        fun toByteArray(): ByteArray = bytes
    }
}
