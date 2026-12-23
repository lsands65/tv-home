package dev.lsands.tvhome.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.util.Log
import dev.lsands.tvhome.tiles.Tile
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor

/**
 * The apps on the TV. The last known list and its icons are kept on disk, so Home can draw its dock before
 * Android has answered. A refresh then loads only what changed.
 */
class AppCatalog(
    private val context: Context,
    private val worker: Executor,
    private val main: Handler,
    private val iconSize: Int,
) {
    private val packages = context.packageManager
    private val icons = IconMaker(packages, iconSize)
    private val folder = File(context.cacheDir, "apps-$iconSize")
    private val index = File(folder, "index")

    // Only used on the worker.
    private var known: List<Entry>? = null

    /** An app as it was when its icon was made. */
    private class Entry(val saved: SavedApp, val tile: Tile)

    /** Calls [onApps] on the main thread with the saved list, if there is one, and again if anything changed. */
    fun refresh(onApps: (List<Tile>) -> Unit) = worker.execute {
        if (known == null) known = readSaved()?.also { publish(it, onApps) }
        val old = known.orEmpty().associateBy { it.saved.packageName }
        val fresh = installed().map { app ->
            old[app.saved.packageName]?.takeIf { it.saved == app.saved } ?: load(app)
        }
        val same = known != null && fresh.map { it.saved } == known!!.map { it.saved }
        if (!same) {
            known = fresh
            publish(fresh, onApps)
            save(fresh, old)
        }
    }

    fun launchIntent(packageName: String): Intent? =
        packages.getLeanbackLaunchIntentForPackage(packageName) ?: packages.getLaunchIntentForPackage(packageName)

    private fun publish(entries: List<Entry>, onApps: (List<Tile>) -> Unit) {
        val tiles = entries.map { it.tile }
        main.post { onApps(tiles) }
    }

    private class Installed(val saved: SavedApp, val info: ResolveInfo)

    private fun installed(): List<Installed> {
        val forTv = query(Intent.CATEGORY_LEANBACK_LAUNCHER)
        // Apps made for phones that someone installed on purpose. The TV's own ones are parts, not apps.
        val others = query(Intent.CATEGORY_LAUNCHER)
            .filter { it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
        return (forTv + others)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }
            .mapNotNull { info ->
                val name = info.activityInfo.packageName
                try {
                    val label = info.activityInfo.applicationInfo.loadLabel(packages).toString()
                    Installed(SavedApp(name, packages.getPackageInfo(name, 0).lastUpdateTime, SavedApp.clean(label)), info)
                } catch (e: PackageManager.NameNotFoundException) {
                    null // Removed while we were looking.
                }
            }
            .sortedBy { it.saved.packageName }
    }

    private fun query(category: String) =
        packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)

    private fun load(app: Installed): Entry {
        val icon = try {
            icons.make(app.info.activityInfo)
        } catch (e: RuntimeException) {
            Log.w("AppCatalog", "No icon for ${app.saved.packageName}", e)
            null
        }
        return entry(app.saved, icon)
    }

    private fun entry(saved: SavedApp, icon: Bitmap?) =
        Entry(saved, Tile(saved.packageName, saved.label, Tile.Kind.APP, icon))

    private fun readSaved(): List<Entry>? = try {
        if (!index.isFile) null
        else index.readLines().mapNotNull(SavedApp::parse)
            // One without its picture is left out, and so loaded again.
            .mapNotNull { app -> BitmapFactory.decodeFile(iconFile(app).path)?.let { entry(app, it) } }
    } catch (e: IOException) {
        null
    }

    private fun save(entries: List<Entry>, old: Map<String, Entry>) {
        try {
            folder.mkdirs()
            for (entry in entries) {
                if (old[entry.saved.packageName] === entry) continue
                iconFile(entry.saved).outputStream().use { entry.tile.icon?.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            // Written last and moved into place, so a power cut never leaves a list without its icons.
            val draft = File(folder, "index.new")
            draft.writeText(entries.joinToString("\n") { it.saved.line() })
            if (!draft.renameTo(index)) throw IOException("could not replace $index")
            val current = entries.mapTo(HashSet()) { iconFile(it.saved).name }
            folder.listFiles()?.filter { it.name.endsWith(".png") && it.name !in current }?.forEach { it.delete() }
        } catch (e: IOException) {
            Log.w("AppCatalog", "Could not save the app list", e)
        }
    }

    private fun iconFile(app: SavedApp) = File(folder, "${app.packageName}-${app.updated}.png")
}

/** One line of the saved app list. */
data class SavedApp(val packageName: String, val updated: Long, val label: String) {
    fun line() = "$packageName\t$updated\t$label"

    companion object {
        fun clean(label: String) = label.replace(Regex("\\s+"), " ").trim()

        fun parse(line: String): SavedApp? {
            val parts = line.split('\t')
            return if (parts.size == 3) SavedApp(parts[0], parts[1].toLongOrNull() ?: return null, parts[2]) else null
        }
    }
}
