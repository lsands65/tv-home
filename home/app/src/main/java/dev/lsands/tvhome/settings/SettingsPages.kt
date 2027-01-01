package dev.lsands.tvhome.settings

import dev.lsands.tvhome.art.ArtDim
import dev.lsands.tvhome.art.ArtPace
import dev.lsands.tvhome.art.ArtShow
import dev.lsands.tvhome.art.ArtStay
import dev.lsands.tvhome.data.HdmiInput
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Mat
import dev.lsands.tvhome.photos.PhotoPage
import dev.lsands.tvhome.photos.Photos
import dev.lsands.tvhome.photos.QrCode
import dev.lsands.tvhome.scene.BackgroundChange
import dev.lsands.tvhome.saver.SaverShow
import dev.lsands.tvhome.saver.SaverWait
import dev.lsands.tvhome.tiles.Tile
import dev.lsands.tvhome.update.Channel
import dev.lsands.tvhome.update.Updater

/** The settings themselves: which lines there are, what they say and what they change. */
class SettingsPages(
    private val settings: HomeSettings,
    private val panel: SettingsPanel,
    private val photos: Photos,
    private val updater: Updater,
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

        /** Opens the TV's own page where a person allows TV Home to install its updates. */
        fun askForUpdates()

        /** Asks for the Deck's network address, and calls [done] after it was saved. */
        fun askForDeckAddress(done: () -> Unit)

        /** Runs [action] on the main thread. */
        fun later(action: () -> Unit)
        fun mayReadWatchList(): Boolean
        fun askForWatchList()
    }

    private enum class Page { MAIN, DOCK, HIDDEN, SAVER, ART, PHOTOS, UPDATES }

    private var page = Page.MAIN
    private var inputs: List<HdmiInput> = emptyList()

    /** The Dock apps page keeps its order while it is open, so a line does not run away when it is ticked. */
    private var dockPageOrder: List<Tile> = emptyList()

    /** Phones can add photos while this is there, which is as long as its page is on screen. */
    private var photoPage: PhotoPage? = null
    private var photoCode: QrCode? = null

    fun open() = openAt("Look")

    /** For the Steam tile before an input was chosen. */
    fun openAtSteamInput() = openAt(STEAM_INPUT)

    private fun openAt(name: String) {
        inputs = owner.hdmiInputs()
        showMain(name)
    }

    fun close() {
        closePhotoPage()
        panel.hide()
    }

    /** One page back. */
    fun back() {
        when (page) {
            Page.MAIN -> close()
            Page.DOCK -> showMain("Dock apps")
            Page.HIDDEN -> showMain("Hidden apps")
            Page.SAVER -> showMain(SAVER)
            Page.ART -> showMain(ART)
            Page.UPDATES -> showMain(UPDATES)
            Page.PHOTOS -> {
                closePhotoPage()
                showSaver(PHOTOS)
            }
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
            Row(SAVER, if (settings.saverWait == SaverWait.NEVER) "Never" else settings.saverShow.label) { if (it >= 0) showSaver(SAVER_WAIT) },
            Row(ART, settings.artShow.label) { if (it >= 0) showArt(0) },
            Row(STEAM_INPUT, inputs.firstOrNull { it.id == settings.steamInput }?.label ?: if (inputs.isEmpty()) "None found" else "Choose") {
                chooseInput(step(it))
                showMain(STEAM_INPUT)
            },
            Row(DECK_ADDRESS, settings.deckAddress ?: "Not set") {
                if (it >= 0) owner.askForDeckAddress { if (page == Page.MAIN && panel.isShowing) showMain(DECK_ADDRESS) }
            },
            // Only there until it is allowed. After that, there is nothing to choose.
            Row("Keep watching", "Allow") { if (it >= 0) owner.askForWatchList() }.takeIf { !owner.mayReadWatchList() },
            Row(UPDATES, settings.channel.label) { if (it >= 0) showUpdates(0) },
            Row("TV settings") { if (it >= 0) owner.openTvSettings() },
        )
        panel.show("Settings", "", rows, rows.indexOfFirst { it.name == selected })
    }

    private fun showSaver(selected: String) {
        page = Page.SAVER
        val rows = listOf(
            Row(SAVER_WAIT, settings.saverWait.label) {
                settings.saverWait = SaverWait.entries.cycle(settings.saverWait, step(it))
                showSaver(SAVER_WAIT)
            },
            Row(SAVER_SHOW, settings.saverShow.label) {
                settings.saverShow = SaverShow.entries.cycle(settings.saverShow, step(it))
                showSaver(SAVER_SHOW)
            },
            Row(PHOTOS, photos.files().size.toString()) { if (it >= 0) openPhotos() },
        )
        panel.show(SAVER, "", rows, rows.indexOfFirst { it.name == selected })
    }

    private fun showArt(selected: Int) {
        page = Page.ART
        val rows = listOf(
            Row("Paintings", settings.artShow.label) {
                settings.artShow = ArtShow.entries.cycle(settings.artShow, step(it))
                showArt(0)
            },
            Row("Each one stays", settings.artPace.label) {
                settings.artPace = ArtPace.entries.cycle(settings.artPace, step(it))
                showArt(1)
            },
            Row("Mat border", settings.artMat.label) {
                settings.artMat = Mat.entries.cycle(settings.artMat, step(it))
                showArt(2)
            },
            Row("Dim in the evening", settings.artDim.label) {
                settings.artDim = ArtDim.entries.cycle(settings.artDim, step(it))
                showArt(3)
            },
            Row("Keep the TV on", settings.artStay.label) {
                settings.artStay = ArtStay.entries.cycle(settings.artStay, step(it))
                showArt(4)
            },
        )
        val saved = when (val count = settings.favorites.size) {
            0 -> if (settings.artShow == ArtShow.FAVORITES) "No favorites yet, so this week's paintings show." else "No favorites yet."
            1 -> "1 favorite."
            else -> "$count favorites."
        }
        panel.show(ART, "Starts from its tile in More apps. There, Left and Right browse and OK saves a favorite.\n$saved", rows, selected)
    }

    private fun showUpdates(selected: Int) {
        page = Page.UPDATES
        val ready = updater.isReady
        val rows = listOfNotNull(
            Row("Versions", settings.channel.label) {
                settings.channel = Channel.entries.cycle(settings.channel, step(it))
                updater.channelChanged()
            },
            Row(if (ready) "Install now" else "Check now", updater.status) {
                if (it == SettingsPanel.OK) {
                    if (ready) updater.install(true) else updater.check(true)
                }
            },
            // Only there until it is allowed. After that, there is nothing to choose.
            Row("Install by themselves", "Allow") { if (it >= 0) owner.askForUpdates() }.takeIf { !updater.isAllowed },
        )
        val about = when (settings.channel) {
            Channel.STABLE -> "Finished versions only."
            Channel.BETA -> "New versions while they are still being tested. After a change to Stable, this version stays until a newer stable one is out."
        }
        val how = if (updater.isAllowed) "Updates install by themselves when you leave Home."
        else "The TV has to allow that updates install by themselves."
        panel.show(UPDATES, "$about\n$how", rows, selected)
    }

    /** The updater has news. */
    fun updatesChanged() {
        if (panel.isShowing && page == Page.UPDATES) showUpdates(panel.selected)
    }

    private fun openPhotos() {
        val host = PhotoPage.homeAddress()
        if (host != null) {
            // It calls from its own thread, and maybe after the page was left.
            val opened = PhotoPage(photos, host) { owner.later { if (page == Page.PHOTOS && photoPage != null) showPhotos(false) } }
            photoPage = opened
            photoCode = opened.open()?.let(::QrCode)
        }
        showPhotos(false)
    }

    private fun closePhotoPage() {
        photoPage?.close()
        photoPage = null
        photoCode = null
    }

    /** [sure] is after the first press on Remove, which takes two. */
    private fun showPhotos(sure: Boolean) {
        page = Page.PHOTOS
        val count = photos.files().size
        val rows = listOfNotNull(
            Row("Remove all photos", if (sure) "Press OK again" else "") {
                if (it == SettingsPanel.OK && sure) photos.clear()
                showPhotos(it == SettingsPanel.OK && !sure)
            }.takeIf { count > 0 },
        )
        val news = when (count) {
            0 -> "No photos on this TV yet."
            1 -> "1 photo on this TV."
            else -> "$count photos on this TV."
        }
        val how = if (photoCode == null) "The TV is not on your network, so phones cannot reach it."
        else "Scan with a phone on your Wi-Fi to add photos. The page closes when you leave this screen."
        panel.show(PHOTOS, "$how\n$news", rows, 0, photoCode)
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
        private const val ART = "Art mode"
        private const val SAVER = "Screensaver"
        private const val SAVER_WAIT = "Start"
        private const val SAVER_SHOW = "Show"
        private const val UPDATES = "Updates"
        private const val PHOTOS = "Your photos"
        private const val STEAM_INPUT = "Steam Deck input"
        private const val DECK_ADDRESS = "Deck wake address"
    }
}
