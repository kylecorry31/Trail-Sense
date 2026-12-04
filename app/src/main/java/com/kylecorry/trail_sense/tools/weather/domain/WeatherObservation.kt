package com.kylecorry.trail_sense.tools.weather.domain

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.shared.data.Identifiable
import java.time.Instant

data class WeatherObservation(
    override val id: Long,
    val time: Instant,
    val pressure: Pressure,
    val temperature: Temperature,
    val humidity: Float?,
    val location: Coordinate
) : Identifiable {
    fun pressureReading(): Reading<Pressure> {
        return Reading(pressure, time)
    }
}
