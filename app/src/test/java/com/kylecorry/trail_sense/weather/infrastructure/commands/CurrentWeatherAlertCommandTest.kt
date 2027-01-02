package com.kylecorry.trail_sense.tools.weather.infrastructure.commands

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

internal class CurrentWeatherAlertCommandTest {

    private lateinit var command: CurrentWeatherAlertCommand
    private lateinit var prefs: IWeatherPreferences
    private lateinit var alerter: IValueAlerter<WeatherForecast>
    private val weather = WeatherForecast(
            Instant.EPOCH,
            CurrentConditions(null, PressureTendency(PressureCharacteristic.Steady, 0f), null),
            null,
            emptyList(),
            emptyList()
        )

    @BeforeEach
    fun setup(){
        prefs = mock()
        alerter = mock()

        whenever(prefs.shouldMonitorWeather).thenReturn(true)

        command = CurrentWeatherAlertCommand(prefs, alerter)
    }

    @Test
    fun `skips the current weather alert when monitoring is off`(){
        whenever(prefs.shouldMonitorWeather).thenReturn(false)

        command.execute(weather)

        verify(alerter, never()).alert(any())
    }
    @Test
    fun `sends a current weather alert when monitoring is enabled`(){
        command.execute(weather)

        verify(alerter, times(1)).alert(any())
    }

}
