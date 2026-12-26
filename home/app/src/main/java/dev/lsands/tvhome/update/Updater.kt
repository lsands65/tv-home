package dev.lsands.tvhome.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Handler
import android.util.Log
import dev.lsands.tvhome.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Keeps TV Home up to date from the releases on GitHub. It looks and downloads only while Home is on screen, and
 * installs at the moment Home is left, because installing closes Home. Android itself does the installing, and
 * accepts only a file signed with the same key as the app that is running.
 */
class Updater(
    private val context: Context,
    private val main: Handler,
    private val channel: () -> Channel,
    private val onChange: () -> Unit = {},
) {
    private val installer = context.packageManager.packageInstaller
    private val notes = UpdateNotes(context)
    private var running: Check? = null
    private var failed = false

    /** A version is downloaded and waits to be installed. */
    val isReady get() = notes.readyCode > BuildConfig.VERSION_CODE && installer.getSessionInfo(notes.readySession) != null

    /** Whether Android lets TV Home install its own updates. Without that it asks a person every time. */
    val isAllowed get() = context.packageManager.canRequestPackageInstalls()

    val status get() = when {
        running != null -> "Checking"
        isReady -> "Ready"
        failed -> "Could not check"
        notes.refused > BuildConfig.VERSION_CODE -> "Did not install"
        notes.lastCheck != 0L -> "Up to date"
        else -> ""
    }

    fun checkIfDue() {
        if (running == null && UpdateSchedule.isDue(notes.lastCheck, System.currentTimeMillis())) check(false)
    }

    /** [asked] is when someone pressed the button, which also tries again what did not install before. */
    fun check(asked: Boolean) {
        running?.cancelled = true
        failed = false
        if (asked) notes.refused = 0
        running = Check(channel()).apply { start() }
        onChange()
    }

    /** What was downloaded may not belong to the channel that was just chosen. */
    fun channelChanged() {
        discardReady()
        check(true)
    }

    /** Home left the screen: stop looking, and install what is ready. */
    fun homeLeft() {
        running?.cancelled = true
        running = null
        if (isReady && isAllowed && !notes.mustAsk) install(false)
    }

    /** [asked] lets Android show its question, on a TV that insists on one. */
    fun install(asked: Boolean) {
        val id = notes.readySession
        val result = Intent(context, InstallResult::class.java)
            .putExtra(InstallResult.CODE, notes.readyCode)
            .putExtra(InstallResult.ASKED, asked)
        notes.setReady(0, 0)
        try {
            // Mutable, because Android adds the outcome to it. It names its receiver, so it can go nowhere else.
            val tell = PendingIntent.getBroadcast(
                context, 0, result, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            installer.openSession(id).use { it.commit(tell.intentSender) }
        } catch (e: IOException) {
            Log.w(TAG, "Could not install", e)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not install", e)
        }
    }

    private fun discardReady() {
        abandon(notes.readySession)
        notes.setReady(0, 0)
    }

    private fun abandon(session: Int) {
        try {
            if (session != 0) installer.abandonSession(session)
        } catch (e: RuntimeException) {
            // It is already gone.
        }
    }

    private inner class Check(private val channel: Channel) : Thread("update") {
        @Volatile
        var cancelled = false

        private val readyCode = notes.readyCode.takeIf { isReady } ?: 0
        private val readySession = notes.readySession
        private val refused = notes.refused

        override fun run() {
            var session = 0
            var release: Release? = null
            var worked = false
            try {
                // Left over from a download that was cut off with the power.
                for (old in installer.mySessions) if (old.sessionId != readySession && !old.isCommitted) abandon(old.sessionId)
                val found = channel.lists.mapNotNull { list -> read("${Release.ADDRESS}/$list")?.let(Release::parse) }
                release = Release.toInstall(found, maxOf(BuildConfig.VERSION_CODE, readyCode))?.takeIf { it.code != refused }
                if (release != null && !cancelled) session = download(release)
                worked = true
            } catch (e: IOException) {
                Log.i(TAG, "Could not check: ${e.message}")
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not check", e)
            }
            main.post { finish(worked, release, session) }
        }

        private fun finish(worked: Boolean, release: Release?, session: Int) {
            if (running !== this) {
                abandon(session)
                return
            }
            running = null
            failed = !worked
            // After a failure too, so a TV without internet does not ask every minute.
            notes.lastCheck = System.currentTimeMillis()
            if (release != null && session != 0) {
                discardReady()
                notes.setReady(release.code, session)
            }
            onChange()
        }

        private fun open(address: String): HttpURLConnection {
            val connection = URL(address).openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT
            connection.readTimeout = TIMEOUT
            connection.useCaches = false
            return connection
        }

        /** Null when there is no such release yet. */
        private fun read(address: String): String? {
            val connection = open(address)
            try {
                return when (val code = connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> connection.inputStream.use { stream ->
                        val part = ByteArray(LONGEST_LIST)
                        var size = 0
                        while (size < part.size) {
                            val count = stream.read(part, size, part.size - size)
                            if (count < 0) break
                            size += count
                        }
                        String(part, 0, size)
                    }
                    HttpURLConnection.HTTP_NOT_FOUND -> null
                    else -> throw IOException("the server answered $code")
                }
            } finally {
                connection.disconnect()
            }
        }

        /** Hands the file to Android as it comes in, and returns the session that holds it. */
        private fun download(release: Release): Int {
            val connection = open(release.address)
            var id = 0
            try {
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK) throw IOException("the server answered $code")
                val size = connection.contentLengthLong
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(context.packageName)
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                if (size > 0) params.setSize(size)
                id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    session.openWrite("home.apk", 0, size).use { out ->
                        val part = ByteArray(64 * 1024)
                        connection.inputStream.use { stream ->
                            while (true) {
                                if (cancelled) throw IOException("Home was left")
                                val count = stream.read(part)
                                if (count < 0) break
                                out.write(part, 0, count)
                            }
                        }
                        session.fsync(out)
                    }
                }
                return id
            } catch (e: Exception) {
                abandon(id)
                throw e
            } finally {
                connection.disconnect()
            }
        }
    }

    private companion object {
        const val TAG = "Updater"
        const val TIMEOUT = 15_000
        const val LONGEST_LIST = 4096
    }
}
