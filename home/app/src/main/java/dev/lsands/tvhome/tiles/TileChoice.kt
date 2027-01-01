package dev.lsands.tvhome.tiles

/** What holding OK on a tile offers, and a [note] where that needs one. No Android in here. */
enum class TileChoice(val label: String, val note: String = "") {
    MOVE("Move"),
    ADD("Add to dock"),
    FULL("Add to dock", "The dock is full"),
    REMOVE("Take off the dock"),
    HIDE("Hide", "Bring it back in Settings");

    companion object {
        /**
         * The choices for [tile], none for the More apps button. [dock] is what the dock shows.
         * Settings cannot be hidden, because it is the way to everything that is.
         */
        fun of(tile: Tile, dock: List<Tile>, dockLimit: Int): List<TileChoice> {
            if (tile.kind == Tile.Kind.MORE) return emptyList()
            val docked = dock.any { it.key == tile.key }
            return listOfNotNull(
                MOVE.takeIf { docked && dock.size > 1 },
                if (docked) REMOVE else if (dock.size < dockLimit) ADD else FULL,
                HIDE.takeIf { tile.kind != Tile.Kind.SETTINGS },
            )
        }
    }
}
