package dev.lsands.tvhome.dock

import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Tiles

/** A rounded box, in pixels of a 1920-wide screen. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float, val radius: Float)

/** How the app that was open shrinks into its tile when Home comes back. */
object Landing {
    val SCREEN = Box(0f, 0f, Look.WIDTH, Look.HEIGHT, 0f)

    /** The face of a tile in [pose], in a dock that starts at [top]. A selected tile is larger, around its middle. */
    fun face(pose: Pose, top: Float): Box {
        val x = pose.x + Tiles.SIZE / 2
        val y = top + Tiles.SIZE / 2
        val half = Tiles.SIZE / 2 * pose.scale
        return Box(x - half, y - half, x + half, y + half, Tiles.RADIUS * pose.scale)
    }

    /** Between the whole screen, at 0, and [face], at 1. */
    fun at(progress: Float, face: Box) = Box(
        mix(SCREEN.left, face.left, progress),
        mix(SCREEN.top, face.top, progress),
        mix(SCREEN.right, face.right, progress),
        mix(SCREEN.bottom, face.bottom, progress),
        // Rounded early, and more while it is large, so it is a card from the moment it leaves the edges of the screen.
        face.radius * (2 - progress) * (progress * 5).coerceAtMost(1f),
    )

    /** How much of the app's icon shows on the card. */
    fun icon(progress: Float) = (progress / .12f).coerceIn(0f, 1f)

    /** The size of the icon, as a part of the card's height. It starts small in the middle, like on a splash screen. */
    fun iconSize(progress: Float) = mix(.36f, 1f, progress)

    /** How far the card has gone from dark to the color of the icon. Late, so a white one never lights up the room. */
    fun tint(progress: Float) = ((progress - .3f) / .5f).coerceIn(0f, 1f)

    /** How solid the card is. It turns into its own tile, but fades over the More apps button. */
    fun card(progress: Float, onOwnTile: Boolean) = if (onOwnTile) 1f else 1 - ((progress - .75f) / .25f).coerceIn(0f, 1f)

    private fun mix(a: Float, b: Float, t: Float) = if (t >= 1f) b else a + (b - a) * t
}
