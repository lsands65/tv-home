package dev.lsands.tvhome.dock

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.LinearInterpolator
import dev.lsands.tvhome.looks.Look
import dev.lsands.tvhome.looks.Motion

/** Where everything is, some milliseconds after an app was left. No Android in here, so it is unit tested. */
object ComeBackPlan {
    private val SCENERY = SpringTo(750f, 1f)
    private val DOCK = SpringTo(500f, .8f)
    private val TILE = SpringTo(380f, .55f)

    /** How large the background is. It starts closer by. */
    fun scenery(time: Float) = mix(1.14f, 1f, SCENERY.at(time))

    /** How far the dock still is below its place, on a 1920-wide screen. It starts under the edge. */
    fun dock(time: Float) = mix(270f, 0f, DOCK.at(time - 60))

    /** How large the selected tile is, next to its usual size. */
    fun tile(time: Float) = mix(.7f, 1f, TILE.at(time - 170))

    /** How dark Home is. */
    fun shade(time: Float): Float {
        val t = (time / 420f).coerceIn(0f, 1f)
        return .55f * (1 - t * t * (3 - 2 * t))
    }

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
}

/** Coming back from an app: the background settles and gets light, and the dock springs up from below. */
class ComeBack(private val scenery: View, private val dock: DockView, private val shade: View) {
    private val scale = Look.scaleFor(dock.resources.displayMetrics.widthPixels)
    private val clock = ValueAnimator.ofFloat(0f, Motion.COME_BACK).apply {
        startDelay = Motion.COME_BACK_DELAY
        duration = Motion.COME_BACK.toLong()
        interpolator = LinearInterpolator()
        addUpdateListener { step(it.animatedValue as Float) }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) = rest()
        })
    }

    init {
        shade.visibility = View.GONE
    }

    fun play() {
        clock.cancel()
        shade.visibility = View.VISIBLE
        step(0f)
        clock.start()
    }

    /** Jumps to rest, so nothing keeps moving behind another app. */
    fun stop() {
        clock.cancel()
        rest()
    }

    private fun step(time: Float) = place(
        ComeBackPlan.scenery(time), ComeBackPlan.dock(time), ComeBackPlan.tile(time), ComeBackPlan.shade(time),
    )

    private fun rest() {
        place(1f, 0f, 1f, 0f)
        shade.visibility = View.GONE
    }

    private fun place(size: Float, below: Float, tile: Float, dark: Float) {
        scenery.scaleX = size
        scenery.scaleY = size
        dock.translationY = below * scale
        dock.pop = tile
        shade.alpha = dark
    }
}
