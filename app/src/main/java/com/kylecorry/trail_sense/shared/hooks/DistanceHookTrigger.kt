package com.kylecorry.trail_sense.shared.hooks

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance

internal class DistanceHookTrigger {

    private var lastLocation: Coordinate? = null
    private val lock = Any()
    private var lastReturnValue = false

    fun getValue(location: Coordinate, threshold: Distance, highAccuracy: Boolean = true): Boolean {
        synchronized(lock) {
            val last = lastLocation
            if (last == null) {
                lastLocation = location
                lastReturnValue = !lastReturnValue
                return lastReturnValue
            }

            if (location == last && threshold.value > 0) {
                return lastReturnValue
            }

            val distance = location.distanceTo(last, highAccuracy)
            if (distance >= threshold.meters().value) {
                lastLocation = location
                lastReturnValue = !lastReturnValue
                return lastReturnValue
            }

            return lastReturnValue
        }
    }

}
