package dev.lsands.tvhome.scene

enum class BackgroundChange(val label: String) {
    NEVER("Never"),
    EVERY_MINUTE("Every minute"),
    EVERY_HOUR("Every hour"),
}

object SceneSchedule {
    const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE

    /** Whether a background last changed at [last] should change at [now]. Also right after hours in another app. */
    fun isDue(change: BackgroundChange, last: Long, now: Long): Boolean = when (change) {
        BackgroundChange.NEVER -> false
        BackgroundChange.EVERY_MINUTE -> now / MINUTE != last / MINUTE
        BackgroundChange.EVERY_HOUR -> now / HOUR != last / HOUR
    }

    /** Milliseconds from [now] until the clock shows the next minute. */
    fun untilNextMinute(now: Long): Long = MINUTE - now % MINUTE
}
