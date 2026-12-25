package com.kylecorry.trail_sense.tools.tides.ui

import com.kylecorry.sol.math.interpolation.Interpolation

/**
 * Moves waves for a moment, then calms them until they are still and mostly flat
 */
class WaveMotion {

    /**
     * How long the waves have moved in seconds, which passes slower than real time while they start and stop
     */
    var position = 0.0
        private set

    /**
     * The height of the waves, from mostly flat when they are still to 1 at full speed
     */
    val height: Float
        get() = Interpolation.lerp(speed * speed * (3 - 2 * speed), STILL_HEIGHT, 1f)

    val isMoving: Boolean
        get() = remainingMillis > 0 || speed > 0f

    private var speed = 0f
    private var remainingMillis = 0L

    fun start() {
        remainingMillis = MOVE_MILLIS
    }

    fun stop() {
        remainingMillis = 0
        speed = 0f
    }

    fun advance(millis: Long) {
        speed = if (remainingMillis > 0) {
            (speed + millis / SPEED_UP_MILLIS).coerceAtMost(1f)
        } else {
            (speed - millis / SLOW_DOWN_MILLIS).coerceAtLeast(0f)
        }
        remainingMillis = (remainingMillis - millis).coerceAtLeast(0)
        position += speed * millis / 1000.0
    }

    private companion object {
        const val STILL_HEIGHT = 0.15f
        const val MOVE_MILLIS = 400L
        const val SPEED_UP_MILLIS = 300f
        const val SLOW_DOWN_MILLIS = 1500f
    }
}
