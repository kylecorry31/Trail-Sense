package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import com.kylecorry.sol.science.meteorology.Meteorology
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.tools.weather.domain.WeatherObservation
import java.time.Duration
import java.time.Instant

internal object ForecastPressures {
    private val MIN_DURATION = Duration.ofMinutes(10)
    private val MIN_MAX_READING_AGE = Duration.ofHours(3)

    /**
     * @param observations sea level readings, oldest first
     * @return the pressures with the atmospheric tide removed, or empty when the readings span less than 10 minutes
     */
    fun getPressures(observations: List<WeatherObservation>): List<Reading<Pressure>> {
        if (!hasEnoughReadings(observations)) {
            return emptyList()
        }
        return observations.map { removeTide(it) }
    }

    fun takeIfLastIsRecent(
        pressures: List<Reading<Pressure>>,
        updateFrequency: Duration,
        now: Instant
    ): List<Reading<Pressure>> {
        val last = pressures.lastOrNull() ?: return emptyList()
        val isRecent = Duration.between(last.time, now) <= getMaxReadingAge(updateFrequency)
        return if (isRecent) pressures else emptyList()
    }

    fun getMaxReadingAge(updateFrequency: Duration): Duration {
        return maxOf(MIN_MAX_READING_AGE, updateFrequency.multipliedBy(2))
    }

    private fun removeTide(observation: WeatherObservation): Reading<Pressure> {
        val reading = observation.pressureReading()
        val tide = Meteorology.getPressureTide(reading.time, observation.location).hpa().value
        val pressure = Pressure.hpa(reading.value.hpa().value - tide).convertTo(reading.value.units)
        return reading.copy(value = pressure)
    }

    private fun hasEnoughReadings(readings: List<WeatherObservation>): Boolean {
        val start = readings.minOfOrNull { it.time } ?: return false
        val end = readings.maxOf { it.time }
        return Duration.between(start, end) >= MIN_DURATION
    }
}
