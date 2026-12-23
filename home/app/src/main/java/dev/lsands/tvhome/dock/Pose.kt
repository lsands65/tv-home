package dev.lsands.tvhome.dock

import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Tiles

/** Where one tile is and how it looks at a moment. [x] is its left edge on a 1920-wide screen. */
data class Pose(val x: Float, val scale: Float, val alpha: Float, val focus: Float)

/** The poses of the dock at rest. Animations run from wherever the tiles are now to these. */
class DockPlan(private val state: DockState, private val left: Float?) {
    /** Left edge of a row of [count] tiles: centered, unless the look pins it. */
    fun rowStart(count: Int) = left ?: ((1920f - (count * Tiles.STEP - Tiles.GAP)) / 2)

    val rowStart get() = rowStart(state.rowSize)
    val rowEnd get() = rowStart + state.rowSize * Tiles.STEP - Tiles.GAP
    val selectedCenter get() = rowStart + state.slot * Tiles.STEP + Tiles.SIZE / 2

    private val buttonInDock get() = rowStart(state.dock.size + 1) + state.dock.size * Tiles.STEP

    fun dockTile(index: Int): Pose {
        val x = rowStart(state.dock.size + 1) + index * Tiles.STEP
        return if (state.isOpen) Pose(x - Motion.LEAVE_DISTANCE, Motion.LEAVE_SCALE, 0f, 0f) else shown(x, state.slot == index)
    }

    fun moreTile(index: Int): Pose = when {
        !state.isOpen -> Pose(buttonInDock, Motion.ENTER_SCALE, 0f, 0f)
        state.inView(index) -> {
            val slot = index - state.scroll
            shown(rowStart + slot * Tiles.STEP, state.slot == slot)
        }
        index < state.scroll -> Pose(rowStart - Tiles.STEP / 2, Motion.LEAVE_SCALE, 0f, 0f)
        else -> Pose(rowEnd - Tiles.SIZE - Tiles.STEP / 2, Motion.LEAVE_SCALE, 0f, 0f)
    }

    fun button(): Pose = shown(rowStart + (state.rowSize - 1) * Tiles.STEP, state.slot == state.rowSize - 1)

    fun dockDelay(index: Int) =
        if (state.isOpen) (state.dock.size - 1 - index) * Motion.LEAVE_STAGGER
        else Motion.RETURN_DELAY + index * Motion.RETURN_STAGGER

    fun moreDelay(index: Int): Float {
        val slot = (index - state.scroll).coerceIn(0, Tiles.MAX_IN_ROW)
        return if (state.isOpen) Motion.ENTER_DELAY + slot * Motion.ENTER_STAGGER
        else (Tiles.MAX_IN_ROW - 1 - slot).coerceAtMost(state.more.size - 1).coerceAtLeast(0) * Motion.GO_STAGGER
    }

    private fun shown(x: Float, selected: Boolean) =
        if (selected) Pose(x, Tiles.FOCUS_SCALE, 1f, 1f) else Pose(x, 1f, 1f, 0f)
}
