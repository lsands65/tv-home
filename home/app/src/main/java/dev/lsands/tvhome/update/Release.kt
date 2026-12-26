package dev.lsands.tvhome.update

import dev.lsands.tvhome.BuildConfig
import java.io.StringReader
import java.util.Properties

/**
 * Which versions this TV gets. Beta also gets the stable ones, so it is never behind. [branch] is where it reads its
 * list of paintings.
 */
enum class Channel(val label: String, val lists: List<String>, val branch: String) {
    STABLE("Stable", listOf("latest/download/${Release.LIST}"), "main"),
    BETA("Beta", listOf("latest/download/${Release.LIST}", "download/beta-latest/${Release.LIST}"), "beta"),
}

/** A version on GitHub, as its small text file there describes it. `releaseFiles` in install.gradle writes that file. */
data class Release(val code: Int, val name: String, val tag: String, val file: String) {
    val address get() = "$ADDRESS/download/$tag/$file"

    companion object {
        /** The releases of this repo on GitHub, except in the build that the tests update from. */
        const val ADDRESS = BuildConfig.UPDATES
        const val LIST = "latest.properties"
        private val PLAIN = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")

        /** Null if anything is missing or could point somewhere else than a file of a release. */
        fun parse(text: String): Release? {
            val read = Properties()
            try {
                read.load(StringReader(text))
            } catch (e: IllegalArgumentException) {
                return null
            }
            val code = read.getProperty("code")?.toIntOrNull() ?: return null
            val (name, tag, file) = listOf("name", "tag", "file").map { key ->
                read.getProperty(key)?.takeIf(PLAIN::matches) ?: return null
            }
            return Release(code, name, tag, file)
        }

        /** The newest of [found], if it is newer than what runs now. Android refuses to go back. */
        fun toInstall(found: List<Release>, running: Int) = found.maxByOrNull { it.code }?.takeIf { it.code > running }
    }
}

object UpdateSchedule {
    const val EVERY = 6 * 60 * 60_000L

    /** Also due when [last] is in the future, which happens when the TV's clock was wrong. */
    fun isDue(last: Long, now: Long) = now !in last until last + EVERY
}
