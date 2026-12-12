package com.kylecorry.trail_sense.tools.tides.ui

import android.annotation.SuppressLint
import android.view.View
import androidx.core.view.isVisible
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.setCompoundDrawables
import com.kylecorry.andromeda.fragments.useBackgroundCallback
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.list.AndromedaListView
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.useResumeEffect
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.shared.views.DatePickerView
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.CurrentTideCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.DailyTideCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.LoadTideSourceCommand
import com.kylecorry.trail_sense.tools.tides.ui.mappers.TideListItemMapper
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.Duration
import java.time.Instant
import java.time.LocalDate


class TidesFragment : TrailSenseReactiveFragment(R.layout.fragment_tool_tide, INTERVAL_1_FPS) {

    private fun updateTideList(
        tides: List<Tide>,
        source: TideSource?,
        mapper: TideListItemMapper,
        tideList: AndromedaListView
    ) {
        if (source?.usesHarmonics == true) {
            tideList.setItems(tides, mapper)
            return
        }

        val updatedTides = tides.map {
            val matchingTide = source?.tides?.firstOrNull { t ->
                Duration.between(t.time, it.time).abs() < Duration.ofMinutes(2)
            }

            it.copy(height = matchingTide?.height)
        }

        tideList.setItems(updatedTides, mapper)
    }

    override fun update() {
        val context = useAndroidContext()
        val tideTitle = useView<Toolbar>(R.id.tide_title)
        val loading = useView<View>(R.id.loading)
        val tideListDate = useView<DatePickerView>(R.id.tide_list_date)
        val chartView = useView<Chart>(R.id.chart)
        val tideList = useView<AndromedaListView>(R.id.tide_list)
        val rightButton = tideTitle.rightButton
        val formatService = useMemo(context) { FormatService.getInstance(context) }
        val prefs = useMemo(context) { UserPreferences(context) }
        val units = prefs.baseDistanceUnits
        val tideService = useMemo(context) { TideService(context) }
        val currentTideCommand = useMemo(tideService) { CurrentTideCommand(tideService) }
        val dailyTideCommand = useMemo(tideService) { DailyTideCommand(tideService) }
        val loadTideCommand = useMemo(context) { LoadTideSourceCommand(context) }
        val chart = useMemo(chartView) { TideChart(chartView) }
        val (displayDate, setDisplayDate) = useState(LocalDate.now())
        val (source, setTable) = useState<TideSource?>(null)
        val (loadState, setLoadState) = useState<TideSourceLoadState>(TideSourceLoadState.NotRequested)
        val loadTideSource = useBackgroundCallback(
            loadTideCommand,
            context,
            setLoadState
        ) {
            val updatedSource = loadTideCommand.execute()
            val locationSubsystem = LocationSubsystem.getInstance(context)
            if (updatedSource?.isAutomaticNearbyTide == true &&
                locationSubsystem.locationAge > Duration.ofMinutes(30)
            ) {
                locationSubsystem.updateLocation()
            }
            currentCoroutineContext().ensureActive()
            setLoadState(TideSourceLoadState.Loaded(updatedSource))
        }
        val isLoading = loadState !is TideSourceLoadState.Loaded
        val daily = useBackgroundMemo(
            source,
            displayDate,
            dailyTideCommand,
            lifecycleHookTrigger.onResume(),
            cancelWhenRerun = true
        ) {
            source?.let { dailyTideCommand.execute(it, displayDate) }
        }
        val current = useBackgroundMemo(
            source,
            displayDate,
            currentTideCommand,
            lifecycleHookTrigger.onResume(),
            frequency(Duration.ofMinutes(1)),
            cancelWhenRerun = true
        ) {
            source?.let { currentTideCommand.execute(it) }
        }
        val mapper = useMemo(context, source) {
            TideListItemMapper(context) { source?.usesHarmonics == true }
        }

        useEffect(rightButton, setTable) {
            rightButton.setOnClickListener {
                setTable(null)
                findNavController().navigate(R.id.action_tides_to_tideList)
            }
        }

        useEffect(loading, isLoading) {
            loading.isVisible = isLoading
        }

        useEffect(tideList, loadState) {
            if (loadState is TideSourceLoadState.Loading) {
                tideList.setItems(emptyList())
            }
        }

        useEffect(loadState, setTable) {
            val result = loadState as? TideSourceLoadState.Loaded ?: return@useEffect
            setTable(result.source)
            if (result.source == null) {
                Alerts.dialog(
                    requireContext(),
                    getString(R.string.no_tides),
                    getString(R.string.calibrate_new_tide)
                ) { cancelled ->
                    if (!cancelled) {
                        findNavController().navigate(R.id.action_tides_to_tideList)
                    }
                }
            }
        }

        useEffect(tideListDate, setDisplayDate) {
            tideListDate.setOnDateChangeListener {
                setDisplayDate(it)
            }
        }

        useResumeEffect(
            setDisplayDate,
            source,
            setLoadState,
            loadTideSource
        ) {
            if (source == null) {
                setDisplayDate(LocalDate.now())
                ShowTideDisclaimerCommand(this) {
                    setLoadState(TideSourceLoadState.Loading)
                    loadTideSource()
                }.execute()
            }
        }

        useEffect(tideListDate, displayDate, lifecycleHookTrigger.onResume()) {
            // WHY: Setting the date only triggers a change event if it actually changes
            tideListDate.date = displayDate
        }

        useEffect(tideTitle, current, formatService, units, lifecycleHookTrigger.onResume()) {
            val current = current ?: return@useEffect
            val name = TideFormatter(requireContext()).getTideTypeName(current.type)
            val waterLevel = if (current.waterLevel != null) {
                val height = Distance.meters(current.waterLevel).convertTo(units)
                " (${formatService.formatDistance(height, 2, true)})"
            } else {
                ""
            }
            @SuppressLint("SetTextI18n")
            tideTitle.title.text = name + waterLevel
            tideTitle.title.setCompoundDrawables(
                Resources.dp(requireContext(), 24f).toInt(),
                left = if (current.rising) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down
            )
            CustomUiUtils.setImageColor(
                tideTitle.title,
                Resources.androidTextColorSecondary(requireContext())
            )
        }

        useEffect(
            tideList,
            daily,
            displayDate,
            chart,
            source,
            mapper,
            lifecycleHookTrigger.onResume()
        ) {
            val daily = daily ?: return@useEffect
            chart.plot(daily.waterLevels, daily.waterLevelRange)
            updateTideList(daily.tides, source, mapper, tideList)
        }

        useEffect(chart, daily, displayDate, lifecycleHookTrigger.onResume()) {
            val daily = daily ?: return@useEffect
            val currentLevel = daily.waterLevels.minByOrNull {
                Duration.between(Instant.now(), it.time).abs()
            }
            if (currentLevel != null && displayDate == LocalDate.now()) {
                chart.highlight(currentLevel, daily.waterLevelRange)
            } else {
                chart.removeHighlight()
            }
        }

        useEffect(tideTitle, source, formatService, lifecycleHookTrigger.onResume()) {
            val source = source ?: return@useEffect
            val location = source.location
            tideTitle.subtitle.text = source.name
                ?: if (location != null) formatService.formatLocation(location) else getString(
                    android.R.string.untitled
                )
        }

    }

    private sealed class TideSourceLoadState {
        object NotRequested : TideSourceLoadState()
        object Loading : TideSourceLoadState()
        data class Loaded(val source: TideSource?) : TideSourceLoadState()
    }

}
