package dev.lsands.tvhome

import dev.lsands.tvhome.dock.ComeBackPlan
import dev.lsands.tvhome.dock.SpringTo
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComeBackTest {
    @Test
    fun `a spring starts at rest, and only a loose one passes its end`() {
        val firm = SpringTo(500f, 1f)
        val loose = SpringTo(500f, .6f)
        assertEquals(0f, firm.at(-10f), 0f)
        assertEquals(0f, loose.at(0f), 0f)
        assertTrue((0..2000).all { firm.at(it.toFloat()) <= 1f })
        assertTrue((0..2000).any { loose.at(it.toFloat()) > 1.05f })
    }

    @Test
    fun `the dock starts under the edge of the screen in both looks`() {
        for (look in Look.entries) assertTrue(look.dock.top + ComeBackPlan.dock(0f) >= Look.HEIGHT)
    }

    @Test
    fun `the background always covers the screen`() {
        assertTrue((0..1000).all { ComeBackPlan.scenery(it.toFloat()) >= 1f })
    }

    @Test
    fun `everything has arrived when the time is over, so nothing jumps`() {
        val end = Motion.COME_BACK
        assertEquals(1f, ComeBackPlan.scenery(end), .001f)
        assertEquals(0f, ComeBackPlan.dock(end), .5f)
        assertEquals(1f, ComeBackPlan.tile(end), .005f)
        assertEquals(0f, ComeBackPlan.shade(end), 0f)
    }
}
