package dev.lsands.tvhome.looks

import dev.lsands.tvhome.art.Piece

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
        // Only for a TV without internet. The others come from art/Paintings.kt.
        scenes = Piece.BUILT_IN.map { Scene(backdrop = it.address) },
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

/** One background. [backdrop] is in the app's assets, or a file if it starts with a slash. [cutout] is drawn in front of the clock; [glass] is the same picture, blurred ahead of time. */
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

    /** While OK is down, and the other tiles while one has its menu open. */
    const val HELD_SCALE = .9f
    const val DIMMED = .22f
    const val JIGGLE_DEGREES = 1.7f
    const val RING = 5f

    /** Dark space between a tile and its ring, so the ring shows around white tiles too. */
    const val RING_GAP = 5f

    /** Room around a tile for its ring and shadow. Nothing may be drawn outside it. */
    const val MARGIN = 56f

    const val BAND_PADDING = 24f
    const val BAND_RADIUS = 54f

    /** The most tiles that fit in a row in both looks, with the More apps button. */
    const val MAX_IN_ROW = 9
}

/** The cards above the dock. */
object Cards {
    const val WIDTH = 452f
    const val HEIGHT = 136f
    const val GAP = 28f
    const val RADIUS = 30f
    const val PADDING = 16f
    const val ART_WIDTH = 176f
    const val ART_HEIGHT = 104f
    const val ART_RADIUS = 16f
    const val TEXT_LEFT = PADDING + ART_WIDTH + 22f
    const val TEXT_WIDTH = WIDTH - TEXT_LEFT - PADDING - 8f

    const val FOCUS_SCALE = 1.05f
    const val RING = 5f

    /** Room around a card for its ring. Nothing may be drawn outside it. */
    const val MARGIN = 14f

    /** From the top of a card to the top of the dock, and to the top of the row's title. */
    const val ABOVE_DOCK = 254f
    const val TITLE_ABOVE = 58f

    const val IN_VIEW = 3
}

/** The border around a painting in Art mode, as of card in a frame. [bevel] is its cut edge. */
enum class Mat(val label: String, val paper: Int, val bevel: Int) {
    NONE("None", 0, 0),
    WHITE("White", 0xFFF1EFEA.toInt(), 0xFFCFCBC2.toInt()),
    CREAM("Cream", 0xFFE4D9C3.toInt(), 0xFFF6F0E2.toInt()),
    DARK("Dark", 0xFF26272B.toInt(), 0xFF4A4B50.toInt()),
    ;

    companion object {
        /** The least there is on any side. */
        const val EDGE = 104f
        const val BEVEL = 4f
    }
}

/** The menu that holding OK on a tile opens. */
object Menu {
    const val WIDTH = 420f
    const val LINE = 76f
    const val PADDING = 12f
    const val TEXT_INSET = 22f
    const val RADIUS = 38f

    /** How small it is when it comes out of its tile. */
    const val SCALE_FROM = .25f

    /** From its bottom to the top of the dock, and the least room beside it. */
    const val ABOVE_DOCK = 40f
    const val EDGE = 48f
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

    /** Coming back from an app. The delay lets Home's first picture reach the screen, so the start is seen. */
    const val COME_BACK = 1000f
    const val COME_BACK_DELAY = 50L

    const val SCENE_FADE = 1200L
    const val PANEL = 260L

    const val SPRING = 480f
    const val VANISH = 200f
    const val SOFT = 260L

    /** Half a swing of a tile that can be moved, and how many before it rests if nobody does. */
    const val JIGGLE = 125L
    const val JIGGLES = 480

    const val SAVER_FADE = 1800L
    const val SAVER_PICTURE = 45_000L

    /** How long the name of a painting stays. */
    const val SAVER_CAPTION = 8_000L

    /** From one painting to the next with the remote. */
    const val ART_BROWSE = 600L
}

object Ink {
    const val WHITE = 0xFFFFFFFF.toInt()
    const val SOFT = 0xC2FFFFFF.toInt()
    const val PANEL = 0xFF131722.toInt()
    const val PANEL_SHADE = 0x8005070D.toInt()
    const val ON_WHITE = 0xFF131722.toInt()
    const val ON_WHITE_SOFT = 0xFF3C4457.toInt()
    const val RING_GAP = 0xFF131722.toInt()
    const val CARD = 0xDB2C1E14.toInt()
    const val CARD_EMPTY = 0x28FFFFFF
    const val CARD_DETAIL = 0xDBFFFFFF.toInt()
    const val BAR = 0x47FFFFFF
    const val GLASS_TINT = 0x570A0E1A
    const val PLAQUE = 0xE0131722.toInt()
    const val MENU = 0xC72A2E3A.toInt()
    const val MENU_ALONE = 0xF0262A35.toInt()
    const val MENU_EDGE = 0x26FFFFFF
    const val RED = 0xFFFF7A70.toInt()
    const val RED_ON_WHITE = 0xFFD70015.toInt()
    const val SOFT_SHADE = 0x59060912
    const val SOFT_SHADE_ALONE = 0xB3060912.toInt()
    const val SPLASH = 0xFF06080E.toInt()
}
