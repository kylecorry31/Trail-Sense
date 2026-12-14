package com.kylecorry.trail_sense.tools.weather.ui

import android.view.View
import androidx.core.view.isVisible
import com.kylecorry.andromeda.alerts.toast
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.google.android.material.button.MaterialButton
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.PressureUnits
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.TemperatureUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FeatureState
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.ResettableLoadingIndicator
import com.kylecorry.trail_sense.shared.alerts.ViewLoadingIndicator
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.usePauseEffect
import com.kylecorry.trail_sense.shared.extensions.useResumeEffect
import com.kylecorry.trail_sense.shared.extensions.useSubscription
import com.kylecorry.trail_sense.shared.extensions.useToolEventListener
import com.kylecorry.trail_sense.shared.extensions.useTrigger
import com.kylecorry.trail_sense.shared.permissions.RequestRemoveBatteryRestrictionCommand
import com.kylecorry.trail_sense.shared.permissions.requestNotifications
import com.kylecorry.trail_sense.shared.views.PlayBarView
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolService
import com.kylecorry.trail_sense.tools.tools.infrastructure.getFeatureState
import com.kylecorry.trail_sense.tools.tools.infrastructure.observe
import com.kylecorry.trail_sense.tools.weather.WeatherToolRegistration
import com.kylecorry.trail_sense.tools.weather.domain.WeatherObservation
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPressures
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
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

class WeatherFragment : TrailSenseReactiveFragment(R.layout.activity_weather) {

