package dev.lsands.tvhome.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.util.Log
import android.util.LruCache
import dev.lsands.tvhome.scene.SceneLoader
import dev.lsands.tvhome.watch.WatchRowView
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executor

/** The pictures on cards, cropped to the size they are shown and kept on disk at that size. */
class ArtStore(
    private val context: Context,
    private val worker: Executor,
    private val main: Handler,
    private val width: Int,
    private val height: Int,
) : WatchRowView.Art {
    private val folder = File(context.cacheDir, "art-${width}x$height")
    private val memory = LruCache<String, Bitmap>(IN_MEMORY)
    private val waiting = HashSet<String>()

    override fun ready(address: String): Bitmap? = memory.get(address)

    /** Calls [onReady] on the main thread once the picture can be had from [ready]. Not called if it cannot. */
    override fun fetch(address: String, onReady: () -> Unit) {
        if (memory.get(address) != null || !waiting.add(address)) return
        worker.execute {
            val picture = try {
                saved(address) ?: download(address)
            } catch (e: IOException) {
                Log.i("ArtStore", "No picture: ${e.message}")
                null
            } catch (e: RuntimeException) {
                Log.i("ArtStore", "No picture: ${e.message}")
                null
            }
            main.post {
                waiting.remove(address)
                if (picture != null) {
                    memory.put(address, picture)
                    onReady()
                }
            }
        }
    }

    private fun file(address: String): File {
        val name = MessageDigest.getInstance("SHA-256").digest(address.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(folder, "$name.jpg")
    }

    private fun saved(address: String): Bitmap? {
        val file = file(address)
        if (!file.isFile) return null
        file.setLastModified(System.currentTimeMillis())
        return BitmapFactory.decodeFile(file.path)
    }

    private fun download(address: String): Bitmap {
        val bytes = open(address).use(::readSome)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val wide = options.outWidth * height > options.outHeight * width
        options.inSampleSize =
            if (wide) SceneLoader.sampleSize(options.outHeight, height) else SceneLoader.sampleSize(options.outWidth, width)
        options.inJustDecodeBounds = false
        val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: throw IOException("not a picture")
        return crop(full).also { save(address, it) }
    }

    private fun open(address: String): InputStream {
        val uri = Uri.parse(address)
        return when (uri.scheme) {
            "http", "https" -> {
                val connection = URL(address).openConnection() as HttpURLConnection
                connection.connectTimeout = TIMEOUT
                connection.readTimeout = TIMEOUT
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    connection.disconnect()
                    throw IOException("the server answered ${connection.responseCode}")
                }
                connection.inputStream
            }
            // Pictures an app shares. Not files: a card has no business naming one of Home's.
            ContentResolver.SCHEME_CONTENT, ContentResolver.SCHEME_ANDROID_RESOURCE ->
                context.contentResolver.openInputStream(uri) ?: throw IOException("nothing there")
            else -> throw IOException("unknown kind of address")
        }
    }

    private fun readSome(stream: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val part = ByteArray(16 * 1024)
        while (true) {
            val count = stream.read(part)
            if (count < 0) return out.toByteArray()
            out.write(part, 0, count)
            if (out.size() > LARGEST) throw IOException("the picture is too large")
        }
    }

    private fun crop(full: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val scale = maxOf(width / full.width.toFloat(), height / full.height.toFloat())
        val w = full.width * scale
        val h = full.height * scale
        val place = RectF((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        Canvas(result).drawBitmap(full, null, place, Paint(Paint.FILTER_BITMAP_FLAG))
        return result
    }

    private fun save(address: String, picture: Bitmap) {
        try {
            folder.mkdirs()
            file(address).outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            folder.listFiles()?.sortedByDescending { it.lastModified() }?.drop(ON_DISK)?.forEach { it.delete() }
        } catch (e: IOException) {
            Log.w("ArtStore", "Could not keep a picture", e)
        }
    }

    private companion object {
        const val IN_MEMORY = 40
        const val ON_DISK = 200
        const val TIMEOUT = 8_000
        const val LARGEST = 12 * 1024 * 1024
    }
}
