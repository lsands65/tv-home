package dev.lsands.tvhome

import dev.lsands.tvhome.saver.SaverKind.FILM
import dev.lsands.tvhome.saver.SaverKind.PAINTING
import dev.lsands.tvhome.saver.SaverKind.PHOTO
import dev.lsands.tvhome.saver.SaverShow
import dev.lsands.tvhome.saver.SaverTurns
import dev.lsands.tvhome.saver.Tar
import dev.lsands.tvhome.saver.WebFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class SaverTest {
    private fun next(turns: SaverTurns, count: Int) = List(count) { turns.next() }

    @Test
    fun `one kind, or all in turn`() {
        assertEquals(listOf(PAINTING, PAINTING), next(SaverTurns(SaverShow.PAINTINGS, true), 2))
        assertEquals(listOf(FILM, FILM), next(SaverTurns(SaverShow.FILMS, true), 2))
        assertEquals(listOf(PHOTO, PHOTO), next(SaverTurns(SaverShow.PHOTOS, true), 2))
        assertEquals(listOf(FILM, PHOTO, PAINTING, FILM), next(SaverTurns(SaverShow.EVERYTHING, true), 4))
    }

    @Test
    fun `without photos there are paintings`() {
        assertEquals(listOf(PAINTING, PAINTING), next(SaverTurns(SaverShow.PHOTOS, false), 2))
        assertEquals(listOf(FILM, PAINTING, FILM), next(SaverTurns(SaverShow.EVERYTHING, false), 3))
    }

    @Test
    fun `films that keep failing are left out`() {
        val turns = SaverTurns(SaverShow.FILMS, true)
        repeat(2) { turns.filmFailed() }
        turns.filmPlayed()
        repeat(2) { turns.filmFailed() }
        assertEquals(FILM, turns.next())
        turns.filmFailed()
        assertEquals(listOf(PAINTING, PAINTING), next(turns, 2))

        val all = SaverTurns(SaverShow.EVERYTHING, true)
        repeat(2) { all.filmFailed() }
        assertEquals(FILM, all.next())
        all.filmFailed()
        assertEquals(listOf(PHOTO, PAINTING, PHOTO), next(all, 3))
    }

    private fun tar(vararg files: Pair<String, ByteArray>) = ByteArrayOutputStream().apply {
        for ((name, bytes) in files) {
            val header = ByteArray(512)
            name.toByteArray().copyInto(header)
            "%011o".format(bytes.size).toByteArray().copyInto(header, 124)
            header[156] = (if ("PaxHeader" in name) 'x' else '0').code.toByte()
            write(header)
            write(bytes.copyOf((bytes.size + 511) / 512 * 512))
        }
        write(ByteArray(1024))
    }.toByteArray()

    @Test
    fun `one file out of an archive`() {
        val list = ByteArray(700) { 'x'.code.toByte() }
        val archive = tar("./" to ByteArray(0), "./._entries.json" to ByteArray(3), "./PaxHeader/entries.json" to ByteArray(136), "./entries.json" to list)
        assertArrayEquals(list, Tar.find(archive, "entries.json"))
        assertNull(Tar.find(archive, "missing"))
        assertNull(Tar.find(archive.copyOf(3200), "entries.json"))
        assertNull(Tar.find(ByteArray(0), "entries.json"))
    }

    @Test
    fun `a video is read in order and from any place`() {
        val requests = AtomicInteger()
        serve(requests, most = film.size) { video ->
            assertArrayEquals(film.copyOfRange(0, 5000), video.read(0, 5000))
            assertArrayEquals(film.copyOfRange(5000, 9000), video.read(5000, 4000))
            assertEquals(1, requests.get())
            assertEquals(film.size.toLong(), video.size)
            assertArrayEquals(film.copyOfRange(90_000, 100_000), video.read(90_000, 20_000))
            assertArrayEquals(film.copyOfRange(9000, 9100), video.read(9000, 100))
            assertEquals(3, requests.get())
        }
    }

    @Test
    fun `a video goes on after the connection breaks`() {
        val requests = AtomicInteger()
        serve(requests, most = 40_000) { video ->
            assertArrayEquals(film, video.read(0, film.size))
            assertEquals(3, requests.get())
        }
    }

    private val film = ByteArray(100_000) { (it * 31).toByte() }

    private fun WebFile.read(from: Int, length: Int): ByteArray {
        val bytes = ByteArray(length)
        var done = 0
        while (done < length) {
            val count = readAt((from + done).toLong(), bytes, done, length - done)
            if (count < 0) return bytes.copyOf(done)
            done += count
        }
        return bytes
    }

    /** [most] is how much of the film comes before the connection breaks. */
    private fun serve(requests: AtomicInteger, most: Int, use: (WebFile) -> Unit) {
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) {
                try {
                    server.accept().use { answer(it, requests, most) }
                } catch (e: IOException) {
                    // The reader left early, or the test is over.
                }
            }
        }
        server.use {
            val video = WebFile("http://127.0.0.1:${server.localPort}/")
            use(video)
            video.close()
        }
    }

    private fun answer(client: Socket, requests: AtomicInteger, most: Int) {
        val lines = generateSequence(client.getInputStream().bufferedReader()::readLine).takeWhile { it.isNotEmpty() }.toList()
        val from = lines.first { it.startsWith("Range:") }.substringAfter("bytes=").removeSuffix("-").toInt()
        requests.incrementAndGet()
        val out = client.getOutputStream()
        out.write("HTTP/1.1 206 Partial Content\r\nContent-Length: ${film.size - from}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(film, from, minOf(most, film.size - from))
        out.flush()
    }
}
