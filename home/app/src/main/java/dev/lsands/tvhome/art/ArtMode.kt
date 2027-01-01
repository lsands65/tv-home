package dev.lsands.tvhome.art

import java.time.Instant
import java.time.ZoneId

/** Which paintings Art mode goes through. */
enum class ArtShow(val label: String) {
    ALL("This week's paintings"),
    FAVORITES("Favorites"),
}

/** How long one painting stays, unless the remote asks for another. */
enum class ArtPace(val label: String) {
    HOUR("An hour"),
    DAY("A day"),
    ALWAYS("Until you change it"),
    ;

    /** Whether a painting that came at [since] should make room at [now]. 0 is never. Also right after days without Art mode. */
    fun isDue(since: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean = since != 0L && when (this) {
        // A clock that was set back counts too, or a painting could stay for years.
        HOUR -> now - since !in 0 until ArtStay.HOUR_MILLIS
        DAY -> date(since, zone) != date(now, zone)
        ALWAYS -> false
    }

    private fun date(time: Long, zone: ZoneId) = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
}

/** From when in the evening the art is darker. It lasts until six in the morning. */
enum class ArtDim(val label: String, private val from: Int) {
    NEVER("Never", 24),
    SIX("From 6 PM", 18),
    EIGHT("From 8 PM", 20),
    TEN("From 10 PM", 22),
    ;

    fun isDark(hour: Int) = this != NEVER && (hour >= from || hour < MORNING)

    private companion object {
        const val MORNING = 6
    }
}

/** How long Art mode keeps the TV on after the last button. After that the TV's own sleep timer decides. */
enum class ArtStay(val label: String, private val hours: Long) {
    TV("As long as the TV does", 0),
    TWO("For 2 hours", 2),
    FOUR("For 4 hours", 4),
    EIGHT("For 8 hours", 8),
    ALWAYS("Until you leave it", Long.MAX_VALUE),
    ;

    /** [passed] is the milliseconds since the last button. */
    fun keepsOn(passed: Long) = this == ALWAYS || passed < hours * HOUR_MILLIS

    companion object {
        const val HOUR_MILLIS = 60 * 60_000L
    }
}

/** The paintings that were saved with OK, oldest first. They stay on the TV when their week is over. */
object Favorites {
    /** At about 1 MB each. */
    const val MOST = 60

    /** Adds [piece] at the end, or takes it out. The same list if it is full. */
    fun toggle(all: List<Piece>, piece: Piece): List<Piece> = when {
        has(all, piece) -> all.filter { it.address != piece.address }
        all.size >= MOST -> all
        else -> all + piece
    }

    /** By address, because the list may have corrected a title since. */
    fun has(all: List<Piece>, piece: Piece) = all.any { it.address == piece.address }

    fun write(all: List<Piece>) = all.joinToString("\n") { "${it.address}|${it.title}|${it.artist}" }

    /** Leaves out paintings that came with an earlier version of the app and are gone. */
    fun read(text: String): List<Piece> = text.lines().mapNotNull { line ->
        val parts = line.split('|')
        if (parts.size == 3) Piece(parts[0], parts[1], parts[2]) else null
    }.filter { it.isBuiltIn || "://" in it.address }
}
