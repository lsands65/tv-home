package dev.lsands.tvhome.art

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.lsands.tvhome.looks.Ink
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Type
import dev.lsands.tvhome.saver.PictureView
import dev.lsands.tvhome.scene.SceneLoader
import dev.lsands.tvhome.settings.HomeSettings
import java.time.LocalTime

/**
 * Art mode: the TV as a painting on the wall. One stays for an hour or a day, and the remote browses and saves favorites.
 * It has no timer of its own. Home calls [tick] once a minute.
 */
class ArtView(
    context: Context,
    type: Type,
    private val loader: SceneLoader,
    private val paintings: Paintings,
    private val settings: HomeSettings,
    /** It hides everything behind it now, so that need not be drawn. */
    private val onCovered: () -> Unit,
) : FrameLayout(context) {
    private val s = Look.scaleFor(resources.displayMetrics.widthPixels)
    private val pictures = PictureView(context)
    private val shade = View(context).apply { setBackgroundColor(Color.BLACK); alpha = 0f }
    private val name = text(30f, type.medium, Color.WHITE)
    private val note = text(25f, type.regular, Ink.SOFT)

    /** The card with the painting's name, which shows for a moment. */
    private val plaque = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { setColor(Ink.PLAQUE); cornerRadius = px(24f).toFloat() }
        setPadding(px(32f), px(24f), px(32f), px(24f))
        addView(name)
        addView(note)
        alpha = 0f
    }

    private var search: Paintings.Search? = null

    /** The painting on screen. */
    private var shown: Painting? = null

    /** What to go through, from when Art mode began, so that removing a favorite does not move the others. Empty is this week's. */
    private var wall: List<Piece> = emptyList()
    private var lastKey = 0L

    /** From the moment it is asked for until it is left. */
    var isOn = false
        private set

    init {
        visibility = GONE
        addView(pictures)
        addView(shade)
        addView(plaque, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
            setMargins(px(64f), px(64f), px(64f), px(56f))
        })
    }

    fun start() {
        if (isOn) return
        isOn = true
        wall = if (settings.artShow == ArtShow.FAVORITES) settings.favorites else emptyList()
        pictures.mat = settings.artMat
        shade.alpha = 0f
        visibility = VISIBLE
        val now = System.currentTimeMillis()
        val since = settings.artSince
        if (since == 0L || settings.artPace.isDue(since, now)) settings.setArt(settings.artTurn + if (since == 0L) 0 else 1, now)
        keyPressed()
        dim()
        show(Motion.SAVER_FADE, standIn = true, HELP)
    }

    fun stop() {
        if (!isOn) return
        isOn = false
        keepScreenOn = false
        search?.cancel()
        loader.cancel()
        removeCallbacks(waiting)
        plaque.animate().cancel()
        plaque.alpha = 0f
        shade.animate().cancel()
        pictures.clear()
        shown = null
        visibility = GONE
    }

    /** Once a minute while it is on: the next painting, the evening, and letting the TV sleep, each when it is time. */
    fun tick(now: Long) {
        if (!isOn) return
        if (settings.artPace.isDue(settings.artSince, now)) {
            settings.setArt(settings.artTurn + 1, now)
            show(Motion.SAVER_FADE, standIn = false, "")
        }
        dim()
        keepOn()
    }

    /** Another painting, [by] 1 or -1, which then stays as long as any other. */
    fun browse(by: Int) {
        keyPressed()
        settings.setArt(settings.artTurn + by, System.currentTimeMillis())
        show(Motion.ART_BROWSE, standIn = false, "")
        // Only seen if the painting has to come from far.
        postDelayed(waiting, PATIENCE)
    }

    /** Saves the painting on screen, or takes it out again. */
    fun toggleFavorite() {
        keyPressed()
        val piece = shown?.piece ?: return
        val before = settings.favorites
        val after = Favorites.toggle(before, piece)
        settings.favorites = after
        showPlaque(
            piece.caption,
            when {
                after.size > before.size -> SAVED
                after.size < before.size -> "Removed from favorites"
                else -> "Favorites are full, at ${Favorites.MOST}. Remove one first."
            },
        )
    }

    /** The painting's name, and what the buttons do. */
    fun explain() {
        keyPressed()
        shown?.let { showPlaque(it.piece.caption, HELP) }
    }

    private fun show(fade: Long, standIn: Boolean, help: String) {
        search?.cancel()
        loader.cancel()
        removeCallbacks(waiting)
        search = paintings.find(settings.artTurn, standIn, wall) { painting ->
            loader.load(painting.scene, resources.displayMetrics.widthPixels) { loaded ->
                if (!isOn) return@load
                removeCallbacks(waiting)
                shown = painting
                pictures.showPicture(loaded.backdrop, fade) { if (isOn) onCovered() }
                val saved = if (Favorites.has(settings.favorites, painting.piece)) SAVED else ""
                showPlaque(painting.piece.caption, listOf(saved, help).filter { it.isNotEmpty() }.joinToString("\n"))
            }
        }
    }

    private val waiting = Runnable { if (isOn) showPlaque("Fetching the painting", "") }

    private fun showPlaque(title: String, detail: String) {
        name.text = title
        note.text = detail
        note.visibility = if (detail.isEmpty()) GONE else VISIBLE
        plaque.animate().cancel()
        plaque.animate().alpha(1f).setStartDelay(0).setDuration(Motion.PANEL).withEndAction {
            plaque.animate().alpha(0f).setStartDelay(Motion.SAVER_CAPTION).setDuration(Motion.SAVER_FADE)
        }
    }

    private fun dim() {
        val wanted = if (settings.artDim.isDark(LocalTime.now().hour)) DARK else 0f
        if (shade.alpha != wanted) shade.animate().alpha(wanted).setDuration(Motion.SAVER_FADE)
    }

    private fun keyPressed() {
        lastKey = SystemClock.elapsedRealtime()
        keepOn()
    }

    private fun keepOn() {
        keepScreenOn = settings.artStay.keepsOn(SystemClock.elapsedRealtime() - lastKey)
    }

    private fun px(size: Float) = Math.round(size * s)

    private fun text(size: Float, face: Typeface, color: Int) = TextView(context).apply {
        typeface = face
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s)
        setLineSpacing(px(6f).toFloat(), 1f)
    }

    private companion object {
        const val HELP = "Left and Right browse. OK saves a favorite. Back leaves."
        const val SAVED = "Saved in favorites"
        const val PATIENCE = 600L
        const val DARK = .5f
    }
}
