package dev.lsands.tvhome.dock

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A spring from 0 to 1. [response] is how long one swing takes, in milliseconds. With a [damping] of 1 it stops
 * without passing its end, and with less it goes past it and comes back.
 */
class SpringTo(private val response: Float, private val damping: Float) {
    fun at(time: Float): Float {
        if (time <= 0f) return 0f
        val speed = 2 * PI.toFloat() / response
        val left = exp(-damping * speed * time)
        if (damping >= 1f) return 1 - left * (1 + speed * time)
        val swing = speed * sqrt(1 - damping * damping)
        return 1 - left * (cos(swing * time) + damping * speed / swing * sin(swing * time))
    }
}
