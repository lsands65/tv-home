package dev.lsands.tvhome.saver

/** How long Home is left alone before the screensaver starts. */
enum class SaverWait(val label: String, val millis: Long) {
    HALF_MINUTE("After 30 seconds", 30_000),
    MINUTE("After 1 minute", 60_000),
    FIVE_MINUTES("After 5 minutes", 300_000),
    NEVER("Never", 0),
}

enum class SaverShow(val label: String, internal vararg val kinds: SaverKind) {
    PAINTINGS("Paintings", SaverKind.PAINTING),
    FILMS("Aerial films", SaverKind.FILM),
    PHOTOS("Your photos", SaverKind.PHOTO),
    EVERYTHING("Everything", SaverKind.FILM, SaverKind.PHOTO, SaverKind.PAINTING),
}

enum class SaverKind { PAINTING, FILM, PHOTO }

/** What comes next. What cannot be shown is left out, and paintings, which always can, take the place of nothing. */
class SaverTurns(show: SaverShow, hasPhotos: Boolean) {
    private val kinds = show.kinds.filterTo(mutableListOf()) { it != SaverKind.PHOTO || hasPhotos }
    private var last: SaverKind? = null
    private var failures = 0

    fun next(): SaverKind {
        val next = if (kinds.isEmpty()) SaverKind.PAINTING else kinds[(kinds.indexOf(last) + 1) % kinds.size]
        last = next
        return next
    }

    fun filmPlayed() {
        failures = 0
    }

    /** After a few in a row there are no more films, until the screensaver starts again. */
    fun filmFailed() {
        if (++failures < ENOUGH_FAILURES) return
        // The kind before it, so that the turn goes on to the one after it.
        last = kinds.getOrNull(kinds.indexOf(SaverKind.FILM) - 1)
        kinds -= SaverKind.FILM
    }

    private companion object {
        const val ENOUGH_FAILURES = 3
    }
}
