package dev.lsands.tvhome.tiles

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.lsands.tvhome.dock.Easing
import dev.lsands.tvhome.looks.Ink
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Menu
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Type

/** The small menu above a tile, after holding OK on it. While the tile is being moved, it says how. */
class TileMenuView(context: Context, type: Type) : FrameLayout(context) {
    private val s = Look.scaleFor(resources.displayMetrics.widthPixels)
    private val title = text(30f, type.medium).apply {
        isSingleLine = true
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    private val hint = text(24f, type.regular).apply { setTextColor(Ink.SOFT) }
    private val lines = List(MOST_LINES) {
        text(29f, type.regular).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(Menu.TEXT_INSET), 0, px(Menu.TEXT_INSET), 0)
            background = GradientDrawable().apply { cornerRadius = px(18f).toFloat() }
        }
    }
    private val sheet = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = px(Menu.RADIUS).toFloat()
            setColor(Ink.PANEL)
        }
        setPadding(px(Menu.PADDING), px(26f), px(Menu.PADDING), px(24f))
    }
    private var choices: List<TileChoice> = emptyList()
    private var index = 0

    /** The key of the tile it is about. */
    var key: String? = null
        private set
    var isMoving = false
        private set
    val isShowing get() = visibility == VISIBLE
    val selected get() = choices[index]

    init {
        visibility = GONE
        title.setPadding(px(Menu.TEXT_INSET), 0, px(Menu.TEXT_INSET), px(14f))
        hint.setPadding(px(Menu.TEXT_INSET), px(10f), px(Menu.TEXT_INSET), 0)
        sheet.addView(title)
        for (line in lines) sheet.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(Menu.LINE)))
        sheet.addView(hint)
        addView(sheet, LayoutParams(px(Menu.WIDTH), LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    /** Opens for [tile], whose middle is at [center] on a 1920-wide screen, in a dock whose top is at [dockTop]. */
    fun show(tile: Tile, choices: List<TileChoice>, center: Float, dockTop: Float) {
        this.choices = choices
        index = 0
        key = tile.key
        isMoving = false
        title.text = tile.label
        (sheet.layoutParams as LayoutParams).bottomMargin = px(Look.HEIGHT - dockTop + Menu.ABOVE_DOCK)
        sheet.requestLayout()
        paint()
        visibility = VISIBLE
        sheet.animate().cancel()
        sheet.translationX = left(center)
        sheet.translationY = px(18f).toFloat()
        sheet.alpha = 0f
        sheet.animate().alpha(1f).translationY(0f).setDuration(Motion.MENU).setInterpolator { Easing.FOCUS.at(it) }
    }

    /** Up or Down. */
    fun select(by: Int) {
        index = (index + by).coerceIn(0, choices.size - 1)
        paint()
    }

    fun startMoving() {
        isMoving = true
        paint()
    }

    /** Stays above its tile, which is now at [center]. */
    fun follow(center: Float) {
        sheet.animate().alpha(1f).translationX(left(center)).translationY(0f).setDuration(Motion.FOCUS.toLong())
            .setInterpolator { Easing.FOCUS.at(it) }
    }

    fun hide() {
        sheet.animate().cancel()
        visibility = GONE
        isMoving = false
        key = null
    }

    private fun left(center: Float) =
        (center - Menu.WIDTH / 2).coerceIn(Menu.EDGE, Look.WIDTH - Menu.EDGE - Menu.WIDTH) * s

    private fun paint() {
        lines.forEachIndexed { i, line ->
            val choice = choices.getOrNull(i).takeIf { !isMoving }
            line.visibility = if (choice == null) GONE else VISIBLE
            if (choice == null) return@forEachIndexed
            val on = i == index
            line.text = choice.label
            line.contentDescription = choice.label
            line.isSelected = on
            line.setTextColor(if (on) Ink.ON_WHITE else if (choice == TileChoice.FULL) Ink.SOFT else Ink.WHITE)
            (line.background as GradientDrawable).setColor(if (on) Ink.WHITE else Color.TRANSPARENT)
        }
        hint.text = if (isMoving) TileChoice.MOVE.hint else selected.hint
    }

    private fun px(size: Float) = Math.round(size * s)

    private fun text(size: Float, face: Typeface) = TextView(context).apply {
        typeface = face
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s)
        includeFontPadding = false
    }

    private companion object {
        /** Moving, on or off the dock, hiding. */
        const val MOST_LINES = 3
    }
}
