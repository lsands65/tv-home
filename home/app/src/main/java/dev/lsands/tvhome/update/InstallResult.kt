package dev.lsands.tvhome.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log

/** Android says here how installing an update went. */
class InstallResult : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notes = UpdateNotes(context)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        Log.i("Updater", "Installing ended with $status: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> notes.refused = 0
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                if (intent.getBooleanExtra(ASKED, false)) showQuestion(context, intent) else waitForPerson(context, notes, intent)
            // Someone said no, or the update was set aside for a person. It is offered again later.
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> notes.refused = intent.getIntExtra(CODE, 0)
        }
    }

    private fun showQuestion(context: Context, intent: Intent) {
        @Suppress("DEPRECATION") // Its replacement is newer than Android 12.
        val question = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
        try {
            context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: RuntimeException) {
            Log.w("Updater", "Could not ask", e)
        }
    }

    /** Nobody asked for a question on screen now. The next look downloads it again, for the button in Settings. */
    private fun waitForPerson(context: Context, notes: UpdateNotes, intent: Intent) {
        notes.mustAsk = true
        notes.lastCheck = 0
        try {
            context.packageManager.packageInstaller.abandonSession(intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, 0))
        } catch (e: RuntimeException) {
            // It is already gone.
        }
    }

    companion object {
        const val CODE = "code"
        const val ASKED = "asked"
    }
}
