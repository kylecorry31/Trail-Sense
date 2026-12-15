package com.kylecorry.trail_sense.tools.weather.infrastructure.commands

import com.kylecorry.sol.science.meteorology.PressureCharacteristic
import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.trail_sense.shared.alerts.IDismissibleValueAlerter
import com.kylecorry.trail_sense.shared.preferences.Flag
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.CurrentConditions
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlert
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherAlertType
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

internal class StormAlertCommandTest {
    private lateinit var command: StormAlertCommand
    private lateinit var flag: Flag
    private lateinit var prefs: IWeatherPreferences
    private lateinit var alerter: IDismissibleValueAlerter<WeatherForecast>

    @BeforeEach
    fun setup() {
        flag = mock()
        prefs = mock()
        alerter = mock()

        whenever(prefs.sendStormAlerts).thenReturn(true)
        whenever(prefs.shouldMonitorWeather).thenReturn(true)
        whenever(flag.get()).thenReturn(false)

        command = StormAlertCommand(flag, prefs, alerter)
    }

    @Test
    fun doesNotAlertIfNoStorm() {
        command.execute(weather(false))
        verify(flag, times(1)).set(false)
        verify(alerter, never()).alert(any())
        verify(alerter, times(1)).dismiss()
    }

    @Test
    fun doesNotAlertIfAlreadySent() {
        whenever(flag.get()).thenReturn(true)
        command.execute(weather(true))
        verify(flag, never()).set(any())
        verify(alerter, never()).alert(any())
        verify(alerter, never()).dismiss()
    }

    @Test
    fun doesNotAlertIfAlertsOff() {
        whenever(prefs.sendStormAlerts).thenReturn(false)
        command.execute(weather(true))
        verify(flag, never()).set(any())
        verify(alerter, never()).alert(any())
        verify(alerter, never()).dismiss()
    }

    @Test
    fun doesNotAlertIfMonitorOff() {
        whenever(prefs.shouldMonitorWeather).thenReturn(false)
        command.execute(weather(true))
        verify(flag, never()).set(any())
        verify(alerter, never()).alert(any())
        verify(alerter, never()).dismiss()
    }

    @Test
    fun alertsIfStorm() {
        val forecast = weather(true)
        command.execute(forecast)
        verify(flag, times(1)).set(true)
        verify(alerter, times(1)).alert(forecast)
        verify(alerter, never()).dismiss()
    }

    private fun weather(hasStorm: Boolean): WeatherForecast {
        return WeatherForecast(
            Instant.EPOCH,
            CurrentConditions(null, PressureTendency(PressureCharacteristic.Steady, 0f), null),
            null,
            emptyList(),
            if (hasStorm) listOf(WeatherAlert(WeatherAlertType.Storm, Instant.EPOCH, Instant.EPOCH)) else emptyList()
        )
    }
}
