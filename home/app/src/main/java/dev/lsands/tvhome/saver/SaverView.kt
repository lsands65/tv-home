package dev.lsands.tvhome.saver

import android.content.Context
import android.graphics.Color
import android.media.MediaPlayer
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout
import android.widget.TextView
import dev.lsands.tvhome.art.Paintings
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import dev.lsands.tvhome.looks.Type
import dev.lsands.tvhome.photos.PhotoLoader
import dev.lsands.tvhome.photos.Photos
import dev.lsands.tvhome.scene.SceneLoader
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor

/**
 * The screensaver: paintings, aerial films, photos or all of them in turn. Films play on their own layer at the back, and the
 * pictures in front of it fade away to show them.
 */
class SaverView(
    context: Context,
    type: Type,
    private val loader: SceneLoader,
    private val worker: Executor,
    private val photos: Photos,
    private val paintings: Paintings,
    private val owner: Owner,
) : FrameLayout(context), SurfaceHolder.Callback {
    interface Owner {
        /** Which painting comes next. */
        fun nextPainting(): Int

        /** The screensaver hides everything behind it now, so that need not be drawn. */
        fun onCovered()
    }

    private val screen = SurfaceView(context).apply { visibility = INVISIBLE }
    private val pictures = PictureView(context)
    private val place = TextView(context).apply {
        val s = Look.scaleFor(resources.displayMetrics.widthPixels)
        typeface = type.medium
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, 28f * s)
        setShadowLayer(10f * s, 0f, s, Color.argb(153, 0, 0, 0))
        setPadding((96 * s).toInt(), 0, (96 * s).toInt(), (64 * s).toInt())
        alpha = 0f
    }
    private val source = Films(context)
    private var films: List<Film> = emptyList()
    private var film = 0
    private var turns = SaverTurns(SaverShow.PAINTINGS, false)
    private val photoLoader = resources.displayMetrics.let { PhotoLoader(it.widthPixels, it.heightPixels) }

    /** In a new order each time the screensaver starts. */
    private var album: List<File> = emptyList()
    private var photo = 0

    private var search: Paintings.Search? = null

    /** Nothing covers Home yet. */
    private var first = true

    private var playing: Playing? = null

    /** Counts tries at showing a film or a photo, so that late news about an earlier one is ignored. */
    private var attempt = 0
    private var wantsSurface = false

    private class Playing(val film: Film) {
        val video = WebVideo(film.address)
        val player = MediaPlayer()
    }

    /** From the moment it is asked for until a key is pressed. */
    var isOn = false
        private set

    init {
        visibility = GONE
        addView(screen)
        addView(pictures)
        addView(place, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        screen.holder.addCallback(this)
    }

    fun start(show: SaverShow) {
        if (isOn) return
        isOn = true
        album = photos.files().shuffled()
        turns = SaverTurns(show, album.isNotEmpty())
        first = true
        visibility = VISIBLE
        next.run()
    }

    fun stop() {
        if (!isOn) return
        isOn = false
        removeCallbacks(next)
        removeCallbacks(tooLong)
        loader.cancel()
        search?.cancel()
        endFilm()
        pictures.clear()
        visibility = GONE
    }

    private val next = Runnable {
        if (isOn) {
            when (turns.next()) {
                SaverKind.PAINTING -> showPainting()
                SaverKind.FILM -> startFilm()
                SaverKind.PHOTO -> showPhoto()
            }
        }
    }

    private fun showPainting() {
        // What is on screen stays until the painting comes, except Home itself.
        search = paintings.find(owner.nextPainting(), standIn = first) { painting ->
            loader.load(painting.scene, resources.displayMetrics.widthPixels) { loaded ->
                if (isOn) pictures.showPicture(loaded.backdrop) {
                    covered()
                    painting.caption?.let(::showCaption)
                }
            }
            removeCallbacks(next)
            postDelayed(next, Motion.SAVER_PICTURE)
        }
        first = false
    }

    /** Names the painting for a moment, as beside a painting on a wall. */
    private fun showCaption(caption: String) {
        place.text = caption
        place.animate().alpha(1f).setStartDelay(0).setDuration(Motion.SAVER_FADE).withEndAction {
            place.animate().alpha(0f).setStartDelay(Motion.SAVER_CAPTION)
        }
    }

    private fun showPhoto() {
        val mine = ++attempt
        val file = album[photo++ % album.size]
        worker.execute {
            val picture = photoLoader.load(file)
            post {
                if (mine != attempt) return@post
                if (picture == null) {
                    showPainting()
                } else {
                    pictures.showPicture(picture) { covered() }
                    postDelayed(next, Motion.SAVER_PICTURE)
                }
            }
        }
    }

    private fun covered() {
        if (!isOn) return
        endFilm()
        owner.onCovered()
    }

    // Films

    /** Behind black, so nothing shows until the film does. */
    private fun startFilm() {
        pictures.showBlack {
            covered()
            if (isOn) findFilm()
        }
    }

    private fun findFilm() {
        val mine = ++attempt
        postDelayed(tooLong, LONGEST_WAIT)
        val known = films
        // Also when the list is known: the worker has let go of the last film's player by the time it gets here.
        worker.execute {
            val found = known.ifEmpty { source.load() }
            post {
                films = found
                if (mine == attempt) if (found.isEmpty()) filmFailed("there is no list") else showScreen()
            }
        }
    }

    /** The player needs the screen's surface, which may be there still, or comes in [surfaceCreated]. */
    private fun showScreen() {
        screen.visibility = VISIBLE
        wantsSurface = true
        if (screen.holder.surface.isValid) play(screen.holder)
    }

    override fun surfaceCreated(holder: SurfaceHolder) = play(holder)

    private fun play(holder: SurfaceHolder) {
        if (!wantsSurface) return
        wantsSurface = false
        val mine = attempt
        val now = Playing(films[film++ % films.size])
        playing = now
        val player = now.player
        try {
            player.setSurface(holder.surface)
            player.setDataSource(now.video)
            player.setVolume(0f, 0f)
            player.setOnPreparedListener {
                if (mine == attempt) {
                    player.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                    player.start()
                }
            }
            player.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && mine == attempt) reveal(now)
                false
            }
            player.setOnCompletionListener { if (mine == attempt) filmEnded() }
            player.setOnErrorListener { _, what, extra ->
                if (mine == attempt) filmFailed("player error $what, $extra")
                true
            }
            player.prepareAsync()
        } catch (e: IOException) {
            filmFailed(e.message)
        } catch (e: IllegalStateException) {
            filmFailed(e.message)
        }
    }

    private fun reveal(now: Playing) {
        removeCallbacks(tooLong)
        turns.filmPlayed()
        pictures.showNothing()
        place.text = now.film.place
        place.animate().alpha(1f).setStartDelay(0).setDuration(Motion.SAVER_FADE)
    }

    private val tooLong = Runnable { filmFailed("it took too long") }

    private fun filmFailed(why: String?) {
        Log.w("Saver", "No film: $why")
        turns.filmFailed()
        filmEnded()
    }

    /** Its last picture stays until something covers it. */
    private fun filmEnded() {
        attempt++
        removeCallbacks(tooLong)
        next.run()
    }

    /** Lets go of the player. Off the main thread, because it may wait for the network. */
    private fun endFilm() {
        attempt++
        wantsSurface = false
        removeCallbacks(tooLong)
        place.animate().cancel()
        place.alpha = 0f
        screen.visibility = INVISIBLE
        val old = playing ?: return
        playing = null
        worker.execute {
            old.video.close()
            old.player.release()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) = Unit

    private companion object {
        const val LONGEST_WAIT = 30_000L
    }
}
