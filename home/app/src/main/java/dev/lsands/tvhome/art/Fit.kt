package dev.lsands.tvhome.art

/** A rectangle in whole pixels. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

/** Where a picture goes on a screen of another shape. */
object Fit {
    /** The middle part of a picture of [w] by [h] that has the shape of the screen. */
    fun cover(w: Int, h: Int, screenW: Int, screenH: Int): Box {
        if (screenW <= 0 || screenH <= 0) return Box(0, 0, w, h)
        val partW = minOf(w.toLong(), h.toLong() * screenW / screenH).toInt()
        val partH = minOf(h.toLong(), w.toLong() * screenH / screenW).toInt()
        val left = (w - partW) / 2
        val top = (h - partH) / 2
        return Box(left, top, left + partW, top + partH)
    }

    /** Where all of a picture of [w] by [h] goes in the middle of the screen, at least [edge] from every side. */
    fun contain(w: Int, h: Int, screenW: Int, screenH: Int, edge: Int): Box {
        val scale = minOf((screenW - 2 * edge).toFloat() / w, (screenH - 2 * edge).toFloat() / h)
        val shownW = Math.round(w * scale)
        val shownH = Math.round(h * scale)
        val left = (screenW - shownW) / 2
        val top = (screenH - shownH) / 2
        return Box(left, top, left + shownW, top + shownH)
    }
}
