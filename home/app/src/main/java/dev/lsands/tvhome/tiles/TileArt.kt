package dev.lsands.tvhome.tiles

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import dev.lsands.tvhome.looks.Tiles

/** Draws what every tile shares, once, at the size it is shown: shadows, and the pictures of Home's own tiles. */
class TileArt(private val scale: Float) {
    private val shadowSize = ((Tiles.SIZE + 2 * Tiles.MARGIN) * scale).toInt()

    val restingShadow = shadow(blur = 14f, drop = 4f, strength = 71)
    val focusShadow = shadow(blur = 34f, drop = 14f, strength = 135)

    val steam by lazy { picture(0xFF3566E8.toInt(), 0xFF1C3F9F.toInt(), ::drawDeck) }
    val settings by lazy { picture(0xFF4A5468.toInt(), 0xFF4A5468.toInt(), ::drawSliders) }
    val saver by lazy { picture(0xFFE58A5C.toInt(), 0xFF7A4F8F.toInt(), ::drawPeaks) }
    val art by lazy { picture(0xFF2F7F79.toInt(), 0xFF1B4A57.toInt(), ::drawFramed) }
    val more by lazy { picture(0xFF343B4D.toInt(), 0xFF343B4D.toInt()) { _, _ -> } }

    fun iconFor(tile: Tile): Bitmap? = when (tile.kind) {
        Tile.Kind.STEAM -> steam
        Tile.Kind.SETTINGS -> settings
        Tile.Kind.SAVER -> saver
        Tile.Kind.ART -> art
        Tile.Kind.MORE -> more
        Tile.Kind.APP -> tile.icon
    }

    private fun shadow(blur: Float, drop: Float, strength: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(shadowSize, shadowSize, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(strength, 0, 0, 0)
            maskFilter = BlurMaskFilter(blur * scale / 1.6f, BlurMaskFilter.Blur.NORMAL)
        }
        val start = Tiles.MARGIN * scale
        val end = start + Tiles.SIZE * scale
        val radius = Tiles.RADIUS * scale
        Canvas(bitmap).drawRoundRect(start, start + drop * scale, end, end + drop * scale, radius, radius, paint)
        return bitmap
    }

    private fun picture(top: Int, bottom: Int, draw: (Canvas, Paint) -> Unit): Bitmap {
        val size = iconPixels(scale)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(size / Tiles.SIZE, size / Tiles.SIZE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, Tiles.SIZE, top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(0f, 0f, Tiles.SIZE, Tiles.SIZE, Tiles.RADIUS, Tiles.RADIUS, paint)
        paint.shader = null
        draw(canvas, paint)
        return bitmap
    }

    private fun drawDeck(canvas: Canvas, paint: Paint) {
        val blue = 0xFF1D3FA8.toInt()
        paint.color = 0xFFF3F6FF.toInt()
        canvas.drawRoundRect(13f, 35f, 103f, 81f, 18f, 18f, paint)
        paint.color = blue
        canvas.drawRoundRect(34f, 41f, 82f, 75f, 3f, 3f, paint)
        canvas.drawCircle(24f, 50f, 5f, paint)
        canvas.drawCircle(92f, 50f, 5f, paint)
        paint.color = 0xFF8EA6EA.toInt()
        canvas.drawRoundRect(19.5f, 62f, 28.5f, 71f, 2f, 2f, paint)
        canvas.drawRoundRect(87.5f, 62f, 96.5f, 71f, 2f, 2f, paint)
        paint.color = Color.WHITE
        canvas.drawPath(Path().apply { moveTo(53f, 50f); lineTo(66f, 58f); lineTo(53f, 66f); close() }, paint)
    }

    private fun drawPeaks(canvas: Canvas, paint: Paint) {
        paint.color = 0xFFFFD9A0.toInt()
        canvas.drawCircle(76f, 42f, 11f, paint)
        paint.color = Color.WHITE
        val peaks = Path().apply { moveTo(18f, 88f); lineTo(46f, 48f); lineTo(66f, 74f); lineTo(78f, 60f); lineTo(98f, 88f); close() }
        canvas.drawPath(peaks, paint)
    }

    /** A small landscape in a frame. */
    private fun drawFramed(canvas: Canvas, paint: Paint) {
        paint.color = Color.WHITE
        canvas.drawRoundRect(18f, 27f, 98f, 89f, 6f, 6f, paint)
        paint.color = 0xFF1F5B63.toInt()
        canvas.drawRect(28f, 37f, 88f, 79f, paint)
        paint.color = 0xFFFFD9A0.toInt()
        canvas.drawCircle(74f, 50f, 6f, paint)
        paint.color = Color.WHITE
        canvas.drawPath(Path().apply { moveTo(28f, 79f); lineTo(48f, 52f); lineTo(61f, 69f); lineTo(69f, 60f); lineTo(85f, 79f); close() }, paint)
    }

    private fun drawSliders(canvas: Canvas, paint: Paint) {
        paint.color = Color.WHITE
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(28f, 42f, 56f, 42f, paint)
        canvas.drawLine(76f, 42f, 88f, 42f, paint)
        canvas.drawLine(28f, 74f, 40f, 74f, paint)
        canvas.drawLine(60f, 74f, 88f, 74f, paint)
        canvas.drawCircle(66f, 42f, 9f, paint)
        canvas.drawCircle(50f, 74f, 9f, paint)
    }

    companion object {
        /** Icons are made at the size of a selected tile, so selecting one never blurs it. */
        fun iconPixels(scale: Float) = Math.round(Tiles.SIZE * Tiles.FOCUS_SCALE * scale)
    }
}
