package dev.lsands.tvhome.settings

import dev.lsands.tvhome.data.HdmiInput
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.scene.BackgroundChange
import dev.lsands.tvhome.saver.SaverShow
import dev.lsands.tvhome.saver.SaverWait
import dev.lsands.tvhome.tiles.Tile

/** The settings themselves: which lines there are, what they say and what they change. */
class SettingsPages(
    private val settings: HomeSettings,
    private val panel: SettingsPanel,
    private val owner: Owner,
) {
    /** What the panel needs from Home. */
    interface Owner {
        /** Every app and home tile, by name. */
        fun allTiles(): List<Tile>
        fun hdmiInputs(): List<HdmiInput>
        fun lookChanged()
        fun tilesChanged()
        fun openTvSettings()
        fun mayReadWatchList(): Boolean
        fun askForWatchList()
    }

    private enum class Page { MAIN, DOCK, HIDDEN }

    private var page = Page.MAIN
    private var inputs: List<HdmiInput> = emptyList()

    /** The Dock apps page keeps its order while it is open, so a line does not run away when it is ticked. */
    private var dockPageOrder: List<Tile> = emptyList()

    fun open() = openAt("Look")

    /** For the Steam tile before an input was chosen. */
    fun openAtSteamInput() = openAt(STEAM_INPUT)

    private fun openAt(name: String) {
        inputs = owner.hdmiInputs()
        showMain(name)
    }

    /** One page back. */
    fun back() {
        when (page) {
            Page.MAIN -> panel.hide()
            Page.DOCK -> showMain("Dock apps")
            Page.HIDDEN -> showMain("Hidden apps")
        }
    }

    private fun showMain(selected: String) {
        page = Page.MAIN
        val rows = listOfNotNull(
            Row("Dock apps", settings.dock.count { key -> owner.allTiles().any { it.key == key } }.toString()) { if (it >= 0) showDock(null) },
            Row("Hidden apps", settings.hidden.count { key -> owner.allTiles().any { it.key == key } }.toString()) { if (it >= 0) showHidden(0) },
            Row("Look", settings.look.label) {
                settings.look = Look.entries.cycle(settings.look, step(it))
                owner.lookChanged()
                showMain("Look")
            },
            Row(CHANGE, settings.change.label) {
                settings.change = BackgroundChange.entries.cycle(settings.change, step(it))
                showMain(CHANGE)
            },
            Row(SAVER, settings.saverWait.label) {
                settings.saverWait = SaverWait.entries.cycle(settings.saverWait, step(it))
                showMain(SAVER)
            },
            Row(SAVER_SHOW, settings.saverShow.label) {
                settings.saverShow = SaverShow.entries.cycle(settings.saverShow, step(it))
                showMain(SAVER_SHOW)
            },
            Row(STEAM_INPUT, inputs.firstOrNull { it.id == settings.steamInput }?.label ?: if (inputs.isEmpty()) "None found" else "Choose") {
                chooseInput(step(it))
                showMain(STEAM_INPUT)
            },
            // Only there until it is allowed. After that, there is nothing to choose.
            Row("Keep watching", "Allow") { if (it >= 0) owner.askForWatchList() }.takeIf { !owner.mayReadWatchList() },
            Row("TV settings") { if (it >= 0) owner.openTvSettings() },
        )
        panel.show("Settings", "", rows, rows.indexOfFirst { it.name == selected })
    }

    private fun chooseInput(by: Int) {
        if (inputs.isEmpty()) return
        val now = inputs.indexOfFirst { it.id == settings.steamInput }
        val next = if (now < 0) (if (by > 0) 0 else inputs.size - 1) else (now + by).mod(inputs.size)
        settings.steamInput = inputs[next].id
    }

    private fun showDock(selectedKey: String?) {
        if (page != Page.DOCK) {
            page = Page.DOCK
            val order = settings.dock
            dockPageOrder = owner.allTiles().sortedBy { order.indexOf(it.key).let { i -> if (i < 0) Int.MAX_VALUE else i } }
        }
        val dock = settings.dock.filter { key -> dockPageOrder.any { it.key == key } }
        // Moving a tile reorders the ticked lines, which stay together at the top.
        dockPageOrder = dock.mapNotNull { key -> dockPageOrder.firstOrNull { it.key == key } } +
            dockPageOrder.filter { it.key !in dock }
        val rows = dockPageOrder.map { tile ->
            val place = dock.indexOf(tile.key)
            Row(tile.label, if (place >= 0) "${place + 1}" else "") { by ->
                settings.dock =
                    if (by == SettingsPanel.OK) DockEdits.toggle(dock, tile.key, DOCK_LIMIT) else DockEdits.shift(dock, tile.key, by)
                if (tile.key in settings.dock) settings.hidden -= tile.key
                owner.tilesChanged()
                showDock(tile.key)
            }
        }
        panel.show(
            "Dock apps", "OK adds or removes, up to $DOCK_LIMIT. Left and Right move.",
            rows, dockPageOrder.indexOfFirst { it.key == selectedKey },
        )
    }

    private fun showHidden(selected: Int) {
        page = Page.HIDDEN
        val rows = owner.allTiles().filter { it.kind != Tile.Kind.SETTINGS }.mapIndexed { i, tile ->
            Row(tile.label, if (tile.key in settings.hidden) "Hidden" else "") {
                settings.hidden = if (tile.key in settings.hidden) settings.hidden - tile.key else settings.hidden + tile.key
                owner.tilesChanged()
                showHidden(i)
            }
        }
        panel.show("Hidden apps", "OK hides an app or shows it again.", rows, selected)
    }

    private fun step(by: Int) = if (by == SettingsPanel.OK) 1 else by

    companion object {
        /** One less than a full row, which leaves the More apps button its place. */
        const val DOCK_LIMIT = dev.lsands.tvhome.looks.Tiles.MAX_IN_ROW - 1
        private const val CHANGE = "Change background"
        private const val SAVER = "Start screensaver"
        private const val SAVER_SHOW = "Screensaver shows"
        private const val STEAM_INPUT = "Steam Deck input"
    }
}
