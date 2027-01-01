package dev.lsands.tvhome

import dev.lsands.tvhome.settings.DockEdits
import dev.lsands.tvhome.settings.cycle
import dev.lsands.tvhome.tiles.Arrangement
import dev.lsands.tvhome.tiles.Tile
import org.junit.Assert.assertEquals
import org.junit.Test

class ArrangementTest {
    private val apps = listOf("Zebra", "apple", "Mango").map { Tile(it, it, Tile.Kind.APP) }

    private fun keys(tiles: List<Tile>) = tiles.map { it.key }

    @Test
    fun `the dock follows the saved order and skips what is not installed`() {
        val result = Arrangement.of(apps, listOf("Mango", "gone", Tile.STEAM.key, "apple"), emptySet(), 8)
        assertEquals(listOf("Mango", Tile.STEAM.key, "apple"), keys(result.dock))
        assertEquals(listOf(Tile.ART.key, Tile.SAVER.key, Tile.SETTINGS.key, "Zebra"), keys(result.more))
    }

    @Test
    fun `hidden apps are nowhere, but settings can always be reached`() {
        val result = Arrangement.of(apps, listOf("apple"), setOf("apple", "Zebra", Tile.SETTINGS.key), 8)
        assertEquals(emptyList<String>(), keys(result.dock))
        assertEquals(listOf(Tile.ART.key, "Mango", Tile.SAVER.key, Tile.SETTINGS.key, Tile.STEAM.key), keys(result.more))
    }

    @Test
    fun `what does not fit in the dock is behind More apps`() {
        val result = Arrangement.of(apps, listOf("Zebra", "apple", "Mango"), emptySet(), 2)
        assertEquals(listOf("Zebra", "apple"), keys(result.dock))
        assertEquals(listOf("Mango", Tile.SAVER.key), keys(result.more).filter { it == "Mango" || it == Tile.SAVER.key })
    }

    @Test
    fun `dock edits`() {
        assertEquals(listOf("a", "b", "c"), DockEdits.toggle(listOf("a", "b"), "c", 3))
        assertEquals(listOf("b"), DockEdits.toggle(listOf("a", "b"), "a", 3))
        assertEquals(listOf("a", "b"), DockEdits.toggle(listOf("a", "b"), "c", 2))
        assertEquals(listOf("b", "a"), DockEdits.shift(listOf("a", "b"), "a", 1))
        assertEquals(listOf("a", "b"), DockEdits.shift(listOf("a", "b"), "a", -1))
        assertEquals(listOf("a", "b"), DockEdits.shift(listOf("a", "b"), "x", 1))
    }

    @Test
    fun `choices go around`() {
        assertEquals("a", listOf("a", "b").cycle("b", 1))
        assertEquals("b", listOf("a", "b").cycle("a", -1))
    }
}
