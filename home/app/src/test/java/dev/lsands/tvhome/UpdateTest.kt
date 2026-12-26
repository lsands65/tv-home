package dev.lsands.tvhome

import dev.lsands.tvhome.update.Channel
import dev.lsands.tvhome.update.Release
import dev.lsands.tvhome.update.UpdateSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    private val text = "code=200\nname=2026.12.26-1609\ntag=v2026.12.26-1609\nfile=tv-home-2026.12.26-1609.apk\n"

    private fun release(code: Int) = Release(code, "n", "t", "f.apk")

    @Test
    fun `a release reads back and names its file`() {
        val release = Release.parse(text)!!
        assertEquals(200, release.code)
        assertEquals(
            "https://github.com/lsands65/tv-home/releases/download/v2026.12.26-1609/tv-home-2026.12.26-1609.apk",
            release.address,
        )
    }

    @Test
    fun `a broken or strange list is no release`() {
        assertNull(Release.parse(""))
        assertNull(Release.parse("<html>Sign in to this Wi-Fi</html>"))
        assertNull(Release.parse(text.replace("200", "many")))
        assertNull(Release.parse(text.replace("tag=v", "tag=../v")))
        assertNull(Release.parse("bad=\\u00zz"))
    }

    @Test
    fun `only something newer is installed, and the newest of all`() {
        assertNull(Release.toInstall(emptyList(), 5))
        assertNull(Release.toInstall(listOf(release(4), release(5)), 5))
        assertEquals(8, Release.toInstall(listOf(release(8), release(7)), 5)?.code)
    }

    @Test
    fun `beta also looks at stable, and stable never at beta`() {
        assertTrue(Channel.BETA.lists.containsAll(Channel.STABLE.lists))
        assertTrue(Channel.STABLE.lists.none { "beta" in it })
    }

    @Test
    fun `it looks again after a while, and when the clock was wrong`() {
        val now = 10 * UpdateSchedule.EVERY
        assertTrue(UpdateSchedule.isDue(0, now))
        assertFalse(UpdateSchedule.isDue(now, now))
        assertFalse(UpdateSchedule.isDue(now - UpdateSchedule.EVERY + 1, now))
        assertTrue(UpdateSchedule.isDue(now - UpdateSchedule.EVERY, now))
        assertTrue(UpdateSchedule.isDue(now + 1, now))
    }
}
