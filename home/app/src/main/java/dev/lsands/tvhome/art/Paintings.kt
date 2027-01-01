package dev.lsands.tvhome.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import dev.lsands.tvhome.BuildConfig
import dev.lsands.tvhome.looks.Scene
import dev.lsands.tvhome.update.Channel
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.concurrent.Executor

/** A painting that is on this TV. */
class Painting(val scene: Scene, val piece: Piece)

/**
 * This week's paintings. Each is fetched from the museum when its turn comes, or one turn ahead, kept at the size of the
 * screen, and removed when its week is over, unless it is a favorite. Without internet the paintings that came with the app take turns
 * with those already here. Works only while someone waits for a painting, so never behind another app.
 */
class Paintings(
    context: Context,
    /** Its own thread, because a museum can be slow. */
    private val worker: Executor,
    private val main: Handler,
    private val channel: () -> Channel,
    /** Kept when their week is over. Asked on the worker. */
    private val favorites: () -> List<Piece>,
) {
    /** One request for a painting. */
    class Search {
        @Volatile
        var isCancelled = false
            private set

        /** The painting that was asked for, or what replaces it, was handed over. */
        var isDone = false
            internal set

        fun cancel() {
            isCancelled = true
        }
    }

    private val width = context.resources.displayMetrics.widthPixels
    private val height = context.resources.displayMetrics.heightPixels

    // In the cache, so Android may take the room back too.
    private val folder = File(context.cacheDir, "paintings")

    // These are used by the worker only.
    private var list: ArtList? = null
    private var listFrom: File? = null
    private var nextList = 0L
    private var nextTry = 0L
    private val broken = HashSet<String>()

    /**
     * Calls [onFound] on the main thread with painting number [turn], or another one if it cannot be had.
     * With [standIn] and a painting that has yet to be fetched, it is called twice, at once with one that is here.
     * They are this week's, unless [wall] names others.
     */
    fun find(turn: Int, standIn: Boolean, wall: List<Piece> = emptyList(), onFound: (Painting) -> Unit): Search {
        val search = Search()
        val list = File(folder, "${channel().branch}.txt")
        worker.execute { if (!search.isCancelled) work(search, list, turn, standIn, wall, onFound) }
        return search
    }

    private fun work(search: Search, file: File, turn: Int, standIn: Boolean, wall: List<Piece>, onFound: (Painting) -> Unit) {
        fun hand(painting: Painting, last: Boolean) = main.post {
            if (last) search.isDone = true
            if (!search.isCancelled) onFound(painting)
        }

        folder.mkdirs()
        readList(file)
        val here = wall.ifEmpty(::week).at(turn)?.takeIf(::isHere)
        if (here != null) hand(painting(here), true) else if (standIn) hand(other(turn, wall), false)

        refreshList(file, search)
        tidy(week())
        val pieces = wall.ifEmpty(::week)
        if (here == null) {
            val piece = pieces.at(turn)
            when {
                piece != null && (isHere(piece) || fetch(piece, search)) -> hand(painting(piece), true)
                standIn -> main.post { search.isDone = true }
                else -> hand(other(turn, wall), true)
            }
        }
        pieces.at(turn + 1)?.let { if (!isHere(it)) fetch(it, search) }
    }

    private fun week() = list?.week(LocalDate.now()).orEmpty()

    private fun List<Piece>.at(turn: Int) = if (isEmpty()) null else this[turn.mod(size)]

    private fun isHere(piece: Piece) = piece.isBuiltIn || File(folder, piece.file).isFile

    private fun painting(piece: Piece) =
        Painting(Scene(backdrop = if (piece.isBuiltIn) piece.address else File(folder, piece.file).path), piece)

    /** One that needs no internet. */
    private fun other(turn: Int, wall: List<Piece>): Painting {
        val all = wall.filter(::isHere).ifEmpty { week().filter(::isHere) + Piece.BUILT_IN }
        return painting(all[turn.mod(all.size)])
    }

    /** Removes the paintings of earlier weeks, and what a download that was cut off left behind. */
    private fun tidy(week: List<Piece>) {
        if (week.isEmpty()) return
        val keep = (week + favorites()).mapTo(HashSet()) { it.file }
        folder.listFiles()?.forEach { if (it.name !in keep && it.extension != "txt") it.delete() }
    }

    // The list

    private fun readList(file: File) {
        if (listFrom == file) return
        list = try {
            if (file.isFile) parse(file.readText()) else null
        } catch (e: IOException) {
            null
        }
        listFrom = file
        nextList = 0
    }

    private fun parse(text: String) = ArtList.parse(text, plainHttp = !BuildConfig.ART.startsWith("https://"))

    private fun refreshList(file: File, search: Search) {
        val age = System.currentTimeMillis() - file.lastModified()
        if (list != null && age in 0 until DAY) return
        val now = SystemClock.elapsedRealtime()
        if (now < nextList || search.isCancelled) return
        try {
            val bytes = ByteArrayOutputStream()
            download("${BuildConfig.ART}/${file.nameWithoutExtension}/art/list.txt", bytes, LONGEST_LIST, search)
            val text = bytes.toString("UTF-8")
            list = parse(text) ?: throw IOException("there are no paintings in it")
            file.writeText(text)
        } catch (e: IOException) {
            Log.i(TAG, "No new list: ${e.message}")
            if (!search.isCancelled) nextList = now + HOUR
        }
    }

    // The pictures

    private fun fetch(piece: Piece, search: Search): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (search.isCancelled || now < nextTry || piece.address in broken || folder.usableSpace < KEEP_FREE) return false
        val original = File(folder, "original.part")
        val fitted = File(folder, "fitted.part")
        try {
            original.outputStream().use { download(piece.address, it, LARGEST, search) }
            val picture = fit(original)
            fitted.outputStream().use { if (!picture.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) throw IOException("it cannot be kept") }
            picture.recycle()
            return fitted.renameTo(File(folder, piece.file))
        } catch (e: ImageDecoder.DecodeException) {
            Log.w(TAG, "Not a picture: ${piece.address}")
            broken += piece.address
        } catch (e: Refused) {
            Log.w(TAG, "${piece.address}: ${e.message}")
            broken += piece.address
        } catch (e: IOException) {
            Log.i(TAG, "No painting: ${e.message}")
            if (!search.isCancelled) nextTry = now + PAUSE
        } finally {
            original.delete()
            fitted.delete()
        }
        return false
    }

    /**
     * Fills the screen, and keeps what sticks out for a frame that shows all of the painting. The screen has to cut that
     * off. A very long or tall one is cut here, at twice the screen.
     */
    private fun fit(file: File): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val scale = maxOf(width.toFloat() / info.size.width, height.toFloat() / info.size.height)
        val w = maxOf(width, Math.round(info.size.width * scale))
        val h = maxOf(height, Math.round(info.size.height * scale))
        decoder.setTargetSize(w, h)
        val keptW = minOf(w, 2 * width)
        val keptH = minOf(h, 2 * height)
        val left = (w - keptW) / 2
        val top = (h - keptH) / 2
        decoder.crop = Rect(left, top, left + keptW, top + keptH)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

    /** This one address does not work, which says nothing about the others. */
    private class Refused(why: String) : IOException(why)

    private fun download(address: String, to: OutputStream, most: Int, search: Search) {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT
        connection.readTimeout = TIMEOUT
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw Refused("the server answered $code")
            val end = SystemClock.elapsedRealtime() + LONGEST_WAIT
            val part = ByteArray(32 * 1024)
            var size = 0
            connection.inputStream.use { stream ->
                while (true) {
                    if (search.isCancelled) throw IOException("nobody waits for it now")
                    if (SystemClock.elapsedRealtime() > end) throw IOException("it took too long")
                    val count = stream.read(part)
                    if (count < 0) break
                    size += count
                    if (size > most) throw Refused("it is too large")
                    to.write(part, 0, count)
                }
            }
            val promised = connection.contentLength
            if (promised in (size + 1)..most) throw IOException("it stopped halfway")
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TAG = "Paintings"
        const val TIMEOUT = 15_000
        const val LONGEST_WAIT = 90_000L
        const val HOUR = 60 * 60_000L
        const val DAY = 24 * HOUR
        const val PAUSE = 10 * 60_000L
        const val LONGEST_LIST = 256 * 1024
        const val LARGEST = 20 * 1024 * 1024
        const val QUALITY = 90
        const val KEEP_FREE = 256L * 1024 * 1024
    }
}