    override fun update() {
        val weatherTitle = useView<Toolbar>(R.id.weather_title)
        val weatherUpdating = useView<View>(R.id.weather_updating)
        val forecastCard = useView<ForecastCardView>(R.id.forecast_card)
        val pressureCard = useView<PressureCardView>(R.id.pressure_card)
        val temperatureCard = useView<WeatherStatCardView>(R.id.temperature_card)
        val humidityCard = useView<WeatherStatCardView>(R.id.humidity_card)
        val cloudsCard = useView<WeatherStatCardView>(R.id.clouds_card)
        val monitorBanner = useView<View>(R.id.monitor_banner)
        val monitorBannerButton = useView<MaterialButton>(R.id.monitor_banner_button)
        val weatherPlayBar = useView<PlayBarView>(R.id.weather_play_bar)

        val context = useAndroidContext()
        val prefs = useService<UserPreferences>()
        val formatService = useService<FormatService>()
        val weatherSubsystem = useService<WeatherSubsystem>()
        val weatherMonitorService = useMemo(context) {
            Tools.getService(context, WeatherToolRegistration.SERVICE_WEATHER_MONITOR)!!
        }
        val temperatureUnits = useMemo(prefs) { prefs.temperatureUnits }

        val (useSeaLevelPressure, setUseSeaLevelPressure) = useState(false)
        val (pressureUnits, setPressureUnits) = useState(PressureUnits.Hpa)
        val (pressureRange, setPressureRange) = useState(Duration.ofHours(48))
        val resumeTrigger = lifecycleHookTrigger.onResume()
        val (weatherRefreshKey, triggerWeatherRefresh) = useTrigger()

        useSubscription(weatherSubsystem.weatherChanged) {
            triggerWeatherRefresh()
        }

        val history = useBackgroundMemo(
            weatherSubsystem,
            weatherRefreshKey,
            resumeTrigger,
            cancelWhenRerun = true
        ) {
            weatherSubsystem.getHistory().filter {
                Duration.between(it.time, Instant.now()) <= MODEL_HISTORY
            }
        } ?: emptyList()
        val weather = useBackgroundMemo(
            weatherSubsystem,
            weatherRefreshKey,
            resumeTrigger,
            cancelWhenRerun = true
        ) {
            weatherSubsystem.getWeather()
        }

        val loadingIndicator = useMemo(weatherUpdating) {
            ResettableLoadingIndicator(ViewLoadingIndicator(weatherUpdating))
        }
        val logger = useMemo(loadingIndicator) {
            WeatherLogger(
                requireContext(),
                Duration.ofSeconds(30),
                Duration.ofMillis(500),
                loadingIndicator
            )
        }
        val chart = useMemo(pressureCard.chart, pressureUnits, formatService) {
            PressureChart(pressureCard.chart) { timeAgo, pressure ->
                if (timeAgo == null || pressure == null) {
                    pressureCard.marker.isVisible = false
                } else {
                    val formatted = formatService.formatPressure(
                        Pressure.from(pressure, pressureUnits),
                        Units.getDecimalPlaces(pressureUnits)
                    )
                    pressureCard.marker.text = getString(
                        R.string.pressure_reading_time_ago,
                        formatted,
                        formatService.formatDuration(timeAgo, false)
                    )
                    pressureCard.marker.isVisible = true
                }
            }
        }

        useEffect(weatherTitle) {
            WeatherQuickActionBinder(
                this,
                weatherTitle,
                prefs.weather
            ).bind()
        }

        val (statusRefreshKey, triggerStatusRefresh) = useTrigger()
        useToolEventListener(WeatherToolRegistration.BROADCAST_WEATHER_MONITOR_STATE_CHANGED) {
            triggerStatusRefresh()
        }
        useToolEventListener(WeatherToolRegistration.BROADCAST_WEATHER_MONITOR_FREQUENCY_CHANGED) {
            triggerStatusRefresh()
        }

        useEffect(
            weatherPlayBar,
            monitorBanner,
            statusRefreshKey,
            resumeTrigger
        ) {
            updateStatusBar(weatherMonitorService, weatherPlayBar, monitorBanner)
        }

        useEffect(weatherPlayBar, monitorBannerButton, pressureCard, weatherMonitorService) {
            weatherPlayBar.setOnSubtitleClickListener {
                ChangeWeatherFrequencyCommand(requireContext()) { onUpdate() }.execute()
            }

            weatherPlayBar.setOnPlayButtonClickListener { toggleWeatherMonitor(weatherMonitorService) }
            monitorBannerButton.setOnClickListener { toggleWeatherMonitor(weatherMonitorService) }

            pressureCard.range = prefs.weather.pressureHistory
            setPressureRange(pressureCard.range)
            pressureCard.setOnRangeChangedListener {
                setPressureRange(it)
                prefs.weather.pressureHistory = it
            }
        }

        useResumeEffect(
            logger,
            loadingIndicator,
            prefs
        ) {
            loadingIndicator.reset()
            logger.start()
            setUseSeaLevelPressure(prefs.weather.useSeaLevelPressure)
            setPressureUnits(prefs.pressureUnits)
            ShowHistoricTemperatureDisclaimerCommand(requireContext()).execute()
        }

        usePauseEffect(logger, loadingIndicator) {
            logger.stop()
            loadingIndicator.hide()
        }

        useEffect(history, pressureRange, chart, pressureUnits, resumeTrigger) {
            displayPressureChart(
                chart,
                history.filter { isInPressureRange(it.time, pressureRange) },
                pressureUnits
            )
        }

        useEffect(forecastCard, weather, history, prefs, resumeTrigger) {
            updateForecastCard(forecastCard, weather, history, prefs)
        }

        useEffect(
            pressureCard,
            weather,
            pressureUnits,
            useSeaLevelPressure,
            resumeTrigger
        ) {
            updatePressureCard(pressureCard, weather, pressureUnits, useSeaLevelPressure)
        }

        useEffect(
            temperatureCard,
            weather,
            history,
            temperatureUnits,
            formatService,
            resumeTrigger
        ) {
            updateTemperatureCard(
                temperatureCard,
                weather,
                history,
                temperatureUnits,
                formatService
            )
        }

        useEffect(humidityCard, weather, history, formatService, resumeTrigger) {
            updateHumidityCard(humidityCard, weather, history, formatService)
        }

        useEffect(cloudsCard, weather, resumeTrigger) {
            updateCloudsCard(cloudsCard, weather)
        }
    }

