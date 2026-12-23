package dev.lsands.tvhome

import android.content.Context
import android.os.SystemClock
import java.io.File
import java.io.IOException

/**
 * Notices when Home keeps crashing. Without a working Home app this TV can end up restarting over and over, so
 * after two crashes in a minute Home comes up as a plain list of apps instead.
 */
class CrashGuard(context: Context) {
    private val record = File(context.filesDir, "crashes")

    fun install() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            note(SystemClock.elapsedRealtime())
            before?.uncaughtException(thread, error)
        }
    }

    fun isLooping() = isLooping(read(), SystemClock.elapsedRealtime())

    fun forget() {
        record.delete()
    }

    private fun note(now: Long) {
        try {
            record.writeText((read() + now).takeLast(LIMIT).joinToString("\n"))
        } catch (e: IOException) {
            // Nothing left to do: the app is going down.
        }
    }

    private fun read(): List<Long> = try {
        if (record.isFile) record.readLines().mapNotNull { it.toLongOrNull() } else emptyList()
    } catch (e: IOException) {
        emptyList()
    }

    companion object {
        private const val LIMIT = 2
        private const val WINDOW = 60_000L

        /** Times count from when the TV started, so ones from before a restart lie in the future and are ignored. */
        fun isLooping(crashes: List<Long>, now: Long) = crashes.count { now - it in 0..WINDOW } >= LIMIT
    }
}
