package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.science.meteorology.Meteorology
import kotlin.math.PI

object Raindrops {

    /**
     * @return the time from a drop touching the ground to it having spread out, D / v
     */
    fun contactSeconds(diameterMillimeters: Float): Float {
        return diameterMillimeters / 1000f / Meteorology.getRaindropTerminalVelocity(diameterMillimeters)
    }

    /**
     * @return the lowest frequency of the sound of a drop landing, which lasts about its contact time
     */
    fun impactHertz(diameterMillimeters: Float): Float {
        return 1f / (2f * PI.toFloat() * contactSeconds(diameterMillimeters))
    }

    // WHY: The force of a drop rises to its peak in about a fifth of the contact time (Gordillo et al. 2018)
    fun peakForceHertz(diameterMillimeters: Float): Float {
        return impactHertz(diameterMillimeters) / 0.2f
    }

    /* WHY: The force of a drop rises as it touches and falls away as it spreads. The sound follows how fast the
     * force changes, about D v^3, and lasts about the contact time. */
    fun impactEnergy(diameterMillimeters: Float): Float {
        val speed = Meteorology.getRaindropTerminalVelocity(diameterMillimeters)
        val pressure = diameterMillimeters * speed * speed * speed
        return pressure * pressure * contactSeconds(diameterMillimeters)
    }
}
