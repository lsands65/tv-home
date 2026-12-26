package dev.lsands.tvhome

import dev.lsands.tvhome.art.ArtDim
import dev.lsands.tvhome.art.ArtPace
import dev.lsands.tvhome.art.ArtStay
import dev.lsands.tvhome.art.Box
import dev.lsands.tvhome.art.Favorites
import dev.lsands.tvhome.art.Fit
import dev.lsands.tvhome.art.Piece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

class ArtModeTest {
    private val zone = ZoneId.of("America/Chicago")

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun piece(i: Int) = Piece("https://museum.example/$i.jpg", "Hills $i", "Someone, 1900")

    @Test
    fun `a painting stays a whole hour`() {
        val since = at("2026-12-26T19:55:00")
        assertFalse(ArtPace.HOUR.isDue(since, at("2026-12-26T20:00:00"), zone))
        assertFalse(ArtPace.HOUR.isDue(since, at("2026-12-26T20:54:59"), zone))
        assertTrue(ArtPace.HOUR.isDue(since, at("2026-12-26T20:55:00"), zone))
        assertTrue(ArtPace.HOUR.isDue(since, at("2026-12-29T08:00:00"), zone))
    }

    @Test
    fun `a painting for a day changes with the date on the wall`() {
        val since = at("2026-12-26T00:10:00")
        assertFalse(ArtPace.DAY.isDue(since, at("2026-12-26T23:59:00"), zone))
        assertTrue(ArtPace.DAY.isDue(since, at("2026-12-27T00:00:00"), zone))
    }

    @Test
    fun `the first painting is not skipped, and one may stay for good`() {
        for (pace in ArtPace.entries) assertFalse(pace.isDue(0, at("2026-12-26T12:00:00"), zone))
        assertFalse(ArtPace.ALWAYS.isDue(at("2026-01-01T12:00:00"), at("2026-12-26T12:00:00"), zone))
    }

    @Test
    fun `a clock that was wrong does not hold a painting for years`() {
        val now = at("2026-12-26T12:00:00")
        assertTrue(ArtPace.HOUR.isDue(at("2036-01-01T00:00:00"), now, zone))
        assertTrue(ArtPace.DAY.isDue(at("2036-01-01T00:00:00"), now, zone))
    }

    @Test
    fun `evenings are dark until six`() {
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 20, 21, 22, 23), (0..23).filter(ArtDim.EIGHT::isDark))
        assertEquals(emptyList<Int>(), (0..23).filter(ArtDim.NEVER::isDark))
    }

    @Test
    fun `the TV stays on for as long as was chosen`() {
        assertFalse(ArtStay.TV.keepsOn(0))
        assertTrue(ArtStay.FOUR.keepsOn(4 * ArtStay.HOUR_MILLIS - 1))
        assertFalse(ArtStay.FOUR.keepsOn(4 * ArtStay.HOUR_MILLIS))
        assertTrue(ArtStay.ALWAYS.keepsOn(Long.MAX_VALUE))
    }

    @Test
    fun `favorites go in and out, and there is an end to them`() {
        val two = Favorites.toggle(Favorites.toggle(emptyList(), piece(1)), piece(2))
        assertEquals(listOf(piece(1), piece(2)), two)
        // The list has given it another title and a season since.
        assertEquals(listOf(piece(2)), Favorites.toggle(two, piece(1).copy(title = "Dunes", seasons = setOf("winter"))))
        val full = List(Favorites.MOST, ::piece)
        assertEquals(full, Favorites.toggle(full, piece(1000)))
        assertEquals(Favorites.MOST - 1, Favorites.toggle(full, piece(3)).size)
    }

    @Test
    fun `favorites come back as they were saved`() {
        val some = listOf(piece(1), Piece.BUILT_IN[2], piece(2))
        assertEquals(some, Favorites.read(Favorites.write(some)))
        assertEquals(emptyList<Piece>(), Favorites.read(""))
        assertEquals(emptyList<Piece>(), Favorites.read("gallery/not-any-more.jpg|Gone|Nobody\nnonsense"))
    }

    @Test
    fun `the paintings that come with the app are there`() {
        val assets = generateSequence(File("").absoluteFile) { it.parentFile }
            .flatMap { sequenceOf(File(it, "src/main/assets"), File(it, "home/app/src/main/assets")) }.first { it.isDirectory }
        for (piece in Piece.BUILT_IN) assertTrue(piece.address, File(assets, piece.address).isFile)
    }

    @Test
    fun `without a frame a painting fills the screen`() {
        assertEquals(Box(0, 0, 1920, 1080), Fit.cover(1920, 1080, 1920, 1080))
        assertEquals(Box(0, 180, 1920, 1260), Fit.cover(1920, 1440, 1920, 1080))
        assertEquals(Box(660, 0, 2580, 1080), Fit.cover(3240, 1080, 1920, 1080))
        assertEquals(Box(0, 0, 3840, 2160), Fit.cover(3840, 2160, 1920, 1080))
    }

    @Test
    fun `in a frame all of it shows, in the middle`() {
        for ((w, h) in listOf(1920 to 1440, 3840 to 1080, 1920 to 1080, 1920 to 2160)) {
            val box = Fit.contain(w, h, 1920, 1080, 100)
            assertTrue("$box", box.left >= 100 && box.top >= 100 && (box.left == 100 || box.top == 100))
            assertEquals(1920.0, (box.left + box.right).toDouble(), 1.0)
            assertEquals(1080.0, (box.top + box.bottom).toDouble(), 1.0)
            assertEquals(w.toDouble() / h, box.width.toDouble() / box.height, .01)
        }
    }
}
