package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.science.astronomy.RiseSetTransitTimes
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.sol.science.shared.Season
import java.time.Duration

data class SunDay(
    val times: Map<SunTimesMode, RiseSetTransitTimes>,
    val risePosition: CelestialObservation?,
    val setPosition: CelestialObservation?,
    val highestPosition: CelestialObservation?,
    val daylight: Map<SunTimesMode, Duration>,
    val season: Season
)
