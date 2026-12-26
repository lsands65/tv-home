package dev.lsands.tvhome.tiles

/** What holding OK on a tile offers. [hint] says what will happen, before it does. No Android in here. */
enum class TileChoice(val label: String, val hint: String) {
    MOVE("Move", "Left or Right, then OK"),
    ADD("Add to dock", "At the end of the row"),
    FULL("Add to dock", "The dock is full"),
    REMOVE("Take off the dock", "It stays under More apps"),
    HIDE("Hide", "Settings can bring it back");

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
