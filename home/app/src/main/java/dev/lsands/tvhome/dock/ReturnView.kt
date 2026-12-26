package dev.lsands.tvhome.dock

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import dev.lsands.tvhome.looks.Ink
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.tiles.Tile

/**
 * Coming back from an app: a card as large as the screen shrinks into the app's tile, while the [scenery] behind it
 * and the [rows] of tiles settle into place. The remote works all the while: the card follows its tile.
 */
class ReturnView(
    context: Context,
    private val dock: DockView,
    private val scenery: View,
    private val rows: List<View>,
) : View(context) {
    private val card = Paint(Paint.ANTI_ALIAS_FLAG)
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private var tile: Tile? = null
    private var icon: Bitmap? = null
    private var tint = Ink.SPLASH
    private var progress = 1f

    private val clock = ValueAnimator.ofFloat(0f, 1f).apply {
        startDelay = Motion.COME_BACK_DELAY
        duration = Motion.COME_BACK
        interpolator = LinearInterpolator()
        addUpdateListener { step(Easing.COME_BACK.at(it.animatedValue as Float)) }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) = rest()
        })
    }

    init {
        visibility = GONE
    }

    /** [tile] is what was opened from Home, or null if the app was opened some other way. Then there is no card. */
    fun play(tile: Tile?) {
        clock.cancel()
        this.tile = tile
        icon = tile?.let(dock::iconOf)
        tint = icon?.let(::edgeOf) ?: Ink.SPLASH
        visibility = if (tile == null) GONE else VISIBLE
        step(0f)
        clock.start()
    }

    /** Jumps to rest, so nothing keeps moving behind another app. */
    fun stop() {
        clock.cancel()
        rest()
    }

    private fun rest() {
        tile = null
        icon = null
        visibility = GONE
        step(1f)
    }

    private fun step(progress: Float) {
        this.progress = progress
        zoom(scenery, Motion.COME_BACK_SCENERY, progress)
        for (row in rows) zoom(row, Motion.COME_BACK_ROWS, progress)
        if (tile != null) invalidate()
    }

    /** These views fill the screen, so they grow and shrink around its middle. */
    private fun zoom(view: View, from: Float, progress: Float) {
        val scale = from + (1 - from) * progress
        view.scaleX = scale
        view.scaleY = scale
    }

    override fun onDraw(canvas: Canvas) {
        val tile = tile ?: return
        val s = Look.scaleFor(width)
        val now = Landing.at(progress, dock.faceOf(tile))
        val solid = Landing.card(progress, dock.isInView(tile))
        canvas.scale(s, s)
        box.set(now.left, now.top, now.right, now.bottom)
        card.color = blend(Ink.SPLASH, tint, Landing.tint(progress))
        card.alpha = (solid * 255).toInt()
        canvas.drawRoundRect(box, now.radius, now.radius, card)

        val icon = icon ?: return
        val half = minOf(box.width(), box.height()) / 2 * Landing.iconSize(progress)
        box.set(box.centerX() - half, box.centerY() - half, box.centerX() + half, box.centerY() + half)
        picture.alpha = (Landing.icon(progress) * solid * 255).toInt()
        canvas.drawBitmap(icon, null, box, picture)
    }

    /** The color at the middle of the icon's left edge, so the icon and the card around it become one. */
    private fun edgeOf(icon: Bitmap): Int? {
        if (icon.config == Bitmap.Config.HARDWARE) return null
        return (icon.getPixel(icon.width / 16, icon.height / 2) or OPAQUE)
    }

    private fun blend(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )

    private companion object {
        const val OPAQUE = 0xFF000000.toInt()
    }
}