    private fun toggleWeatherMonitor(weatherMonitorService: ToolService) {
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

    private fun updateStatusBar(
        weatherMonitorService: ToolService,
        weatherPlayBar: PlayBarView,
        monitorBanner: View
    ) {
        val state = weatherMonitorService.getFeatureState()
        weatherPlayBar.setState(state, weatherMonitorService.getFrequency())
        monitorBanner.isVisible = state == FeatureState.Off
    }

    private fun updateForecastCard(
        forecastCard: ForecastCardView,
        weather: WeatherForecast?,
        history: List<WeatherObservation>,
        prefs: UserPreferences
    ) {
        val forecast = weather ?: return
        forecastCard.show(
            forecast,
            getHistoryDuration(history),
            forecast.current.observation?.time,
            ForecastPressures.getMaxReadingAge(prefs.weather.weatherUpdateFrequency)
        )
    }

    private fun updatePressureCard(
        pressureCard: PressureCardView,
        weather: WeatherForecast?,
        pressureUnits: PressureUnits,
        useSeaLevelPressure: Boolean
    ) {
        val forecast = weather ?: return
        pressureCard.show(
            forecast.current.observation?.pressure,
            forecast.current.pressureTendency,
            pressureUnits,
            useSeaLevelPressure
        )
    }

    private fun updateTemperatureCard(
        temperatureCard: WeatherStatCardView,
        weather: WeatherForecast?,
        history: List<WeatherObservation>,
        temperatureUnits: TemperatureUnits,
        formatService: FormatService
    ) {
        val forecast = weather ?: return
        val observation = forecast.current.observation
        temperatureCard.show(
            TemperatureWeatherField(
                observation?.temperature,
                forecast.dailyTemperatureRange,
                { showTemperatureChart(history, temperatureUnits, formatService) },
                { showTemperatureForecast() }
            ).getStat(requireContext())
        )
    }

    private fun updateHumidityCard(
        humidityCard: WeatherStatCardView,
        weather: WeatherForecast?,
        history: List<WeatherObservation>,
        formatService: FormatService
    ) {
        val forecast = weather ?: return
        val observation = forecast.current.observation
        humidityCard.show(
            HumidityWeatherField(observation?.humidity, observation?.temperature) {
                showHumidityChart(history, formatService)
            }
                .getStat(requireContext())
        )
    }

    private fun updateCloudsCard(cloudsCard: WeatherStatCardView, weather: WeatherForecast?) {
        val forecast = weather ?: return
        cloudsCard.show(CloudWeatherField(forecast.current.cloud).getStat(requireContext()))
    }

    private fun getHistoryDuration(history: List<WeatherObservation>): Duration? {
        val first = history.firstOrNull() ?: return null
        val last = history.last()
        return minOf(Duration.between(first.time, last.time), MODEL_HISTORY).takeIf { !it.isZero }
    }

    private fun isInPressureRange(time: Instant, pressureRange: Duration): Boolean {
        return Duration.between(time, Instant.now()) <= pressureRange
    }

    private fun displayPressureChart(
        chart: PressureChart,
        readings: List<WeatherObservation>,
        pressureUnits: PressureUnits
    ) {
        val displayReadings =
            readings.map { it.pressureReading() }.map { it.copy(value = it.value.convertTo(pressureUnits)) }
        if (displayReadings.isEmpty()) {
            chart.clear()
        } else {
            chart.plot(displayReadings)
        }
    }

    private fun showHumidityChart(history: List<WeatherObservation>, formatService: FormatService) {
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

    private fun showTemperatureChart(
        history: List<WeatherObservation>,
        temperatureUnits: TemperatureUnits,
        formatService: FormatService
    ) {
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

    companion object {
        private val MODEL_HISTORY = Duration.ofHours(48)
    }
}
