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

/** The screensaver: one picture filling the screen, giving way to the next. Still between changes. */
class SaverView(context: Context) : View(context) {
    private var current: Bitmap? = null
    private var previous: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val screen = RectF()
    private val fade = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = Motion.SAVER_FADE
        addUpdateListener { invalidate() }
    }

    init {
        visibility = GONE
    }

    /** From the moment it is asked for until a key is pressed. */
    var isOn = false
        private set

    /** Called when a picture covers the whole screen, so what is behind need not be drawn. */
    var onCovered: () -> Unit = {}

    fun start() {
        isOn = true
    }

    fun show(picture: Bitmap) {
        if (!isOn) return
        previous = current
        current = picture
        visibility = VISIBLE
        fade.start()
    }

    fun stop() {
        isOn = false
        fade.cancel()
        visibility = GONE
        current = null
        previous = null
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = screen.set(0f, 0f, w.toFloat(), h.toFloat())

    override fun onDraw(canvas: Canvas) {
        val shown = if (fade.isRunning) fade.animatedValue as Float else 1f
        if (shown < 1f) previous?.let { draw(canvas, it, 1f) } else previous = null
        current?.let { draw(canvas, it, shown) }
        if (shown >= 1f && current != null) post(onCovered)
    }

    private fun draw(canvas: Canvas, picture: Bitmap, alpha: Float) {
        paint.color = Color.BLACK
        paint.alpha = (alpha * 255).toInt()
        canvas.drawBitmap(picture, null, screen, paint)
    }
}
