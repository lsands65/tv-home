package dev.lsands.tvhome

import dev.lsands.tvhome.scene.Softener
import dev.lsands.tvhome.dock.Spring
import dev.lsands.tvhome.data.HdmiInput
import dev.lsands.tvhome.data.SavedApp
import dev.lsands.tvhome.data.TvInputs
import dev.lsands.tvhome.dock.Easing
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.scene.BackgroundChange
import dev.lsands.tvhome.scene.SceneLoader
import dev.lsands.tvhome.scene.SceneSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SmallPartsTest {
    private val minute = SceneSchedule.MINUTE

    @Test
    fun `backgrounds change on time and after time away`() {
        val start = 100 * 60 * minute
        assertFalse(SceneSchedule.isDue(BackgroundChange.NEVER, start, start + 500 * minute))
        assertFalse(SceneSchedule.isDue(BackgroundChange.EVERY_MINUTE, start, start + minute - 1))
        assertTrue(SceneSchedule.isDue(BackgroundChange.EVERY_MINUTE, start, start + minute))
        assertFalse(SceneSchedule.isDue(BackgroundChange.EVERY_HOUR, start, start + 59 * minute))
        assertTrue(SceneSchedule.isDue(BackgroundChange.EVERY_HOUR, start, start + 61 * minute))
    }

    @Test
    fun `the timer wakes when the minute turns`() {
        assertEquals(minute, SceneSchedule.untilNextMinute(5 * minute))
        assertEquals(1, SceneSchedule.untilNextMinute(5 * minute - 1))
    }

    @Test
    fun `two crashes in a minute are a loop, old ones and ones from before a restart are not`() {
        assertFalse(CrashGuard.isLooping(listOf(1_000), 2_000))
        assertTrue(CrashGuard.isLooping(listOf(1_000, 5_000), 9_000))
        assertFalse(CrashGuard.isLooping(listOf(1_000, 5_000), 100_000))
        assertFalse(CrashGuard.isLooping(listOf(500_000, 501_000), 9_000))
    }

    @Test
    fun `a saved app reads back`() {
        val app = SavedApp("tv.example", 123, SavedApp.clean("  Big\tScreen\nTV "))
        assertEquals("Big Screen TV", app.label)
        assertEquals(app, SavedApp.parse(app.line()))
        assertNull(SavedApp.parse("half a line"))
        assertNull(SavedApp.parse("a\tnot a number\tb"))
    }

    @Test
    fun `sockets with the same name get numbers`() {
        val inputs = listOf(HdmiInput("a", "HDMI"), HdmiInput("b", "HDMI"), HdmiInput("c", "Console"))
        assertEquals(listOf("HDMI 1", "HDMI 2", "Console"), TvInputs.numbered(inputs).map { it.label })
    }

    @Test
    fun `curves start and end where they should, and the morph overshoots`() {
        for (curve in listOf(Easing.FOCUS, Easing.MORPH, Easing.BAND, Easing.GLYPH)) {
            assertEquals(0f, curve.at(-1f), 0f)
            assertEquals(1f, curve.at(2f), 0f)
        }
        assertTrue((1..99).any { Easing.MORPH.at(it / 100f) > 1f })
        assertTrue((1..99).none { Easing.FOCUS.at(it / 100f) > 1.0001f })
    }

    @Test
    fun `pictures are not decoded larger than needed or smaller than shown`() {
        assertEquals(1, SceneLoader.sampleSize(1920, 1920))
        assertEquals(4, SceneLoader.sampleSize(1920, 480))
        assertEquals(1, SceneLoader.sampleSize(1920, 3840))
    }

    @Test
    fun `every picture a look names is in the app`() {
        val assets = File("src/main/assets").takeIf { it.isDirectory } ?: File("app/src/main/assets")
        for (scene in Look.entries.flatMap { it.scenes }) {
            for (path in listOfNotNull(scene.backdrop, scene.cutout, scene.glass)) {
                assertTrue(path, File(assets, path).isFile)
            }
        }
    }

    @Test
    fun `a spring ends where it should, after going a little too far`() {
        val way = (0..100).map { Spring.at(it / 100f) }
        assertEquals(0f, way.first(), 0f)
        assertEquals(1f, way.last(), 0f)
        assertEquals(1f, way[99], .01f)
        assertTrue(way.max() in 1.02f..1.1f)
    }

    @Test
    fun `softening evens out a picture and keeps its size and colors`() {
        val white = 0xFFFFFFFF.toInt()
        assertTrue(Softener.soften(IntArray(12 * 5) { white }, 12, 5, 2).all { it == white })
        val soft = Softener.soften(IntArray(40 * 20) { if (it % 40 < 20) white else 0xFF000000.toInt() }, 40, 20, 3)
        assertEquals(800, soft.size)
        assertEquals(white, soft[0])
        assertEquals(0xFF000000.toInt(), soft[39])
        assertTrue(soft[20] and 255 in 60..195)
    }
}
