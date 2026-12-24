package com.kylecorry.trail_sense.tools.weather.ui

import android.view.View
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.setCompoundDrawables
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.andromeda.pickers.Pickers
import com.google.android.material.button.MaterialButton
import com.kylecorry.sol.time.Time
import com.kylecorry.sol.units.PressureUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FeatureState
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.ResettableLoadingIndicator
import com.kylecorry.trail_sense.shared.alerts.ViewLoadingIndicator
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.usePauseEffect
import com.kylecorry.trail_sense.shared.extensions.useResumeEffect
import com.kylecorry.trail_sense.shared.extensions.useSubscription
import com.kylecorry.trail_sense.shared.extensions.useToolEventListener
import com.kylecorry.trail_sense.shared.extensions.useTrigger
import com.kylecorry.trail_sense.shared.views.PlayBarView
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.trail_sense.shared.views.chart.ChartSlideListener
import com.kylecorry.trail_sense.shared.views.chart.StatChartView
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolService
import com.kylecorry.trail_sense.tools.tools.infrastructure.getFeatureState
import com.kylecorry.trail_sense.tools.weather.WeatherToolRegistration
import com.kylecorry.trail_sense.tools.weather.domain.WeatherObservation
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPressures
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherForecast
import com.kylecorry.trail_sense.tools.weather.infrastructure.WeatherLogger
import com.kylecorry.trail_sense.tools.weather.infrastructure.commands.ChangeWeatherFrequencyCommand
import com.kylecorry.trail_sense.tools.weather.infrastructure.subsystem.WeatherSubsystem
import com.kylecorry.trail_sense.tools.weather.quickactions.WeatherQuickActionBinder
import com.kylecorry.trail_sense.tools.weather.ui.charts.WeatherHistoryChart
import com.kylecorry.trail_sense.tools.weather.ui.dialogs.ShowHighLowTemperatureDialogCommand
import com.kylecorry.trail_sense.tools.weather.ui.fields.WeatherReading
import com.kylecorry.trail_sense.tools.weather.ui.fields.getHumidityReading
import com.kylecorry.trail_sense.tools.weather.ui.fields.getPressureReading
import com.kylecorry.trail_sense.tools.weather.ui.fields.getTemperatureReading
import java.time.Duration
import java.time.Instant

class WeatherFragment : TrailSenseReactiveFragment(R.layout.activity_weather) {

