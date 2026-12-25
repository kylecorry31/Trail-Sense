package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.science.astronomy.RiseSetTransitTimes
import com.kylecorry.sol.science.astronomy.units.CelestialObservation

data class MoonDay(
    val times: RiseSetTransitTimes,
    val risePosition: CelestialObservation?,
    val setPosition: CelestialObservation?,
    val highestPosition: CelestialObservation?,
    val isSupermoon: Boolean
)
