package dev.lsands.tvhome.settings

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.lsands.tvhome.dock.Easing
import dev.lsands.tvhome.looks.Ink
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Type
import dev.lsands.tvhome.photos.QrCode

/** The panel on the right. It shows a page of [Row]s; what the rows are and do is [SettingsPages]' business. */
class SettingsPanel(context: Context, private val type: Type, footer: String) : FrameLayout(context) {
    private val s = Look.scaleFor(resources.displayMetrics.widthPixels)
    private val title = text(52f, type.regular)
    private val hint = text(25f, type.regular).apply { setTextColor(Ink.SOFT) }
    private val code = QrView(context).apply { visibility = GONE }
    private val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val scroller = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        isFocusable = false
        addView(list)
    }
    private val sheet = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Ink.PANEL)
        setPadding(px(56f), px(84f), px(72f), px(60f))
    }
    private var rows: List<Row> = emptyList()

    /** The line that is selected. */
    var selected = 0
        private set

    init {
        setBackgroundColor(Ink.PANEL_SHADE)
        visibility = GONE
        title.setPadding(px(28f), 0, px(28f), 0)
        hint.setPadding(px(28f), px(10f), px(28f), 0)
        hint.setLineSpacing(px(6f).toFloat(), 1f)
        sheet.addView(title)
        sheet.addView(hint)
        sheet.addView(code, LinearLayout.LayoutParams(px(400f), px(400f)).apply { topMargin = px(36f); marginStart = px(28f) })
        sheet.addView(scroller, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = px(30f); bottomMargin = px(24f) })
        sheet.addView(
            text(25f, type.regular).apply {
                text = footer
                setTextColor(Ink.SOFT)
                setLineSpacing(px(6f).toFloat(), 1f)
                setPadding(px(28f), 0, px(28f), 0)
            },
        )
        addView(sheet, LayoutParams(px(760f), MATCH, Gravity.END))
    }

    val isShowing get() = visibility == VISIBLE

    /** Shows a page. [selected] is the line to start on, and [code] is for a phone to scan. */
    fun show(title: String, hint: String, rows: List<Row>, selected: Int, code: QrCode? = null) {
        this.code.show(code)
        this.title.text = title
        this.hint.text = hint
        this.hint.visibility = if (hint.isEmpty()) GONE else VISIBLE
        this.rows = rows
        while (list.childCount > rows.size) list.removeViewAt(list.childCount - 1)
        while (list.childCount < rows.size) {
            list.addView(RowView(), LinearLayout.LayoutParams(MATCH, px(ROW)).apply { bottomMargin = px(ROW_GAP) })
        }
        this.selected = selected.coerceIn(0, maxOf(0, rows.size - 1))
        paint()
        if (!isShowing) {
            visibility = VISIBLE
            alpha = 0f
            sheet.translationX = px(80f).toFloat()
            animate().alpha(1f).setDuration(Motion.PANEL)
            sheet.animate().translationX(0f).setDuration(Motion.PANEL).setInterpolator { Easing.FOCUS.at(it) }
        }
    }

    fun hide() {
        animate().cancel()
        sheet.animate().cancel()
        visibility = GONE
    }

    /** Up, Down, Left, Right and OK. Back is the owner's. */
    fun key(code: Int) {
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> select(selected - 1)
            KeyEvent.KEYCODE_DPAD_DOWN -> select(selected + 1)
            KeyEvent.KEYCODE_DPAD_LEFT -> rows.getOrNull(selected)?.change?.invoke(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> rows.getOrNull(selected)?.change?.invoke(1)
            else -> rows.getOrNull(selected)?.change?.invoke(OK)
        }
    }

    private fun select(index: Int) {
        if (index !in rows.indices) return
        selected = index
        paint()
    }

    private fun paint() {
        rows.forEachIndexed { i, row -> (list.getChildAt(i) as RowView).show(row, i == selected) }
        val row = px(ROW) + px(ROW_GAP)
        // After layout, so the first showing of a page can scroll too.
        scroller.post {
            val top = selected * row
            if (top < scroller.scrollY) scroller.scrollTo(0, top)
            if (top + row > scroller.scrollY + scroller.height) scroller.scrollTo(0, top + row - scroller.height)
        }
    }

    private fun px(size: Float) = Math.round(size * s)

    private fun text(size: Float, face: android.graphics.Typeface) = TextView(context).apply {
        typeface = face
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s)
        includeFontPadding = false
    }

    private inner class RowView : LinearLayout(context) {
        private val name = text(31f, type.regular).apply {
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        private val value = text(28f, type.regular).apply { isSingleLine = true }

        init {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(28f), 0, px(28f), 0)
            addView(name, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(value, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = px(24f) })
            background = GradientDrawable().apply { cornerRadius = px(24f).toFloat() }
        }

        fun show(row: Row, on: Boolean) {
            name.text = row.name
            value.text = row.value
            name.setTextColor(if (on) Ink.ON_WHITE else Ink.WHITE)
            value.setTextColor(if (on) Ink.ON_WHITE_SOFT else Ink.SOFT)
            (background as GradientDrawable).setColor(if (on) Ink.WHITE else Color.TRANSPARENT)
            isSelected = on
            contentDescription = "${row.name} ${row.value}"
        }
    }

    companion object {
        /** What [Row.change] gets when OK is pressed, as opposed to Left (-1) and Right (1). */
        const val OK = 0
        private const val ROW = 80f
        private const val ROW_GAP = 8f
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    }
}