    override fun update() {
        val weatherTitle = useView<Toolbar>(R.id.weather_title)
        val weatherUpdating = useView<View>(R.id.weather_updating)
        val forecastView = useView<ForecastView>(R.id.forecast)
        val historyDurationView = useView<TextView>(R.id.history_duration)
        val readingDescription = useView<TextView>(R.id.reading_description)
        val readingLink = useView<TextView>(R.id.reading_link)
        val historyChart = useView<StatChartView>(R.id.history_chart)
        val footer = useView<TextView>(R.id.forecast_footer)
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
        val (historyDuration, setHistoryDuration) = useState(prefs.weather.pressureHistory)
        val (selectedReadingId, setSelectedReadingId) = useState(R.id.pressure_card)
        val (selectedTime, setSelectedTime) = useState<Instant?>(null)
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
        val chart = useMemo(historyChart) { WeatherHistoryChart(historyChart.chart, historyChart.marker) }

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

        useEffect(weatherPlayBar, monitorBannerButton, weatherMonitorService) {
            weatherPlayBar.setOnSubtitleClickListener {
                ChangeWeatherFrequencyCommand(requireContext()) { onUpdate() }.execute()
            }

            weatherPlayBar.setOnPlayButtonClickListener { toggleWeatherMonitor(weatherMonitorService) }
            monitorBannerButton.setOnClickListener { toggleWeatherMonitor(weatherMonitorService) }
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
        }

        usePauseEffect(logger, loadingIndicator) {
            logger.stop()
            loadingIndicator.hide()
        }

        useEffect(forecastView, weather, history, prefs, resumeTrigger) {
            updateForecast(forecastView, weather, history, prefs)
        }

        useEffect(footer, weather, formatService, resumeTrigger) {
            footer.text = weather?.let { formatFooter(it, formatService) }
        }

        useEffect(historyDurationView, historyDuration, formatService) {
            historyDurationView.text =
                getString(R.string.last_duration, formatService.formatDuration(historyDuration, short = true))
            historyDurationView.setOnClickListener {
                val names = HISTORY_DURATIONS.map { formatService.formatDuration(it, short = true) }
                Pickers.menu(historyDurationView, names) { index ->
                    prefs.weather.pressureHistory = HISTORY_DURATIONS[index]
                    setHistoryDuration(HISTORY_DURATIONS[index])
                    setSelectedTime(null)
                    true
                }
            }
        }

        val readings = useMemo(
            context,
            weather,
            history,
            historyDuration,
            pressureUnits,
            temperatureUnits,
            useSeaLevelPressure
        ) {
            val shown = history.filter { Duration.between(it.time, Instant.now()) <= historyDuration }
            listOfNotNull(
                getPressureReading(context, weather, shown, pressureUnits, useSeaLevelPressure),
                getTemperatureReading(context, weather, shown, temperatureUnits) { showTemperatureForecast() },
                getHumidityReading(context, weather, shown, temperatureUnits)
            )
        }
        val reading = readings.firstOrNull { it.stat.id == selectedReadingId } ?: readings.first()

        useEffect(historyChart, readings, reading) {
            historyChart.showStats(readings.map { it.stat }, reading.stat.id) { setSelectedReadingId(it) }
        }

        useEffect(readingDescription, readingLink, reading) {
            readingDescription.text = reading.description
            readingDescription.setCompoundDrawables(
                size = Resources.dp(context, 16f).toInt(),
                left = reading.descriptionIcon
            )
            TextViewCompat.setCompoundDrawableTintList(readingDescription, readingDescription.textColors)
            readingLink.isVisible = reading.link != null
            readingLink.text = reading.link?.text
            readingLink.setOnClickListener { reading.link?.onClick?.invoke() }
        }

        useEffect(historyChart, reading) {
            val start = reading.history.firstOrNull()?.time
            historyChart.chart.setOnTouchListener(ChartSlideListener(historyChart.chart) { hours ->
                setSelectedTime(start?.plus(Time.hours(hours.toDouble())))
            })
        }

        useEffect(historyChart, chart, reading, selectedTime, formatService, resumeTrigger) {
            showHistory(historyChart, chart, reading, selectedTime, formatService)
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

    private fun updateForecast(
        forecastView: ForecastView,
        weather: WeatherForecast?,
        history: List<WeatherObservation>,
        prefs: UserPreferences
    ) {
        val forecast = weather ?: return
        forecastView.show(
            forecast,
            getHistoryDuration(history),
            forecast.current.observation?.time,
            ForecastPressures.getMaxReadingAge(prefs.weather.weatherUpdateFrequency)
        )
    }

    private fun formatFooter(forecast: WeatherForecast, formatService: FormatService): String {
        val historyUsed = forecast.pressureHistoryUsed?.let {
            getString(R.string.weather_based_on_readings, formatService.formatDuration(it, short = true))
        }
        val updated = forecast.current.observation?.let {
            getString(R.string.weather_updated_time_ago, formatAge(it.time, formatService))
        }
        return listOfNotNull(historyUsed, updated).joinToString(" ${getString(R.string.dot)} ")
    }

    private fun formatAge(time: Instant, formatService: FormatService): String {
        val age = maxOf(Duration.between(time, Instant.now()), Duration.ofMinutes(1))
        return formatService.formatDuration(age, short = true)
    }

    /**
     * @param selectedTime null to select the latest reading
     */
    private fun showHistory(
        view: StatChartView,
        chart: WeatherHistoryChart,
        reading: WeatherReading,
        selectedTime: Instant?,
        formatService: FormatService
    ) {
        val canPlot = reading.history.size >= 2
        view.selectionLabel.isInvisible = !canPlot
        if (!canPlot) {
            chart.clear()
            return
        }
        val selected = if (selectedTime == null) {
            reading.history.last()
        } else {
            reading.history.minBy { Duration.between(it.time, selectedTime).abs() }
        }
        view.selectionLabel.show(
            getString(R.string.time_ago, formatAge(selected.time, formatService)),
            reading.format(selected.value)
        )
        chart.plot(reading.history, selected, reading.chartRange, reading.formatAxisLabel, reading.temperatureUnits)
    }

    private fun getHistoryDuration(history: List<WeatherObservation>): Duration? {
        val first = history.firstOrNull() ?: return null
        val last = history.last()
        return minOf(Duration.between(first.time, last.time), MODEL_HISTORY).takeIf { !it.isZero }
    }

    private fun showTemperatureForecast() {
        inBackground {
            ShowHighLowTemperatureDialogCommand(this@WeatherFragment).execute()
        }
    }

    companion object {
        private val MODEL_HISTORY = Duration.ofHours(48)
        private val HISTORY_DURATIONS = listOf(6L, 12L, 24L, 48L).map { Duration.ofHours(it) }
    }
}
