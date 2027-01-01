package dev.lsands.tvhome.scene

/** Blurs a small picture. Done once, on the worker, when a painting is loaded: never while something moves. */
object Softener {
    /** Three passes of an average over 2 * [radius] + 1 pixels each way, which is close to a real blur. */
    fun soften(pixels: IntArray, width: Int, height: Int, radius: Int): IntArray {
        var from = pixels.copyOf()
        var to = IntArray(pixels.size)
        repeat(3) {
            // Each pass also turns the picture on its side, so two of them do both directions and turn it back.
            pass(from, to, width, height, radius)
            pass(to, from, height, width, radius)
        }
        return from
    }

    private fun pass(from: IntArray, to: IntArray, width: Int, height: Int, radius: Int) {
        val count = 2 * radius + 1
        for (y in 0 until height) {
            fun at(x: Int) = from[y * width + x.coerceIn(0, width - 1)]
            var r = 0
            var g = 0
            var b = 0
            fun add(color: Int, sign: Int) {
                r += sign * (color shr 16 and 255)
                g += sign * (color shr 8 and 255)
                b += sign * (color and 255)
            }
            for (x in -radius..radius) add(at(x), 1)
            for (x in 0 until width) {
                to[x * height + y] = (255 shl 24) or (r / count shl 16) or (g / count shl 8) or (b / count)
                add(at(x + radius + 1), 1)
                add(at(x - radius), -1)
            }
        }
    }
}
