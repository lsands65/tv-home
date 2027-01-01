package dev.lsands.tvhome.tiles

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.lsands.tvhome.dock.Curve
import dev.lsands.tvhome.dock.Easing
import dev.lsands.tvhome.dock.Spring
import dev.lsands.tvhome.looks.Ink
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Menu
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Type
import dev.lsands.tvhome.scene.SoftView

/**
 * The menu that springs out of a tile after holding OK on it, over a background out of focus. While the tile is being
 * moved, a line above it says how.
 */
class TileMenuView(context: Context, private val type: Type) : FrameLayout(context) {
    private val s = Look.scaleFor(resources.displayMetrics.widthPixels)

    /** Belongs under the dock, so the tile stays sharp. */
    val backdrop = SoftView(context)

    private val title = text(22f, type.regular).apply {
        setTextColor(Ink.SOFT)
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        setPadding(px(Menu.TEXT_INSET), px(12f), px(Menu.TEXT_INSET), px(14f))
    }
    private val sheet = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = glass(Menu.RADIUS, Ink.MENU)
        setPadding(px(Menu.PADDING), px(Menu.PADDING), px(Menu.PADDING), px(Menu.PADDING))
        visibility = GONE
    }
    private val how = text(26f, type.medium).apply {
        text = "Left or Right, then OK"
        background = glass(40f, Ink.MENU_ALONE)
        setPadding(px(34f), px(20f), px(34f), px(20f))
        visibility = GONE
    }
    private var lines: List<Line> = emptyList()
    private var index = 0

    /** The key of the tile it is about. */
    var key: String? = null
        private set
    val isShowing get() = key != null
    var isMoving = false
        private set
    val selected get() = lines[index].choice

    init {
        addView(sheet, LayoutParams(px(Menu.WIDTH), LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        addView(how, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    /** Opens for [tile], whose middle is at [center] on a 1920-wide screen, in a dock whose top is at [dockTop]. */
    fun show(tile: Tile, choices: List<TileChoice>, center: Float, dockTop: Float) {
        key = tile.key
        isMoving = false
        index = 0
        title.text = tile.label
        sheet.removeAllViews()
        sheet.addView(title)
        lines = choices.map(::Line)
        for (line in lines) {
            if (line.choice == TileChoice.HIDE && lines.size > 1) {
                val divider = View(context).apply { setBackgroundColor(Ink.MENU_EDGE) }
                sheet.addView(divider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(2f)).apply {
                    setMargins(px(Menu.TEXT_INSET), px(8f), px(Menu.TEXT_INSET), px(8f))
                })
            }
            sheet.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(Menu.LINE)))
        }
        paint()
        for (view in arrayOf(sheet, how)) {
            (view.layoutParams as LayoutParams).bottomMargin = px(Look.HEIGHT - dockTop + Menu.ABOVE_DOCK)
        }
        requestLayout()
        backdrop.show(true)
        appear(sheet, center)
    }

    /** Up or Down. */
    fun select(by: Int) {
        index = (index + by).coerceIn(0, lines.size - 1)
        paint()
    }

    fun startMoving(center: Float) {
        isMoving = true
        backdrop.show(false)
        vanish(sheet)
        appear(how, center)
    }

    /** Stays above its tile, which is now at [center]. */
    fun follow(center: Float) {
        how.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(left(how, center)).run(Motion.SPRING, Spring)
    }

    fun hide() {
        if (!isShowing) return
        key = null
        isMoving = false
        backdrop.show(false)
        vanish(sheet)
        vanish(how)
    }

    /** Jumps to the end of any movement, so nothing keeps moving behind another app. */
    fun settle() {
        backdrop.settle()
        for (view in arrayOf(sheet, how)) {
            view.animate().cancel()
            if (!isShowing) view.visibility = GONE
        }
    }

    /** Grows out of the tile. */
    private fun appear(view: View, center: Float) {
        view.animate().cancel()
        measure(view)
        view.translationX = left(view, center)
        view.pivotX = center * s - view.translationX
        view.pivotY = view.measuredHeight + Menu.ABOVE_DOCK * s
        view.scaleX = Menu.SCALE_FROM
        view.scaleY = Menu.SCALE_FROM
        view.alpha = 0f
        view.visibility = VISIBLE
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).run(Motion.SPRING, Spring)
    }

    /** Goes back into it. */
    private fun vanish(view: View) {
        if (view.visibility != VISIBLE) return
        view.animate().alpha(0f).scaleX(Menu.SCALE_FROM).scaleY(Menu.SCALE_FROM).run(Motion.VANISH, Easing.FOCUS)
            .withEndAction { view.visibility = GONE }
    }

    private fun android.view.ViewPropertyAnimator.run(length: Float, curve: Curve) =
        setDuration(length.toLong()).setInterpolator { curve.at(it) }.withEndAction(null)

    private fun measure(view: View) {
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        view.measure(if (view == sheet) MeasureSpec.makeMeasureSpec(px(Menu.WIDTH), MeasureSpec.EXACTLY) else free, free)
    }

    private fun left(view: View, center: Float): Float {
        val width = view.measuredWidth
        return (center * s - width / 2f).coerceIn(Menu.EDGE * s, (Look.WIDTH - Menu.EDGE) * s - width)
    }

    private fun paint() = lines.forEachIndexed { i, line -> line.paint(i == index) }

    private fun px(size: Float) = Math.round(size * s)

    private fun glass(radius: Float, color: Int) = GradientDrawable().apply {
        cornerRadius = radius * s
        setColor(color)
        setStroke(px(1.5f), Ink.MENU_EDGE)
    }

    private fun text(size: Float, face: Typeface) = TextView(context).apply {
        typeface = face
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s)
        includeFontPadding = false
    }

    private inner class Line(val choice: TileChoice) : LinearLayout(context) {
        private val glyph = ChoiceGlyph(choice, px(34f))
        private val name = text(29f, type.regular).apply { text = choice.label }
        private val note = text(21f, type.regular).apply {
            text = choice.note
            setPadding(0, px(5f), 0, 0)
            visibility = if (choice.note.isEmpty()) GONE else VISIBLE
        }

        init {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(Menu.TEXT_INSET), 0, px(Menu.TEXT_INSET), 0)
            background = GradientDrawable().apply { cornerRadius = (Menu.RADIUS - Menu.PADDING) * s }
            contentDescription = choice.label
            addView(ImageView(context).apply { setImageDrawable(glyph) }, LayoutParams(px(34f), px(34f)))
            val words = LinearLayout(context).apply {
                orientation = VERTICAL
                addView(name)
                addView(note)
            }
            addView(words, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(20f) })
        }

        fun paint(on: Boolean) {
            val color = when (choice) {
                TileChoice.HIDE -> if (on) Ink.RED_ON_WHITE else Ink.RED
                TileChoice.FULL -> if (on) Ink.ON_WHITE_SOFT else Ink.SOFT
                else -> if (on) Ink.ON_WHITE else Ink.WHITE
            }
            glyph.paint(color)
            name.setTextColor(color)
            note.setTextColor(if (on) Ink.ON_WHITE_SOFT else Ink.SOFT)
            (background as GradientDrawable).setColor(if (on) Ink.WHITE else Color.TRANSPARENT)
            isSelected = on
        }
    }
}
