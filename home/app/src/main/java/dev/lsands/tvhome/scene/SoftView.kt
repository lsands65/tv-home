package dev.lsands.tvhome.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import dev.lsands.tvhome.looks.Ink
import dev.lsands.tvhome.looks.Motion

/** The background out of focus, behind the menu of a tile. It is a picture blurred ahead of time that fades in. */
class SoftView(context: Context) : View(context) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val screen = RectF()
    private var isOn = false
    var picture: Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }

    init {
        visibility = GONE
    }

    fun show(on: Boolean) {
        if (on == isOn) return
        isOn = on
        if (on && visibility != VISIBLE) {
            alpha = 0f
            visibility = VISIBLE
        }
        animate().alpha(if (on) 1f else 0f).setDuration(Motion.SOFT).withEndAction { settle() }
    }

    /** Jumps to the end of any fade. */
    fun settle() {
        animate().cancel()
        alpha = if (isOn) 1f else 0f
        visibility = if (isOn) VISIBLE else GONE
    }

    override fun hasOverlappingRendering() = false

    override fun onDraw(canvas: Canvas) {
        screen.set(0f, 0f, width.toFloat(), height.toFloat())
        picture?.let { canvas.drawBitmap(it, null, screen, paint) }
        canvas.drawColor(if (picture == null) Ink.SOFT_SHADE_ALONE else Ink.SOFT_SHADE)
    }
}
