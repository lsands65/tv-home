package dev.lsands.tvhome.scene

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.util.Log
import dev.lsands.tvhome.looks.Scene
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.Executor

/** A scene's pictures, decoded. */
class LoadedScene(val scene: Scene, val backdrop: Bitmap, val cutout: Bitmap?, val glass: Bitmap?, painted: Bitmap? = null) {
    /** The whole scene out of focus. */
    val soft = glass ?: painted
}

/** Decodes scenes off the main thread, straight into graphics memory. Only the newest request is delivered. */
class SceneLoader(
    private val assets: AssetManager,
    private val worker: Executor,
    private val main: Handler,
    /** Whether to blur the scenes that do not come with a blurred picture. */
    private val soften: Boolean = false,
    private val config: Bitmap.Config = Bitmap.Config.HARDWARE,
) {
    private var request = 0

    fun load(scene: Scene, screenWidth: Int, onLoaded: (LoadedScene) -> Unit) {
        val mine = ++request
        worker.execute {
            val loaded = decode(scene, screenWidth) ?: return@execute
            main.post { if (mine == request) onLoaded(loaded) }
        }
    }

    fun cancel() {
        request++
    }

    private fun decode(scene: Scene, screenWidth: Int): LoadedScene? = try {
        LoadedScene(
            scene,
            backdrop = bitmap(scene.backdrop, screenWidth),
            cutout = scene.cutout?.let { bitmap(it, screenWidth) },
            // It is a blur, so a quarter of the size looks the same.
            glass = scene.glass?.let { bitmap(it, screenWidth / 4) },
            painted = if (soften && scene.glass == null) softened(scene.backdrop) else null,
        )
    } catch (e: IOException) {
        Log.w("Scene", "Could not load $scene", e)
        null
    }

    private fun open(path: String): InputStream = if (path.startsWith("/")) File(path).inputStream() else assets.open(path)

    private fun softened(path: String): Bitmap {
        val small = bitmap(path, SOFT_WIDTH, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        val soft = Softener.soften(pixels, small.width, small.height, maxOf(1, small.width / 32))
        return Bitmap.createBitmap(soft, small.width, small.height, Bitmap.Config.ARGB_8888)
    }

    private fun bitmap(path: String, neededWidth: Int, config: Bitmap.Config = this.config): Bitmap {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(path).use { BitmapFactory.decodeStream(it, null, options) }
        options.inSampleSize = sampleSize(options.outWidth, neededWidth)
        options.inJustDecodeBounds = false
        options.inPreferredConfig = config
        return open(path).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("$path is not a picture")
    }

    companion object {
        private const val SOFT_WIDTH = 160

        /** The largest power of two that still leaves at least [needed] pixels. */
        fun sampleSize(actual: Int, needed: Int): Int {
            var size = 1
            while (needed > 0 && actual / (size * 2) >= needed) size *= 2
            return size
        }
    }
}
