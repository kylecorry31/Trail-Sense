package com.kylecorry.trail_sense.tools.weather.domain.sealevel

import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.shared.data.DataUtils
import com.kylecorry.trail_sense.tools.weather.domain.RawWeatherObservation
import java.time.Duration

object PressureCalibration {

    const val DEFAULT_SMOOTHING = 0.5f
    private const val MILLIS_PER_HOUR = 3_600_000f

    private val HOURLY_SMOOTHING_OPTIONS = DataUtils.AutomaticSmoothingOptions(
        targetNoise = 0.1f,
        minimumSpan = 1f,
        maximumSpan = 4f,
        spanStep = 0.5f
    )

    fun calibrate(
        readings: List<Reading<RawWeatherObservation>>,
        useSeaLevel: Boolean,
        useTemperature: Boolean,
        smoothing: Float = DEFAULT_SMOOTHING
    ): List<Reading<Pressure>> {
        val pressures = readings.map {
            val pressure = if (useSeaLevel) it.value.seaLevel(useTemperature) else Pressure.hpa(it.value.pressure)
            Reading(pressure, it.time)
        }
        return smooth(pressures, smoothing)
    }

    fun smooth(pressures: List<Reading<Pressure>>, smoothing: Float = DEFAULT_SMOOTHING): List<Reading<Pressure>> {
        val start = pressures.firstOrNull()?.time ?: return pressures
        return DataUtils.smoothAutomatically(
            pressures,
            HOURLY_SMOOTHING_OPTIONS,
            smoothing,
            { _, reading -> Duration.between(start, reading.time).toMillis() / MILLIS_PER_HOUR },
            { it.value.hpa().value }
        ) { reading, smoothed ->
            reading.copy(value = Pressure.hpa(smoothed).convertTo(reading.value.units))
        }
    }
}
