package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Reading
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.time.Duration
import java.time.Instant
import java.util.stream.Stream

internal class LoggedSkyTest {

    @ParameterizedTest
    @MethodSource("provideClouds")
    fun `splits the logged clouds by age`(clouds: List<Reading<CloudGenus?>>, expected: LoggedSky) {
        assertEquals(expected, LoggedSky.fromLoggedClouds(clouds, now))
    }

    companion object {
        private val now = Instant.parse("2026-11-28T12:00:00Z")

        private fun log(minutesAgo: Long, vararg genera: CloudGenus?): List<Reading<CloudGenus?>> {
            return genera.map { Reading(it, now.minus(Duration.ofMinutes(minutesAgo))) }
        }

        @JvmStatic
        fun provideClouds(): Stream<Arguments> {
            return Stream.of(
                Arguments.of(emptyList<Reading<CloudGenus?>>(), LoggedSky.none),
                Arguments.of(log(300, CloudGenus.Stratus), LoggedSky.none),
                Arguments.of(log(-10, CloudGenus.Stratus), LoggedSky.none),
                Arguments.of(log(10, null), LoggedSky(setOf(null), emptySet())),
                Arguments.of(log(10, CloudGenus.Cumulus), LoggedSky(setOf(CloudGenus.Cumulus), emptySet())),
                Arguments.of(
                    log(10, CloudGenus.Cumulus, CloudGenus.Altostratus),
                    LoggedSky(setOf(CloudGenus.Cumulus, CloudGenus.Altostratus), emptySet())
                ),
                Arguments.of(
                    log(40, CloudGenus.Stratus) + log(10, null),
                    LoggedSky(setOf(CloudGenus.Stratus, null), emptySet())
                ),
                Arguments.of(
                    log(200, CloudGenus.Cirrus) + log(120, CloudGenus.Cirrostratus) + log(20, CloudGenus.Altostratus),
                    LoggedSky(setOf(CloudGenus.Altostratus), setOf(CloudGenus.Cirrus, CloudGenus.Cirrostratus))
                ),
                Arguments.of(log(90, CloudGenus.Cumulus), LoggedSky(emptySet(), setOf(CloudGenus.Cumulus)))
            )
        }
    }
}
