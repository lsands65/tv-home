package dev.lsands.tvhome

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentCallbacks2
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import dev.lsands.tvhome.data.AppCatalog
import dev.lsands.tvhome.data.TvInputs
import dev.lsands.tvhome.dock.DockView
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Type
import dev.lsands.tvhome.scene.SceneLoader
import dev.lsands.tvhome.scene.SceneSchedule
import dev.lsands.tvhome.scene.SceneView
import dev.lsands.tvhome.settings.HomeSettings
import dev.lsands.tvhome.settings.SettingsPages
import dev.lsands.tvhome.settings.SettingsPanel
import dev.lsands.tvhome.tiles.Arrangement
import dev.lsands.tvhome.tiles.Tile
import dev.lsands.tvhome.tiles.TileArt
import java.util.Date
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Home. It owns the parts of the screen, starts and stops them, and sends each key to the one in charge.
 * The parts do not know about each other. Nothing runs while another app is in front.
 */
class HomeActivity : Activity(), SettingsPages.Owner {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var worker: ExecutorService
    private lateinit var settings: HomeSettings
    private lateinit var catalog: AppCatalog
    private lateinit var inputs: TvInputs
    private lateinit var loader: SceneLoader

    private lateinit var scene: SceneView
    private lateinit var dock: DockView
    private lateinit var panel: SettingsPanel
    private lateinit var pages: SettingsPages
    private lateinit var splash: SteamSplash

    private var apps: List<Tile> = emptyList()
    private var plain = false
    private var started = false
    private var screenWidth = 0

    /** The only timer: once a minute, and only while Home is on screen. */
    private val minute = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            scene.setTime(Date(now))
            if (turnScene(now) || scene.scene == null) loadScene()
            main.postDelayed(this, SceneSchedule.untilNextMinute(now))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        settings = HomeSettings(this)
        inputs = TvInputs(this)
        loader = SceneLoader(assets, worker, main)
        catalog = AppCatalog(this, worker, main, TileArt.iconPixels(Look.scaleFor(screenWidth)))

        val type = Type(assets)
        scene = SceneView(this, type)
        dock = DockView(this, type)
        panel = SettingsPanel(this, type, "These choices stay on this TV.\nRunning commit ${BuildConfig.COMMIT}")
        pages = SettingsPages(settings, panel, this)
        splash = SteamSplash(this, type)

        // One view holds the focus and Home moves its own selection, so Android never picks where it goes.
        val root = FrameLayout(this)
        root.isFocusable = true
        root.isFocusableInTouchMode = true
        root.defaultFocusHighlightEnabled = false
        root.descendantFocusability = FrameLayout.FOCUS_BLOCK_DESCENDANTS
        for (part in arrayOf<View>(scene, dock, panel, splash)) root.addView(part)
        setContentView(root)
        root.requestFocus()

        dock.setLook(settings.look)
        dock.alpha = 0f // Until it has apps in it.
    }

    override fun onStart() {
        super.onStart()
        if (plain) return
        splash.hide()
        started = true
        minute.run()
        refreshApps()
    }

    override fun onStop() {
        super.onStop()
        if (plain) return
        started = false
        main.removeCallbacks(minute)
        main.removeCallbacks(switchToDeck)
        dock.settle()
        scene.stop()
        panel.hide()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (plain) return
        loader.cancel()
        worker.shutdown()
    }

    /** Home was pressed while Home was already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (plain) return
        main.removeCallbacks(switchToDeck)
        splash.hide()
        panel.hide()
        dock.reset()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Another app needs the room. The pictures load again when Home comes back.
        if (!plain && level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            loader.cancel()
            scene.clear()
            dock.setGlass(null)
        }
    }

    // Keys

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (plain) return super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            -> arrow(keyCode)
            // These act when the button is let go, so the app that opens never sees half a press.
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_B,
            -> event.startTracking()
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (plain || !event.isTracking || event.isCanceled) return super.onKeyUp(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_B -> back()
            else -> ok()
        }
        return true
    }

    private fun arrow(code: Int) {
        when {
            splash.isShowing -> Unit
            panel.isShowing -> panel.key(code)
            code == KeyEvent.KEYCODE_DPAD_LEFT -> dock.move(-1)
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> dock.move(1)
            code == KeyEvent.KEYCODE_DPAD_DOWN -> dock.close()
        }
    }

    private fun back() {
        when {
            splash.isShowing -> {
                main.removeCallbacks(switchToDeck)
                splash.hide()
            }
            panel.isShowing -> pages.back()
            // On the dock itself Back does nothing: there is nowhere further back than Home.
            else -> dock.close()
        }
    }

    private fun ok() {
        when {
            splash.isShowing -> Unit
            panel.isShowing -> panel.key(KeyEvent.KEYCODE_DPAD_CENTER)
            else -> press(dock.selected)
        }
    }

    private fun press(tile: Tile) {
        when (tile.kind) {
            Tile.Kind.MORE -> if (dock.isOpen) dock.close() else dock.open()
            Tile.Kind.SETTINGS -> pages.open()
            Tile.Kind.STEAM -> openDeck()
            Tile.Kind.APP -> catalog.launchIntent(tile.packageName)?.let(::start)
        }
    }

    private fun start(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            refreshApps()
        } catch (e: SecurityException) {
            refreshApps()
        }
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
        loader.load(look.scenes[settings.sceneIndex(look)], screenWidth) { loaded ->
            scene.show(look, loaded)
            dock.setGlass(loaded.glass)
            dock.setLook(look)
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
        if (due || since == 0L) settings.setScene(look, settings.sceneIndex(look) + if (due) 1 else 0, now)
        return due
    }

    private fun arrange() {
        dock.setTiles(Arrangement.of(apps, settings.dock, settings.hidden, SettingsPages.DOCK_LIMIT))
    }

    // What the settings panel asks for

    override fun allTiles() = (apps + Tile.STEAM + Tile.SETTINGS).sortedBy { it.label.lowercase() }
    override fun hdmiInputs() = inputs.hdmi()
    override fun lookChanged() = loadScene()
    override fun tilesChanged() = arrange()
    override fun openTvSettings() = start(Intent(Settings.ACTION_SETTINGS))

    private companion object {
        /** Lets the splash appear before the TV starts switching. */
        const val SPLASH_LEAD = 350L
    }
}
