package dev.lsands.tvhome.update

import android.content.Context

/** What the updater has to remember between two looks, apart from the choices people make. */
class UpdateNotes(context: Context) {
    private val saved = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    var lastCheck: Long
        get() = saved.getLong("last_check", 0L)
        set(value) = saved.edit().putLong("last_check", value).apply()

    /** The version Android would not install. It is not tried again unless someone asks. */
    var refused: Int
        get() = saved.getInt("refused", 0)
        set(value) = saved.edit().putInt("refused", value).apply()

    /** This TV wants a person to confirm every update, so none starts by itself. */
    var mustAsk: Boolean
        get() = saved.getBoolean("must_ask", false)
        set(value) = saved.edit().putBoolean("must_ask", value).apply()

    /** The version that is downloaded, and Android's number for it. Both 0 for none. */
    val readyCode get() = saved.getInt("ready_code", 0)
    val readySession get() = saved.getInt("ready_session", 0)

    // Written at once: installing ends the app before a later write would happen.
    fun setReady(code: Int, session: Int) {
        saved.edit().putInt("ready_code", code).putInt("ready_session", session).commit()
    }
}
