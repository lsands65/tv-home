package dev.lsands.tvhome.settings

/** One line of the settings panel. [change] gets -1 from Left, 1 from Right and 0 from OK. */
class Row(val name: String, val value: String = "", val change: (Int) -> Unit)

/** Edits to the dock, from the Dock apps page and from the menu of a tile. */
object DockEdits {
    /** Adds [key] at the end, or takes it out. Does nothing when the dock is full. */
    fun toggle(dock: List<String>, key: String, limit: Int): List<String> = when {
        key in dock -> dock - key
        dock.size >= limit -> dock
        else -> dock + key
    }

    /** Moves [key] earlier or later. */
    fun shift(dock: List<String>, key: String, by: Int): List<String> {
        val from = dock.indexOf(key)
        val to = from + by
        if (from < 0 || to !in dock.indices) return dock
        return dock.toMutableList().apply { add(to, removeAt(from)) }
    }

    /**
     * Moves [key] past its neighbour in [shown], which is the part of the [saved] dock that is on screen. The rest,
     * hidden or not installed right now, keeps its place in the order.
     */
    fun slide(saved: List<String>, shown: List<String>, key: String, by: Int): List<String> {
        val from = shown.indexOf(key)
        val neighbour = shown.getOrNull(from + by)
        if (from < 0 || by == 0 || neighbour == null) return saved
        return (saved - key).toMutableList().apply { add(indexOf(neighbour) + if (by > 0) 1 else 0, key) }
    }
}

fun <T> List<T>.cycle(current: T, by: Int): T = this[(indexOf(current) + by).mod(size)]
