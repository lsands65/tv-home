package dev.lsands.tvhome.looks

/**
 * Everything that decides how Home looks. Sizes are pixels on a 1920x1080 screen; views multiply them by
 * [Look.scaleFor] so a different resolution keeps the same proportions.
 */
enum class Look(
    val label: String,
    val scenes: List<Scene>,
    val clock: ClockStyle,
    val dock: DockStyle,
    val scrim: Scrim,
) {
    SCENIC(
        label = "Scenic",
        scenes = listOf("night", "golden", "water", "fog", "dawn").map { name ->
            Scene(
                backdrop = "scenes/$name.jpg",
                cutout = if (name == "water") null else "scenes/${name}_fg.webp",
                glass = "scenes/${name}_glass.jpg",
                sky = when (name) {
                    "fog" -> .5f
                    "dawn" -> .22f
                    else -> 0f
                },
            )
        },
        clock = ClockStyle.BehindTheScenery,
        dock = DockStyle(top = 890f, left = null, glass = true, labelAbove = 78f),
        scrim = Scrim(520f, intArrayOf(0x00060912, 0x9E060912.toInt()), floatArrayOf(0f, 1f)),
    ),
    GALLERY(
        label = "Gallery",
        scenes = listOf(
            "hudson-river", "lake-george", "sunset-on-the-river", "light-on-the-sea", "wooded-landscape", "herdsmen",
        ).map { Scene(backdrop = "gallery/$it.jpg") },
        clock = ClockStyle.BottomRight,
        dock = DockStyle(top = 908f, left = 96f, glass = false, labelAbove = 62f),
        scrim = Scrim(
            700f,
            intArrayOf(0x00120B06, 0x80120B06.toInt(), 0xDB120B06.toInt()),
            floatArrayOf(0f, .45f, 1f),
        ),
    );

    companion object {
        const val WIDTH = 1920f
        const val HEIGHT = 1080f

        fun scaleFor(widthPx: Int) = widthPx / WIDTH

        fun named(name: String?) = entries.firstOrNull { it.name == name } ?: SCENIC
    }
}

/** One background. [cutout] is drawn in front of the clock; [glass] is the same picture, blurred ahead of time. */
data class Scene(
    val backdrop: String,
    val cutout: String? = null,
    val glass: String? = null,
    /** How much to darken the top of a pale sky, so the clock and date stand out. */
    val sky: Float = 0f,
)

enum class ClockStyle { BehindTheScenery, BottomRight }

/** [left] is null when the dock is centered. [labelAbove] is how far the app's name sits above the dock. */
data class DockStyle(val top: Float, val left: Float?, val glass: Boolean, val labelAbove: Float)

/** The shade at the bottom of the screen that keeps the dock readable. */
class Scrim(val height: Float, val colors: IntArray, val stops: FloatArray)

object Tiles {
    const val SIZE = 116f
    const val RADIUS = 30f
    const val GAP = 26f
    const val STEP = SIZE + GAP
    const val FOCUS_SCALE = 1.14f
    const val RING = 5f

    /** Room around a tile for its ring and shadow. Nothing may be drawn outside it. */
    const val MARGIN = 56f

    const val BAND_PADDING = 24f
    const val BAND_RADIUS = 54f

    /** The most tiles that fit in a row in both looks, with the More apps button. */
    const val MAX_IN_ROW = 9
}

/** Durations in milliseconds. */
object Motion {
    const val FOCUS = 200f

    const val MORPH = 460f
    const val MORPH_FADE = 220f
    const val MORPH_GLYPH = 420f
    const val LABEL_HIDDEN = 300f
    const val LABEL_FADE = 140f

    /** Dock tiles leave from the right, one after another; the other apps follow. */
    const val LEAVE_STAGGER = 28f
    const val ENTER_DELAY = 90f
    const val ENTER_STAGGER = 34f
    const val RETURN_DELAY = 120f
    const val RETURN_STAGGER = 28f
    const val GO_STAGGER = 24f

    const val LEAVE_DISTANCE = 170f
    const val LEAVE_SCALE = .55f
    const val ENTER_SCALE = .35f

    const val SCENE_FADE = 1200L
    const val PANEL = 260L
}

object Ink {
    const val WHITE = 0xFFFFFFFF.toInt()
    const val SOFT = 0xC2FFFFFF.toInt()
    const val PANEL = 0xFF131722.toInt()
    const val PANEL_SHADE = 0x8005070D.toInt()
    const val ON_WHITE = 0xFF131722.toInt()
    const val ON_WHITE_SOFT = 0xFF3C4457.toInt()
    const val SPLASH = 0xFF06080E.toInt()
}
