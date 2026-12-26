package dev.lsands.tvhome.dock

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.TextView
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Tiles
import dev.lsands.tvhome.looks.Type
import dev.lsands.tvhome.tiles.Arrangement
import dev.lsands.tvhome.tiles.Tile
import dev.lsands.tvhome.tiles.TileArt
import dev.lsands.tvhome.tiles.TileView

/**
 * The dock, and the other apps that take its place. Every tile keeps its view, so moving the selection creates
 * nothing. One animator drives every movement: each starts from where things are, so a press in the middle of
 * an animation bends it instead of making it jump or queue.
 */
class DockView(context: Context, type: Type) : ViewGroup(context) {
    private val s = Look.scaleFor(resources.displayMetrics.widthPixels)
    private val state = DockState(Tiles.MAX_IN_ROW)
    private val art = TileArt(s)
    private var look = Look.SCENIC
    private var plan = DockPlan(state, look.dock.left)

    private val band = BandView(context)
    private val label = TextView(context).apply {
        typeface = type.medium
        setTextColor(Color.WHITE)
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 30f * s)
        setShadowLayer(10f * s, 0f, s, Color.argb(153, 0, 0, 0))
        gravity = Gravity.CENTER
        isSingleLine = true
        includeFontPadding = false
    }
    private val button = Track(TileView(context, art).apply { bind(Tile.MORE) })
    private var dockTracks: List<Track> = emptyList()
    private var moreTracks: List<Track> = emptyList()

    private var morphing = false
    private var bandFrom = 0f
    private var bandTo = 0f
    private var turnFrom = 0f
    private val clock = ValueAnimator().apply {
        interpolator = LinearInterpolator()
        addUpdateListener { step(it.animatedValue as Float) }
    }

    val selected get() = state.selected
    val isOpen get() = state.isOpen

    /** The dock's tiles, also while the other apps are in its place. */
    val tiles get() = state.dock

    /** The middle of the selected tile once it is at rest, on a 1920-wide screen. */
    val selectedCenter get() = plan.selectedCenter

    /** The selected tile's name, which makes room for the menu. */
    var isNamed = true
        set(value) {
            field = value
            label.visibility = if (value) VISIBLE else INVISIBLE
        }

    init {
        clipChildren = true
        addView(band)
        addView(label)
        addView(button.view)
    }

    fun setLook(look: Look) {
        if (look == this.look) return
        this.look = look
        plan = DockPlan(state, look.dock.left)
        band.visibility = if (look.dock.glass) VISIBLE else INVISIBLE
        requestLayout()
        settle()
    }

    fun setGlass(bitmap: Bitmap?) = band.setGlass(bitmap, resources.displayMetrics.widthPixels)

    fun setTiles(arrangement: Arrangement) {
        state.set(arrangement)
        fill()
        settle()
    }

    /** The same, but every tile travels to its new place. [closeOn] is the tile to bring the dock back on, if any. */
    fun changeTiles(arrangement: Arrangement, closeOn: String? = null) {
        val wasOpen = state.isOpen
        state.set(arrangement)
        if (closeOn != null) state.closeOn(closeOn)
        fill()
        animate(morph = state.isOpen != wasOpen)
    }

    /** A tile keeps its view, also when it goes from one row to the other. */
    private fun fill() {
        val old = (dockTracks + moreTracks).associateByTo(HashMap()) { it.view.tile?.key }
        fun tracksFor(tiles: List<Tile>) = tiles.map { tile ->
            val track = old.remove(tile.key) ?: Track(TileView(context, art)).also { addView(it.view) }
            track.apply { view.bind(tile) }
        }
        dockTracks = tracksFor(state.dock)
        moreTracks = tracksFor(state.more)
        for (gone in old.values) removeView(gone.view)
    }

    /** False while the selection is somewhere else, which leaves the dock without a ring. */
    var isActive = true
        set(value) {
            if (field == value) return
            field = value
            animate(morph = false)
        }

    /** Left or right. */
    fun move(by: Int) {
        if (state.move(by)) animate(morph = false)
    }

    fun open() {
        if (state.open()) animate(morph = true)
    }

    fun close() {
        if (state.close()) animate(morph = true)
    }

    fun reset() {
        val wasOpen = state.isOpen
        state.reset()
        animate(morph = wasOpen)
    }

    /** Jumps to rest, so nothing keeps moving behind another app. */
    fun settle() {
        clock.cancel()
        aim(morph = false)
        step(Float.MAX_VALUE)
        band.stop()
    }

    private fun animate(morph: Boolean) {
        clock.cancel()
        aim(morph)
        val length = if (morph) {
            Motion.MORPH + maxOf(
                dockTracks.maxOfOrNull { it.delay } ?: 0f, moreTracks.maxOfOrNull { it.delay } ?: 0f, Motion.LABEL_HIDDEN,
            )
        } else {
            Motion.FOCUS
        }
        clock.setFloatValues(0f, length)
        clock.duration = length.toLong()
        clock.start()
    }

    private fun aim(morph: Boolean) {
        morphing = morph
        dockTracks.forEachIndexed { i, it -> it.aim(rest(plan.dockTile(i)), if (morph) plan.dockDelay(i) else 0f) }
        moreTracks.forEachIndexed { i, it -> it.aim(plan.moreTile(i), if (morph) plan.moreDelay(i) else 0f) }
        button.aim(rest(plan.button()), 0f)
        bandFrom = band.from
        bandTo = band.to
        turnFrom = button.view.turn
        if (morph) label.alpha = 0f
        label.text = if (state.isOpen && state.selected.kind == Tile.Kind.MORE) "Back to dock" else state.selected.label
        label.translationX = plan.selectedCenter * s - LABEL_WIDTH * s / 2
    }

    private fun rest(pose: Pose) = if (isActive || pose.focus == 0f) pose else pose.copy(scale = 1f, focus = 0f)

    private fun step(time: Float) {
        dockTracks.forEach { it.step(time, morphing) }
        moreTracks.forEach { it.step(time, morphing) }
        button.step(time, morphing)

        val bandTime = if (morphing) Motion.MORPH else Motion.FOCUS
        val band = Easing.BAND.at(time / bandTime)
        this.band.setEdges(
            mix(bandFrom, plan.rowStart - Tiles.BAND_PADDING, band),
            mix(bandTo, plan.rowEnd + Tiles.BAND_PADDING, band),
        )
        button.view.turn = mix(turnFrom, if (state.isOpen) 1f else 0f, Easing.GLYPH.at(time / Motion.MORPH_GLYPH))
        label.alpha = if (morphing) ((time - Motion.LABEL_HIDDEN) / Motion.LABEL_FADE).coerceIn(0f, 1f) else 1f
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (i in 0 until childCount) getChildAt(i).takeIf { it is TileView }?.measure(free, free)
        band.measure(exactly(BAND_WIDTH), exactly(Tiles.SIZE + 2 * Tiles.BAND_PADDING))
        label.measure(exactly(LABEL_WIDTH), exactly(LABEL_HEIGHT))
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
    }

    private fun exactly(size: Float) = MeasureSpec.makeMeasureSpec((size * s).toInt(), MeasureSpec.EXACTLY)

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val top = look.dock.top
        for (i in 0 until childCount) {
            val view = getChildAt(i)
            when (view) {
                band -> place(view, (Look.WIDTH - BAND_WIDTH) / 2, top - Tiles.BAND_PADDING)
                label -> place(view, 0f, top - look.dock.labelAbove)
                else -> place(view, 0f, top - Tiles.MARGIN)
            }
        }
    }

    private fun place(view: android.view.View, x: Float, y: Float) {
        val left = (x * s).toInt()
        val top = (y * s).toInt()
        view.layout(left, top, left + view.measuredWidth, top + view.measuredHeight)
    }

    /** One tile's journey from where it was to where it belongs. */
    private class Track(val view: TileView) {
        private var from = view.pose
        private var to = view.pose
        var delay = 0f
            private set

        fun aim(target: Pose, delay: Float) {
            from = view.pose
            to = target
            // Tiles that are not seen and will not be seen go straight to their place.
            if (from.alpha <= 0f && to.alpha <= 0f) from = target
            this.delay = delay
        }

        fun step(time: Float, morph: Boolean) {
            val t = time - delay
            val move = if (morph) Easing.MORPH.at(t / Motion.MORPH) else Easing.FOCUS.at(t / Motion.FOCUS)
            val fade = Easing.FOCUS.at(t / if (morph) Motion.MORPH_FADE else Motion.FOCUS)
            view.apply(
                x = mix(from.x, to.x, move),
                scale = mix(from.scale, to.scale, move),
                alpha = mix(from.alpha, to.alpha, fade),
                focus = mix(from.focus, to.focus, fade),
            )
        }
    }

    private companion object {
        const val LABEL_WIDTH = 400f
        const val LABEL_HEIGHT = 40f

        /** Wide enough for a full row and the overshoot. */
        const val BAND_WIDTH = Tiles.MAX_IN_ROW * Tiles.STEP + 2 * Tiles.BAND_PADDING + 80f

        fun mix(a: Float, b: Float, t: Float) = if (t >= 1f) b else a + (b - a) * t
    }
}
