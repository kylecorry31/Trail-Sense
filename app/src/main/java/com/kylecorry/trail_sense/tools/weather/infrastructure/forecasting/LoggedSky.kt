package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Reading
import java.time.Duration
import java.time.Instant

/**
 * @param recent the clouds logged in the past hour, where null is a clear sky
 * @param earlier the same for 1 to 4 hours ago
 */
internal data class LoggedSky(val recent: Set<CloudGenus?>, val earlier: Set<CloudGenus?>) {

    val isLogged = recent.isNotEmpty() || earlier.isNotEmpty()

    companion object {
        private val RECENT = Duration.ofHours(1)
        private val EARLIER = Duration.ofHours(4)

        val none = LoggedSky(emptySet(), emptySet())

        fun fromLoggedClouds(clouds: List<Reading<CloudGenus?>>, now: Instant): LoggedSky {
            return LoggedSky(
                getClouds(clouds, now, Duration.ZERO, RECENT),
                getClouds(clouds, now, RECENT, EARLIER)
            )
        }

        private fun getClouds(
            clouds: List<Reading<CloudGenus?>>,
            now: Instant,
            newest: Duration,
            oldest: Duration
        ): Set<CloudGenus?> {
            return clouds.filter {
                val age = Duration.between(it.time, now)
                age >= newest && age < oldest
            }.map { it.value }.toSet()
        }
    }
}
