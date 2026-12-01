package com.kylecorry.trail_sense.tools.weather.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.kylecorry.andromeda.alerts.toast
import com.kylecorry.andromeda.fragments.BoundFragment
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.observe
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.PressureUnits
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ActivityWeatherBinding
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FeatureState
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.ResettableLoadingIndicator
import com.kylecorry.trail_sense.shared.alerts.ViewLoadingIndicator
import com.kylecorry.trail_sense.shared.debugging.isDebug
import com.kylecorry.trail_sense.shared.permissions.RequestRemoveBatteryRestrictionCommand
import com.kylecorry.trail_sense.shared.permissions.requestNotifications
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.infrastructure.getFeatureState
import com.kylecorry.trail_sense.tools.tools.infrastructure.observe
import com.kylecorry.trail_sense.tools.weather.WeatherToolRegistration
import com.kylecorry.trail_sense.tools.weather.domain.CurrentWeather
import com.kylecorry.trail_sense.tools.weather.domain.WeatherObservation
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecaster
import com.kylecorry.trail_sense.tools.weather.infrastructure.WeatherLogger
import com.kylecorry.trail_sense.tools.weather.infrastructure.commands.ChangeWeatherFrequencyCommand
import com.kylecorry.trail_sense.tools.weather.infrastructure.subsystem.WeatherSubsystem
import com.kylecorry.trail_sense.tools.weather.quickactions.WeatherQuickActionBinder
import com.kylecorry.trail_sense.tools.weather.ui.charts.HumidityChart
import com.kylecorry.trail_sense.tools.weather.ui.charts.PressureChart
import com.kylecorry.trail_sense.tools.weather.ui.charts.TemperatureChart
import com.kylecorry.trail_sense.tools.weather.ui.dialogs.ShowHighLowTemperatureDialogCommand
import com.kylecorry.trail_sense.tools.weather.ui.dialogs.ShowHistoricTemperatureDisclaimerCommand
import com.kylecorry.trail_sense.tools.weather.ui.fields.CloudWeatherField
import com.kylecorry.trail_sense.tools.weather.ui.fields.HumidityWeatherField
import com.kylecorry.trail_sense.tools.weather.ui.fields.TemperatureWeatherField
import java.time.Duration
import java.time.Instant

class WeatherFragment : BoundFragment<ActivityWeatherBinding>() {

    private var useSeaLevelPressure = false
    private var units = PressureUnits.Hpa

    private val prefs by lazy { UserPreferences(requireContext()) }
    private val temperatureUnits by lazy { prefs.temperatureUnits }

    private lateinit var chart: PressureChart

    private val formatService by lazy { FormatService.getInstance(requireContext()) }

    private var history by state<List<WeatherObservation>>(emptyList())
    private var rawHistory by state<List<Reading<Pressure>>>(emptyList())

    private val weatherSubsystem by lazy { WeatherSubsystem.getInstance(requireContext()) }
    private var weather by state<CurrentWeather?>(null)
    private var pressureRange by state(Duration.ofHours(48))
    private val loadingIndicator by lazy {
        ResettableLoadingIndicator(
            ViewLoadingIndicator(binding.weatherUpdating)
        )
    }

    private val logger by lazy {
        WeatherLogger(
            requireContext(),
            Duration.ofSeconds(30),
            Duration.ofMillis(500),
            loadingIndicator
        )
    }

    private val weatherMonitorService by lazy {
        Tools.getService(requireContext(), WeatherToolRegistration.SERVICE_WEATHER_MONITOR)!!
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        WeatherQuickActionBinder(
            this,
            binding,
            prefs.weather
        ).bind()

        chart = PressureChart(binding.pressureCard.chart) { timeAgo, pressure ->
            if (timeAgo == null || pressure == null) {
                binding.pressureCard.marker.isVisible = false
            } else {
                val formatted = formatService.formatPressure(
                    Pressure.from(pressure, units),
                    Units.getDecimalPlaces(units)
                )
                binding.pressureCard.marker.text = getString(
                    R.string.pressure_reading_time_ago,
                    formatted,
                    formatService.formatDuration(timeAgo, false)
                )
                binding.pressureCard.marker.isVisible = true
            }
        }

        observe(weatherSubsystem.weatherChanged) {
            updateWeather()
        }

        updateStatusBar()

        Tools.observe(this, WeatherToolRegistration.BROADCAST_WEATHER_MONITOR_STATE_CHANGED) {
            onMain {
                updateStatusBar()
            }
        }

        Tools.observe(this, WeatherToolRegistration.BROADCAST_WEATHER_MONITOR_FREQUENCY_CHANGED) {
            onMain {
                updateStatusBar()
            }
        }

        binding.weatherPlayBar.setOnSubtitleClickListener {
            ChangeWeatherFrequencyCommand(requireContext()) { onUpdate() }.execute()
        }

        binding.weatherPlayBar.setOnPlayButtonClickListener { toggleWeatherMonitor() }
        binding.monitorBannerButton.setOnClickListener { toggleWeatherMonitor() }

        binding.pressureCard.range = prefs.weather.pressureHistory
        pressureRange = binding.pressureCard.range
        binding.pressureCard.setOnRangeChangedListener {
            pressureRange = it
            prefs.weather.pressureHistory = it
        }
    }

