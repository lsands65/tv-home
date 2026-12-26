package dev.lsands.tvhome

import dev.lsands.tvhome.art.ArtList
import dev.lsands.tvhome.art.Season
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class ArtTest {
    private val seasons = "season winter 12-01 02-28\nseason christmas 12-10 01-01\nseason summer 06-01 08-31\n"

    private fun lines(count: Int, season: String = "") =
        (1..count).joinToString("") { "https://museum.example/$season$it.jpg | $season $it | Someone, 1900 | $season\n" }

    private fun list(text: String) = ArtList.parse(text)!!

    private fun day(text: String) = LocalDate.parse(text)

    /** The real list, which every TV reads. */
    private val real = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "art/list.txt") }.first { it.isFile }.readText()

    @Test
    fun `a season may run over New Year`() {
        val winter = Season("winter", Season.dayOfYear(12, 1), Season.dayOfYear(2, 28))
        assertTrue(winter.isOn(day("2026-12-01")))
        assertTrue(winter.isOn(day("2027-01-15")))
        assertTrue(winter.isOn(day("2027-02-28")))
        assertFalse(winter.isOn(day("2027-03-01")))
        assertFalse(winter.isOn(day("2026-11-30")))
        val summer = Season("summer", Season.dayOfYear(6, 1), Season.dayOfYear(8, 31))
        assertTrue(summer.isOn(day("2026-07-04")))
        assertFalse(summer.isOn(day("2026-12-26")))
        assertTrue(winter.length < 120)
    }

    @Test
    fun `paintings of the season take turns with those for all year, and others stay away`() {
        val list = list(seasons + lines(30) + lines(20, "winter") + lines(20, "summer"))
        val week = list.week(day("2027-01-20"))
        assertEquals(ArtList.MOST, week.size)
        assertEquals(ArtList.MOST, week.toSet().size)
        week.forEachIndexed { i, piece -> assertEquals(if (i % 2 == 0) setOf("winter") else emptySet<String>(), piece.seasons) }
        assertTrue(list.week(day("2026-10-10")).all { it.seasons.isEmpty() })
    }

    @Test
    fun `Christmas goes before winter`() {
        val list = list(seasons + lines(30) + lines(40, "winter") + lines(4, "christmas"))
        assertEquals(4, list.week(day("2026-12-25")).count { "christmas" in it.seasons })
        assertEquals(0, list.week(day("2027-01-02")).count { "christmas" in it.seasons })
    }

    @Test
    fun `the same all week, and others the next`() {
        val list = list(lines(60))
        // 1970 began on a Thursday, and so does each of these weeks.
        val week = list.week(day("2026-12-24"))
        assertEquals(week, list.week(day("2026-12-30")))
        assertNotEquals(week, list.week(day("2026-12-31")))
    }

    @Test
    fun `a short list is shown whole`() {
        assertEquals(3, list(lines(3)).week(day("2026-12-24")).size)
        assertEquals(5, list(seasons + lines(2) + lines(3, "winter")).week(day("2026-12-24")).size)
    }

    @Test
    fun `lines that make no sense are left out`() {
        assertNull(ArtList.parse("<html>Sign in to this Wi-Fi</html>"))
        assertNull(ArtList.parse(""))
        assertNull(ArtList.parse("http://plain.example/a.jpg | A | B"))
        assertNull(ArtList.parse("file:///data/a.jpg | A | B"))
        assertNull(ArtList.parse("https://museum.example/a.jpg | A | B | monsoon"))
        assertNull(ArtList.parse("season monsoon 13-01 02-40\nhttps://museum.example/a.jpg | A | B | monsoon"))
        assertEquals(1, ArtList.parse("http://plain.example/a.jpg | A | B", plainHttp = true)!!.week(day("2026-12-24")).size)
        val piece = list("# note\n\nhttps://museum.example/a.jpg | Hills | Someone, 1900\nnonsense\n").week(day("2026-12-24")).single()
        assertEquals("Hills\nSomeone, 1900", piece.caption)
        assertTrue(piece.file.matches(Regex("[0-9a-f-]{36}\\.jpg")))
    }

    @Test
    fun `the real list fills every week of the year`() {
        val list = list(real)
        for (i in 0L until 366L) {
            val date = day("2026-12-26").plusDays(i)
            val week = list.week(date)
            assertEquals("$date", ArtList.MOST, week.size)
            assertTrue("$date", week.count { it.seasons.isNotEmpty() } >= 6)
        }
        val christmas = list.week(day("2026-12-25"))
        assertTrue(christmas.count { "christmas" in it.seasons } >= 4)
        assertTrue(christmas.none { "summer" in it.seasons })
    }
}
