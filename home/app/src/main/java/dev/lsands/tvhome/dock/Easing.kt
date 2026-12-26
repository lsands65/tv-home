package dev.lsands.tvhome.dock

/** How far a movement is, from 0 to 1, at a moment from 0 to 1. On the way it may go past 1. */
interface Curve {
    fun at(progress: Float): Float
}

/** A weight on a spring: quick at first, a little too far, then at rest. */
object Spring : Curve {
    private const val DAMPING = .68
    private const val STIFFNESS = 9.5

    override fun at(progress: Float): Float {
        if (progress <= 0f) return 0f
        if (progress >= 1f) return 1f
        val swing = STIFFNESS * kotlin.math.sqrt(1 - DAMPING * DAMPING)
        val fade = kotlin.math.exp(-DAMPING * STIFFNESS * progress)
        val wave = kotlin.math.cos(swing * progress) + DAMPING * STIFFNESS / swing * kotlin.math.sin(swing * progress)
        return (1 - fade * wave).toFloat()
    }
}

/** A CSS-style cubic-bezier curve from 0,0 to 1,1. Unlike PathInterpolator, it may overshoot. */
class Easing(private val x1: Float, private val y1: Float, private val x2: Float, private val y2: Float) : Curve {
    override fun at(progress: Float): Float {
        if (progress <= 0f) return 0f
        if (progress >= 1f) return 1f
        var low = 0f
        var high = 1f
        repeat(14) {
            val middle = (low + high) / 2
            if (curve(middle, x1, x2) < progress) low = middle else high = middle
        }
        return curve((low + high) / 2, y1, y2)
    }

    private fun curve(t: Float, a: Float, b: Float): Float {
        val u = 1 - t
        return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t
    }

    companion object {
        val FOCUS = Easing(.2f, .8f, .2f, 1f)
        val MORPH = Easing(.3f, 1.2f, .5f, 1f)
        val BAND = Easing(.3f, 1.1f, .5f, 1f)
        val GLYPH = Easing(.3f, 1.35f, .5f, 1f)
    }
}
