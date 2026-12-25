package com.kylecorry.trail_sense.settings.ui

import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.preference.ListPreference
import com.kylecorry.andromeda.fragments.AndromedaPreferenceFragment
import com.kylecorry.andromeda.pickers.Pickers
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.preferences.setOptions
import com.kylecorry.trail_sense.tools.paths.infrastructure.BacktrackAutomations
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.DistanceUtils
import com.kylecorry.trail_sense.shared.DistanceUtils.toRelativeDistance
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.automations.Automation
import com.kylecorry.trail_sense.shared.automations.AutomationRepo
import com.kylecorry.trail_sense.shared.permissions.requestBacktrackPermission
import com.kylecorry.trail_sense.shared.permissions.requestNotifications
import com.kylecorry.trail_sense.shared.preferences.setupDistanceSetting
import com.kylecorry.trail_sense.shared.preferences.setupNotificationSetting
import com.kylecorry.trail_sense.shared.preferences.setupSetting
import com.kylecorry.trail_sense.shared.sensors.gps.GPSPowerMode
import com.kylecorry.trail_sense.tools.paths.PathsToolRegistration
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.hiking.HikingService
import com.kylecorry.trail_sense.tools.paths.infrastructure.BacktrackScheduler
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathService
import com.kylecorry.trail_sense.tools.paths.infrastructure.services.BacktrackService
import com.kylecorry.trail_sense.tools.paths.ui.ElevationSmoothingChartPreference
import com.kylecorry.trail_sense.tools.paths.ui.commands.ChangeBacktrackFrequencyCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.ToggleBacktrackCommand
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class PathsSettingsFragment : AndromedaPreferenceFragment() {

    private val formatService by lazy { FormatService.getInstance(requireContext()) }
    private val prefs by lazy { UserPreferences(requireContext()) }
    private val elevationSmoothingChart
        get() = findPreference<ElevationSmoothingChartPreference>(getString(R.string.pref_holder_elevation_smoothing_chart))
    private var elevationPreviewPath = emptyList<PathPoint>()
    private var elevationPreviewJob: Job? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupElevationSmoothingPreview()
    }

    override fun onDestroyView() {
        elevationSmoothingChart?.releaseChart()
        super.onDestroyView()
    }

    private fun setupElevationSmoothingPreview() {
        val context = requireContext()
        viewLifecycleOwner.lifecycleScope.launch {
            val pathService = PathService.getInstance(context)
            val path = onIO {
                val pathId = pathService.getMostRecentPathIdWithElevationChange(MIN_PREVIEW_ELEVATION_CHANGE_METERS)
                    ?: return@onIO null
                pathService.getWaypoints(pathId)
                    .sortedBy { it.id }
                    .filter { it.elevation != null }
                    .downsample(MAX_PREVIEW_POINTS)
            } ?: return@launch
            elevationPreviewPath = path
            elevationSmoothingChart?.setPath(path)
            elevationSmoothingChart?.isVisible = true
            updateElevationSmoothingPreview(prefs.paths.elevationSmoothing)
        }
    }

    private fun updateElevationSmoothingPreview(smoothing: Float) {
        elevationPreviewJob?.cancel()
        elevationPreviewJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(PREVIEW_DEBOUNCE_MS.milliseconds)
            val smoothed = onDefault { HikingService.correctElevations(elevationPreviewPath, smoothing) }
            elevationSmoothingChart?.plot(smoothed)
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.paths_preferences, rootKey)
        setupBacktrackAutomation()
        setupElevationSmoothing()
        setupBacktrack()
    }

    private fun setupElevationSmoothing() {
        setupSetting(
            seekBar(R.string.pref_elevation_smoothing),
            setup = {
                value = (prefs.paths.elevationSmoothing * prefs.paths.elevationSmoothingScale).toInt()
                onChange(this) {
                    updateElevationSmoothingPreview(it.toString().toFloat() / prefs.paths.elevationSmoothingScale)
                }
            },
            render = { summary = formatService.formatPercentage(prefs.paths.elevationSmoothing * 100) }
        )
    }

    private fun setupBacktrack() {
        val backtrackService =
            Tools.getService(requireContext(), PathsToolRegistration.SERVICE_BACKTRACK) ?: return

        setupSetting(
            switch(R.string.pref_backtrack_enabled),
            setup = { isEnabled = !backtrackService.isBlocked() },
            render = { isChecked = prefs.paths.backtrackEnabled },
            onClick = { ToggleBacktrackCommand(this) { it.isChecked = false }.execute() }
        )

        onChange(switch(R.string.pref_backtrack_keep_awake)) { restartBacktrack() }

        val gpsPowerModeNames = mapOf(
            GPSPowerMode.Inherit to getString(R.string.gps_power_usage_inherit),
            GPSPowerMode.Low to getString(R.string.gps_power_usage_low),
            GPSPowerMode.Balanced to getString(R.string.gps_power_usage_balanced),
            GPSPowerMode.High to getString(R.string.gps_power_usage_high)
        )
        setupSetting(
            list(R.string.pref_backtrack_gps_power_usage),
            setup = {
                setOptions(gpsPowerModeNames) { it.id.toString() }
                onChange(this) { restartBacktrack() }
            },
            render = { isVisible = !prefs.paths.backtrackKeepDeviceAwake }
        )

        setupSetting(
            preference(R.string.pref_backtrack_interval),
            render = {
                summary = formatService.formatDuration(prefs.paths.backtrackRecordFrequency, includeSeconds = true)
            },
            onClick = { ChangeBacktrackFrequencyCommand(requireContext(), lifecycleScope) { }.execute() }
        )

        setupDistanceSetting(
            getString(R.string.pref_backtrack_min_distance_holder),
            {
                prefs.paths.backtrackMinimumDistance
                    .convertTo(prefs.baseDistanceUnits)
                    .toRelativeDistance()
            },
            { distance ->
                prefs.paths.backtrackMinimumDistance = distance ?: Distance.meters(0f)
            },
            DistanceUtils.hikingDistanceUnits,
            description = getString(R.string.pref_backtrack_min_distance_summary)
        )

        setupSetting(
            preference(R.string.pref_backtrack_path_color),
            render = { icon?.setTint(prefs.paths.defaultPathColor.color) },
            onClick = {
                CustomUiUtils.pickColor(requireContext(), prefs.paths.defaultPathColor, it.title.toString()) { color ->
                    color?.let { prefs.paths.defaultPathColor = color }
                }
            }
        )

        setupSetting(
            preference(R.string.pref_backtrack_history_days),
            render = { summary = formatService.formatDays(prefs.paths.backtrackHistory.toDays().toInt()) },
            onClick = {
                Pickers.number(
                    requireContext(),
                    it.title.toString(),
                    null,
                    prefs.paths.backtrackHistory.toDays().toInt(),
                    allowDecimals = false,
                    allowNegative = false,
                    hint = getString(R.string.days)
                ) { days ->
                    days?.let { prefs.paths.backtrackHistory = Duration.ofDays(days.toLong()) }
                }
            }
        )

        setupNotificationSetting(
            getString(R.string.pref_backtrack_notifications_link),
            BacktrackService.FOREGROUND_CHANNEL_ID,
            getString(R.string.backtrack)
        )
    }

    private fun restartBacktrack() {
        lifecycleScope.launch { BacktrackScheduler.restart(requireContext()) }
    }

    private fun setupBacktrackAutomation() {
        val repo = getAppService<AutomationRepo>()
        val triggers = mutableMapOf<ListPreference, List<Automation>>()
        val stop = list(R.string.pref_backtrack_stop_trigger) ?: return
        val automaticOnly = switch(R.string.pref_backtrack_stop_automatic_only) ?: return
        automaticOnly.isEnabled = false

        fun save(options: List<Automation>, selected: Automation?) {
            lifecycleScope.launch { repo.setSelection(options, selected) }
        }

        fun setupTrigger(preference: ListPreference, choices: List<Pair<Int, Automation>>, needsLocation: Boolean = false) {
            val options = choices.map { it.second }
            val names = choices.associate { (name, automation) -> automation.broadcast to getString(name) }
            preference.setOptions(mapOf(MANUAL to getString(R.string.manual)) + names)
            preference.setOnPreferenceChangeListener { _, value ->
                val selected = options.firstOrNull { it.broadcast == value }
                if (selected != null && needsLocation) {
                    requestBacktrackPermission { granted ->
                        if (granted) {
                            save(options, selected)
                            requestNotifications()
                        }
                    }
                } else {
                    save(options, selected)
                }
                false
            }
            triggers[preference] = options
        }

        setupTrigger(
            list(R.string.pref_backtrack_start_trigger) ?: return,
            listOf(R.string.start_navigation to BacktrackAutomations.start),
            needsLocation = true
        )
        setupTrigger(
            stop,
            listOf(R.string.stop_navigation to BacktrackAutomations.stop)
        )
        lifecycleScope.launch {
            repo.getAll().collect { rules ->
                for ((preference, options) in triggers) {
                    preference.value = options.firstOrNull { it in rules }?.broadcast ?: MANUAL
                }
                automaticOnly.isEnabled = stop.value != MANUAL
            }
        }
    }

    companion object {
        private const val MANUAL = "manual"
        private const val MIN_PREVIEW_ELEVATION_CHANGE_METERS = 50f
        private const val MAX_PREVIEW_POINTS = 200
        private const val PREVIEW_DEBOUNCE_MS = 100L

        private fun <T> List<T>.downsample(maxSize: Int): List<T> {
            if (size <= maxSize) {
                return this
            }
            return List(maxSize) { this[it * lastIndex / (maxSize - 1)] }
        }
    }
}
