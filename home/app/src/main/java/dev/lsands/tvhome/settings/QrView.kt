package dev.lsands.tvhome.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import dev.lsands.tvhome.photos.QrCode

/** A QR code on white, with the light edge around it that phones look for. */
class QrView(context: Context) : View(context) {
    private var code: QrCode? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun show(code: QrCode?) {
        visibility = if (code == null) GONE else VISIBLE
        if (code !== this.code) invalidate()
        this.code = code
    }

    override fun onDraw(canvas: Canvas) {
        val code = code ?: return
        // Whole pixels, so that no line shows between two dark squares.
        val square = width / (QrCode.SIZE + 2 * EDGE)
        val start = (width - square * QrCode.SIZE) / 2
        paint.color = Color.WHITE
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), square * 2f, square * 2f, paint)
        paint.color = Color.BLACK
        paint.isAntiAlias = false
        for (y in 0 until QrCode.SIZE) for (x in 0 until QrCode.SIZE) {
            if (!code.isDark(x, y)) continue
            val left = (start + x * square).toFloat()
            val top = (start + y * square).toFloat()
            canvas.drawRect(left, top, left + square, top + square, paint)
        }
        paint.isAntiAlias = true
    }

    private companion object {
        const val EDGE = 4
    }
}
