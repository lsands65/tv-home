package dev.lsands.tvhome

import dev.lsands.tvhome.dock.DockPlan
import dev.lsands.tvhome.dock.DockState
import dev.lsands.tvhome.looks.Tiles
import dev.lsands.tvhome.tiles.Arrangement
import dev.lsands.tvhome.tiles.Tile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockStateTest {
    private fun tiles(prefix: String, count: Int) = List(count) { Tile("$prefix$it", "$prefix$it", Tile.Kind.APP) }

    private fun state(dock: Int, more: Int) =
        DockState(Tiles.MAX_IN_ROW).apply { set(Arrangement(tiles("d", dock), tiles("m", more))) }

    @Test
    fun `starts on the first tile and stops at both ends`() {
        val state = state(3, 2)
        assertEquals("d0", state.selected.key)
        assertFalse(state.move(-1))
        repeat(3) { assertTrue(state.move(1)) }
        assertEquals(Tile.Kind.MORE, state.selected.kind)
        assertFalse(state.move(1))
    }

    @Test
    fun `opening lands beside the button and closing comes back to it`() {
        val state = state(3, 4)
        assertTrue(state.open())
        assertEquals("m3", state.selected.key)
        assertEquals(5, state.rowSize)
        assertTrue(state.move(1))
        assertEquals(Tile.Kind.MORE, state.selected.kind)
        assertEquals(4, state.slot)
        assertTrue(state.close())
        assertEquals(Tile.Kind.MORE, state.selected.kind)
        assertEquals(3, state.slot)
    }

    @Test
    fun `does not open with nothing to show`() {
        assertFalse(state(3, 0).open())
    }

    @Test
    fun `every app can be reached and is in view when selected, however many there are`() {
        for (count in 1..30) {
            val state = state(6, count)
            state.open()
            val seen = mutableListOf(state.selected.key)
            while (state.move(-1)) {
                seen += state.selected.key
                assertTrue(state.inView(count - seen.size))
                assertTrue(state.slot in 0 until state.rowSize - 1)
            }
            assertEquals(tiles("m", count).map { it.key }.reversed(), seen)
            repeat(count) { assertTrue(state.move(1)) }
            assertEquals(Tile.Kind.MORE, state.selected.kind)
            assertEquals(state.rowSize - 1, state.slot)
            assertTrue(state.rowSize <= Tiles.MAX_IN_ROW)
        }
    }

    @Test
    fun `an app list that arrives later keeps the selection`() {
        val state = state(3, 3)
        state.move(1)
        state.set(Arrangement(tiles("d", 5).reversed(), tiles("m", 3)))
        assertEquals("d1", state.selected.key)
        state.set(Arrangement(tiles("x", 1), tiles("m", 3)))
        assertEquals("x0", state.selected.key)
    }

    @Test
    fun `losing every other app while they are showing brings the dock back`() {
        val state = state(2, 1)
        state.open()
        state.set(Arrangement(tiles("d", 2), emptyList()))
        assertFalse(state.isOpen)
        assertEquals(2, state.slot)
        assertEquals(Tile.Kind.MORE, state.selected.kind)
    }

    @Test
    fun `an app added from the other apps is selected in the dock`() {
        val state = state(2, 3)
        state.open()
        state.set(Arrangement(tiles("d", 2) + tiles("m", 3)[2], tiles("m", 2)))
        state.closeOn("m2")
        assertFalse(state.isOpen)
        assertEquals("m2", state.selected.key)
        assertEquals(2, state.slot)
    }

    @Test
    fun `taking a tile away selects the one that takes its place`() {
        val state = state(3, 1)
        state.move(1)
        state.set(Arrangement(tiles("d", 3) - tiles("d", 3)[1], tiles("m", 1) + tiles("d", 3)[1]))
        assertEquals("d2", state.selected.key)
        state.set(Arrangement(tiles("d", 1), tiles("m", 1)))
        assertEquals("d0", state.selected.key)
    }

    @Test
    fun `an empty dock still has the button`() {
        val state = state(0, 2)
        assertEquals(Tile.Kind.MORE, state.selected.kind)
        assertEquals(1, state.rowSize)
    }

    @Test
    fun `a full row stays on screen in both looks`() {
        val state = state(Tiles.MAX_IN_ROW - 1, 30)
        for (left in listOf(null, 96f)) {
            for (open in listOf(false, true)) {
                if (open) state.open() else state.reset()
                val plan = DockPlan(state, left)
                assertTrue(plan.rowStart >= Tiles.BAND_PADDING)
                // The Gallery clock starts at about 1400.
                assertTrue(plan.rowEnd < if (left == null) 1920f else 1400f)
            }
        }
    }

    @Test
    fun `exactly one tile is selected and hidden rows are not seen`() {
        val state = state(4, 12)
        for (open in listOf(false, true)) {
            if (open) state.open()
            val plan = DockPlan(state, null)
            val dock = state.dock.indices.map(plan::dockTile)
            val more = state.more.indices.map(plan::moreTile)
            assertEquals(1, (dock + more + plan.button()).count { it.focus == 1f })
            assertEquals(if (open) 0 else 4, dock.count { it.alpha == 1f })
            assertEquals(if (open) 8 else 0, more.count { it.alpha == 1f })
        }
    }
}
