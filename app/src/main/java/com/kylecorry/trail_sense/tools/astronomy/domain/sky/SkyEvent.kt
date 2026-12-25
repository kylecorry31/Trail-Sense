package com.kylecorry.trail_sense.tools.astronomy.domain.sky

import com.kylecorry.sol.science.astronomy.meteors.MeteorShower
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.Eclipse
import java.time.Instant
import java.time.ZonedDateTime

/**
 * @param position where to look at the peak
 */
data class SkyEvent(
    val type: AstronomyEvent,
    val start: ZonedDateTime,
    val peak: ZonedDateTime,
    val end: ZonedDateTime,
    val position: CelestialObservation,
    val shower: MeteorShower? = null,
    val eclipse: Eclipse? = null
) {
    operator fun contains(time: Instant): Boolean {
        return time in start.toInstant()..end.toInstant()
    }
}
