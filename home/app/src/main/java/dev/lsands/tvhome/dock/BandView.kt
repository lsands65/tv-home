package dev.lsands.tvhome.dock

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Tiles

/** The strip of frosted glass behind the dock: a piece of a picture blurred ahead of time, never a live blur. */
class BandView(context: Context) : View(context) {
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val oldGlass = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(87, 10, 14, 26) }
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fade = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = Motion.SCENE_FADE
        addUpdateListener { invalidate() }
    }

    /** Edges of the band on a 1920-wide screen. */
    var from = 0f
        private set
    var to = 0f
        private set

    fun setGlass(bitmap: Bitmap?, screenWidth: Int) {
        oldGlass.shader = glass.shader
        glass.shader = bitmap?.let {
            val scale = screenWidth / it.width.toFloat()
            BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(scale, scale) })
            }
        }
        if (oldGlass.shader != null && glass.shader != null) fade.start()
        invalidate()
    }

    fun setEdges(from: Float, to: Float) {
        if (from == this.from && to == this.to) return
        this.from = from
        this.to = to
        invalidate()
    }

    fun stop() {
        fade.end()
        oldGlass.shader = null
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        sheen.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(), Color.argb(33, 255, 255, 255), Color.argb(18, 255, 255, 255), Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (glass.shader == null) return
        val s = Look.scaleFor(resources.displayMetrics.widthPixels)
        val l = from * s - left
        val r = to * s - left
        val h = height.toFloat()
        val radius = Tiles.BAND_RADIUS * s

        // The glass is a picture of the whole screen, so it is drawn in the screen's coordinates.
        canvas.save()
        canvas.translate(-left.toFloat(), -top.toFloat())
        if (fade.isRunning && oldGlass.shader != null) {
            drawPiece(canvas, l, r, radius, oldGlass)
            glass.alpha = ((fade.animatedValue as Float) * 255).toInt()
        } else {
            glass.alpha = 255
        }
        drawPiece(canvas, l, r, radius, glass)
        canvas.restore()
        canvas.drawRoundRect(l, 0f, r, h, radius, radius, tint)
        canvas.drawRoundRect(l, 0f, r, h, radius, radius, sheen)
    }

    private fun drawPiece(canvas: Canvas, l: Float, r: Float, radius: Float, paint: Paint) =
        canvas.drawRoundRect(l + left, top.toFloat(), r + left, bottom.toFloat(), radius, radius, paint)
}
