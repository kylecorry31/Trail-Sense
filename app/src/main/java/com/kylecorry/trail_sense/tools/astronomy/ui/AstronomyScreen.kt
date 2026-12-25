package com.kylecorry.trail_sense.tools.astronomy.ui

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.astronomy.RiseSetTransitTimes
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.science.astronomy.moon.MoonPhase
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.extensions.SelectedTime
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.ChartPeriod
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.HorizonCrossing
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.LightStage
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.MoonDay
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.Sky
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SunDay
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.AstronomyViewMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

data class AstronomySettings(
    val viewMode: AstronomyViewMode,
    val sunTimesMode: SunTimesMode,
    val centerSunAndMoon: Boolean,
    val showAtmosphere: Boolean,
    val isLowPowerModeOn: Boolean
) {
    val showsDirection = viewMode == AstronomyViewMode.Direction
}

/**
 * @param time the selected time, or the same time of day on the date of the sky while the selected date is loading
 * @param period the times shown on the chart and timeline
 * @param declination the declination to subtract from true north
 * @param details what is shown instead of the overview, or null to show the overview
 */
data class AstronomyScreen(
    val sky: Sky,
    val time: Instant,
    val isNow: Boolean,
    val period: Range<Instant>,
    val settings: AstronomySettings,
    val declination: Float,
    val sun: SunStatus,
    val overview: AstronomyOverview,
    val details: AstronomyDetails?
) {
    companion object {
        private const val MAX_SKY_DISTANCE_METERS = 10_000f
        private val HALF_DAY = Duration.ofHours(12)

        /**
         * @param sky the last sky that loaded, which can be for another date or location
         * @param location the user's location, or null if it isn't known
         */
        fun from(
            sky: Sky?,
            location: Coordinate?,
            selected: SelectedTime,
            settings: AstronomySettings,
            declination: Float,
            sheet: AstronomySheet?
        ): AstronomyScreen? {
            if (sky == null || location == null || sky.location.distanceTo(location) >= MAX_SKY_DISTANCE_METERS) {
                return null
            }
            val isLoaded = sky.covers(selected.time - HALF_DAY, selected.time + HALF_DAY)
            val time = if (isLoaded) selected.time else selected.time.toZonedDateTime().with(sky.date).toInstant()
            return AstronomyScreen(
                sky,
                time,
                selected.isNow,
                ChartPeriod.get(
                    time,
                    selected.now,
                    centered = !settings.showsDirection && settings.centerSunAndMoon
                ),
                settings,
                declination,
                SunStatus.from(sky, time, settings.sunTimesMode),
                AstronomyOverview(
                    sky,
                    sky.sunDay.times.getValue(settings.sunTimesMode),
                    today = selected.now.toZonedDateTime().toLocalDate()
                ),
                sheet?.let { AstronomyDetails.from(it, sky, time, settings.sunTimesMode) }
            )
        }
    }
}

/**
 * @param next the next sunrise or sunset, or null if there isn't one soon
 * @param nextTwilight when it gets dark or light, or null if there isn't one or [next] is already for a twilight
 */
data class SunStatus(
    val light: LightStage,
    val isUp: Boolean,
    val next: HorizonCrossing?,
    val nextTwilight: HorizonCrossing?
) {
    companion object {
        fun from(sky: Sky, time: Instant, mode: SunTimesMode): SunStatus {
            val crossings = sky.getSunCrossings(mode)
            return SunStatus(
                sky.getLightStage(time),
                crossings.isUp(time),
                crossings.getNext(time),
                if (mode == SunTimesMode.Actual) sky.getNextCivilTwilight(time) else null
            )
        }
    }
}

/**
 * @param today the date that names such as Tomorrow are relative to, so they are shown again when it changes
 */
data class AstronomyOverview(val sky: Sky, val sunTimes: RiseSetTransitTimes, val today: LocalDate)

sealed interface AstronomyDetails {
    data class Sun(
        val day: SunDay,
        val position: CelestialObservation,
        val timesMode: SunTimesMode
    ) : AstronomyDetails

    data class Moon(val day: MoonDay, val position: CelestialObservation, val phase: MoonPhase) : AstronomyDetails

    data class Event(val event: SkyEvent) : AstronomyDetails

    companion object {
        fun from(sheet: AstronomySheet, sky: Sky, time: Instant, sunTimesMode: SunTimesMode): AstronomyDetails {
            return when (sheet) {
                AstronomySheet.Sun -> Sun(sky.sunDay, sky.sun.getPosition(time), sunTimesMode)
                AstronomySheet.Moon -> Moon(
                    sky.moonDay,
                    sky.moon.getPosition(time),
                    AstronomyService().getMoonPhase(time.toZonedDateTime())
                )

                is AstronomySheet.Event -> Event(sheet.event)
            }
        }
    }
}
