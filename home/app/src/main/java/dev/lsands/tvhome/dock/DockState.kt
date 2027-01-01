package dev.lsands.tvhome.dock

import dev.lsands.tvhome.tiles.Arrangement
import dev.lsands.tvhome.tiles.Tile

/**
 * Which row is showing and which tile is selected. No Android in here, so all of it is unit tested.
 *
 * The dock row is the dock's tiles and then the More button. When [isOpen], the row is the other apps and the
 * same button, which now closes it.
 */
class DockState(private val rowLimit: Int) {
    var dock: List<Tile> = emptyList()
        private set
    var more: List<Tile> = emptyList()
        private set
    var isOpen = false
        private set

    private var dockIndex = 0
    private var moreIndex = 0

    /** The first of the other apps that is in view, when there are more than fit. */
    var scroll = 0
        private set

    private val moreInView get() = minOf(more.size, rowLimit - 1)

    /** Tiles in the row that is showing, with the More button. */
    val rowSize get() = if (isOpen) moreInView + 1 else dock.size + 1

    /** Where the selected tile is in the row that is showing. */
    val slot get() = if (!isOpen) dockIndex else if (moreIndex == more.size) moreInView else moreIndex - scroll

    val selected: Tile
        get() = if (isOpen) more.getOrElse(moreIndex) { Tile.MORE } else dock.getOrElse(dockIndex) { Tile.MORE }

    /** Whether the app at [index] behind More apps is one of those in view. */
    fun inView(index: Int) = index in scroll until scroll + moreInView

    /** Replaces the tiles, keeping the same one selected if it is still there. */
    fun set(arrangement: Arrangement) {
        val key = selected.key
        val wasOpen = isOpen
        val onButton = selected.kind == Tile.Kind.MORE && (dock.isNotEmpty() || isOpen)
        dock = arrangement.dock
        more = arrangement.more
        if (isOpen && more.isEmpty()) isOpen = false
        dockIndex = place(dock, key, onButton || wasOpen, dockIndex)
        moreIndex = place(more, key, onButton, moreIndex)
        keepInView()
    }

    private fun place(tiles: List<Tile>, key: String, onButton: Boolean, old: Int): Int {
        val same = tiles.indexOfFirst { it.key == key }
        return if (same >= 0) same else if (onButton) tiles.size else old.coerceIn(0, maxOf(0, tiles.size - 1))
    }

    /** Moves the selection. False at the end of the row. */
    fun move(by: Int): Boolean {
        val last = if (isOpen) more.size else dock.size
        val old = if (isOpen) moreIndex else dockIndex
        val new = (old + by).coerceIn(0, last)
        if (isOpen) moreIndex = new else dockIndex = new
        keepInView()
        return new != old
    }

    /** Shows the other apps, on the one beside the button. False if there are none. */
    fun open(): Boolean {
        if (isOpen || more.isEmpty()) return false
        isOpen = true
        moreIndex = more.size - 1
        keepInView()
        return true
    }

    /** Brings the dock back, on the More button. */
    fun close(): Boolean {
        if (!isOpen) return false
        isOpen = false
        dockIndex = dock.size
        return true
    }

    /** Brings the dock back, on the tile with [key]. */
    fun closeOn(key: String) {
        isOpen = false
        dockIndex = dock.indexOfFirst { it.key == key }.takeIf { it >= 0 } ?: dock.size
    }

    /** What pressing Home does: the dock, on its first tile. */
    fun reset() {
        isOpen = false
        dockIndex = 0
    }

    private fun keepInView() {
        val target = moreIndex.coerceAtMost(maxOf(0, more.size - 1))
        scroll = scroll.coerceIn(target - moreInView + 1, maxOf(target, target - moreInView + 1))
            .coerceIn(0, maxOf(0, more.size - moreInView))
    }
}
