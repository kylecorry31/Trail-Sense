package com.kylecorry.trail_sense.tools.weather.domain.forecasting.alerts

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlert
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlertType
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

internal class WeatherAlertGenerator {

    /**
     * @param temperatureRange today's typical low and high, or null when unknown
     * @param stormProbability the chance of a storm, or null when no storm is predicted
     * @param issuedAt when the forecast the storm comes from starts
     */
    fun getAlerts(
        now: ZonedDateTime,
        issuedAt: Instant,
        temperatureRange: Range<Temperature>?,
        stormProbability: Float?
    ): List<WeatherAlert> {
        val alerts = mutableListOf<WeatherAlert>()

        if (stormProbability != null) {
            alerts.add(
                WeatherAlert(
                    WeatherAlertType.Storm,
                    issuedAt,
                    issuedAt.plus(STORM_DURATION),
                    stormProbability
                )
            )
        }

        temperatureRange ?: return alerts
        val dayStart = now.toLocalDate().atStartOfDay(now.zone)
        val dayEnd = dayStart.plusDays(1)

        if (temperatureRange.start.celsius().value <= COLD) {
            alerts.add(WeatherAlert(WeatherAlertType.Cold, dayStart.toInstant(), dayEnd.toInstant()))
        }

        if (temperatureRange.end.celsius().value >= HOT) {
            alerts.add(WeatherAlert(WeatherAlertType.Hot, dayStart.toInstant(), dayEnd.toInstant()))
        }

        return alerts
    }

    companion object {
        const val COLD = 5f
        const val HOT = 32.5f
        private val STORM_DURATION = Duration.ofHours(3)
    }
}
