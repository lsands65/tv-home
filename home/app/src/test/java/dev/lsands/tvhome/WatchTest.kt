package dev.lsands.tvhome

import dev.lsands.tvhome.watch.Lines
import dev.lsands.tvhome.watch.Program
import dev.lsands.tvhome.watch.RowState
import dev.lsands.tvhome.watch.WatchRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchTest {
    @Test
    fun `what was started comes first, newest first, and once`() {
        val rows = WatchRows.of(
            listOf(
                Program("a", "Suggested", rank = 9),
                Program("a", "Older", started = true, rank = 1),
                Program("a", "Newer", started = true, rank = 5),
                Program("a", " newer ", rank = 99),
                Program("b", "Only suggested"),
                Program("a", " "),
                Program("", "Nobody's"),
            ),
        )
        assertEquals(setOf("a", "b"), rows.keys)
        assertEquals(listOf("Newer", "Older", "Suggested"), rows.getValue("a").cards.map { it.title })
        assertEquals("Keep watching", rows.getValue("a").title)
        assertEquals("Suggested", rows.getValue("b").title)
    }

    @Test
    fun `a row has a limit`() {
        val many = List(30) { Program("a", "Show $it", started = true) }
        assertEquals(WatchRows.MOST, WatchRows.of(many).getValue("a").cards.size)
    }

    @Test
    fun `details and progress`() {
        fun card(program: Program) = WatchRows.of(listOf(program)).getValue("a").cards.single()
        assertEquals("S2 E4", card(Program("a", "Show", season = "2", episode = "4", episodeTitle = "Name")).detail)
        assertEquals("Name", card(Program("a", "Show", episodeTitle = "Name")).detail)
        assertEquals("", card(Program("a", "Film", episodeTitle = "film")).detail)
        assertEquals(.25f, card(Program("a", "Film", position = 25, duration = 100)).progress, 0f)
        assertEquals(1f, card(Program("a", "Film", position = 250, duration = 100)).progress, 0f)
        assertEquals(0f, card(Program("a", "Film", position = 25)).progress, 0f)
    }

    @Test
    fun `long titles take two lines and then stop`() {
        fun wrap(text: String) = Lines.wrap(text) { it.length <= 10 }
        assertEquals(listOf("Short"), wrap("Short"))
        assertEquals(listOf("One two", "three four"), wrap("One two three four"))
        assertEquals(listOf("One two", "three fou…"), wrap("One two three four five"))
        assertEquals(listOf("Incompreh…"), wrap("Incomprehensible title"))
        assertEquals("", Lines.cut("") { true })
    }

    @Test
    fun `the selected card is always in view`() {
        for (count in 1..8) {
            val row = RowState(3).apply { set(count) }
            assertFalse(row.move(-1))
            val steps = List(count - 1) { 1 } + List(count - 1) { -1 }
            for (step in steps) {
                assertTrue(row.move(step))
                assertTrue(row.index in row.scroll until row.scroll + row.shown)
                assertTrue(row.scroll + row.shown <= count)
            }
            assertEquals(0, row.index)
            assertEquals(0, row.scroll)
        }
    }
}
