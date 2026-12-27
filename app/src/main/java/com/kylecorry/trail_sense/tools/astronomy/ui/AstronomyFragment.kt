package com.kylecorry.trail_sense.tools.astronomy.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.slider.LabelFormatter
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.alerts.toast
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.fragments.BoundFragment
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.markdown.MarkdownService
import com.kylecorry.andromeda.pickers.Pickers
import com.kylecorry.andromeda.sense.location.IGPS
import com.kylecorry.luna.concurrency.CoroutineQueueRunner
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.luna.text.capitalizeWords
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.time.Time.atEndOfDay
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ActivityAstronomyBinding
import com.kylecorry.trail_sense.main.MainActivity
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.ErrorBannerReason
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.declination.DeclinationFactory
import com.kylecorry.trail_sense.shared.extensions.withCancelableLoading
import com.kylecorry.trail_sense.shared.hooks.HookTriggers
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.shared.sensors.gps.MockedGPS
import com.kylecorry.trail_sense.shared.sensors.overrides.CachedGPS
import com.kylecorry.trail_sense.shared.views.UserError
import com.kylecorry.trail_sense.tools.astronomy.domain.AstroPositions
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.quickactions.AstronomyQuickActionBinder
import com.kylecorry.trail_sense.tools.astronomy.ui.commands.AstroChartData
import com.kylecorry.trail_sense.tools.astronomy.ui.commands.CenteredAstroChartDataProvider
import com.kylecorry.trail_sense.tools.astronomy.ui.commands.DailyAstroChartDataProvider
import com.kylecorry.trail_sense.tools.astronomy.ui.items.LunarEclipseListItemProducer
import com.kylecorry.trail_sense.tools.astronomy.ui.items.MeteorShowerListItemProducer
import com.kylecorry.trail_sense.tools.astronomy.ui.items.MoonListItemProducer
import com.kylecorry.trail_sense.tools.astronomy.ui.items.SolarEclipseListItemProducer
import com.kylecorry.trail_sense.tools.astronomy.ui.items.SunListItemProducer
import com.kylecorry.trail_sense.tools.augmented_reality.ui.ARMode
import com.kylecorry.trail_sense.tools.augmented_reality.ui.AugmentedRealityFragment
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class AstronomyFragment : BoundFragment<ActivityAstronomyBinding>() {

    private lateinit var gps: IGPS

    private lateinit var chart: AstroChart

    private lateinit var sunTimesMode: SunTimesMode

    private val sensorService by lazy { SensorService(requireContext()) }
    private val prefs by lazy { UserPreferences(requireContext()) }
    private val astronomyService = AstronomyService()
    private val formatService by lazy { FormatService.getInstance(requireContext()) }
    private val declination by lazy { DeclinationFactory().getDeclinationStrategy(prefs, gps) }
    private val markdownService by lazy { DependencyRegistry.get<MarkdownService>() }

    private var lastAstronomyEventSearch: AstronomyEvent? = null

    private var minChartTime = ZonedDateTime.now()
    private var maxChartTime = ZonedDateTime.now()
    private val maxProgress = 60 * 24

    private var gpsErrorShown = false

    private val triggers = HookTriggers()

    private var displayDate by state(LocalDate.now())
    private var location by state(Coordinate.zero)
    private var currentSeekChartTime by state(ZonedDateTime.now())
    private var isSeeking by state(false)

    private val moonUpdaterQueue = CoroutineQueueRunner()

    private val astroChartDataProvider by lazy {
        if (prefs.astronomy.centerSunAndMoon) {
            CenteredAstroChartDataProvider()
        } else {
            DailyAstroChartDataProvider()
        }
    }

    private var data = AstroChartData(emptyList(), emptyList())

    private val producers by lazy {
        listOf(
            SunListItemProducer(requireContext()),
            MoonListItemProducer(requireContext()),
            MeteorShowerListItemProducer(requireContext()),
            LunarEclipseListItemProducer(requireContext()),
            SolarEclipseListItemProducer(requireContext())
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        AstronomyQuickActionBinder(
            this, binding, prefs.astronomy
        ).bind()

        chart = AstroChart(binding.sunMoonChart, this::showTimeSeeker)

        binding.button3d.isVisible =
            Tools.isToolAvailable(requireContext(), Tools.AUGMENTED_REALITY)
        binding.button3d.setOnClickListener {
            val time = if (isSeeking) {
                currentSeekChartTime
            } else if (binding.displayDate.date == LocalDate.now()) {
                ZonedDateTime.now()
            } else {
                binding.displayDate.date.atTime(ZonedDateTime.now().toLocalTime()).toZonedDateTime()
            }
            AugmentedRealityFragment.open(
                findNavController(),
                ARMode.Astronomy,
                enableCamera = prefs.astronomy.startCameraIn3DView,
                Bundle().apply {
                    putString("time", time.toString())
                }
            )
        }

        binding.displayDate.setOnDateChangeListener {
            displayDate = it
        }

        binding.displayDate.searchEnabled = true
        binding.displayDate.setOnSearchListener {
            val options = listOf(
                AstronomyEvent.FullMoon,
                AstronomyEvent.NewMoon,
                AstronomyEvent.QuarterMoon,
                AstronomyEvent.MeteorShower,
                AstronomyEvent.LunarEclipse,
                AstronomyEvent.SolarEclipse,
                AstronomyEvent.Supermoon
            )

            val optionNames = listOf(
                getString(R.string.full_moon),
                getString(R.string.new_moon),
                getString(R.string.quarter_moon),
                getString(R.string.meteor_shower),
                getString(R.string.lunar_eclipse),
                getString(R.string.solar_eclipse),
                getString(R.string.supermoon)
            ).map { it.capitalizeWords() }

            Pickers.item(
                requireContext(),
                getString(R.string.find_next_occurrence),
                optionNames,
                options.indexOf(lastAstronomyEventSearch)
            ) {
                if (it != null) {
                    val search = options[it]
                    lastAstronomyEventSearch = search
                    val currentDate = binding.displayDate.date
                    inBackground {
                        val job = launch {
                            val nextEvent = astronomyService.findNextEvent(
                                search, location, currentDate
                            )
                            onMain {
                                binding.displayDate.date = nextEvent ?: currentDate

                                if (nextEvent == null) {
                                    toast(
                                        getString(
                                            R.string.unable_to_find_next_astronomy,
                                            optionNames[it].lowercase()
                                        )
                                    )
                                }
                            }
                        }

                        Alerts.withCancelableLoading(
                            requireContext(),
                            getString(R.string.loading),
                            onCancel = { job.cancel() }) {
                            job.join()
                        }
                    }
                }
            }
        }

        gps = sensorService.getGPS(SensorService.SINGLE_FIX_GPS_FREQUENCY, tag = "AstronomyFragment")

        sunTimesMode = prefs.astronomy.sunTimesMode

        binding.timeSeeker.valueFrom = 0f
        binding.timeSeeker.valueTo = maxProgress.toFloat()
        binding.timeSeeker.labelBehavior = LabelFormatter.LABEL_GONE

        binding.timeSeeker.addOnChangeListener { _, value, _ ->
            val progress = value.toInt()
            val seconds = (Duration.between(
                minChartTime, maxChartTime
            ).seconds * progress / maxProgress.toFloat()).toLong()
            currentSeekChartTime = minChartTime.plusSeconds(seconds)
        }

        scheduleUpdates(INTERVAL_1_FPS)
    }

    private fun showTimeSeeker(time: ZonedDateTime?) {
        if (!isBound) {
            return
        }
        if (isSeeking && time == null) {
            return
        }
        isSeeking = true
        binding.timeSeekerPanel.isVisible = true
        binding.astronomyDetailList.isVisible = false
        binding.button3d.isVisible = false
        currentSeekChartTime = time ?: ZonedDateTime.now()
        binding.seekTime.text =
            formatService.formatTime(currentSeekChartTime.toLocalTime(), includeSeconds = false)

        binding.timeSeeker.value = getSeekProgress().toFloat()

        binding.closeSeek.setOnClickListener {
            hideTimeSeeker()
        }
    }

    private fun updateSeekPositions() {
        val positions = getSunMoonPositions(currentSeekChartTime)
        binding.sunPositionText.text = markdownService.toMarkdown(
            getString(
                R.string.sun_moon_position_template,
                getString(R.string.sun),
                formatService.formatDegrees(positions.sunAltitude),
                formatService.formatDegrees(positions.sunAzimuth)
            )
        )

        binding.moonPositionText.text = markdownService.toMarkdown(
            getString(
                R.string.sun_moon_position_template,
                getString(R.string.moon),
                formatService.formatDegrees(positions.moonAltitude),
                formatService.formatDegrees(positions.moonAzimuth)
            )
        )
    }

    private fun getSeekProgress(): Int {
        val totalDuration = Duration.between(minChartTime, maxChartTime).seconds
        if (totalDuration <= 0) {
            return 0
        }

        val currentDuration = Duration.between(minChartTime, currentSeekChartTime).seconds
        val progress = maxProgress * currentDuration / totalDuration.toFloat()
        return progress.toInt().coerceIn(0, maxProgress)
    }

    private fun hideTimeSeeker() {
        if (!isBound) {
            return
        }
        isSeeking = false
        binding.timeSeekerPanel.isVisible = false
        binding.astronomyDetailList.isVisible = true
        binding.button3d.isVisible =
            Tools.isToolAvailable(requireContext(), Tools.AUGMENTED_REALITY)
        plotCurrentPositions(binding.displayDate.date)
    }

    private fun plotCurrentPositions(displayDate: LocalDate) {
        if (displayDate == LocalDate.now()) {
            plotMoonImage(data.moon)
            plotSunImage(data.sun)
        } else {
            chart.moveSun(null)
            chart.moveMoon(null)
        }
    }

    private fun getSunMoonPositions(time: ZonedDateTime): AstroPositions {
        val moonPosition = astronomyService.getMoonPosition(location, time)
        val sunPosition = astronomyService.getSunPosition(location, time)
        val declination = getDeclination()

        val sunAzimuth =
            sunPosition.azimuth.withDeclination(-declination).value
        val moonAzimuth =
            moonPosition.azimuth.withDeclination(-declination).value

        return AstroPositions(
            moonPosition.altitude,
            sunPosition.altitude,
            moonAzimuth,
            sunAzimuth
        )
    }

    override fun onResume() {
        super.onResume()
        chart.setBands(prefs.astronomy.showAstronomyBands)
        binding.displayDate.reset()
        requestLocationUpdate()

        CustomUiUtils.oneTimeToast(
            requireContext(),
            getString(R.string.tap_sun_moon_hint),
            "cache_tap_sun_moon_shown"
        )
    }

    override fun onPause() {
        super.onPause()
        gps.stop(this::onLocationUpdate)
        gpsErrorShown = false
        moonUpdaterQueue.cancel()
    }

    private fun requestLocationUpdate() {
        location = gps.location
        if (gps.hasValidReading) {
            onLocationUpdate()
        } else {
            gps.start(this::onLocationUpdate)
        }
    }

    private fun onLocationUpdate(): Boolean {
        location = gps.location
        return false
    }

    private fun getDeclination(): Float {
        return if (prefs.compass.useTrueNorth) 0f else declination.getDeclination()
    }

    private suspend fun updateMoonUI() {
        if (!isBound) {
            return
        }

        val time = if (isSeeking) {
            currentSeekChartTime.truncatedTo(ChronoUnit.HOURS)
        } else if (displayDate == LocalDate.now()) {
            ZonedDateTime.now()
        } else {
            displayDate.atStartOfDay(ZoneId.systemDefault())
        }

        val moonPhase = onDefault { astronomyService.getMoonPhase(time) }
        val tilt = onDefault { astronomyService.getMoonTilt(location, time) }

        withContext(Dispatchers.Main) {
            if (!isBound) {
                return@withContext
            }
            val size = Resources.dp(requireContext(), 24f).toInt()
            chart.setMoonImage(
                MoonPhaseImageMapper(requireContext()).getPhaseImage(
                    moonPhase.phaseAngle,
                    size,
                    size,
                    tilt
                )
            )
        }
    }

    private suspend fun updateAstronomyChart() {
        val displayDate = binding.displayDate.date

        data = onDefault {
            val time =
                if (displayDate == LocalDate.now()) ZonedDateTime.now() else displayDate.atStartOfDay()
                    .toZonedDateTime()
            astroChartDataProvider.get(location, time)
        }

        minChartTime = data.sun.first().time.toZonedDateTime()
        maxChartTime = data.sun.last().time.toZonedDateTime()

        onMain {
            chart.plot(data.sun, data.moon)
            plotCurrentPositions(displayDate)
        }
    }

    private fun plotSeekPositions() {
        plotMoonImage(data.moon, currentSeekChartTime)
        plotSunImage(data.sun, currentSeekChartTime)
    }

    private fun plotSunImage(
        altitudes: List<Reading<Float>>, time: ZonedDateTime = ZonedDateTime.now()
    ) {
        val instant = time.toInstant()
        val current = altitudes.minByOrNull {
            Duration.between(instant, it.time).abs()
        }
        chart.moveSun(current)
    }

    private fun plotMoonImage(
        altitudes: List<Reading<Float>>,
        time: ZonedDateTime = ZonedDateTime.now(),
    ) {
        val instant = time.toInstant()
        val current = altitudes.minByOrNull {
            Duration.between(instant, it.time).abs()
        }
        chart.moveMoon(current)
    }

    private suspend fun updateAstronomyDetails() {
        if (!isBound) {
            return
        }

        val displayDate = binding.displayDate.date

        onDefault {
            val declination = getDeclination()

            val items = producers.map { it.getListItem(displayDate, location, declination) }

            onMain {
                binding.astronomyDetailList.setItems(items.filterNotNull())
            }
        }
    }

    private suspend fun displayTimeUntilNextSunEvent() {
        val currentTime = LocalDateTime.now()

        val (nextSunrise, nextSunset) = onDefault {
            astronomyService.getNextSunrise(location, sunTimesMode) to
                    astronomyService.getNextSunset(location, sunTimesMode)
        }

        onMain {
            if (nextSunrise != null && (nextSunset == null || nextSunrise.isBefore(nextSunset))) {
                binding.astronomyTitle.title.text =
                    formatService.formatDuration(Duration.between(currentTime, nextSunrise))
                binding.astronomyTitle.subtitle.text = getString(R.string.until_sunrise)
            } else if (nextSunset != null) {
                binding.astronomyTitle.title.text =
                    formatService.formatDuration(Duration.between(currentTime, nextSunset))
                binding.astronomyTitle.subtitle.text = getString(R.string.until_sunset)
            } else if (astronomyService.isSunUp(location)) {
                binding.astronomyTitle.title.text = getString(R.string.sun_up_no_set)
                binding.astronomyTitle.subtitle.text = getString(R.string.sun_does_not_set)
            } else {
                binding.astronomyTitle.title.text = getString(R.string.sun_down_no_set)
                binding.astronomyTitle.subtitle.text = getString(R.string.sun_does_not_rise)
            }
        }
    }

    private fun detectAndShowGPSError() {
        if (gpsErrorShown) {
            return
        }

        if (gps is MockedGPS && prefs.gps.locationOverride == Coordinate.zero) {
            val activity = requireActivity() as MainActivity
            val navController = findNavController()
            val error = UserError(
                ErrorBannerReason.LocationNotSet,
                getString(R.string.location_not_set),
                R.drawable.satellite,
                getString(R.string.set)
            ) {
                activity.errorBanner.dismiss(ErrorBannerReason.LocationNotSet)
                navController.navigate(R.id.calibrateGPSFragment)
            }
            activity.errorBanner.report(error)
            gpsErrorShown = true
        } else if (gps is CachedGPS && location == Coordinate.zero) {
            val error = UserError(
                ErrorBannerReason.NoGPS, getString(R.string.location_disabled), R.drawable.satellite
            )
            (requireActivity() as MainActivity).errorBanner.report(error)
            gpsErrorShown = true
        }
    }

    override fun generateBinding(
        layoutInflater: LayoutInflater, container: ViewGroup?
    ): ActivityAstronomyBinding {
        return ActivityAstronomyBinding.inflate(layoutInflater, container, false)
    }

    override fun onUpdate() {
        effect("location_unset", gps, lifecycleHookTrigger.onResume()) {
            detectAndShowGPSError()
        }

        effect(
            "list",
            displayDate,
            location,
            lifecycleHookTrigger.onResume()
        ) {
            inBackground {
                updateAstronomyDetails()
            }
        }

        effect(
            "seek_details",
            currentSeekChartTime,
            displayDate,
            isSeeking,
            location,
            lifecycleHookTrigger.onResume()
        ) {
            if (!isSeeking) {
                return@effect
            }
            updateSeekPositions()
            binding.seekTime.text = formatService.formatTime(
                currentSeekChartTime.toLocalTime(),
                includeSeconds = false
            )
        }

        effect(
            "chart",
            displayDate,
            location,
            triggers.frequency("chart", Duration.ofMinutes(1)),
            lifecycleHookTrigger.onResume()
        ) {
            inBackground {
                if (!isBound) {
                    return@inBackground
                }
                updateAstronomyChart()

                if (isSeeking) {
                    plotSeekPositions()
                }
            }
        }

        effect("seek_chart", currentSeekChartTime, isSeeking) {
            if (isSeeking) {
                plotSeekPositions()
            }
        }

        effect(
            "sun_time",
            location,
            triggers.frequency("sun_time", Duration.ofMinutes(1)),
            lifecycleHookTrigger.onResume()
        ) {
            inBackground {
                displayTimeUntilNextSunEvent()
            }
        }

        val seekHour = currentSeekChartTime.truncatedTo(ChronoUnit.HOURS)
        effect(
            "moon_phase",
            displayDate,
            seekHour,
            isSeeking,
            triggers.frequency("moon_phase", Duration.ofMinutes(15)),
            lifecycleHookTrigger.onResume()
        ) {
            inBackground {
                moonUpdaterQueue.enqueue {
                    updateMoonUI()
                }
            }
        }

        effect("day_view_decorator", location) {
            binding.displayDate.setDayViewDecorator(
                AstronomyDayViewDecorator(location, viewLifecycleOwner.lifecycleScope)
            )
        }
    }

}
