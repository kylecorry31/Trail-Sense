package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import com.kylecorry.sol.science.meteorology.PressureCharacteristic
import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import java.time.Duration
import kotlin.math.min

internal object PressureTendencyCalculator {
    private const val TENDENCY_HOURS = 3
    private const val TENDENCY_CHANGE_HPA = 1.5f
    private const val TENDENCY_FAST_CHANGE_HPA = 3.5f
    private const val MILLIS_PER_HOUR = 3_600_000f

    /**
     * @param pressures sea level pressures with the atmospheric tide removed, oldest first
     * @return the change over the past 3 hours, measured as the forecast network measures it, or the rate of change
     * over a shorter history scaled to 3 hours
     */
    fun getTendency(pressures: List<Reading<Pressure>>): PressureTendency {
        val current = pressures.lastOrNull() ?: return PressureTendency.zero
        val hours = min(
            TENDENCY_HOURS.toFloat(),
            Duration.between(pressures.first().time, current.time).toMillis() / MILLIS_PER_HOUR
        )
        if (hours <= 0f) {
            return PressureTendency.zero
        }
        val change = getPressureDifference(pressures, TENDENCY_HOURS) * TENDENCY_HOURS / hours
        val characteristic = when {
            change <= -TENDENCY_FAST_CHANGE_HPA -> PressureCharacteristic.FallingFast
            change <= -TENDENCY_CHANGE_HPA -> PressureCharacteristic.Falling
            change >= TENDENCY_FAST_CHANGE_HPA -> PressureCharacteristic.RisingFast
            change >= TENDENCY_CHANGE_HPA -> PressureCharacteristic.Rising
            else -> PressureCharacteristic.Steady
        }
        return PressureTendency(characteristic, change)
    }

    /**
     * @param pressures readings oldest first
     * @return the current pressure minus the pressure [hours] ago in hPa, interpolated between readings, or from the
     * oldest reading when the history is shorter
     */
    fun getPressureDifference(pressures: List<Reading<Pressure>>, hours: Int): Float {
        val current = pressures.last()
        val time = current.time.minus(Duration.ofHours(hours.toLong()))
        val nextIndex = pressures.indexOfFirst { !it.time.isBefore(time) }
        val past = if (nextIndex <= 0) {
            pressures.first().value.hpa().value
        } else {
            val before = pressures[nextIndex - 1]
            val after = pressures[nextIndex]
            val span = Duration.between(before.time, after.time).toMillis().toFloat()
            val fraction = Duration.between(before.time, time).toMillis() / span
            before.value.hpa().value + (after.value.hpa().value - before.value.hpa().value) * fraction
        }
        return current.value.hpa().value - past
    }
}
