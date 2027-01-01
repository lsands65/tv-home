package dev.lsands.tvhome

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ComponentCallbacks2
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import dev.lsands.tvhome.art.ArtView
import dev.lsands.tvhome.art.Paintings
import dev.lsands.tvhome.data.AppCatalog
import dev.lsands.tvhome.data.ArtStore
import dev.lsands.tvhome.data.TvInputs
import dev.lsands.tvhome.data.WatchList
import dev.lsands.tvhome.deck.WakeOnLan
import dev.lsands.tvhome.dock.ComeBack
import dev.lsands.tvhome.dock.DockView
import dev.lsands.tvhome.looks.Cards
import dev.lsands.tvhome.looks.Ink
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Scene
import dev.lsands.tvhome.looks.Type
import dev.lsands.tvhome.photos.Photos
import dev.lsands.tvhome.saver.SaverView
import dev.lsands.tvhome.saver.SaverWait
import dev.lsands.tvhome.scene.SceneLoader
import dev.lsands.tvhome.scene.SceneSchedule
import dev.lsands.tvhome.scene.SceneView
import dev.lsands.tvhome.settings.DockEdits
import dev.lsands.tvhome.settings.HomeSettings
import dev.lsands.tvhome.settings.SettingsPages
import dev.lsands.tvhome.settings.SettingsPanel
import dev.lsands.tvhome.tiles.Arrangement
import dev.lsands.tvhome.tiles.Tile
import dev.lsands.tvhome.tiles.TileArt
import dev.lsands.tvhome.tiles.TileChoice
import dev.lsands.tvhome.tiles.TileMenuView
import dev.lsands.tvhome.update.Updater
import dev.lsands.tvhome.watch.WatchCard
import dev.lsands.tvhome.watch.WatchRow
import dev.lsands.tvhome.watch.WatchRowView
import java.io.File
import java.util.Date
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Home. It owns the parts of the screen, starts and stops them, and sends each key to the one in charge.
 * The parts do not know about each other. Nothing runs while another app is in front.
 */
class HomeActivity : Activity(), SettingsPages.Owner, SaverView.Owner {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var worker: ExecutorService
    private lateinit var settings: HomeSettings
    private lateinit var catalog: AppCatalog
    private lateinit var inputs: TvInputs
    private lateinit var updater: Updater
    private lateinit var loader: SceneLoader

    private lateinit var scene: SceneView
    private lateinit var dock: DockView
    private lateinit var menu: TileMenuView
    private lateinit var panel: SettingsPanel
    private lateinit var pages: SettingsPages
    private lateinit var splash: SteamSplash
    private lateinit var watchRow: WatchRowView
    private lateinit var saver: SaverView
    private lateinit var comeBack: ComeBack
    private lateinit var art: ArtView

    private lateinit var artWorker: ExecutorService
    private lateinit var museumWorker: ExecutorService
    private lateinit var paintings: Paintings
    private var search: Paintings.Search? = null
    private lateinit var watchList: WatchList
    private var rows: Map<String, WatchRow> = emptyMap()

    private var apps: List<Tile> = emptyList()
    private var plain = false
    private var started = false
    private var isBack = false
    private var screenWidth = 0
    private var deckDialog: AlertDialog? = null

