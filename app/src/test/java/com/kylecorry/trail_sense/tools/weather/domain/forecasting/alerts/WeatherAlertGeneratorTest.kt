package com.kylecorry.trail_sense.tools.weather.domain.forecasting.alerts

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlert
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlertType
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.alerts.WeatherAlertGenerator.Companion.COLD
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.alerts.WeatherAlertGenerator.Companion.HOT
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.stream.Stream

internal class WeatherAlertGeneratorTest {

    @ParameterizedTest
    @MethodSource("provideAlerts")
    fun `returns the alert types`(
        stormProbability: Float?,
        low: Float,
        high: Float,
        alerts: List<WeatherAlertType>
    ) {
        val range = Range(Temperature.celsius(low), Temperature.celsius(high))
        val actual = WeatherAlertGenerator().getAlerts(now, now.toInstant(), range, stormProbability)
        assertEquals(alerts, actual.map { it.type })
    }

    @Test
    fun `a storm alert lasts three hours from the forecast with its probability`() {
        val issuedAt = now.minusMinutes(20).toInstant()

        val alerts = WeatherAlertGenerator().getAlerts(now, issuedAt, null, 0.6f)

        assertEquals(
            listOf(WeatherAlert(WeatherAlertType.Storm, issuedAt, issuedAt.plusSeconds(3 * 60 * 60), 0.6f)),
            alerts
        )
    }

    @Test
    fun `a temperature alert lasts the day`() {
        val range = Range(Temperature.celsius(COLD), Temperature.celsius(10f))

        val alerts = WeatherAlertGenerator().getAlerts(now, now.toInstant(), range, null)

        val dayStart = now.toLocalDate().atStartOfDay(now.zone)
        assertEquals(
            listOf(WeatherAlert(WeatherAlertType.Cold, dayStart.toInstant(), dayStart.plusDays(1).toInstant())),
            alerts
        )
    }

    @Test
    fun `no temperature alerts without a temperature range`() {
        assertEquals(emptyList<WeatherAlert>(), WeatherAlertGenerator().getAlerts(now, now.toInstant(), null, null))
    }

    companion object {
        private val now = ZonedDateTime.of(2026, 12, 3, 16, 0, 0, 0, ZoneId.of("America/New_York"))

        @JvmStatic
        fun provideAlerts(): Stream<Arguments> {
            return Stream.of(
                Arguments.of(null, 10f, 20f, emptyList<WeatherAlertType>()),
                Arguments.of(0.4f, 10f, 20f, listOf(WeatherAlertType.Storm)),
                Arguments.of(null, COLD, 20f, listOf(WeatherAlertType.Cold)),
                Arguments.of(null, 10f, HOT, listOf(WeatherAlertType.Hot)),
                Arguments.of(
                    0.4f,
                    COLD,
                    HOT,
                    listOf(WeatherAlertType.Storm, WeatherAlertType.Cold, WeatherAlertType.Hot)
                ),
            )
        }
    }
}
