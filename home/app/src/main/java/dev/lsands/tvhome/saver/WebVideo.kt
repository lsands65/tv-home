package dev.lsands.tvhome.saver

import android.media.MediaDataSource
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** [WebFile] in the form the player takes. */
class WebVideo(address: String) : MediaDataSource() {
    private val file = WebFile(address)

    override fun getSize() = file.size
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, count: Int) = file.readAt(position, buffer, offset, count)
    override fun close() = file.close()
}

/**
 * Hands the player a video from the web, piece by piece. The player fetches in another process that does not
 * accept the certificates of Apple's servers, so Home fetches instead, with certificates checked as usual.
 */
class WebFile(private val address: String) {
    private var connection: HttpURLConnection? = null
    private var stream: InputStream? = null
    private var at = 0L

    /** Unknown, which is -1, until the first read. */
    @Volatile
    var size = -1L
        private set

    @Volatile
    private var closed = false

    /**
     * Reads mostly run on from each other. A jump, such as to the index at the end of the file, asks again from there.
     * So does a connection that breaks, which happens in the minutes a film takes.
     */
    fun readAt(position: Long, buffer: ByteArray, offset: Int, count: Int): Int {
        if (count == 0) return 0
        var tries = 0
        while (true) {
            if (closed) throw IOException("closed")
            if (size in 0..position) return -1
            try {
                if (stream == null || position != at) open(position)
                val read = stream!!.read(buffer, offset, count)
                if (read < 0 && position < size) throw IOException("the connection ended early")
                if (read > 0) at += read
                return read
            } catch (e: IOException) {
                stream = null
                if (closed || ++tries == TRIES) throw e
                Thread.sleep(PAUSE * tries)
            }
        }
    }

    private fun open(position: Long) {
        connection?.disconnect()
        val next = URL(address).openConnection() as HttpURLConnection
        connection = next
        next.connectTimeout = TIMEOUT
        next.readTimeout = TIMEOUT
        next.setRequestProperty("Accept-Encoding", "identity")
        next.setRequestProperty("Range", "bytes=$position-")
        val code = next.responseCode
        if (closed) {
            next.disconnect()
            throw IOException("closed")
        }
        if (code != HttpURLConnection.HTTP_PARTIAL && !(code == HttpURLConnection.HTTP_OK && position == 0L)) {
            throw IOException("the server answered $code")
        }
        if (size < 0 && next.contentLengthLong >= 0) size = position + next.contentLengthLong
        stream = next.inputStream
        at = position
    }

    fun close() {
        closed = true
        connection?.disconnect()
    }

    private companion object {
        const val TIMEOUT = 15_000
        const val TRIES = 4
        const val PAUSE = 500L
    }
}
