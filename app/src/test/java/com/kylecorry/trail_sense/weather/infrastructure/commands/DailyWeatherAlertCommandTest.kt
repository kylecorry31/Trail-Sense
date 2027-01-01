package com.kylecorry.trail_sense.tools.weather.infrastructure.commands

import com.kylecorry.andromeda.core.time.IZonedDateTimeProvider
import com.kylecorry.sol.science.meteorology.PressureCharacteristic
import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.trail_sense.shared.alerts.IValueAlerter
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.CurrentConditions
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.infrastructure.IWeatherPreferences
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

internal class DailyWeatherAlertCommandTest {

    private lateinit var command: DailyWeatherAlertCommand
    private lateinit var prefs: IWeatherPreferences
    private lateinit var alerter: IValueAlerter<WeatherForecast>
    private lateinit var timeProvider: IZonedDateTimeProvider
    private lateinit var weather: WeatherForecast

    @BeforeEach
    fun setup() {
        weather = WeatherForecast(
            Instant.EPOCH,
            CurrentConditions(null, PressureTendency(PressureCharacteristic.Steady, 0f), null),
            null,
            emptyList(),
            emptyList()
        )

        prefs = mock()
        alerter = mock()
        timeProvider = mock()

        whenever(timeProvider.getTime()).thenReturn(
            ZonedDateTime.of(
                2022,
                1,
                1,
                7,
                0,
                0,
                0,
                ZoneId.of("UTC")
            )
        )

        whenever(prefs.dailyForecastTime).thenReturn(LocalTime.of(6, 0))
        whenever(prefs.shouldMonitorWeather).thenReturn(true)
        whenever(prefs.shouldShowDailyWeatherNotification).thenReturn(true)
        whenever(prefs.dailyWeatherIsForTonight).thenReturn(false)
        whenever(prefs.dailyWeatherLastSent).thenReturn(LocalDate.MIN)

        command = DailyWeatherAlertCommand(prefs, alerter, timeProvider)
    }

    @Test
    fun `after midnight uses previous forecast date`() {
        whenever(prefs.dailyForecastTime).thenReturn(LocalTime.of(23, 0))
        whenever(timeProvider.getTime()).thenReturn(ZonedDateTime.parse("2022-01-02T00:10Z"))
        val previous = LocalDate.of(2022, 1, 1)
        command.execute(weather)
        verify(prefs).dailyWeatherLastSent = previous

        whenever(prefs.dailyWeatherLastSent).thenReturn(previous)
        command.execute(weather)
        verify(alerter, times(1)).alert(weather)
    }

    @Test
    fun `skips the daily forecast when notifications are disabled`() {
        whenever(prefs.shouldShowDailyWeatherNotification).thenReturn(false)

        command.execute(weather)

        verify(alerter, never()).alert(any())
    }

    @Test
    fun `skips the daily forecast when monitoring is off`() {
        whenever(prefs.shouldMonitorWeather).thenReturn(false)

        command.execute(weather)

        verify(alerter, never()).alert(any())
    }

    @Test
    fun `sends the daily forecast only once per day`() {
        whenever(prefs.dailyWeatherLastSent).thenReturn(LocalDate.of(2022, 1, 1))

        command.execute(weather)

        verify(alerter, never()).alert(any())
    }

    @Test
    fun `waits until the daily forecast window opens`() {
        whenever(prefs.dailyForecastTime).thenReturn(LocalTime.of(12, 0))

        command.execute(weather)

        verify(alerter, never()).alert(any())
    }

    @Test
    fun `skips the daily forecast after the notification window closes`() {
        whenever(prefs.dailyForecastTime).thenReturn(LocalTime.of(2, 0))

        command.execute(weather)

        verify(alerter, never()).alert(any())
    }

    @Test
    fun `sends the daily forecast and records the date`() {
        command.execute(weather)

        verify(prefs).dailyWeatherLastSent = LocalDate.of(2022, 1, 1)
        verify(alerter, times(1)).alert(weather)
    }

}
