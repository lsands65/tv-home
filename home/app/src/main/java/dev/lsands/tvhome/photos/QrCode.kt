package dev.lsands.tvhome.photos

/**
 * A QR code of one size, which holds up to [LONGEST] bytes: version 3, error correction level L, always with the
 * first of the eight masks. That is enough for the address of [PhotoPage].
 */
class QrCode(text: String) {
    private val dark = Array(SIZE) { BooleanArray(SIZE) }

    /** The squares whose place is fixed, so that the text goes around them. */
    private val fixed = Array(SIZE) { BooleanArray(SIZE) }

    init {
        drawFixed()
        drawWords(words(text.toByteArray()))
    }

    fun isDark(x: Int, y: Int) = dark[y][x]

    private fun set(x: Int, y: Int, on: Boolean) {
        dark[y][x] = on
        fixed[y][x] = true
    }

    private fun drawFixed() {
        for (i in 0 until SIZE) {
            set(6, i, i % 2 == 0)
            set(i, 6, i % 2 == 0)
        }
        // The three large corner squares, each with a light edge.
        for ((cx, cy) in listOf(3 to 3, SIZE - 4 to 3, 3 to SIZE - 4)) {
            square(cx, cy, 4) { it != 2 && it != 4 }
        }
        square(SIZE - 7, SIZE - 7, 2) { it != 1 }

        // Which level and mask this is, twice.
        var rest = FORMAT
        repeat(10) { rest = (rest shl 1) xor ((rest ushr 9) * 0x537) }
        val format = (FORMAT shl 10 or rest) xor 0x5412
        for (i in 0 until 15) {
            val on = format ushr i and 1 == 1
            when {
                i < 6 -> set(8, i, on)
                i < 8 -> set(8, i + 1, on)
                i == 8 -> set(7, 8, on)
                else -> set(14 - i, 8, on)
            }
            if (i < 8) set(SIZE - 1 - i, 8, on) else set(8, SIZE - 15 + i, on)
        }
        set(8, SIZE - 8, true)
    }

    private fun square(cx: Int, cy: Int, reach: Int, isDark: (Int) -> Boolean) {
        for (y in cy - reach..cy + reach) for (x in cx - reach..cx + reach) {
            if (x in 0 until SIZE && y in 0 until SIZE) set(x, y, isDark(maxOf(Math.abs(x - cx), Math.abs(y - cy))))
        }
    }

    /** The text with its length in front, filled up to [DATA] bytes, then the bytes that repair errors. */
    private fun words(text: ByteArray): IntArray {
        require(text.size <= LONGEST) { "too long for this QR code" }
        val data = IntArray(DATA)
        // Four bits say that bytes follow, so everything after them sits half a byte further on.
        val bytes = intArrayOf(text.size) + text.map { it.toInt() and 0xFF }
        data[0] = 0x4 shl 4
        bytes.forEachIndexed { i, byte ->
            data[i] = data[i] or (byte ushr 4)
            data[i + 1] = byte and 0xF shl 4
        }
        for (i in bytes.size + 1 until DATA) data[i] = if ((i - bytes.size) % 2 == 1) 0xEC else 0x11
        return data + repair(data)
    }

    /** Reed-Solomon: the remainder of [data] divided by a polynomial with the powers of two as its roots. */
    private fun repair(data: IntArray): IntArray {
        val divisor = IntArray(REPAIR).also { it[REPAIR - 1] = 1 }
        var root = 1
        repeat(REPAIR) {
            for (i in 0 until REPAIR) divisor[i] = times(divisor[i], root) xor if (i + 1 < REPAIR) divisor[i + 1] else 0
            root = times(root, 2)
        }
        val rest = IntArray(REPAIR)
        for (byte in data) {
            val factor = byte xor rest[0]
            for (i in 0 until REPAIR) rest[i] = (if (i + 1 < REPAIR) rest[i + 1] else 0) xor times(divisor[i], factor)
        }
        return rest
    }

    private fun times(a: Int, b: Int): Int {
        var product = 0
        for (bit in 7 downTo 0) product = (product shl 1) xor ((product ushr 7) * 0x11D) xor ((b ushr bit and 1) * a)
        return product
    }

    /** Two columns at a time from the right, up and down in turn. */
    private fun drawWords(words: IntArray) {
        var bit = 0
        var upwards = true
        for (right in listOf(28, 26, 24, 22, 20, 18, 16, 14, 12, 10, 8, 5, 3, 1)) {
            for (step in 0 until SIZE) for (x in intArrayOf(right, right - 1)) {
                val y = if (upwards) SIZE - 1 - step else step
                if (fixed[y][x]) continue
                val on = bit < words.size * 8 && words[bit / 8] ushr (7 - bit % 8) and 1 == 1
                dark[y][x] = on != ((x + y) % 2 == 0)
                bit++
            }
            upwards = !upwards
        }
    }

    companion object {
        const val SIZE = 29
        const val LONGEST = 53
        private const val DATA = 55
        private const val REPAIR = 15

        /** Level L is 01, and the first mask is 000. */
        private const val FORMAT = 0x8
    }
}
