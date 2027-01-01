package dev.lsands.tvhome.saver

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import dev.lsands.tvhome.art.Fit
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Mat
import dev.lsands.tvhome.looks.Motion

/** Fades between a picture, black, and nothing, which shows what is behind. Still between changes. */
class PictureView(context: Context) : View(context) {
    /** What fills the screen: [picture], or black without one. */
    private class Sheet(val picture: Bitmap?)

    /** The border around a picture, which then shows whole. Without one it fills the screen, and what sticks out is cut off. */
    var mat = Mat.NONE

    private var current: Sheet? = null
    private var previous: Sheet? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bevel = Paint().apply { style = Paint.Style.STROKE }
    private val screen = RectF()
    private val part = Rect()
    private val hole = Rect()
    private var after: (() -> Unit)? = null
    private val fade = ValueAnimator.ofFloat(0f, 1f).apply {
        addUpdateListener {
            invalidate()
            if (it.animatedFraction >= 1f) finish()
        }
    }

    fun showPicture(picture: Bitmap, duration: Long = Motion.SAVER_FADE, after: () -> Unit) = change(Sheet(picture), duration, after)

    fun showBlack(after: () -> Unit) = change(Sheet(null), Motion.SAVER_FADE, after)

    fun showNothing() = change(null, Motion.SAVER_FADE) {}

    fun clear() {
        after = null
        fade.cancel()
        current = null
        previous = null
        invalidate()
    }

    private fun change(sheet: Sheet?, duration: Long, after: () -> Unit) {
        this.after = null
        fade.cancel()
        previous = current
        current = sheet
        this.after = after
        fade.duration = duration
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
        val picture = sheet.picture
        when {
            picture == null -> canvas.drawRect(screen, paint)
            mat == Mat.NONE -> {
                Fit.cover(picture.width, picture.height, width, height).let { part.set(it.left, it.top, it.right, it.bottom) }
                canvas.drawBitmap(picture, part, screen, paint)
            }
            else -> drawInMat(canvas, picture)
        }
    }

    private fun drawInMat(canvas: Canvas, picture: Bitmap) {
        val s = Look.scaleFor(width)
        Fit.contain(picture.width, picture.height, width, height, Math.round(Mat.EDGE * s)).let { hole.set(it.left, it.top, it.right, it.bottom) }
        val alpha = paint.alpha
        canvas.drawBitmap(picture, null, hole, paint)
        // Around the picture and not behind it, or the paper would shine through while they fade.
        canvas.save()
        canvas.clipOutRect(hole)
        paint.color = mat.paper
        paint.alpha = alpha
        canvas.drawRect(screen, paint)
        bevel.color = mat.bevel
        bevel.alpha = alpha
        // The half that falls on the picture is clipped.
        bevel.strokeWidth = 2 * Mat.BEVEL * s
        canvas.drawRect(hole, bevel)
        canvas.restore()
    }
}
