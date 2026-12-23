package dev.lsands.tvhome

import dev.lsands.tvhome.photos.Blur
import dev.lsands.tvhome.photos.PhotoPage
import dev.lsands.tvhome.photos.Photos
import dev.lsands.tvhome.photos.QrCode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger

class PhotosTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val photo = ByteArray(50_000) { it.toByte() }.also {
        byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()).copyInto(it)
    }

    private fun send(address: String, body: ByteArray?): Int {
        val connection = URI(address).toURL().openConnection() as HttpURLConnection
        if (body != null) {
            connection.doOutput = true
            connection.outputStream.use { it.write(body) }
        }
        return connection.responseCode
    }

    @Test
    fun `a phone adds photos while the page is open`() {
        val photos = Photos(folder.root)
        val added = AtomicInteger()
        val page = PhotoPage(photos, InetAddress.getByName("127.0.0.1")) { added.incrementAndGet() }
        val address = page.open()!!
        try {
            assertEquals(200, send(address, null))
            assertEquals(200, send(address, photo))
            assertEquals(200, send(address, photo))
            assertEquals(2, added.get())
            assertEquals(2, photos.files().size)
            assertArrayEquals(photo, photos.files().first().readBytes())
        } finally {
            page.close()
        }
        try {
            send(address, null)
            fail("the page is still there")
        } catch (e: IOException) {
            // As it should be.
        }
        photos.clear()
        assertEquals(0, photos.files().size)
    }

    @Test
    fun `nothing else gets in`() {
        val photos = Photos(folder.root)
        val page = PhotoPage(photos, InetAddress.getByName("127.0.0.1")) { fail("nothing was added") }
        val address = page.open()!!
        try {
            assertEquals(404, send(address.dropLast(1), photo))
            assertEquals(404, send(address.substringBeforeLast('/') + "/", null))
            assertEquals(415, send(address, "<html>".toByteArray()))
            val uri = URI(address)
            Socket(uri.host, uri.port).use { phone ->
                phone.getOutputStream().write("POST ${uri.path} HTTP/1.1\r\nContent-Length: 99999999\r\n\r\n".toByteArray())
                assertTrue(phone.getInputStream().bufferedReader().readLine().startsWith("HTTP/1.1 413"))
            }
            Socket(uri.host, uri.port).use { phone ->
                phone.getOutputStream().write("POST ${uri.path} HTTP/1.1\r\nContent-Length: 500\r\n\r\n".toByteArray() + photo.copyOf(99))
                phone.shutdownOutput()
                assertEquals(-1, phone.getInputStream().read())
            }
            assertEquals(0, folder.root.listFiles()!!.size)
        } finally {
            page.close()
        }
    }

    /** Made by this class and read back with another program's QR reader. */
    @Test
    fun `the code says the address`() {
        val code = QrCode("http://192.168.100.100:65535/0123456789abcdef")
        val rows = List(QrCode.SIZE) { y -> String(CharArray(QrCode.SIZE) { x -> if (code.isDark(x, y)) '#' else '.' }) }
        val expected = """
            #######...#....###.##.#######
            #.....#..#....##...#..#.....#
            #.###.#.#..#...#..#.#.#.###.#
            #.###.#..#..#..##..##.#.###.#
            #.###.#..#..##.##..##.#.###.#
            #.....#...####.##.##..#.....#
            #######.#.#.#.#.#.#.#.#######
            ........#..#.#.###.#.........
            ###.#####...###..##..##...#..
            #..#.#..##.##.#..##...##.#..#
            ##...##...###.#.#....####.###
            #...##..###.########.###.#.#.
            #.###.#...##.#...##...##.#.##
            .#..#...#.##.#...##...##.##.#
            #.##.####.....#.....#......##
            ##..##..##.#.##..##.##..##.#.
            ###..##..#..##...####.#....##
            .##.#..#...###...##..###..#.#
            #..##.##..#####.###.##...#.##
            .##..#..#.#.##...###.###.#.#.
            #.#####.#.####...##.#####....
            ........#.##.#...##.#...#.###
            #######.#...###....##.#.##.##
            #.....#.#...####.####...##...
            #.###.#.##..##...##.######.#.
            #.###.#..#..##.....#.#..##.##
            #.###.#.##......##..##..###.#
            #.....#.######.#.##.##...#.#.
            #######.#...##...##.###..#.##
            """.trimIndent()
        assertEquals(expected, rows.joinToString("\n"))
    }

    @Test
    fun `blur evens out and keeps plain areas`() {
        val red = 0xFFFF0000.toInt()
        val plain = IntArray(12) { red }
        Blur.soften(plain, 4, 3, 2)
        assertArrayEquals(IntArray(12) { red }, plain)
        val dot = IntArray(9) { 0xFF000000.toInt() }.also { it[4] = 0xFFFFFFFF.toInt() }
        Blur.soften(dot, 3, 3, 1)
        assertArrayEquals(IntArray(9) { 0xFF1C1C1C.toInt() }, dot)
    }
}
