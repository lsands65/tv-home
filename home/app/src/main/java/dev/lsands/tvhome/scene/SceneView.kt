package dev.lsands.tvhome.scene

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.format.DateFormat
import android.view.View
import dev.lsands.tvhome.art.Fit
import dev.lsands.tvhome.looks.ClockStyle
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Type
import java.util.Date
import java.util.Locale

/**
 * The background, the clock and the shade under the dock. It redraws once a minute, and during the fade
 * between two scenes. Nothing here moves otherwise.
 */
class SceneView(context: Context, private val type: Type) : View(context) {
    private var look = Look.SCENIC
    private var current: Drawn? = null
    private var previous: Drawn? = null
    private var time = ""
    private var date = ""

    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private val scrim = Paint()
    private val sky = Paint()
    private val clock = Paint(Paint.ANTI_ALIAS_FLAG)
    private val day = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val screen = RectF()
    private val part = Rect()
    private var sheen: Shader? = null
    private val fade = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = Motion.SCENE_FADE
        addUpdateListener { invalidate() }
    }

    val scene get() = current?.loaded?.scene

    fun show(look: Look, loaded: LoadedScene) {
        this.look = look
        previous = current
        current = Drawn(loaded)
        prepare()
        if (previous != null) fade.start()
        invalidate()
    }

    fun setTime(now: Date) {
        val pattern = if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm"
        val newTime = DateFormat.format(pattern, now).toString()
        val newDate = DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd"), now).toString()
        if (newTime == time && newDate == date) return
        time = newTime
        date = newDate
        contentDescription = "$time, $date"
        invalidate()
    }

    /** Finishes any fade, so nothing keeps drawing behind another app. */
    fun stop() {
        fade.end()
        previous = null
    }

    /** Lets go of the pictures, to give their memory back. */
    fun clear() {
        stop()
        current = null
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        screen.set(0f, 0f, w.toFloat(), h.toFloat())
        prepare()
    }

    private fun prepare() {
        if (width == 0) return
        val s = Look.scaleFor(width)
        scrim.shader = LinearGradient(
            0f, height - look.scrim.height * s, 0f, height.toFloat(), look.scrim.colors, look.scrim.stops, Shader.TileMode.CLAMP,
        )
        sky.shader = LinearGradient(
            0f, 0f, 0f, SKY_HEIGHT * s, intArrayOf(SKY, SKY, SKY and 0xFFFFFF), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP,
        )
        sheen = LinearGradient(
            0f, CLOCK_TOP * s, 0f, (CLOCK_TOP + CLOCK_HEIGHT) * s,
            Color.argb(184, 255, 255, 255), Color.argb(97, 255, 255, 255), Shader.TileMode.CLAMP,
        )
        current?.fit(width)
        previous?.fit(width)
    }

    override fun onDraw(canvas: Canvas) {
        val now = current ?: return
        val shown = if (fade.isRunning) fade.animatedValue as Float else 1f
        val before = if (shown < 1f) previous else null.also { previous = null }
        val s = Look.scaleFor(width)

        before?.let { drawPicture(canvas, it.loaded.backdrop, 1f) }
        drawPicture(canvas, now.loaded.backdrop, shown)
        before?.let { drawSky(canvas, it, 1f - shown) }
        drawSky(canvas, now, shown)
        if (look.clock == ClockStyle.BehindTheScenery) {
            drawGlassClock(canvas, before, now, shown, s)
            before?.loaded?.cutout?.let { drawPicture(canvas, it, 1f - shown) }
            now.loaded.cutout?.let { drawPicture(canvas, it, shown) }
            if (now.loaded.cutout != null) drawColonInFront(canvas, before, now, shown, s)
        }
        canvas.drawRect(0f, height - look.scrim.height * s, width.toFloat(), height.toFloat(), scrim)
        drawDate(canvas, s)
        if (look.clock == ClockStyle.BottomRight) drawPlainClock(canvas, s)
    }

    private fun drawPicture(canvas: Canvas, bitmap: Bitmap, alpha: Float) {
        picture.alpha = (alpha * 255).toInt()
        Fit.cover(bitmap.width, bitmap.height, width, height).let { part.set(it.left, it.top, it.right, it.bottom) }
        canvas.drawBitmap(bitmap, part, screen, picture)
    }

    private fun drawSky(canvas: Canvas, drawn: Drawn, alpha: Float) {
        if (drawn.loaded.scene.sky == 0f) return
        sky.alpha = (drawn.loaded.scene.sky * alpha * 255).toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), SKY_HEIGHT * Look.scaleFor(width), sky)
    }

    private fun drawGlassClock(canvas: Canvas, before: Drawn?, now: Drawn, shown: Float, s: Float) {
        clock.typeface = type.light
        clock.textAlign = Paint.Align.CENTER
        clock.textSize = 344f * s
        clock.letterSpacing = 6f / 344f
        val x = width / 2f
        val y = (CLOCK_TOP + CLOCK_HEIGHT / 2) * s - (clock.ascent() + clock.descent()) / 2
        for ((drawn, alpha) in arrayOf(before to 1f, now to shown)) {
            clock.shader = drawn?.glass ?: continue
            clock.alpha = (alpha * 255).toInt()
            canvas.drawText(time, x, y, clock)
        }
        clock.shader = sheen
        clock.alpha = 255
        canvas.drawText(time, x, y, clock)
        clock.shader = null
    }

    /** The digits stand behind the mountains, but a hill over half the colon makes it look like a full stop. */
    private fun drawColonInFront(canvas: Canvas, before: Drawn?, now: Drawn, shown: Float, s: Float) {
        val colon = time.indexOf(':')
        if (colon < 0) return
        val left = width / 2f - clock.measureText(time) / 2 + clock.measureText(time.substring(0, colon))
        canvas.save()
        canvas.clipRect(left, CLOCK_TOP * s, left + clock.measureText(":"), (CLOCK_TOP + CLOCK_HEIGHT) * s)
        // It is drawn over itself, so only where the scenery covered it does anything change much.
        drawGlassClock(canvas, before, now, shown, s)
        canvas.restore()
    }

    private fun drawPlainClock(canvas: Canvas, s: Float) {
        clock.typeface = type.light
        clock.textAlign = Paint.Align.RIGHT
        clock.textSize = 168f * s
        clock.letterSpacing = 0f
        clock.color = Color.WHITE
        canvas.drawText(time, width - 96f * s, 946f * s, clock)
    }

    private fun drawDate(canvas: Canvas, s: Float) {
        day.typeface = type.regular
        if (look.clock == ClockStyle.BottomRight) {
            day.textAlign = Paint.Align.RIGHT
            day.textSize = 32f * s
            day.clearShadowLayer()
            canvas.drawText(date, width - 96f * s, 1012f * s, day)
        } else {
            day.textAlign = Paint.Align.CENTER
            day.textSize = 34f * s
            day.setShadowLayer(12f * s, 0f, s, Color.argb(115, 0, 0, 0))
            canvas.drawText(date, width / 2f, 106f * s, day)
        }
    }

    /** A loaded scene and the paint made from its blurred picture. */
    private class Drawn(val loaded: LoadedScene) {
        val glass = loaded.glass?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }

        fun fit(screenWidth: Int) {
            val bitmap = loaded.glass ?: return
            val scale = screenWidth / bitmap.width.toFloat()
            glass?.setLocalMatrix(Matrix().apply { setScale(scale, scale) })
        }
    }

    private companion object {
        const val SKY = 0xFF1C2A38.toInt()
        const val SKY_HEIGHT = 640f
        const val CLOCK_TOP = 128f
        const val CLOCK_HEIGHT = 340f
    }
}
