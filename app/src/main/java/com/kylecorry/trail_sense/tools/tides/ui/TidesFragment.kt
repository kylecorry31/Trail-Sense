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
import com.kylecorry.trail_sense.tools.tides.domain.TideService
import com.kylecorry.trail_sense.tools.tides.domain.TideTable
import com.kylecorry.trail_sense.tools.tides.domain.commands.CurrentTideCommand
import com.kylecorry.trail_sense.tools.tides.domain.commands.DailyTideCommand
import com.kylecorry.trail_sense.tools.tides.domain.commands.LoadTideTableCommand
import com.kylecorry.trail_sense.tools.tides.ui.mappers.TideListItemMapper
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.Duration
import java.time.Instant
import java.time.LocalDate


class TidesFragment : TrailSenseReactiveFragment(R.layout.fragment_tool_tide, INTERVAL_1_FPS) {

    private fun updateTideList(
        tides: List<Tide>,
        table: TideTable?,
        mapper: TideListItemMapper,
        tideList: AndromedaListView
    ) {
        if (table?.usesHarmonics == true) {
            tideList.setItems(tides, mapper)
            return
        }

        val updatedTides = tides.map {
            val matchingTide = table?.tides?.firstOrNull { t ->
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
        val loadTideCommand = useMemo(context) { LoadTideTableCommand(context) }
        val chart = useMemo(chartView) { TideChart(chartView) }
        val (displayDate, setDisplayDate) = useState(LocalDate.now())
        val (table, setTable) = useState<TideTable?>(null)
        val (loadState, setLoadState) = useState<TideTableLoadState>(TideTableLoadState.NotRequested)
        val loadTideTable = useBackgroundCallback(
            loadTideCommand,
            context,
            setLoadState
        ) {
            val updatedTable = loadTideCommand.execute()
            val locationSubsystem = LocationSubsystem.getInstance(context)
            if (updatedTable?.isAutomaticNearbyTide == true &&
                locationSubsystem.locationAge > Duration.ofMinutes(30)
            ) {
                locationSubsystem.updateLocation()
            }
            currentCoroutineContext().ensureActive()
            setLoadState(TideTableLoadState.Loaded(updatedTable))
        }
        val isLoading = loadState !is TideTableLoadState.Loaded
        val daily = useBackgroundMemo(
            table,
            displayDate,
            dailyTideCommand,
            lifecycleHookTrigger.onResume(),
            cancelWhenRerun = true
        ) {
            table?.let { dailyTideCommand.execute(it, displayDate) }
        }
        val current = useBackgroundMemo(
            table,
            displayDate,
            currentTideCommand,
            lifecycleHookTrigger.onResume(),
            frequency(Duration.ofMinutes(1)),
            cancelWhenRerun = true
        ) {
            table?.let { currentTideCommand.execute(it) }
        }
        val mapper = useMemo(context, table) {
            TideListItemMapper(context) { table?.usesHarmonics == true }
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
            if (loadState is TideTableLoadState.Loading) {
                tideList.setItems(emptyList())
            }
        }

        useEffect(loadState, setTable) {
            val result = loadState as? TideTableLoadState.Loaded ?: return@useEffect
            setTable(result.table)
            if (result.table == null) {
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
            table,
            setLoadState,
            loadTideTable
        ) {
            if (table == null) {
                setDisplayDate(LocalDate.now())
                ShowTideDisclaimerCommand(this) {
                    setLoadState(TideTableLoadState.Loading)
                    loadTideTable()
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
            table,
            mapper,
            lifecycleHookTrigger.onResume()
        ) {
            val daily = daily ?: return@useEffect
            chart.plot(daily.waterLevels, daily.waterLevelRange)
            updateTideList(daily.tides, table, mapper, tideList)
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

        useEffect(tideTitle, table, formatService, lifecycleHookTrigger.onResume()) {
            val table = table ?: return@useEffect
            tideTitle.subtitle.text = table.name
                ?: if (table.location != null) formatService.formatLocation(table.location) else getString(
                    android.R.string.untitled
                )
        }

    }

    private sealed class TideTableLoadState {
        object NotRequested : TideTableLoadState()
        object Loading : TideTableLoadState()
        data class Loaded(val table: TideTable?) : TideTableLoadState()
    }

}
