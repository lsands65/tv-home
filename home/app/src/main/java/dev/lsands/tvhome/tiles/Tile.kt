package dev.lsands.tvhome.tiles

import android.graphics.Bitmap

/** Something in the dock or behind More apps. [key] is what the TV's settings remember it by. */
data class Tile(val key: String, val label: String, val kind: Kind, val icon: Bitmap? = null) {
    enum class Kind { APP, STEAM, SETTINGS, SAVER, ART, MORE }

    /** The app's package, for [Kind.APP]. */
    val packageName get() = key

    companion object {
        /** Home's own tiles, apart from the More apps button. */
        val OWN get() = listOf(STEAM, SETTINGS, SAVER, ART)

        val STEAM = Tile("home:steam", "Steam Deck", Kind.STEAM)
        val SETTINGS = Tile("home:settings", "Settings", Kind.SETTINGS)
        val SAVER = Tile("home:screensaver", "Screensaver", Kind.SAVER)
        val ART = Tile("home:art", "Art mode", Kind.ART)
        val MORE = Tile("home:more", "More apps", Kind.MORE)
    }
}

/** Which tiles go where. */
data class Arrangement(val dock: List<Tile>, val more: List<Tile>) {
    companion object {
        /**
         * Puts [apps] and Home's own tiles in the order of [dockKeys]. Everything else that is not hidden goes
         * behind More apps, by name. Settings can be left out of the dock but is always reachable.
         */
        fun of(apps: List<Tile>, dockKeys: List<String>, hidden: Set<String>, dockLimit: Int): Arrangement {
            val all = (apps + Tile.OWN).associateBy { it.key }
            val dock = dockKeys.distinct().filter { it !in hidden }.mapNotNull { all[it] }.take(dockLimit)
            val docked = dock.mapTo(HashSet()) { it.key }
            val more = all.values
                .filter { it.key !in docked && (it.key !in hidden || it.kind == Tile.Kind.SETTINGS) }
                .sortedBy { it.label.lowercase() }
            return Arrangement(dock, more)
        }
    }
}