    /** The clock's timer: once a minute, and only while Home is on screen. */
    private val minute = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            scene.setTime(Date(now))
            if (turnScene(now) || scene.scene == null || search?.isCancelled == true) loadScene()
            art.tick(now)
            updater.checkIfDue()
            main.postDelayed(this, SceneSchedule.untilNextMinute(now))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = HomeSettings(this)
        updater = Updater(applicationContext, main, { settings.channel }) { if (!plain) pages.updatesChanged() }
        val crashes = (application as HomeApp).crashes
        if (crashes.isLooping()) {
            plain = true
            PlainHome(this) {
                crashes.forget()
                recreate()
            }.show()
            return
        }
        build()
    }

    private fun build() {
        screenWidth = resources.displayMetrics.widthPixels
        worker = Executors.newSingleThreadExecutor()
        inputs = TvInputs(this)
        loader = SceneLoader(assets, worker, main, soften = true)
        catalog = AppCatalog(this, worker, main, TileArt.iconPixels(Look.scaleFor(screenWidth)))

        // Left out of the TV's backup: they stay on this TV, and would not fit in it.
        val photos = Photos(File(noBackupFilesDir, "photos"))
        val type = Type(assets)
        scene = SceneView(this, type)
        dock = DockView(this, type)
        menu = TileMenuView(this, type)
        panel = SettingsPanel(this, type, "These choices stay on this TV.\nVersion ${BuildConfig.VERSION_NAME}, commit ${BuildConfig.COMMIT}")
        pages = SettingsPages(settings, panel, photos, updater, this)
        splash = SteamSplash(this, type)

        // Its own thread, so a slow server holds up nothing but its own pictures.
        artWorker = Executors.newSingleThreadExecutor()
        watchList = WatchList(this, worker, main)
        val size = Look.scaleFor(screenWidth) * Cards.FOCUS_SCALE
        val store = ArtStore(this, artWorker, main, (Cards.ART_WIDTH * size).toInt(), (Cards.ART_HEIGHT * size).toInt())
        watchRow = WatchRowView(this, type, store)
        museumWorker = Executors.newSingleThreadExecutor()
        paintings = Paintings(this, museumWorker, main, { settings.channel }, { settings.favorites })
        saver = SaverView(this, type, SceneLoader(assets, worker, main), artWorker, photos, paintings, this)
        art = ArtView(this, type, SceneLoader(assets, worker, main), paintings, settings, ::onCovered)

        // One view holds the focus and Home moves its own selection, so Android never picks where it goes.
        val root = FrameLayout(this)
        root.isFocusable = true
        root.isFocusableInTouchMode = true
        root.defaultFocusHighlightEnabled = false
        root.descendantFocusability = FrameLayout.FOCUS_BLOCK_DESCENDANTS
        for (part in arrayOf<View>(scene, watchRow, menu.backdrop, dock, menu, panel, splash, saver, art)) root.addView(part)
        val shade = View(this).apply { setBackgroundColor(Ink.SPLASH) }
        root.addView(shade)
        comeBack = ComeBack(scene, dock, shade)
        setContentView(root)
        root.requestFocus()

        dock.setLook(settings.look)
        dock.alpha = 0f // Until it has apps in it.
    }

    override fun onStart() {
        super.onStart()
        if (plain) {
            // A version that keeps crashing can still be replaced by one that does not.
            updater.check(false)
            return
        }
        splash.hide()
        started = true
        minute.run()
        refreshApps()
        refreshRows()
        waitForSaver()
        isBack = true
    }

    /** By now Home knows whether it was the Home button that brought it back, and where the dock is. */
    override fun onResume() {
        super.onResume()
        if (plain || !isBack) return
        isBack = false
        // Not the first time: there is no dock to come back to yet.
        if (dock.alpha == 1f) {
            dock.settle()
            watchRow.appear()
            comeBack.play()
        }
    }

    override fun onStop() {
        super.onStop()
        if (plain) {
            updater.homeLeft()
            return
        }
        started = false
        main.removeCallbacks(minute)
        main.removeCallbacks(switchToDeck)
        deckDialog?.dismiss()
        stopSaver()
        stopArt()
        main.removeCallbacks(startSaver)
        comeBack.stop()
        closeMenu()
        menu.settle()
        dock.settle()
        watchRow.settle()
        scene.stop()
        stopSearch()
        pages.close()
        updater.homeLeft()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (plain) return
        loader.cancel()
        worker.shutdown()
        artWorker.shutdown()
        museumWorker.shutdown()
    }

    /** Home was pressed while Home was already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (plain) return
        main.removeCallbacks(switchToDeck)
        splash.hide()
        pages.close()
        stopSaver()
        stopArt()
        waitForSaver()
        closeMenu()
        leaveRow()
        dock.reset()
        syncRow()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Another app needs the room. The pictures load again when Home comes back.
        if (!plain && level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            loader.cancel()
            scene.clear()
            dock.setGlass(null)
            menu.backdrop.picture = null
            watchRow.setLook(settings.look, null)
        }
    }

    // Keys

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (plain) return super.onKeyDown(keyCode, event)
        waitForSaver()
        if (saver.isOn) {
            // Any button brings Home back, and does nothing else. Volume still works.
            if (event.repeatCount == 0) stopSaver()
            return if (event.isSystem && keyCode != KeyEvent.KEYCODE_BACK) super.onKeyDown(keyCode, event) else true
        }
        if (art.isOn) return artKey(keyCode, event) || super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            -> arrow(keyCode)
            // These act when the button is let go, so the app that opens never sees half a press.
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_B,
            -> {
                event.startTracking()
                if (event.repeatCount == 0 && isOk(keyCode)) dock.isHeld = dockIsInCharge
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    /** Held long enough for the menu. Letting go then does nothing. Anywhere else, holding OK is the same as pressing it. */
    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean {
        if (plain || !isOk(keyCode) || !dockIsInCharge) return false
        return openMenu(dock.selected)
    }

    private fun isOk(keyCode: Int) = keyCode != KeyEvent.KEYCODE_BACK && keyCode != KeyEvent.KEYCODE_BUTTON_B

    /** Whether OK is for the selected tile. */
    private val dockIsInCharge
        get() = !saver.isOn && !art.isOn && !splash.isShowing && !panel.isShowing && !menu.isShowing && !watchRow.isActive

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (!plain && isOk(keyCode)) dock.isHeld = false
        if (plain || !event.isTracking || event.isCanceled) return super.onKeyUp(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_B -> back()
            else -> ok()
        }
        return true
    }

    /** False for a button that Art mode does not use, such as volume. A button that is held counts once. */
    private fun artKey(code: Int, event: KeyEvent): Boolean {
        val act: () -> Unit = when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { -> art.browse(-1) }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { -> art.browse(1) }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> art::explain
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A,
            -> art::toggleFavorite
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_B -> ::stopArt
            else -> return false
        }
        if (event.repeatCount == 0) act()
        return true
    }

    private fun arrow(code: Int) {
        when {
            splash.isShowing -> Unit
            panel.isShowing -> panel.key(code)
            menu.isMoving -> when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> moveTile(-1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> moveTile(1)
            }
            menu.isShowing -> when (code) {
                KeyEvent.KEYCODE_DPAD_UP -> menu.select(-1)
                KeyEvent.KEYCODE_DPAD_DOWN -> menu.select(1)
            }
            watchRow.isActive -> when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> watchRow.move(-1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> watchRow.move(1)
                KeyEvent.KEYCODE_DPAD_DOWN -> leaveRow()
            }
            code == KeyEvent.KEYCODE_DPAD_LEFT -> dock.move(-1)
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> dock.move(1)
            code == KeyEvent.KEYCODE_DPAD_DOWN -> dock.close()
            code == KeyEvent.KEYCODE_DPAD_UP -> if (watchRow.enter()) dock.isActive = false
        }
        syncRow()
    }

    private fun back() {
        when {
            splash.isShowing -> {
                main.removeCallbacks(switchToDeck)
                splash.hide()
            }
            panel.isShowing -> pages.back()
            menu.isShowing -> closeMenu()
            watchRow.isActive -> leaveRow()
            // On the dock itself Back does nothing: there is nowhere further back than Home.
            else -> dock.close()
        }
        syncRow()
    }

    private fun ok() {
        when {
            splash.isShowing -> Unit
            panel.isShowing -> panel.key(KeyEvent.KEYCODE_DPAD_CENTER)
            menu.isShowing -> choose()
            watchRow.isActive -> watchRow.selected?.let(::open)
            else -> press(dock.selected)
        }
    }

    private fun press(tile: Tile) {
        when (tile.kind) {
            Tile.Kind.MORE -> if (dock.isOpen) dock.close() else dock.open()
            Tile.Kind.SETTINGS -> pages.open()
            Tile.Kind.STEAM -> openDeck()
            Tile.Kind.SAVER -> startSaver.run()
            Tile.Kind.ART -> art.start()
            Tile.Kind.APP -> catalog.launchIntent(tile.packageName)?.let(::start)
        }
        syncRow()
    }

    // The menu of a tile

    private fun openMenu(tile: Tile): Boolean {
        val choices = TileChoice.of(tile, dock.tiles, SettingsPages.DOCK_LIMIT)
        if (choices.isEmpty()) return false
        dock.isHeld = false
        dock.mode = DockView.Mode.MENU
        menu.show(tile, choices, dock.selectedCenter, settings.look.dock.top)
        return true
    }

    private fun closeMenu() {
        menu.hide()
        dock.mode = DockView.Mode.PLAIN
    }

    private fun choose() {
        val key = menu.key
        val choice = menu.selected
        when {
            key == null || menu.isMoving -> closeMenu()
            choice == TileChoice.MOVE -> {
                dock.mode = DockView.Mode.MOVING
                menu.startMoving(dock.selectedCenter)
            }
            choice == TileChoice.FULL -> Unit
            else -> {
                closeMenu()
                when (choice) {
                    TileChoice.ADD -> {
                        settings.hidden -= key
                        settings.dock = settings.dock - key + key
                    }
                    TileChoice.REMOVE -> settings.dock -= key
                    else -> settings.hidden += key
                }
                dock.changeTiles(arrangement(), closeOn = key.takeIf { choice == TileChoice.ADD })
                syncRow()
            }
        }
    }

    private fun moveTile(by: Int) {
        val key = menu.key ?: return
        settings.dock = DockEdits.slide(settings.dock, dock.tiles.map { it.key }, key, by)
        dock.changeTiles(arrangement())
        menu.follow(dock.selectedCenter)
    }

    /** What the card names, or its app if that is gone. */
    private fun open(card: WatchCard) {
        if (watchList.intentFor(card)?.let(::start) != true) catalog.launchIntent(card.packageName)?.let(::start)
    }

    private fun start(intent: Intent): Boolean {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (e: ActivityNotFoundException) {
            refreshApps()
        } catch (e: SecurityException) {
            refreshApps()
        }
        return false
    }

    private fun refreshApps() = catalog.refresh { found ->
        apps = found
        arrange()
        if (dock.alpha == 0f) dock.animate().alpha(1f).setDuration(Motion.PANEL)
    }

    // The Steam Deck

    private fun openDeck() {
        val input = inputs.hdmi().firstOrNull { it.id == settings.steamInput }
        if (input == null) {
            pages.openAtSteamInput()
            return
        }
        // Sent first, so the Deck is on its way up while the TV switches. It does nothing to a Deck that is awake.
        settings.deckAddress?.let { address -> worker.execute { WakeOnLan.send(address) } }
        splash.show("Switching to ${input.label}", "Press Home on the remote to come back")
        main.postDelayed(switchToDeck, SPLASH_LEAD)
    }

    private val switchToDeck = Runnable {
        val id = settings.steamInput
        if (id == null || !inputs.switchTo(id)) {
            splash.show("The TV did not switch inputs", "Press Back, then check Steam Deck input in Settings")
        }
    }

    // Scenes

    private fun loadScene() {
        val look = settings.look
        val turn = settings.sceneTurn(look)
        search?.cancel()
        search = null
        if (look != Look.GALLERY) {
            showScene(look, look.scenes[turn.mod(look.scenes.size)])
            return
        }
        // The painting that is there can stay until the next one comes. Nothing, or a scene of the other look, cannot.
        val standIn = scene.scene.let { it == null || it in Look.SCENIC.scenes }
        search = paintings.find(turn, standIn) { showScene(look, it.scene) }
    }

    /** Stops looking for a painting. If it was not found yet, [minute] looks again when Home is back. */
    private fun stopSearch() {
        search?.cancel()
        if (search?.isDone == true) search = null
    }

    private fun showScene(look: Look, wanted: Scene) {
        loader.load(wanted, screenWidth) { loaded ->
            scene.show(look, loaded)
            dock.setGlass(loaded.glass)
            menu.backdrop.picture = loaded.soft
            dock.setLook(look)
            watchRow.setLook(look, loaded.glass)
            if (!started) {
                scene.stop()
                dock.settle()
            }
        }
    }

    /** Moves on to the next scene if it is time. */
    private fun turnScene(now: Long): Boolean {
        val look = settings.look
        val since = settings.sceneSince
        val due = since != 0L && SceneSchedule.isDue(settings.change, since, now)
        if (due || since == 0L) settings.setScene(look, settings.sceneTurn(look) + if (due) 1 else 0, now)
        return due
    }

    private fun arrangement() = Arrangement.of(apps, settings.dock, settings.hidden, SettingsPages.DOCK_LIMIT)

    private fun arrange() {
        // The apps may have changed under the menu.
        closeMenu()
        dock.setTiles(arrangement())
        syncRow()
    }

    // Keep watching

    private fun refreshRows() = watchList.load { found ->
        rows = found
        syncRow()
    }

    /** Shows the cards of the app that is selected in the dock. */
    private fun syncRow() {
        watchRow.show(if (dock.isOpen) null else rows[dock.selected.key])
        if (!watchRow.isActive) dock.isActive = true
    }

    private fun leaveRow() {
        watchRow.leave()
        dock.isActive = true
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        if (!plain) {
            pages.close()
            refreshRows()
        }
    }

    // The screensaver

    /** Starts counting again from the last button press. */
    private fun waitForSaver() {
        main.removeCallbacks(startSaver)
        val wait = settings.saverWait
        if (wait != SaverWait.NEVER) main.postDelayed(startSaver, wait.millis)
    }

    private val startSaver: Runnable = Runnable {
        if (started && !saver.isOn && !art.isOn && !panel.isShowing && !splash.isShowing) {
            closeMenu()
            saver.start(settings.saverShow)
        }
    }

    override fun nextPainting(): Int = settings.saverIndex.also { settings.saverIndex = it + 1 }

    override fun onCovered() = showBehindSaver(false)

    private fun stopSaver() {
        if (!saver.isOn) return
        saver.stop()
        showBehindSaver(true)
    }

    private fun stopArt() {
        if (!art.isOn) return
        art.stop()
        showBehindSaver(true)
    }

    /** The parts that the screensaver or Art mode covers. */
    private fun showBehindSaver(shown: Boolean) {
        if (!shown && !saver.isOn && !art.isOn) return
        for (view in arrayOf(scene, dock)) view.visibility = if (shown) View.VISIBLE else View.INVISIBLE
        if (shown) watchRow.settle() else watchRow.visibility = View.INVISIBLE
    }

    // What the settings panel asks for

    override fun allTiles() = (apps + Tile.OWN).sortedBy { it.label.lowercase() }
    override fun hdmiInputs() = inputs.hdmi()
    override fun lookChanged() = loadScene()
    override fun tilesChanged() = arrange()
    override fun askForDeckAddress(done: () -> Unit) {
        val field = EditText(this).apply {
            isSingleLine = true
            hint = "AA:BB:CC:DD:EE:FF"
            setText(settings.deckAddress.orEmpty())
        }
        deckDialog = AlertDialog.Builder(this)
            .setTitle("Deck wake address")
            .setMessage("The MAC address of the dock's network port. Leave it empty to send no wake signal.")
            .setView(field)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val typed = field.text.toString()
                val address = WakeOnLan.address(typed)
                if (address == null && typed.isNotBlank()) {
                    Toast.makeText(this, "That is not a MAC address", Toast.LENGTH_LONG).show()
                } else {
                    settings.deckAddress = address
                    done()
                }
            }
            .show()
    }

    override fun openTvSettings() {
        start(Intent(Settings.ACTION_SETTINGS))
    }
    override fun askForUpdates() {
        start(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
    }
    override fun later(action: () -> Unit) = main.post(action).let { }
    override fun mayReadWatchList() = watchList.isAllowed
    override fun askForWatchList() = requestPermissions(arrayOf(WatchList.PERMISSION), 0)

    private companion object {
        /** Lets the splash appear before the TV starts switching. */
        const val SPLASH_LEAD = 350L
    }
}
