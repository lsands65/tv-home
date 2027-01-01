package dev.lsands.tvhome.tiles

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.Animation
import android.view.animation.RotateAnimation
import dev.lsands.tvhome.dock.Pose
import dev.lsands.tvhome.looks.Ink
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Tiles

/**
 * One tile. Moving, growing and fading it only changes properties the graphics chip applies, so it is not
 * redrawn while it moves. It is redrawn when its ring fades or, for the More button, when its dots turn.
 */
class TileView(context: Context, private val art: TileArt) : View(context) {
    var tile: Tile? = null
        private set
    var pose = Pose(0f, 1f, 1f, 0f)
        private set

    /** 0 is the four dots, 1 is the cross. */
    var turn = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** Makes the tile larger or smaller for a moment, whatever its pose. */
    var pop = 1f
        set(value) {
            if (field == value) return
            field = value
            scaleX = pose.scale * value
            scaleY = pose.scale * value
        }

    private val s = Look.scaleFor(resources.displayMetrics.widthPixels)
    private val margin = Tiles.MARGIN * s
    private val face = RectF(margin, margin, margin + Tiles.SIZE * s, margin + Tiles.SIZE * s)
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    fun bind(tile: Tile) {
        if (tile == this.tile) return
        this.tile = tile
        contentDescription = tile.label
        invalidate()
    }

    fun apply(x: Float, scale: Float, alpha: Float, focus: Float) {
        if (focus != pose.focus) invalidate()
        pose = Pose(x, scale, alpha, focus)
        isSelected = focus > .5f
        translationX = x * s - margin
        scaleX = scale * pop
        scaleY = scale * pop
        this.alpha = alpha.coerceIn(0f, 1f)
        visibility = if (alpha <= 0f) INVISIBLE else VISIBLE
        // Draws the selected tile over its neighbours. There is no outline, so this casts no shadow.
        translationZ = if (focus > 0f) 1f + focus else 0f
    }

    /** Wiggles while tiles can be moved. An animation of the drawing only: the tile stays where it is for everyone else. */
    fun jiggle(on: Boolean, nth: Int) {
        if (on == (animation != null)) return
        if (!on) {
            clearAnimation()
            return
        }
        // Neighbours lean the other way, and none keeps quite the same time.
        val lean = if (nth % 2 == 0) Tiles.JIGGLE_DEGREES else -Tiles.JIGGLE_DEGREES
        val middle = Animation.RELATIVE_TO_SELF
        startAnimation(RotateAnimation(-lean, lean, middle, .5f, middle, .5f).apply {
            duration = Motion.JIGGLE + nth * 5 % 17
            repeatMode = Animation.REVERSE
            repeatCount = Motion.JIGGLES
            interpolator = AccelerateDecelerateInterpolator()
        })
    }

    override fun hasOverlappingRendering() = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = art.restingShadow.width
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        val tile = tile ?: return
        val focus = pose.focus.coerceIn(0f, 1f)
        if (focus < 1f) {
            picture.alpha = ((1 - focus) * 255).toInt()
            canvas.drawBitmap(art.restingShadow, 0f, 0f, picture)
        }
        if (focus > 0f) {
            picture.alpha = (focus * 255).toInt()
            canvas.drawBitmap(art.focusShadow, 0f, 0f, picture)
            shape.alpha = (focus * 255).toInt()
            drawFrame(canvas, (Tiles.RING_GAP + Tiles.RING) * s)
            shape.color = Ink.RING_GAP
            shape.alpha = (focus * 255).toInt()
            drawFrame(canvas, Tiles.RING_GAP * s)
            shape.color = Color.WHITE
        }
        picture.alpha = 255
        art.iconFor(tile)?.let { canvas.drawBitmap(it, null, face, picture) }
        if (tile.kind == Tile.Kind.MORE) drawGlyph(canvas)
    }

    private fun drawFrame(canvas: Canvas, out: Float) {
        val radius = Tiles.RADIUS * s + out
        canvas.drawRoundRect(face.left - out, face.top - out, face.right + out, face.bottom + out, radius, radius, shape)
    }

    private fun drawGlyph(canvas: Canvas) {
        val middle = Tiles.SIZE / 2
        canvas.save()
        canvas.translate(margin, margin)
        canvas.scale(s, s)
        val shown = turn.coerceIn(0f, 1f)
        if (shown < 1f) {
            canvas.save()
            canvas.rotate(180f * turn, middle, middle)
            canvas.scale(1 - .7f * turn, 1 - .7f * turn, middle, middle)
            shape.alpha = ((1 - shown) * 255).toInt()
            for (left in DOTS) for (top in DOTS) canvas.drawRoundRect(left, top, left + 22f, top + 22f, 7f, 7f, shape)
            canvas.restore()
        }
        if (shown > 0f) {
            canvas.save()
            canvas.rotate(-180f * (1 - turn), middle, middle)
            canvas.scale(.3f + .7f * turn, .3f + .7f * turn, middle, middle)
            shape.alpha = (shown * 255).toInt()
            shape.strokeWidth = 8f
            shape.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(40f, 40f, 76f, 76f, shape)
            canvas.drawLine(76f, 40f, 40f, 76f, shape)
            canvas.restore()
        }
        canvas.restore()
    }

    private companion object {
        val DOTS = floatArrayOf(32f, 62f)
    }
}
