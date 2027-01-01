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

    private var travel = Travel.FOCUS
    private var bandAlphaFrom = 1f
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

    enum class Mode {
        PLAIN,

        /** The selected tile has its menu open, and the others step back. */
        MENU,

        /** The selected tile can be moved, and the others jiggle. */
        MOVING,
    }

    var mode = Mode.PLAIN
        set(value) {
            if (field == value) return
            field = value
            label.visibility = if (value == Mode.PLAIN) VISIBLE else INVISIBLE
            jiggle()
            animate(Travel.SPRING)
        }

    /** OK is down on the selected tile. */
    var isHeld = false
        set(value) {
            if (field == value) return
            field = value
            animate(Travel.SPRING)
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
        animate(if (state.isOpen != wasOpen) Travel.MORPH else Travel.SPRING)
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
        jiggle()
    }

    private fun jiggle() = dockTracks.forEachIndexed { i, track ->
        track.view.jiggle(mode == Mode.MOVING && track.view.tile?.key != state.selected.key, i)
    }

    /** False while the selection is somewhere else, which leaves the dock without a ring. */
    var isActive = true
        set(value) {
            if (field == value) return
            field = value
            animate(Travel.FOCUS)
        }

    /** How large the selected tile is, next to its usual size. */
    var pop = 1f
        set(value) {
            field = value
            val key = state.selected.key
            for (track in dockTracks + moreTracks + button) track.view.pop = if (track.view.tile?.key == key) value else 1f
        }

    /** Left or right. */
    fun move(by: Int) {
        if (state.move(by)) animate(Travel.FOCUS)
    }

    fun open() {
        if (state.open()) animate(Travel.MORPH)
    }

    fun close() {
        if (state.close()) animate(Travel.MORPH)
    }

    fun reset() {
        val wasOpen = state.isOpen
        state.reset()
        animate(if (wasOpen) Travel.MORPH else Travel.FOCUS)
    }

    /** Jumps to rest, so nothing keeps moving behind another app. */
    fun settle() {
        isHeld = false
        clock.cancel()
        aim(Travel.FOCUS)
        step(Float.MAX_VALUE)
        band.stop()
    }

    private fun animate(travel: Travel) {
        clock.cancel()
        aim(travel)
        val length = if (travel == Travel.MORPH) {
            Motion.MORPH + maxOf(
                dockTracks.maxOfOrNull { it.delay } ?: 0f, moreTracks.maxOfOrNull { it.delay } ?: 0f, Motion.LABEL_HIDDEN,
            )
        } else {
            travel.length
        }
        clock.setFloatValues(0f, length)
        clock.duration = length.toLong()
        clock.start()
    }

    private fun aim(travel: Travel) {
        this.travel = travel
        val morph = travel == Travel.MORPH
        bandAlphaFrom = band.alpha
        dockTracks.forEachIndexed { i, it -> it.aim(rest(plan.dockTile(i)), if (morph) plan.dockDelay(i) else 0f) }
        moreTracks.forEachIndexed { i, it -> it.aim(rest(plan.moreTile(i)), if (morph) plan.moreDelay(i) else 0f) }
        button.aim(rest(plan.button()), 0f)
        bandFrom = band.from
        bandTo = band.to
        turnFrom = button.view.turn
        if (morph) label.alpha = 0f
        label.text = if (state.isOpen && state.selected.kind == Tile.Kind.MORE) "Back to dock" else state.selected.label
        label.translationX = plan.selectedCenter * s - LABEL_WIDTH * s / 2
    }

    /** The pose, given what is going on. */
    private fun rest(pose: Pose) = when {
        pose.alpha == 0f -> pose
        pose.focus == 0f -> if (mode == Mode.MENU) pose.copy(alpha = Tiles.DIMMED) else pose
        !isActive -> pose.copy(scale = 1f, focus = 0f)
        isHeld -> pose.copy(scale = pose.scale * Tiles.HELD_SCALE)
        // The ring is on the menu now.
        mode == Mode.MENU -> pose.copy(focus = 0f)
        else -> pose
    }

    private fun step(time: Float) {
        val morphing = travel == Travel.MORPH
        dockTracks.forEach { it.step(time, travel) }
        moreTracks.forEach { it.step(time, travel) }
        button.step(time, travel)

        this.band.alpha = mix(bandAlphaFrom, if (mode == Mode.MENU) Tiles.DIMMED else 1f, Easing.FOCUS.at(time / Motion.FOCUS))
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

    /** The kinds of movement: along the row, between the rows, and with a bounce. */
    private enum class Travel(val curve: Curve, val length: Float, val fade: Float) {
        FOCUS(Easing.FOCUS, Motion.FOCUS, Motion.FOCUS),
        MORPH(Easing.MORPH, Motion.MORPH, Motion.MORPH_FADE),
        SPRING(Spring, Motion.SPRING, Motion.FOCUS),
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

        fun step(time: Float, travel: Travel) {
            val t = time - delay
            val move = travel.curve.at(t / travel.length)
            val fade = Easing.FOCUS.at(t / travel.fade)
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

        fun mix(a: Float, b: Float, t: Float) = if (t == 1f) b else a + (b - a) * t
    }
}
