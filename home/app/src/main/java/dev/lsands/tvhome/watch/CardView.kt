package dev.lsands.tvhome.watch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.view.View
import dev.lsands.tvhome.looks.Cards
import dev.lsands.tvhome.looks.Ink
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Type

/** One card: picture, title, episode and how far along it is. Moving and growing it does not redraw it. */
class CardView(context: Context, type: Type) : View(context) {
    private val s = Look.scaleFor(resources.displayMetrics.widthPixels)
    private val margin = Cards.MARGIN * s
    private val body = RectF(margin, margin, margin + Cards.WIDTH * s, margin + Cards.HEIGHT * s)
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, body.top, 0f, body.bottom, Color.argb(33, 255, 255, 255), Color.argb(18, 255, 255, 255), Shader.TileMode.CLAMP,
        )
    }
    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = type.medium
        textSize = 27f * s
        color = Color.WHITE
    }
    private val detail = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = type.regular
        textSize = 24f * s
        color = Ink.CARD_DETAIL
    }

    private var card: WatchCard? = null
    private var titleLines = emptyList<String>()
    private var detailLine = ""

    /** 0 to 1: how selected it is. */
    var focus = 0f
        set(value) {
            if (field == value) return
            field = value
            scaleX = 1 + (Cards.FOCUS_SCALE - 1) * value
            scaleY = scaleX
            translationZ = value
            invalidate()
        }

    fun bind(card: WatchCard) {
        this.card = card
        picture.shader = null
        val room = Cards.TEXT_WIDTH * s
        titleLines = Lines.wrap(card.title) { title.measureText(it) <= room }
        detailLine = Lines.cut(card.detail) { detail.measureText(it) <= room }
        contentDescription = "${card.title} ${card.detail}"
        invalidate()
    }

    fun setArt(bitmap: Bitmap?) {
        picture.shader = bitmap?.let {
            val left = body.left + Cards.PADDING * s
            val top = body.top + Cards.PADDING * s
            BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(Cards.ART_WIDTH * s / it.width, Cards.ART_HEIGHT * s / it.height)
                    postTranslate(left, top)
                })
            }
        }
        invalidate()
    }

    /** The blurred scene, and where on the screen this card rests. Null for a look without glass. */
    fun setGlass(bitmap: Bitmap?, screenWidth: Int, x: Float, y: Float) {
        glass.shader = bitmap?.let {
            val scale = screenWidth / it.width.toFloat()
            BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(margin - x * s, margin - y * s)
                })
            }
        }
        invalidate()
    }

    override fun hasOverlappingRendering() = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(
        Math.ceil((Cards.WIDTH + 2 * Cards.MARGIN) * s.toDouble()).toInt(),
        Math.ceil((Cards.HEIGHT + 2 * Cards.MARGIN) * s.toDouble()).toInt(),
    )

    override fun onDraw(canvas: Canvas) {
        val card = card ?: return
        val radius = Cards.RADIUS * s
        if (focus > 0f) {
            val ring = Cards.RING * s
            shape.color = Color.WHITE
            shape.alpha = (focus.coerceAtMost(1f) * 255).toInt()
            canvas.drawRoundRect(
                body.left - ring, body.top - ring, body.right + ring, body.bottom + ring, radius + ring, radius + ring, shape,
            )
        }
        if (glass.shader != null) {
            canvas.drawRoundRect(body.left, body.top, body.right, body.bottom, radius, radius, glass)
            shape.color = Ink.GLASS_TINT
            canvas.drawRoundRect(body.left, body.top, body.right, body.bottom, radius, radius, shape)
            canvas.drawRoundRect(body.left, body.top, body.right, body.bottom, radius, radius, sheen)
        } else {
            shape.color = Ink.CARD
            canvas.drawRoundRect(body.left, body.top, body.right, body.bottom, radius, radius, shape)
        }
        drawArt(canvas)
        drawText(canvas, card)
    }

    private fun drawArt(canvas: Canvas) {
        val left = body.left + Cards.PADDING * s
        val top = body.top + Cards.PADDING * s
        val radius = Cards.ART_RADIUS * s
        shape.color = Ink.CARD_EMPTY
        val paint = if (picture.shader != null) picture else shape
        canvas.drawRoundRect(left, top, left + Cards.ART_WIDTH * s, top + Cards.ART_HEIGHT * s, radius, radius, paint)
    }

    private fun drawText(canvas: Canvas, card: WatchCard) {
        val left = body.left + Cards.TEXT_LEFT * s
        val hasDetail = detailLine.isNotEmpty()
        val hasBar = card.progress > 0f
        // The lines sit together in the middle of the card, whichever of them there are.
        val high = 33f * titleLines.size + (if (hasDetail) 31f else 0f) + (if (hasBar) 14f else 0f)
        var y = body.top + (Cards.HEIGHT - high) / 2 * s
        for (line in titleLines) {
            canvas.drawText(line, left, y + 25f * s, title)
            y += 33f * s
        }
        if (hasDetail) {
            canvas.drawText(detailLine, left, y + 23f * s, detail)
            y += 31f * s
        }
        if (hasBar) {
            val top = y + 8f * s
            val right = left + Cards.TEXT_WIDTH * s
            shape.color = Ink.BAR
            canvas.drawRoundRect(left, top, right, top + 6f * s, 3f * s, 3f * s, shape)
            shape.color = Color.WHITE
            canvas.drawRoundRect(left, top, left + (right - left) * card.progress, top + 6f * s, 3f * s, 3f * s, shape)
        }
    }
}
