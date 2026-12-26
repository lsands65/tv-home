package dev.lsands.tvhome

import dev.lsands.tvhome.dock.Box
import dev.lsands.tvhome.dock.Easing
import dev.lsands.tvhome.dock.Landing
import dev.lsands.tvhome.dock.Pose
import dev.lsands.tvhome.looks.Tiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LandingTest {
    private val face = Landing.face(Pose(300f, Tiles.FOCUS_SCALE, 1f, 1f), 890f)

    @Test
    fun `a selected tile is larger around its own middle`() {
        assertEquals(Box(300f, 890f, 416f, 1006f, Tiles.RADIUS), Landing.face(Pose(300f, 1f, 1f, 0f), 890f))
        assertEquals(358f, (face.left + face.right) / 2, .01f)
        assertEquals(948f, (face.top + face.bottom) / 2, .01f)
        assertEquals(Tiles.SIZE * Tiles.FOCUS_SCALE, face.right - face.left, .01f)
    }

    @Test
    fun `the card goes from the whole screen to exactly the tile`() {
        assertEquals(Landing.SCREEN, Landing.at(0f, face))
        assertEquals(face, Landing.at(1f, face))
    }

    @Test
    fun `the card covers its tile all the way, so the tile is never seen twice`() {
        for (step in 0..100) {
            val now = Landing.at(Easing.COME_BACK.at(step / 100f), face)
            assertTrue(now.left <= face.left && now.top <= face.top && now.right >= face.right && now.bottom >= face.bottom)
        }
    }

    @Test
    fun `the card ends as the icon, and is gone over another tile`() {
        assertEquals(0f, Landing.icon(0f), 0f)
        assertEquals(1f, Landing.icon(1f), 0f)
        assertEquals(1f, Landing.card(1f, onOwnTile = true), 0f)
        assertEquals(1f, Landing.card(0f, onOwnTile = false), 0f)
        assertEquals(0f, Landing.card(1f, onOwnTile = false), 0f)
    }
}
