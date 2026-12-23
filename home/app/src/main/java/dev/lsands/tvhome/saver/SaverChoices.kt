package dev.lsands.tvhome.saver

/** How long Home is left alone before the screensaver starts. */
enum class SaverWait(val label: String, val millis: Long) {
    HALF_MINUTE("After 30 seconds", 30_000),
    MINUTE("After 1 minute", 60_000),
    FIVE_MINUTES("After 5 minutes", 300_000),
    NEVER("Never", 0),
}

enum class SaverShow(val label: String) {
    PAINTINGS("Paintings"),
    FILMS("Aerial films"),
    BOTH("Both"),
}

/** Whether a painting or a film is next. */
class SaverTurns(private val show: SaverShow) {
    private var failures = 0
    private var filmWasLast = false

    fun filmIsNext(): Boolean {
        val film = failures < ENOUGH_FAILURES && when (show) {
            SaverShow.PAINTINGS -> false
            SaverShow.FILMS -> true
            SaverShow.BOTH -> !filmWasLast
        }
        filmWasLast = film
        return film
    }

    fun filmPlayed() {
        failures = 0
    }

    /** After a few in a row there are only paintings, until the screensaver starts again. */
    fun filmFailed() {
        failures++
    }

    private companion object {
        const val ENOUGH_FAILURES = 3
    }
}
