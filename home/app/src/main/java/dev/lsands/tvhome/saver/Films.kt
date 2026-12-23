package dev.lsands.tvhome.saver

import android.content.Context
import android.util.Log
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Film(val place: String, val address: String)

/** Apple's published list of its TV aerials. Kept on the TV for a week. Used on a worker thread only. */
class Films(context: Context) {
    private val saved = File(context.cacheDir, "films.json")

    /** In a new order each time. Empty when there is no list to be had. */
    fun load(): List<Film> {
        val age = System.currentTimeMillis() - saved.lastModified()
        if (!saved.isFile || age !in 0..WEEK) {
            try {
                saved.writeBytes(Tar.find(download(), "entries.json") ?: throw IOException("the archive has no list"))
            } catch (e: IOException) {
                Log.w("Films", "No new list of films: ${e.message}")
            }
        }
        return try {
            if (saved.isFile) films(saved.readText()).shuffled() else emptyList()
        } catch (e: IOException) {
            emptyList()
        } catch (e: JSONException) {
            Log.w("Films", "The list of films cannot be read: ${e.message}")
            saved.delete()
            emptyList()
        }
    }

    private fun films(json: String): List<Film> {
        val assets = JSONObject(json).getJSONArray("assets")
        return (0 until assets.length()).map(assets::getJSONObject)
            .filter { it.optBoolean("includeInShuffle", true) }
            .map { Film(it.optString("accessibilityLabel"), it.optString("url-1080-H264")) }
            .filter { it.address.startsWith("https://") }
    }

    private fun download(): ByteArray {
        val connection = URL(LIST).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT
        connection.readTimeout = TIMEOUT
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("the server answered ${connection.responseCode}")
            val out = ByteArrayOutputStream()
            connection.inputStream.use { stream ->
                val part = ByteArray(16 * 1024)
                while (true) {
                    val count = stream.read(part)
                    if (count < 0) break
                    out.write(part, 0, count)
                    if (out.size() > LARGEST) throw IOException("the list is too large")
                }
            }
            return out.toByteArray()
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val LIST = "https://sylvan.apple.com/itunes-assets/Aerials126/v4/c0/45/d9/" +
            "c045d9d0-9606-1535-62fe-189edb4f79eb/resources-atv-23J-2.tar"
        const val WEEK = 7 * 24 * 60 * 60 * 1000L
        const val TIMEOUT = 15_000
        const val LARGEST = 8_000_000
    }
}

/** Just enough of the tar format to take one file out of an archive. */
object Tar {
    private const val BLOCK = 512
    private const val TYPE = 156

    fun find(archive: ByteArray, name: String): ByteArray? {
        var at = 0
        while (at + BLOCK <= archive.size && archive[at] != 0.toByte()) {
            val entry = text(archive, at, 100)
            val size = text(archive, at + 124, 12).trim().toLongOrNull(8) ?: return null
            val start = at + BLOCK
            if (size < 0 || start + size > archive.size) return null
            // Notes about a file come before it, under the same name and with a type of their own.
            val isFile = archive[at + TYPE] == '0'.code.toByte() || archive[at + TYPE] == 0.toByte()
            if (isFile && entry.substringAfterLast('/') == name) return archive.copyOfRange(start, start + size.toInt())
            at = start + ((size + BLOCK - 1) / BLOCK * BLOCK).toInt()
        }
        return null
    }

    private fun text(bytes: ByteArray, from: Int, length: Int): String {
        var end = from
        while (end < from + length && bytes[end] != 0.toByte()) end++
        return String(bytes, from, end - from, Charsets.UTF_8)
    }
}
