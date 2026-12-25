package com.kylecorry.trail_sense.tools.astronomy.ui.sky

import android.content.Context
import com.kylecorry.andromeda.core.math.DecimalFormatter
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.science.astronomy.moon.MoonPhase
import com.kylecorry.sol.science.astronomy.units.CelestialObservation
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.declination.DeclinationUtils
import com.kylecorry.trail_sense.shared.readableName
import com.kylecorry.trail_sense.shared.views.DetailsSection
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.MoonDay
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SunDay
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * @param declination the declination to subtract from true north
 */
class AstronomyDetailsFactory(private val context: Context, private val declination: Float) {

    private val formatter = FormatService.getInstance(context)
    private val eventFormatter = SkyFormatter(context)

    /**
     * @param sunTimesMode the mode which daylight is measured with
     */
    fun getSun(sun: SunDay, sunTimesMode: SunTimesMode): List<DetailsSection> {
        val actual = sun.times.getValue(SunTimesMode.Actual)
        val daylight = sun.daylight.getValue(sunTimesMode)
        return listOf(
            DetailsSection.Table(
                getRiseSetColumns(),
                listOf(
                    getTimes(R.string.sun_actual, actual.rise, actual.set),
                    getDirections(sun.risePosition, sun.setPosition)
                ) + listOf(
                    R.string.sun_civil to SunTimesMode.Civil,
                    R.string.sun_nautical to SunTimesMode.Nautical,
                    R.string.sun_astronomical to SunTimesMode.Astronomical
                ).map { (label, mode) ->
                    val times = sun.times.getValue(mode)
                    getTimes(label, times.rise, times.set)
                }
            ),
            getValues(
                R.string.noon to formatTime(actual.transit),
                R.string.astronomy_altitude_peak to formatAltitude(sun.highestPosition),
                R.string.season to formatter.formatSeason(sun.season)
            ),
            getValues(
                R.string.daylight to formatter.formatDuration(daylight),
                R.string.night to formatter.formatDuration(Duration.ofDays(1) - daylight)
            )
        )
    }

    fun getMoon(moon: MoonDay, phase: MoonPhase): List<DetailsSection> {
        return listOf(
            DetailsSection.Table(
                getRiseSetColumns(),
                listOf(
                    getTimes(R.string.time, moon.times.rise, moon.times.set),
                    getDirections(moon.risePosition, moon.setPosition)
                )
            ),
            getValues(
                R.string.moon_phase to formatter.formatMoonPhase(phase.phase),
                R.string.illumination to formatter.formatPercentage(phase.illumination),
                R.string.supermoon to formatter.formatBooleanYesNo(moon.isSupermoon)
            ),
            getValues(
                R.string.peak_time to formatTime(moon.times.transit),
                R.string.astronomy_altitude_peak to formatAltitude(moon.highestPosition)
            )
        )
    }

    fun getEvent(event: SkyEvent): List<DetailsSection> {
        val direction = R.string.astronomy_direction_peak to formatDirection(event.position)
        val altitude = R.string.astronomy_altitude_peak to formatAltitude(event.position)
        val viewing = eventFormatter.formatViewing(event).orEmpty()
        val peakDate = event.peak.toLocalDate()
        val times = getValues(
            R.string.start_time to formatTime(event.start, peakDate),
            R.string.peak_time to formatTime(event.peak, peakDate),
            R.string.end_time to formatTime(event.end, peakDate)
        )
        return listOf(times) + when {
            event.shower != null -> listOf(
                getValues(R.string.name to event.shower.readableName(), direction, altitude),
                getValues(R.string.rate to viewing)
            )

            event.eclipse != null -> listOf(
                getValues(direction, altitude, R.string.duration to formatter.formatDuration(event.eclipse.duration)),
                getValues(
                    R.string.obscuration to viewing,
                    R.string.magnitude to DecimalFormatter.format(event.eclipse.magnitude, 2)
                )
            )

            else -> emptyList()
        }
    }

    fun formatPosition(position: CelestialObservation): String {
        return context.getString(
            if (position.altitude < 0) R.string.sky_position_below_horizon else R.string.sky_position_up,
            formatter.formatDegrees(abs(position.altitude)),
            formatDirection(position)
        )
    }

    private fun formatTime(time: ZonedDateTime?): String {
        return time?.let { formatter.formatTime(it, includeSeconds = false) } ?: context.getString(R.string.none)
    }

    /**
     * @param displayDate the date which doesn't need to be shown with the time
     */
    private fun formatTime(time: ZonedDateTime, displayDate: LocalDate): String {
        val date = time.toLocalDate()
        return formatter.join(
            formatTime(time),
            if (date != displayDate) formatter.formatRelativeDate(date, abbreviateMonth = true) else null,
            separator = FormatService.Separator.NewLine
        )
    }

    private fun getRiseSetColumns(): List<String> {
        return listOf(context.getString(R.string.astronomy_rise), context.getString(R.string.astronomy_set))
    }

    private fun getTimes(label: Int, rise: ZonedDateTime?, set: ZonedDateTime?): Pair<String, List<String>> {
        return context.getString(label) to listOf(formatTime(rise), formatTime(set))
    }

    private fun getDirections(rise: CelestialObservation?, set: CelestialObservation?): Pair<String, List<String>> {
        return context.getString(R.string.direction) to listOf(rise, set).map {
            it?.let(::formatDirection) ?: context.getString(R.string.none)
        }
    }

    private fun getValues(vararg values: Pair<Int, String>): DetailsSection {
        return DetailsSection.Values(values.map { (label, value) -> context.getString(label) to value })
    }

    private fun formatDirection(position: CelestialObservation): String {
        val bearing = DeclinationUtils.fromTrueNorthBearing(position.azimuth, declination)
        return formatter.join(
            formatter.formatDegrees(bearing.value, replace360 = true),
            formatter.formatDirection(bearing.direction),
            separator = FormatService.Separator.Space
        )
    }

    private fun formatAltitude(position: CelestialObservation?): String {
        return position?.let { formatter.formatDegrees(it.altitude) } ?: context.getString(R.string.none)
    }
}