    private fun toggleWeatherMonitor() {
        when (weatherMonitorService.getFeatureState()) {
            FeatureState.On -> inBackground { weatherMonitorService.disable() }
            FeatureState.Off -> requestNotifications {
                inBackground {
                    weatherMonitorService.enable()
                    RequestRemoveBatteryRestrictionCommand(this@WeatherFragment).execute()
                }
            }

            FeatureState.Unavailable -> toast(getString(R.string.weather_monitoring_disabled))
        }
    }

    private fun updateStatusBar() {
        val state = weatherMonitorService.getFeatureState()
        binding.weatherPlayBar.setState(state, weatherMonitorService.getFrequency())
        binding.monitorBanner.isVisible = state == FeatureState.Off
    }

    override fun onResume() {
        super.onResume()
        loadingIndicator.reset()
        logger.start()
        useSeaLevelPressure = prefs.weather.useSeaLevelPressure
        units = prefs.pressureUnits
        ShowHistoricTemperatureDisclaimerCommand(requireContext()).execute()
        updateWeather()
    }

    override fun onPause() {
        super.onPause()
        logger.stop()
        loadingIndicator.hide()
    }

    private fun updateCards() {
        if (!isBound) return
        val weather = weather ?: return
        binding.forecastCard.show(
            weather.prediction,
            getHistoryDuration(),
            weather.observation?.time,
            WeatherForecaster.getMaxReadingAge(prefs.weather.weatherUpdateFrequency)
        )
        binding.pressureCard.show(
            weather.observation?.pressure,
            weather.pressureTendency,
            units,
            useSeaLevelPressure
        )
        val observation = weather.observation
        binding.temperatureCard.show(
            TemperatureWeatherField(
                observation?.temperature,
                weather.prediction.temperature,
                { showTemperatureChart() },
                { showTemperatureForecast() }
            ).getStat(requireContext())
        )
        binding.humidityCard.show(
            HumidityWeatherField(observation?.humidity, observation?.temperature) { showHumidityChart() }
                .getStat(requireContext())
        )
        binding.cloudsCard.show(CloudWeatherField(weather.clouds).getStat(requireContext()))
    }

    private fun getHistoryDuration(): Duration? {
        val first = history.firstOrNull() ?: return null
        val last = history.last()
        return minOf(Duration.between(first.time, last.time), MODEL_HISTORY).takeIf { !it.isZero }
    }

    private fun updateWeather() {
        inBackground {
            onIO {
                history = weatherSubsystem.getHistory().filter {
                    Duration.between(it.time, Instant.now()) <= MODEL_HISTORY
                }

                loadRawWeatherReadings()

                weather = weatherSubsystem.getWeather()
            }
        }
    }

    override fun onUpdate() {
        super.onUpdate()

        effect("chart", history, rawHistory, pressureRange, lifecycleHookTrigger.onResume()) {
            displayPressureChart(
                history.filter { isInPressureRange(it.time) },
                rawHistory.filter { isInPressureRange(it.time) }
            )
        }

        effect("cards", weather, history, lifecycleHookTrigger.onResume()) {
            updateCards()
        }
    }

    private suspend fun loadRawWeatherReadings() {
        if (isDebug()) {
            if (prefs.weather.useSeaLevelPressure) {
                val raw = weatherSubsystem.getRawHistory(true).filter {
                    Duration.between(
                        it.time,
                        Instant.now()
                    ) <= MODEL_HISTORY
                }
                val useTemperature = prefs.weather.seaLevelFactorInTemp
                rawHistory = raw.map {
                    Reading(it.value.seaLevel(useTemperature), it.time)
                }
            }
        }
    }

    private fun isInPressureRange(time: Instant): Boolean {
        return Duration.between(time, Instant.now()) <= pressureRange
    }

    private fun displayPressureChart(
        readings: List<WeatherObservation>,
        rawReadings: List<Reading<Pressure>>
    ) {
        val displayReadings =
            readings.map { it.pressureReading() }.map { it.copy(value = it.value.convertTo(units)) }
        if (displayReadings.isNotEmpty()) {
            chart.plot(
                displayReadings,
                rawReadings.map { it.copy(value = it.value.convertTo(units)) }.ifEmpty { null }
            )
        }
    }

    private fun showHumidityChart() {
        val readings =
            history.filter { it.humidity != null }.map { Reading(it.humidity!!, it.time) }
        if (readings.size < 2) {
            return
        }
        val readingDuration = Duration.between(readings.first().time, Instant.now())
        CustomUiUtils.showChart(
            this, getString(
                R.string.humidity_history,
                formatService.formatDuration(readingDuration, true)
            )
        ) {
            val chart = HumidityChart(it)
            chart.plot(readings)
        }
    }

    private fun showTemperatureForecast() {
        inBackground {
            ShowHighLowTemperatureDialogCommand(this@WeatherFragment).execute()
        }
    }

    private fun showTemperatureChart() {
        val readings = history.map {
            Reading(it.temperature.convertTo(temperatureUnits).value, it.time)
        }
        if (readings.size < 2) {
            return
        }
        val readingDuration = Duration.between(readings.first().time, Instant.now())
        CustomUiUtils.showChart(
            this, getString(
                R.string.temperature_history,
                formatService.formatDuration(readingDuration, true)
            )
        ) {
            val chart = TemperatureChart(it)
            chart.plot(readings)
        }
    }


    override fun generateBinding(
        layoutInflater: LayoutInflater,
        container: ViewGroup?
    ): ActivityWeatherBinding {
        return ActivityWeatherBinding.inflate(layoutInflater, container, false)
    }

    companion object {
        private val MODEL_HISTORY = Duration.ofHours(48)
    }
}
