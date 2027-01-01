package dev.lsands.tvhome.tiles

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/** The small line drawing beside a choice in the menu, on a grid of 24. */
class ChoiceGlyph(choice: TileChoice, private val size: Int) : Drawable() {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val lines = Path().apply {
        when (choice) {
            TileChoice.MOVE -> {
                line(3f, 12f, 21f, 12f)
                line(7f, 8f, 3f, 12f); lineTo(7f, 16f)
                line(17f, 8f, 21f, 12f); lineTo(17f, 16f)
            }
            TileChoice.ADD, TileChoice.FULL, TileChoice.REMOVE -> {
                addCircle(12f, 12f, 9.5f, Path.Direction.CW)
                line(7.5f, 12f, 16.5f, 12f)
                if (choice != TileChoice.REMOVE) line(12f, 7.5f, 12f, 16.5f)
            }
            TileChoice.HIDE -> {
                moveTo(2f, 12f)
                quadTo(12f, 1.5f, 22f, 12f)
                quadTo(12f, 22.5f, 2f, 12f)
                close()
                addCircle(12f, 12f, 3f, Path.Direction.CW)
                line(4.5f, 20.5f, 19.5f, 3.5f)
            }
        }
    }

    private fun Path.line(x1: Float, y1: Float, x2: Float, y2: Float) {
        moveTo(x1, y1)
        lineTo(x2, y2)
    }

    fun paint(color: Int) {
        pen.color = color
        invalidateSelf()
    }

    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size

    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
        canvas.drawPath(lines, pen)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Android no longer asks")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
