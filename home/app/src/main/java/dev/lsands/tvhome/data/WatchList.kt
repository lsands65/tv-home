package dev.lsands.tvhome.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.tv.TvContract
import android.net.Uri
import android.os.Handler
import android.util.Log
import dev.lsands.tvhome.watch.Program
import dev.lsands.tvhome.watch.WatchCard
import dev.lsands.tvhome.watch.WatchRow
import dev.lsands.tvhome.watch.WatchRows
import java.net.URISyntaxException
import java.util.concurrent.Executor

/** What the apps on this TV have put on its watch list. */
class WatchList(private val context: Context, private val worker: Executor, private val main: Handler) {
    val isAllowed get() = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun load(onRows: (Map<String, WatchRow>) -> Unit) {
        if (!isAllowed) return
        worker.execute {
            val rows = WatchRows.of(
                read(TvContract.WatchNextPrograms.CONTENT_URI, started = true) +
                    read(TvContract.PreviewPrograms.CONTENT_URI, started = false),
            )
            main.post { onRows(rows) }
        }
    }

    /** What pressing a card starts. Only ever something in the app the card came from. */
    fun intentFor(card: WatchCard): Intent? {
        val intent = try {
            Intent.parseUri(card.open ?: return null, Intent.URI_INTENT_SCHEME or Intent.URI_ANDROID_APP_SCHEME)
        } catch (e: URISyntaxException) {
            return null
        }
        intent.selector = null
        // A card may not borrow Home's own access to anything.
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        val component = intent.component
        if (component == null) intent.setPackage(card.packageName)
        else if (component.packageName != card.packageName) return null
        return intent
    }

    private fun read(uri: Uri, started: Boolean): List<Program> = try {
        context.contentResolver.query(uri, null, null, null, null)?.use { rows(it, started) }.orEmpty()
    } catch (e: RuntimeException) {
        Log.w("WatchList", "The TV did not share $uri", e)
        emptyList()
    }

    private fun rows(cursor: Cursor, started: Boolean): List<Program> {
        fun text(name: String) = cursor.getColumnIndex(name).let { if (it < 0) null else cursor.getString(it) }.orEmpty()
        fun number(name: String) = cursor.getColumnIndex(name).let { if (it < 0) 0L else cursor.getLong(it) }
        val browsable = cursor.getColumnIndex("browsable")
        val result = ArrayList<Program>(cursor.count)
        while (cursor.moveToNext()) {
            if (browsable >= 0 && !cursor.isNull(browsable) && cursor.getInt(browsable) == 0) continue
            result += Program(
                packageName = text("package_name"),
                title = text("title"),
                season = text("season_display_number"),
                episode = text("episode_display_number"),
                episodeTitle = text("episode_title"),
                position = number("last_playback_position_millis"),
                duration = number("duration_millis"),
                art = text("poster_art_uri").ifEmpty { text("thumbnail_uri") },
                open = text("intent_uri"),
                started = started,
                rank = number(if (started) "last_engagement_time_utc_millis" else "weight"),
            )
        }
        return result
    }

    companion object {
        const val PERMISSION = "android.permission.READ_TV_LISTINGS"
    }
}
