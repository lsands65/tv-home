package dev.lsands.tvhome.watch

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.TypedValue
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.TextView
import dev.lsands.tvhome.dock.Easing
import dev.lsands.tvhome.looks.Cards
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Type

/** The cards above the dock, for the app that is selected in it. The same few card views show every app's row. */
class WatchRowView(
    context: Context,
    type: Type,
    private val art: Art,
) : ViewGroup(context) {
    /** Where cards get their pictures. */
    interface Art {
        fun ready(address: String): Bitmap?
        fun fetch(address: String, onReady: () -> Unit)
    }

    private val s = Look.scaleFor(resources.displayMetrics.widthPixels)
    private val state = RowState(Cards.IN_VIEW)
    private val title = TextView(context).apply {
        typeface = type.medium
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, 30f * s)
        setShadowLayer(10f * s, 0f, s, Color.argb(153, 0, 0, 0))
        isSingleLine = true
        includeFontPadding = false
    }
    private val cards = List(WatchRows.MOST) { CardView(context, type).apply { visibility = INVISIBLE } }

    private var look = Look.SCENIC
    private var glass: Bitmap? = null
    private var row: WatchRow? = null
    private var shift = 0f
    private var shiftFrom = 0f
    private val focusFrom = FloatArray(cards.size)

    /** Whether the selection is on a card, not in the dock. */
    var isActive = false
        private set

    private val move = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = Motion.FOCUS.toLong()
        interpolator = LinearInterpolator()
        addUpdateListener { step(Easing.FOCUS.at(it.animatedValue as Float)) }
    }

    init {
        addView(title)
        cards.forEach(::addView)
        visibility = INVISIBLE
    }

    val selected: WatchCard? get() = if (isActive) row?.cards?.getOrNull(state.index) else null

    fun setLook(look: Look, glass: Bitmap?) {
        this.look = look
        this.glass = glass
        requestLayout()
        place()
    }

    /** Shows [row], or nothing. The same row again leaves everything as it is. */
    fun show(row: WatchRow?) {
        if (row == this.row) return
        val same = row != null && this.row != null && row.cards.firstOrNull()?.packageName == this.row!!.cards.firstOrNull()?.packageName
        this.row = row
        if (row == null || !same) isActive = false
        animate().cancel()
        if (row == null) {
            animate().alpha(0f).setDuration(120).withEndAction { visibility = INVISIBLE }
            return
        }
        val index = state.index
        state.set(row.cards.size)
        if (same && isActive) state.move(index)
        title.text = row.title
        cards.forEachIndexed { i, view ->
            val card = row.cards.getOrNull(i)
            view.visibility = if (card == null) INVISIBLE else VISIBLE
            if (card != null) {
                view.bind(card)
                view.setArt(card.art?.let(art::ready))
            }
        }
        place()
        fetchArt(row)
        visibility = VISIBLE
        if (!same) appear() else fadeIn()
    }

    /** Comes in from just below, if there is anything to show. */
    fun appear() {
        if (row == null) return
        alpha = 0f
        translationY = 18f * s
        fadeIn()
    }

    private fun fadeIn() {
        animate().alpha(1f).translationY(0f).setDuration(Motion.PANEL).setInterpolator { Easing.FOCUS.at(it) }.withEndAction(null)
    }

    private fun fetchArt(row: WatchRow) = row.cards.forEachIndexed { i, card ->
        val address = card.art ?: return@forEachIndexed
        art.fetch(address) { if (this.row === row) cards[i].setArt(art.ready(address)) }
    }

    /** Up from the dock. False when there is nothing to go to. */
    fun enter(): Boolean {
        if (row == null || isActive) return false
        isActive = true
        run()
        return true
    }

    fun leave(): Boolean {
        if (!isActive) return false
        isActive = false
        run()
        return true
    }

    fun move(by: Int) {
        if (isActive && state.move(by)) {
            layGlass()
            run()
        }
    }

    /** Jumps to rest. */
    fun settle() {
        move.cancel()
        animate().cancel()
        alpha = 1f
        translationY = 0f
        visibility = if (row == null) INVISIBLE else VISIBLE
        place()
    }

    private fun run() {
        move.cancel()
        aim()
        move.start()
    }

    private fun place() {
        aim()
        step(1f)
        layGlass()
    }

    private fun aim() {
        shiftFrom = shift
        cards.forEachIndexed { i, view -> focusFrom[i] = view.focus }
    }

    private fun step(progress: Float) {
        shift = shiftFrom + (state.scroll - shiftFrom) * progress
        val start = rowStart()
        cards.forEachIndexed { i, view ->
            val slot = i - shift
            view.translationX = (start + slot * STEP - Cards.MARGIN) * s
            // Cards past either end fade as they leave the row.
            view.alpha = (1 - maxOf(-slot, slot - (Cards.IN_VIEW - 1))).coerceIn(0f, 1f)
            val target = if (isActive && i == state.index) 1f else 0f
            view.focus = focusFrom[i] + (target - focusFrom[i]) * progress
        }
        title.translationX = start * s
    }

    private fun rowStart() = look.dock.left ?: ((Look.WIDTH - (state.shown * STEP - Cards.GAP)) / 2)

    private fun layGlass() {
        val width = resources.displayMetrics.widthPixels
        cards.forEachIndexed { i, view ->
            if (view.visibility == VISIBLE) view.setGlass(glass, width, rowStart() + (i - state.scroll) * STEP, top(look))
        }
    }

    /** Its cards do not overlap, so fading the row needs no copy of the screen. */
    override fun hasOverlappingRendering() = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        cards.forEach { it.measure(free, free) }
        title.measure(
            MeasureSpec.makeMeasureSpec((600 * s).toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec((40 * s).toInt(), MeasureSpec.EXACTLY),
        )
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val cardTop = ((top(look) - Cards.MARGIN) * s).toInt()
        cards.forEach { it.layout(0, cardTop, it.measuredWidth, cardTop + it.measuredHeight) }
        val titleTop = ((top(look) - Cards.TITLE_ABOVE) * s).toInt()
        title.layout(0, titleTop, title.measuredWidth, titleTop + title.measuredHeight)
    }

    private fun top(look: Look) = look.dock.top - Cards.ABOVE_DOCK

    private companion object {
        const val STEP = Cards.WIDTH + Cards.GAP
    }
}
