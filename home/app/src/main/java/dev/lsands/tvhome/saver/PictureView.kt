package dev.lsands.tvhome.saver

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import dev.lsands.tvhome.looks.Motion

/** Fades between a picture, black, and nothing, which shows what is behind. Still between changes. */
class PictureView(context: Context) : View(context) {
    /** What fills the screen: [picture], or black without one. */
    private class Sheet(val picture: Bitmap?)

    private var current: Sheet? = null
    private var previous: Sheet? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val screen = RectF()
    private var after: (() -> Unit)? = null
    private val fade = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = Motion.SAVER_FADE
        addUpdateListener {
            invalidate()
            if (it.animatedFraction >= 1f) finish()
        }
    }

    fun showPicture(picture: Bitmap, after: () -> Unit) = change(Sheet(picture), after)

    fun showBlack(after: () -> Unit) = change(Sheet(null), after)

    fun showNothing() = change(null) {}

    fun clear() {
        after = null
        fade.cancel()
        current = null
        previous = null
        invalidate()
    }

    private fun change(sheet: Sheet?, after: () -> Unit) {
        this.after = null
        fade.cancel()
        previous = current
        current = sheet
        this.after = after
        fade.start()
    }

    private fun finish() {
        previous = null
        val next = after
        after = null
        if (next != null) post(next)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = screen.set(0f, 0f, w.toFloat(), h.toFloat())

    override fun onDraw(canvas: Canvas) {
        val shown = if (fade.isRunning) fade.animatedValue as Float else 1f
        previous?.let { draw(canvas, it, if (current == null) 1f - shown else 1f) }
        current?.let { draw(canvas, it, shown) }
    }

    private fun draw(canvas: Canvas, sheet: Sheet, alpha: Float) {
        paint.color = Color.BLACK
        paint.alpha = (alpha * 255).toInt()
        if (sheet.picture == null) canvas.drawRect(screen, paint) else canvas.drawBitmap(sheet.picture, null, screen, paint)
    }
}
