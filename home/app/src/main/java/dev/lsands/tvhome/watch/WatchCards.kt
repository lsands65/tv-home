package dev.lsands.tvhome.watch

/** Something an app would like to be picked up again, as the TV's watch list has it. */
data class Program(
    val packageName: String,
    val title: String,
    val season: String = "",
    val episode: String = "",
    val episodeTitle: String = "",
    val position: Long = 0,
    val duration: Long = 0,
    val art: String? = null,
    val open: String? = null,
    /** From the Continue watching list, as opposed to the app's own suggestions. */
    val started: Boolean = false,
    val rank: Long = 0,
)

/** What one card shows. [progress] is 0 when there is no bar. */
data class WatchCard(
    val packageName: String,
    val title: String,
    val detail: String,
    val progress: Float,
    val art: String?,
    val open: String?,
)

/** One app's cards. */
data class WatchRow(val title: String, val cards: List<WatchCard>)

object WatchRows {
    const val MOST = 8

    /** Rows by package. What was started comes first, newest first, then suggestions, heaviest first. */
    fun of(programs: List<Program>): Map<String, WatchRow> = programs
        .filter { it.packageName.isNotEmpty() && it.title.isNotBlank() }
        .groupBy { it.packageName }
        .mapValues { (_, all) ->
            val cards = all
                .sortedWith(compareByDescending<Program> { it.started }.thenByDescending { it.rank })
                // Apps often list the same show in both places.
                .distinctBy { it.title.trim().lowercase() }
                .take(MOST)
            WatchRow(if (cards.any { it.started }) "Keep watching" else "Suggested", cards.map(::card))
        }

    private fun card(program: Program) = WatchCard(
        packageName = program.packageName,
        title = program.title.trim(),
        detail = detail(program),
        progress = if (program.duration > 0 && program.position > 0) {
            (program.position / program.duration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        },
        art = program.art?.takeIf { it.isNotBlank() },
        open = program.open?.takeIf { it.isNotBlank() },
    )

    private fun detail(program: Program): String = when {
        program.season.isNotBlank() && program.episode.isNotBlank() -> "S${program.season.trim()} E${program.episode.trim()}"
        program.episodeTitle.trim().equals(program.title.trim(), ignoreCase = true) -> ""
        else -> program.episodeTitle.trim()
    }
}

object Lines {
    /** [text] over at most two lines that [fits] says fit. What is left over is cut with an ellipsis. */
    fun wrap(text: String, fits: (String) -> Boolean): List<String> {
        if (fits(text)) return listOf(text)
        val words = text.split(' ')
        var count = 0
        while (count < words.size && fits(words.take(count + 1).joinToString(" "))) count++
        // A first word that is too long on its own is cut, and there is no second line.
        if (count == 0) return listOf(cut(text, fits))
        return listOf(words.take(count).joinToString(" "), cut(words.drop(count).joinToString(" "), fits))
    }

    fun cut(text: String, fits: (String) -> Boolean): String {
        if (fits(text)) return text
        var end = text.length
        while (end > 0 && !fits(text.take(end).trimEnd() + "…")) end--
        return text.take(end).trimEnd() + "…"
    }
}

/** Which card is selected and which are in view. */
class RowState(private val inView: Int) {
    var count = 0
        private set
    var index = 0
        private set
    var scroll = 0
        private set

    fun set(count: Int) {
        this.count = count
        index = 0
        scroll = 0
    }

    fun move(by: Int): Boolean {
        val new = (index + by).coerceIn(0, maxOf(0, count - 1))
        if (new == index) return false
        index = new
        scroll = scroll.coerceIn(maxOf(0, index - inView + 1), index)
        return true
    }

    val shown get() = minOf(count, inView)
}
