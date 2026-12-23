package dev.lsands.tvhome

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import dev.lsands.tvhome.dock.Easing
import dev.lsands.tvhome.looks.Ink
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Type

/** What shows between pressing the Steam tile and the Deck's picture appearing. */
class SteamSplash(context: Context, type: Type) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val headline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = type.regular
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }
    private val detail = Paint(headline).apply { color = Ink.SOFT }
    private var title = ""
    private var note = ""

    private val mountains = Path().apply {
        moveTo(150f, 176f); lineTo(252f, 98f); lineTo(326f, 158f); lineTo(382f, 116f); lineTo(470f, 184f)
        lineTo(470f, 210f); quadTo(470f, 222f, 458f, 222f); lineTo(162f, 222f); quadTo(150f, 222f, 150f, 210f); close()
    }

    init {
        setBackgroundColor(Ink.SPLASH)
        visibility = GONE
    }

    val isShowing get() = visibility == VISIBLE

    fun show(title: String, note: String) {
        val opening = !isShowing
        this.title = title
        this.note = note
        contentDescription = "$title. $note"
        visibility = VISIBLE
        if (opening) {
            alpha = 0f
            animate().alpha(1f).setDuration(180).setInterpolator { Easing.FOCUS.at(it) }
        }
        invalidate()
    }

    fun hide() {
        animate().cancel()
        visibility = GONE
    }

    override fun onDraw(canvas: Canvas) {
        val s = Look.scaleFor(width)
        canvas.scale(s, s)
        canvas.save()
        canvas.translate(650f, 320f)
        box(canvas, 0xFF1A1F2E, 10f, 20f, 610f, 240f, 92f)
        box(canvas, 0xFF5B8CFF, 150f, 38f, 470f, 222f, 12f)
        paint.color = 0xFF2C4FB8.toInt()
        canvas.drawPath(mountains, paint)
        dot(canvas, 0xFFDFE8FF, 400f, 78f, 16f)
        dot(canvas, 0xFF343C54, 84f, 92f, 28f)
        dot(canvas, 0xFF343C54, 536f, 92f, 28f)
        box(canvas, 0xFF262D40, 58f, 146f, 110f, 198f, 12f)
        box(canvas, 0xFF262D40, 510f, 146f, 562f, 198f, 12f)
        canvas.restore()
        headline.textSize = 56f
        detail.textSize = 30f
        canvas.drawText(title, Look.WIDTH / 2, 690f, headline)
        canvas.drawText(note, Look.WIDTH / 2, 762f, detail)
    }

    private fun box(canvas: Canvas, color: Long, l: Float, t: Float, r: Float, b: Float, radius: Float) {
        paint.color = color.toInt()
        canvas.drawRoundRect(l, t, r, b, radius, radius, paint)
    }

    private fun dot(canvas: Canvas, color: Long, x: Float, y: Float, radius: Float) {
        paint.color = color.toInt()
        canvas.drawCircle(x, y, radius, paint)
    }
}
