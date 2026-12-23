package dev.lsands.tvhome

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.ListView

/** The fallback Home: a list of apps made of nothing that could have caused the crash. */
class PlainHome(private val activity: Activity, private val retry: () -> Unit) {
    fun show() {
        val packages = activity.packageManager
        val apps = packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)
            .map { it.loadLabel(packages).toString() to it.activityInfo.packageName }
            .filter { it.second != activity.packageName }
            .sortedBy { it.first.lowercase() }
        val lines = listOf("Home stopped working. Try again", "TV settings") + apps.map { it.first }
        val list = ListView(activity)
        list.adapter = ArrayAdapter(activity, android.R.layout.simple_list_item_1, lines)
        list.setOnItemClickListener { _, _, position, _ ->
            when (position) {
                0 -> retry()
                1 -> start(Intent(Settings.ACTION_SETTINGS))
                else -> packages.getLeanbackLaunchIntentForPackage(apps[position - 2].second)?.let(::start)
            }
        }
        activity.setContentView(list)
        list.requestFocus()
    }

    private fun start(intent: Intent) {
        try {
            activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: RuntimeException) {
            // Stay on the list.
        }
    }
}
