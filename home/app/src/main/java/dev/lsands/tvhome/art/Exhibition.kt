package dev.lsands.tvhome.art

import java.time.LocalDate
import java.util.UUID
import kotlin.random.Random

/** A part of the year, from one month and day to another. It may run over New Year. */
data class Season(val name: String, val from: Int, val to: Int) {
    fun isOn(date: LocalDate): Boolean {
        val day = dayOfYear(date.monthValue, date.dayOfMonth)
        return if (from <= to) day in from..to else day >= from || day <= to
    }

    val length get() = (to - from).mod(12 * LONGEST_MONTH)

    companion object {
        private const val LONGEST_MONTH = 31

        /** As if every month had 31 days, which is all that comparing needs. */
        fun dayOfYear(month: Int, day: Int) = (month - 1) * LONGEST_MONTH + day - 1
    }
}

/** A painting at a museum. Without [seasons] it is for all year. */
data class Piece(val address: String, val title: String, val artist: String, val seasons: Set<String> = emptySet()) {
    val caption get() = "$title\n$artist"

    /** What its picture is called on this TV. */
    val file get() = "${UUID.nameUUIDFromBytes(address.toByteArray())}.jpg"

    val isBuiltIn get() = BUILT_IN.any { it.address == address }

    companion object {
        /** The paintings that came with the app, for a TV without internet. Their addresses are in its assets. */
        val BUILT_IN = listOf(
            Piece("gallery/hudson-river.jpg", "Autumn, On the Hudson River", "Jasper Francis Cropsey"),
            Piece("gallery/lake-george.jpg", "Lake George", "John William Casilear"),
            Piece("gallery/sunset-on-the-river.jpg", "Sunset on the River", "Charles-François Daubigny"),
            Piece("gallery/light-on-the-sea.jpg", "A Light on the Sea", "Winslow Homer"),
            Piece("gallery/wooded-landscape.jpg", "A Wooded Landscape", "Meindert Hobbema"),
            Piece("gallery/herdsmen.jpg", "Herdsmen Tending Cattle", "Aelbert Cuyp"),
        )
    }
}

/** What `art/list.txt` in the repo says. */
class ArtList(private val seasons: List<Season>, private val pieces: List<Piece>) {
    /**
     * The paintings for the week of [date]: up to half are of the season, those of the shortest season first, and
     * they take turns with paintings for all year. The same all week, so each is fetched only once.
     */
    fun week(date: LocalDate): List<Piece> {
        val on = seasons.filter { it.isOn(date) }.associate { it.name to it.length }
        val shuffled = pieces.shuffled(Random(Math.floorDiv(date.toEpochDay(), 7L)))
        val seasonal = shuffled.filter { piece -> piece.seasons.any(on::containsKey) }
            .sortedBy { piece -> piece.seasons.minOf { on[it] ?: Int.MAX_VALUE } }
            .take(MOST / 2)
        val always = shuffled.filter { it.seasons.isEmpty() }.take(MOST - seasonal.size)
        return (0 until maxOf(seasonal.size, always.size)).flatMap { listOfNotNull(seasonal.getOrNull(it), always.getOrNull(it)) }
    }

    companion object {
        /** The most paintings a TV keeps, at well under 1 MB each. */
        const val MOST = 24
        private val DAY = Regex("(\\d\\d)-(\\d\\d)")

        /** Null if there is no painting in it, as in the page a hotel's Wi-Fi sends. Lines that make no sense are left out. */
        fun parse(text: String, plainHttp: Boolean = false): ArtList? {
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            val seasons = lines.filter { it.startsWith("season ") }.mapNotNull(::season)
            val names = seasons.mapTo(HashSet()) { it.name }
            val pieces = lines.mapNotNull { piece(it, plainHttp) }.filter { names.containsAll(it.seasons) }
            return if (pieces.isEmpty()) null else ArtList(seasons, pieces)
        }

        private fun season(line: String): Season? {
            val parts = line.split(' ').filter { it.isNotEmpty() }
            if (parts.size != 4) return null
            return Season(parts[1], day(parts[2]) ?: return null, day(parts[3]) ?: return null)
        }

        private fun day(text: String): Int? {
            val (month, day) = DAY.matchEntire(text)?.destructured ?: return null
            return Season.dayOfYear(month.toInt(), day.toInt()).takeIf { month.toInt() in 1..12 && day.toInt() in 1..31 }
        }

        private fun piece(line: String, plainHttp: Boolean): Piece? {
            val parts = line.split('|').map { it.trim() }
            if (parts.size !in 3..4) return null
            if (!parts[0].startsWith("https://") && !(plainHttp && parts[0].startsWith("http://"))) return null
            val seasons = parts.getOrElse(3) { "" }.split(' ').filterTo(LinkedHashSet()) { it.isNotEmpty() }
            return Piece(parts[0], parts[1], parts[2], seasons)
        }
    }
}
